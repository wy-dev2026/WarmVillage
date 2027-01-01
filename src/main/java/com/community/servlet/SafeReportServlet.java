package com.community.servlet;

import com.community.dao.ElderlyDao;
import com.community.dao.GuardianDao;
import com.community.engine.ResponsePathEngine;
import com.community.entity.CallRecord;
import com.community.entity.Elderly;
import com.community.entity.EmergencyTicket;
import com.community.entity.ResponseEvent;
import com.community.util.JsonUtil;
import com.community.util.WebUtil;
import org.json.JSONArray;
import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Calendar;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 报平安防误消警：老人今天已报平安，但仍有未关闭的异常事件/急救工单时，
 * 仅向管理员展示提示，必须由管理员人工确认后才允许关闭，绝不自动消警。
 */
@WebServlet("/api/guardian/safe-report")
public class SafeReportServlet extends BaseServlet {

    private final GuardianDao guardianDao = new GuardianDao();
    private final ElderlyDao elderlyDao = new ElderlyDao();
    private final ResponsePathEngine engine = new ResponsePathEngine();

    /** 管理员提示列表：今日已报平安且仍有未处理事件/工单的老人。 */
    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN", "GRID")) {
            return;
        }
        Date from = dayStart(new Date());
        Date to = nextDay(from);
        List<CallRecord> reports = guardianDao.listSafeReports(from, to);
        JSONArray arr = new JSONArray();
        Set<Long> seen = new HashSet<Long>();
        for (CallRecord call : reports) {
            Long elderlyId = call.elderlyId;
            if (elderlyId == null || !seen.add(elderlyId)) {
                continue;
            }
            List<ResponseEvent> openEvents = guardianDao.listOpenEventsByElderly(elderlyId);
            List<EmergencyTicket> openTickets = guardianDao.listOpenTicketsByElderly(elderlyId);
            if (openEvents.isEmpty() && openTickets.isEmpty()) {
                continue;
            }
            Elderly e = elderlyDao.findById(elderlyId);
            JSONObject o = new JSONObject();
            o.put("elderlyId", elderlyId);
            o.put("elderlyName", e == null ? "" : e.getName());
            o.put("address", e == null ? "" : e.getAddress());
            o.put("reportCallId", call.id);
            o.put("reportCallNo", call.callNo == null ? "" : call.callNo);
            o.put("reportTime", call.startTime == null ? "" : call.startTime.toString());
            o.put("reportText", call.asrText == null ? "" : call.asrText);
            o.put("judgedStatus", call.judgedStatus == null ? "" : call.judgedStatus);
            o.put("responseLevel", call.responseLevel == null ? 0 : call.responseLevel);
            o.put("message", "该老人今天已报平安，但仍有 " + openEvents.size() + " 个未处理事件、"
                    + openTickets.size() + " 个未闭环工单；系统未自动关闭，请核实后人工确认是否关闭。");
            o.put("openEvents", JsonUtil.fromList(openEvents));
            o.put("openTickets", JsonUtil.fromList(openTickets));
            arr.put(o);
        }
        okData(resp, arr);
    }

    /**
     * 管理员人工确认关闭：
     * action=closeEvent + eventId；action=closeTicket + ticketId；均需 confirm=true 二次确认。
     */
    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN")) {
            return;
        }
        JSONObject b = WebUtil.readJson(req);
        String action = b.optString("action", "");
        if (!b.optBoolean("confirm", false)) {
            fail(resp, 400, "关闭未处理事项需管理员二次确认");
            return;
        }
        Date from = dayStart(new Date());
        Date to = nextDay(from);
        WebUtil.UserBrief u = currentUser(req);
        String adminName = "管理员·" + (u.realName == null || u.realName.isEmpty() ? u.username : u.realName);

        if ("closeEvent".equals(action)) {
            long eventId = b.optLong("eventId", 0);
            ResponseEvent ev = guardianDao.findEvent(eventId);
            if (ev == null) {
                fail(resp, 404, "事件不存在");
                return;
            }
            boolean open = ResponseEvent.ST_PENDING_NOTIFY.equals(ev.status)
                    || ResponseEvent.ST_NOTIFIED.equals(ev.status)
                    || ResponseEvent.ST_PENDING_RECEIPT.equals(ev.status);
            if (!open) {
                fail(resp, 409, "事件已关闭或已升级，无需重复关闭");
                return;
            }
            if (!guardianDao.hasReportedSafe(ev.elderlyId, from, to)) {
                fail(resp, 409, "该老人今日未报平安，请走正常回执确认流程");
                return;
            }
            boolean ok = engine.confirm(eventId, u.id,
                    "管理员人工确认关闭：老人今日已报平安（" + adminName + "）");
            if (!ok) {
                fail(resp, 409, "事件已被并发处理，请刷新后重试");
                return;
            }
            ok(resp, "已人工确认关闭事件 #" + eventId + "，同链路未关闭事件已级联关闭");
            return;
        }

        if ("closeTicket".equals(action)) {
            long ticketId = b.optLong("ticketId", 0);
            EmergencyTicket t = guardianDao.findTicket(ticketId);
            if (t == null) {
                fail(resp, 404, "急救工单不存在");
                return;
            }
            if (!"未闭环".equals(t.status)) {
                fail(resp, 409, "工单已闭环或已撤销，无需重复关闭");
                return;
            }
            if (!guardianDao.hasReportedSafe(t.elderlyId, from, to)) {
                fail(resp, 409, "该老人今日未报平安，请按工单核实与决策流程处理");
                return;
            }
            if (t.gridVerify == null || t.gridVerify.trim().isEmpty()) {
                engine.verifyEmergency(ticketId, "管理员人工确认：老人今日已报平安，同意关闭工单");
            }
            boolean ok = engine.decideEmergency(ticketId, ResponsePathEngine.DECISION_NONE,
                    adminName + "（人工确认关闭）", "管理员确认关闭");
            if (!ok) {
                fail(resp, 409, "工单关闭失败，请刷新后重试");
                return;
            }
            ok(resp, "已人工确认关闭急救工单 #" + ticketId + "（决策：无需送医，操作已留痕）");
            return;
        }

        fail(resp, 400, "不支持的操作");
    }

    private static Date dayStart(Date d) {
        Calendar c = Calendar.getInstance();
        c.setTime(d);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTime();
    }

    private static Date nextDay(Date dayStart) {
        Calendar c = Calendar.getInstance();
        c.setTime(dayStart);
        c.add(Calendar.DAY_OF_MONTH, 1);
        return c.getTime();
    }
}
