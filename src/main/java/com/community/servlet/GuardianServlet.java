package com.community.servlet;

import com.community.dao.ElderlyDao;
import com.community.dao.GuardianDao;
import com.community.engine.GuardianService;
import com.community.engine.JudgmentEngine;
import com.community.engine.ReportSafeTriage;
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
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;

/** 平安守护外呼：分批调度触发、外呼记录查询。 */
@WebServlet("/api/guardian/calls")
public class GuardianServlet extends BaseServlet {

    private final GuardianService service = new GuardianService();
    private final GuardianDao dao = new GuardianDao();
    private final ElderlyDao elderlyDao = new ElderlyDao();
    private final ResponsePathEngine responseEngine = new ResponsePathEngine();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        WebUtil.UserBrief u = currentUser(req);
        boolean staff = "ADMIN".equals(u.role) || "GRID".equals(u.role);
        boolean family = "FAMILY".equals(u.role) || "ELDER".equals(u.role);
        if (!staff && !family) {
            fail(resp, 403, "无权查看外呼记录");
            return;
        }
        Long elderlyId = WebUtil.paramLong(req, "elderlyId", 0);
        String judgedStatus = WebUtil.param(req, "judgedStatus", "");
        Integer days = daysParam(req);
        int pageNum = pageParam(req);
        int pageSize = pageSizeParam(req, 10);
        boolean paged = isPaged(req) && staff;
        List<com.community.entity.CallRecord> list = new ArrayList<com.community.entity.CallRecord>();
        if (staff) {
            list = dao.listCalls(elderlyId > 0 ? elderlyId : null,
                    judgedStatus.isEmpty() ? null : judgedStatus, days,
                    paged ? pageNum : 1, paged ? pageSize : 100);
        } else {
            for (Long id : linkedElderlyIds(u)) {
                if (elderlyId > 0 && !elderlyId.equals(id)) {
                    continue;
                }
                list.addAll(dao.listCalls(id, judgedStatus.isEmpty() ? null : judgedStatus, days, 1, 100));
            }
        }
        JSONArray arr = JsonUtil.fromList(list);
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            com.community.entity.Elderly e = elderlyDao.findById(o.optLong("elderlyId", 0));
            o.put("elderlyName", e == null ? "" : e.getName());
            o.put("elderlyPhone", e == null ? "" : e.getPhone());
            o.put("address", e == null ? "" : e.getAddress());
        }
        if (paged) {
            long total = dao.countCalls(elderlyId > 0 ? elderlyId : null,
                    judgedStatus.isEmpty() ? null : judgedStatus, days);
            okData(resp, pagedData(arr, total, pageNum, pageSize));
        } else {
            okData(resp, arr);
        }
    }

    /** 老人/家属仅可只读查看关联档案的外呼记录。 */
    private List<Long> linkedElderlyIds(WebUtil.UserBrief u) {
        List<Long> ids = new ArrayList<Long>();
        for (com.community.entity.Elderly e : elderlyDao.list(u.phone, null, 1, 100)) {
            ids.add(e.getId());
        }
        return ids;
    }

    /** 主动报平安仅由老人本人发起；平安守护处置统一由管理员负责，外呼调度仅开放给管理员和网格员。 */
    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        JSONObject b = WebUtil.readJson(req);
        if ("reportSafe".equals(b.optString("action", ""))) {
            reportSafe(req, resp, b);
            return;
        }
        if (!requireRole(req, resp, "ADMIN", "GRID")) {
            return;
        }
        List<Long> ids = new ArrayList<Long>();
        JSONArray arr = b.optJSONArray("elderlyIds");
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                long id = arr.optLong(i, 0);
                if (id > 0) {
                    ids.add(id);
                }
            }
        }
        GuardianService.BatchResult result = service.dispatch(ids);
        okData(resp, result);
    }

    /**
     * 语音报平安 + AI 三档分诊：仅老人本人可提交，且只能报自己关联的档案。
     * 正常：只入问安台账，当天免外呼；关注：走 A 链通知家属与管理员；紧急：走 B 链生成急救工单。
     * 不会因为报平安自动关闭任何已有异常事件或急救工单，也不会自动拨打 120。
     */
    private void reportSafe(HttpServletRequest req, HttpServletResponse resp, JSONObject b) throws IOException {
        WebUtil.UserBrief u = currentUser(req);
        if (!"ELDER".equals(u.role)) {
            fail(resp, 403, "仅老人本人可报平安");
            return;
        }
        List<Long> scope = linkedElderlyIds(u);
        long elderlyId = b.optLong("elderlyId", 0);
        if (elderlyId <= 0 && !scope.isEmpty()) {
            elderlyId = scope.get(0);
        }
        if (!scope.contains(elderlyId)) {
            fail(resp, 403, "未找到与您关联的老人档案，请联系社区网格员");
            return;
        }
        String text = b.optString("text", b.optString("asrText", "")).trim();
        if (text.isEmpty()) {
            fail(resp, 400, "请按住按钮说出身体状况后再提交");
            return;
        }
        if (text.length() > 480) {
            text = text.substring(0, 480);
        }
        Elderly elderly = elderlyDao.findById(elderlyId);
        if (elderly == null) {
            fail(resp, 400, "老人档案不存在");
            return;
        }

        // 幂等保护：当天已成功报过平安的老人再次提交时，直接返回已有判档，不再重复生成事件/工单
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        Date dayStart = cal.getTime();
        cal.add(Calendar.DAY_OF_MONTH, 1);
        Date dayEnd = cal.getTime();
        for (CallRecord old : dao.listSafeReports(dayStart, dayEnd)) {
            if (old.elderlyId == null || old.elderlyId.longValue() != elderlyId) {
                continue;
            }
            String oldStatus = old.judgedStatus == null || old.judgedStatus.isEmpty() ? "正常" : old.judgedStatus;
            String dupMsg = "今日已报过平安（AI 判定：" + oldStatus + "），无需重复提交，今天不会重复外呼。";
            JSONObject dup = new JSONObject();
            dup.put("callId", old.id);
            dup.put("elderlyId", elderlyId);
            dup.put("elderlyName", elderly.getName());
            dup.put("asrText", old.asrText == null ? "" : old.asrText);
            dup.put("judgedStatus", oldStatus);
            dup.put("responseLevel", old.responseLevel == null ? 0 : old.responseLevel);
            dup.put("path", "紧急".equals(oldStatus) ? "B" : ("关注".equals(oldStatus) ? "A" : JSONObject.NULL));
            dup.put("reason", "今日已报平安，重复提交已忽略");
            dup.put("message", dupMsg);
            dup.put("chainMessage", "");
            dup.put("eventId", JSONObject.NULL);
            dup.put("ticketId", JSONObject.NULL);
            dup.put("duplicate", true);
            JSONObject out = new JSONObject();
            out.put("code", 0);
            out.put("msg", dupMsg);
            out.put("data", dup);
            WebUtil.writeJson(resp, out);
            return;
        }

        Date now = new Date();
        CallRecord call = new CallRecord();
        call.elderlyId = elderlyId;
        call.callNo = "SAFE-" + now.getTime();
        call.startTime = now;
        call.endTime = now;
        call.attempt = 1;
        call.answerType = "语音";
        call.asrText = text;
        call.judgedStatus = "待判定";
        long callId = dao.addCall(call);
        call.id = callId;

        ReportSafeTriage.Result triage = ReportSafeTriage.judge(text);
        dao.updateJudged(callId, triage.status, triage.level);

        String chainMsg = "";
        Long eventId = null;
        Long ticketId = null;
        String msg;
        if (triage.level == ReportSafeTriage.LEVEL_EMERGENCY) {
            JudgmentEngine.Result jr = new JudgmentEngine.Result(
                    JudgmentEngine.LEVEL_EMERGENCY, JudgmentEngine.ST_EMERGENCY, "B",
                    "语音报平安 AI 判为紧急：" + triage.reason);
            chainMsg = responseEngine.startChain(call, elderly, jr);
            List<EmergencyTicket> tickets = dao.listTickets(elderlyId, 1, 5);
            for (EmergencyTicket t : tickets) {
                if (t.callRecordId != null && t.callRecordId.equals(callId)) {
                    ticketId = t.id;
                    break;
                }
            }
            msg = "AI 判档：紧急（" + triage.reason + "）。已生成急救工单并通知家属和网格员，"
                    + "系统不会自动拨打 120，是否送医由社区管理员核实后决定。";
        } else if (triage.level == ReportSafeTriage.LEVEL_ATTENTION) {
            JudgmentEngine.Result jr = new JudgmentEngine.Result(
                    JudgmentEngine.LEVEL_ATTENTION, JudgmentEngine.ST_ATTENTION, "A",
                    "语音报平安 AI 判为关注：" + triage.reason);
            chainMsg = responseEngine.startChain(call, elderly, jr);
            List<ResponseEvent> events = dao.listOpenEventsByElderly(elderlyId);
            for (ResponseEvent ev : events) {
                if (ev.callRecordId != null && ev.callRecordId.equals(callId)) {
                    eventId = ev.id;
                    break;
                }
            }
            msg = "AI 判档：关注（" + triage.reason + "）。已通知家属并生成异常核实事件（A 链），社区管理员会尽快跟进。";
        } else {
            msg = "AI 判档：正常。已记录本次语音报平安，今日不再重复外呼。";
        }

        JSONObject data = new JSONObject();
        data.put("callId", callId);
        data.put("elderlyId", elderlyId);
        data.put("elderlyName", elderly.getName());
        data.put("asrText", text);
        data.put("judgedStatus", triage.status);
        data.put("responseLevel", triage.level);
        data.put("path", triage.path == null ? JSONObject.NULL : triage.path);
        data.put("reason", triage.reason);
        data.put("message", msg);
        data.put("chainMessage", chainMsg == null ? "" : chainMsg);
        data.put("eventId", eventId == null ? JSONObject.NULL : eventId);
        data.put("ticketId", ticketId == null ? JSONObject.NULL : ticketId);
        JSONObject out = new JSONObject();
        out.put("code", 0);
        out.put("msg", msg);
        out.put("data", data);
        WebUtil.writeJson(resp, out);
    }
}
