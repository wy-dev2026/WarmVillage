package com.community.servlet;

import com.community.dao.ElderlyDao;
import com.community.dao.GuardianDao;
import com.community.engine.JudgmentEngine;
import com.community.engine.ResponsePathEngine;
import com.community.entity.CallRecord;
import com.community.entity.Elderly;
import com.community.entity.EmergencyTicket;
import com.community.util.JsonUtil;
import com.community.util.WebUtil;
import org.json.JSONArray;
import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;

/**
 * 急救工单（路径 B）：系统定位为“告警转播者”，不自动拨打 120，
 * 核实与是否急救统一由社区管理员处理，家属仅可只读查看进度。
 */
@WebServlet("/api/guardian/emergency-tickets")
public class EmergencyTicketServlet extends BaseServlet {

    private final GuardianDao dao = new GuardianDao();
    private final ElderlyDao elderlyDao = new ElderlyDao();
    private final ResponsePathEngine engine = new ResponsePathEngine();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        WebUtil.UserBrief u = currentUser(req);
        boolean staff = "ADMIN".equals(u.role) || "GRID".equals(u.role);
        boolean family = "FAMILY".equals(u.role) || "ELDER".equals(u.role);
        if (!staff && !family) {
            fail(resp, 403, "无权查看急救工单");
            return;
        }
        Long elderlyId = WebUtil.paramLong(req, "elderlyId", 0);
        String status = WebUtil.param(req, "status", "");
        Integer days = daysParam(req);
        int pageNum = pageParam(req);
        int pageSize = pageSizeParam(req, 20);
        boolean paged = isPaged(req) && staff;
        JSONArray arr = new JSONArray();
        if (staff) {
            append(arr, dao.listTickets(elderlyId > 0 ? elderlyId : null,
                    status.isEmpty() ? null : status, days,
                    paged ? pageNum : 1, paged ? pageSize : 100));
        } else {
            for (Long eid : linkedElderlyIds(u)) {
                append(arr, dao.listTickets(eid, status.isEmpty() ? null : status, days, 1, 100));
            }
        }
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            Elderly e = elderlyDao.findById(o.optLong("elderlyId", 0));
            o.put("elderlyName", e == null ? "" : e.getName());
            o.put("address", e == null ? "" : e.getAddress());
        }
        if (paged) {
            long total = dao.countTickets(elderlyId > 0 ? elderlyId : null,
                    status.isEmpty() ? null : status, days);
            okData(resp, pagedData(arr, total, pageNum, pageSize));
        } else {
            okData(resp, arr);
        }
    }

    private void append(JSONArray arr, List<EmergencyTicket> list) {
        JSONArray part = JsonUtil.fromList(list);
        for (int i = 0; i < part.length(); i++) {
            arr.put(part.get(i));
        }
    }

    private List<Long> linkedElderlyIds(WebUtil.UserBrief u) {
        List<Long> ids = new java.util.ArrayList<Long>();
        String phone = u.phone == null ? "" : u.phone;
        if (!phone.isEmpty()) {
            for (Elderly e : elderlyDao.list(phone, null, 1, 100)) {
                if (!ids.contains(e.getId())) {
                    ids.add(e.getId());
                }
            }
        }
        for (com.community.entity.FamilyContact c : elderlyDao.contactsByUser(u.id)) {
            if (c.elderlyId != null && !ids.contains(c.elderlyId)) {
                ids.add(c.elderlyId);
            }
        }
        return ids;
    }

    /** 手动生成急救工单（等价于路径 B 判定结果）。 */
    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        JSONObject b = WebUtil.readJson(req);
        String action = b.optString("action", "");
        if ("selfHelp".equals(action)) {
            selfHelp(req, resp, b);
            return;
        }
        WebUtil.UserBrief u = currentUser(req);
        boolean staff = "ADMIN".equals(u.role) || "GRID".equals(u.role);

        // ③ 核实回填：统一由社区管理员回填核实结果，不能直接闭环
        if ("verify".equals(action)) {
            if (!"ADMIN".equals(u.role)) {
                fail(resp, 403, "仅社区管理员可回填核实结果");
                return;
            }
            EmergencyTicket t = checkScope(req, resp, u, b.optLong("id", 0));
            if (t == null) {
                return;
            }
            String result = b.optString("result", "");
            if (!engine.verifyEmergency(t.id, result)) {
                fail(resp, 400, "核实结果为空或工单已结束，无法回填");
                return;
            }
            ok(resp, "管理员核实结果已回填");
            return;
        }

        // ④ 决策：二选一（已送医 / 无需送医），统一由社区管理员在核实后决策并留痕
        if ("decision".equals(action)) {
            if (!"ADMIN".equals(u.role)) {
                fail(resp, 403, "仅社区管理员可进行送医决策");
                return;
            }
            EmergencyTicket t = checkScope(req, resp, u, b.optLong("id", 0));
            if (t == null) {
                return;
            }
            String decision = b.optString("decision", "");
            if (ResponsePathEngine.normalizeDecision(decision) == null) {
                fail(resp, 400, "决策只能选择“已送医”或“无需送医”");
                return;
            }
            if (t.gridVerify == null || t.gridVerify.trim().isEmpty()) {
                fail(resp, 409, "请先回填管理员核实结果，再做出送医决策");
                return;
            }
            String by = "管理员·" + (u.realName == null || u.realName.isEmpty() ? u.username : u.realName)
                    + "（管理端决策）";
            String method = b.optString("method", "管理端决策");
            if (!engine.decideEmergency(t.id, decision, by, method, false)) {
                fail(resp, 409, "工单已闭环或已撤销，不能重复决策");
                return;
            }
            ok(resp, "已闭环：" + ResponsePathEngine.normalizeDecision(decision) + "（决策人 " + by + "）");
            return;
        }

        // ⑤-A 撤销第一层：家属或网格员现场核实为误报后提交撤销申请，不直接消警
        if ("requestRevoke".equals(action)) {
            if (!"FAMILY".equals(u.role) && !"GRID".equals(u.role)) {
                fail(resp, 403, "仅家属或网格员可提交现场核实后的撤销申请");
                return;
            }
            EmergencyTicket t = checkScope(req, resp, u, b.optLong("id", 0));
            if (t == null) {
                return;
            }
            if ("GRID".equals(u.role)) {
                Elderly e = elderlyDao.findById(t.elderlyId);
                if (e == null || e.getGridId() == null || e.getGridId().longValue() != u.id) {
                    fail(resp, 403, "仅该老人所属网格员可提交现场核实撤销申请");
                    return;
                }
            }
            if (!"未闭环".equals(t.status)) {
                fail(resp, 409, "工单已结束，无需再申请撤销");
                return;
            }
            if (t.revokeRequestBy != null && !t.revokeRequestBy.trim().isEmpty()) {
                fail(resp, 409, "该工单已提交过现场核实撤销申请，正在等待管理员复核");
                return;
            }
            String reason = b.optString("reason", "").trim();
            if (reason.isEmpty()) {
                fail(resp, 400, "请填写现场核实情况和撤销原因，以便留痕追溯");
                return;
            }
            String person = u.realName == null || u.realName.isEmpty() ? u.username : u.realName;
            String by = roleText(u.role) + "·" + person + "（现场核实）";
            if (!engine.requestRevoke(t.id, reason, by)) {
                fail(resp, 409, "撤销申请提交失败：工单可能已结束或被并发处理");
                return;
            }
            ok(resp, "已提交现场核实撤销申请，待社区管理员复核后生效；工单记录会保留不删除");
            return;
        }

        // ⑤-B 撤销第二/三层：管理员复核后执行撤销，全程留痕且记录不删除
        if ("revoke".equals(action)) {
            if (!"ADMIN".equals(u.role)) {
                fail(resp, 403, "仅社区管理员可复核撤销误报工单");
                return;
            }
            String reason = b.optString("reason", "");
            if (reason.trim().isEmpty()) {
                fail(resp, 400, "管理员复核撤销必须填写复核意见，以便留痕追溯");
                return;
            }
            String by = "管理员复核·" + (u.realName == null || u.realName.isEmpty() ? u.username : u.realName);
            if (!engine.revokeEmergency(b.optLong("id", 0), reason, by)) {
                fail(resp, 409, "工单不存在或已撤销");
                return;
            }
            ok(resp, "管理员已复核并撤销该误报工单，工单记录及申请/复核痕迹全部保留");
            return;
        }

        if (!requireRole(req, resp, "ADMIN", "GRID")) {
            return;
        }
        Long elderlyId = b.optLong("elderlyId", 0);
        Elderly e = elderlyDao.findById(elderlyId);
        if (e == null) {
            fail(resp, 400, "老人不存在");
            return;
        }
        CallRecord call = null;
        if (b.has("callRecordId") && !b.isNull("callRecordId")) {
            call = dao.findCall(b.getLong("callRecordId"));
        }
        if (call == null) {
            call = new CallRecord();
            call.elderlyId = e.getId();
            call.answerType = "按键";
            call.dtmfKey = "2";
        }
        JudgmentEngine.Result j = new JudgmentEngine.Result(JudgmentEngine.LEVEL_EMERGENCY,
                JudgmentEngine.ST_EMERGENCY, "B",
                b.optString("triggerDesc", "人工触发紧急工单"));
        String msg = engine.startChain(call, e, j);
        ok(resp, msg);
    }

    /** 管理员/网格员可操作任意工单；家属/老人只读查看与自己绑定老人的工单。 */
    private EmergencyTicket checkScope(HttpServletRequest req, HttpServletResponse resp,
                                       WebUtil.UserBrief u, long ticketId) throws IOException {
        EmergencyTicket t = dao.findTicket(ticketId);
        if (t == null) {
            fail(resp, 404, "工单不存在");
            return null;
        }
        boolean staff = "ADMIN".equals(u.role) || "GRID".equals(u.role);
        if (!staff) {
            if (!("FAMILY".equals(u.role) || "ELDER".equals(u.role)) || !linkedElderlyIds(u).contains(t.elderlyId)) {
                fail(resp, 403, "无权访问该资源");
                return null;
            }
        }
        return t;
    }

    private String roleText(String role) {
        if ("ADMIN".equals(role)) {
            return "管理员";
        }
        if ("GRID".equals(role)) {
            return "网格员";
        }
        return "家属";
    }

    /** 老人端一键求助：仅能为本人手机号关联的老人档案发起。 */
    private void selfHelp(HttpServletRequest req, HttpServletResponse resp, JSONObject b) throws IOException {
        WebUtil.UserBrief u = currentUser(req);
        if (!"ELDER".equals(u.role) && !"FAMILY".equals(u.role)) {
            fail(resp, 403, "仅老人或家属可发起一键求助");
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
        Elderly e = elderlyDao.findById(elderlyId);
        if (e == null) {
            fail(resp, 400, "老人档案不存在");
            return;
        }
        // 一键求助同样落一条问安/台账记录，保证四个发现入口汇入同一套判定与台账
        java.util.Date now = new java.util.Date();
        CallRecord call = new CallRecord();
        call.elderlyId = elderlyId;
        call.callNo = "HELP-" + now.getTime();
        call.startTime = now;
        call.endTime = now;
        call.attempt = 1;
        call.answerType = "一键求助";
        call.asrText = "居民端一键求助，请社区管理员立即核实处理";
        call.dtmfKey = "2";
        call.judgedStatus = "待判定";
        long callId = dao.addCall(call);
        call.id = callId;
        dao.updateJudged(callId, JudgmentEngine.ST_EMERGENCY, JudgmentEngine.LEVEL_EMERGENCY);
        JudgmentEngine.Result j = new JudgmentEngine.Result(JudgmentEngine.LEVEL_EMERGENCY,
                JudgmentEngine.ST_EMERGENCY, "B", "居民端一键求助，请社区管理员立即核实处理");
        ok(resp, engine.startChain(call, e, j));
    }
}
