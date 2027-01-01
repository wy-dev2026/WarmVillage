package com.community.servlet;

import com.community.dao.ElderlyDao;
import com.community.dao.GuardianDao;
import com.community.engine.ResponsePathEngine;
import com.community.entity.CallRecord;
import com.community.entity.Elderly;
import com.community.entity.ResponseEvent;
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
 * 响应事件（核心）：升级链路查询、链内事件、手动升级。
 * 事件通过 chain_id + parent_event_id 形成可追溯链路，状态显式建模。
 */
@WebServlet("/api/guardian/events")
public class ResponseEventServlet extends BaseServlet {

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
            fail(resp, 403, "无权查看告警事件");
            return;
        }
        List<Long> scope = staff ? null : linkedElderlyIds(u);

        String chainId = WebUtil.param(req, "chainId", "");
        if (!chainId.isEmpty()) {
            JSONObject detail = chainDetail(chainId);
            if (!staff && !inScope(detail.optJSONArray("events"), scope)) {
                fail(resp, 403, "无权查看该告警链路");
                return;
            }
            okData(resp, detail);
            return;
        }
        Long elderlyId = WebUtil.paramLong(req, "elderlyId", 0);
        String status = WebUtil.param(req, "status", "");
        String path = WebUtil.param(req, "path", "");
        Integer days = daysParam(req);
        int pageNum = pageParam(req);
        int pageSize = pageSizeParam(req, 20);
        boolean paged = isPaged(req) && staff;
        JSONArray arr = new JSONArray();
        if (staff) {
            JSONArray part = JsonUtil.fromList(dao.listEvents(elderlyId > 0 ? elderlyId : null,
                    status.isEmpty() ? null : status, path.isEmpty() ? null : path, days,
                    paged ? pageNum : 1, paged ? pageSize : 200));
            for (int i = 0; i < part.length(); i++) {
                arr.put(part.get(i));
            }
        } else {
            for (Long eid : scope) {
                JSONArray part = JsonUtil.fromList(dao.listEvents(eid,
                        status.isEmpty() ? null : status, path.isEmpty() ? null : path, days, 1, 200));
                for (int i = 0; i < part.length(); i++) {
                    arr.put(part.get(i));
                }
            }
        }
        for (int i = 0; i < arr.length(); i++) {
            enrich(arr.getJSONObject(i));
        }
        if (paged) {
            long total = dao.countEvents(elderlyId > 0 ? elderlyId : null,
                    status.isEmpty() ? null : status, path.isEmpty() ? null : path, days);
            okData(resp, pagedData(arr, total, pageNum, pageSize));
        } else {
            okData(resp, arr);
        }
    }

    /** 家属/老人仅能查看与本人手机号关联的老人。 */
    private List<Long> linkedElderlyIds(WebUtil.UserBrief u) {
        List<Long> ids = new java.util.ArrayList<Long>();
        String phone = u.phone == null ? "" : u.phone;
        for (Elderly e : elderlyDao.list(phone, null, 1, 100)) {
            ids.add(e.getId());
        }
        return ids;
    }

    private boolean inScope(JSONArray events, List<Long> scope) {
        if (events == null) {
            return false;
        }
        for (int i = 0; i < events.length(); i++) {
            if (scope.contains(events.getJSONObject(i).optLong("elderlyId", 0))) {
                return true;
            }
        }
        return false;
    }

    /** 手动升级（也用于演示超时升级）。 */
    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN", "GRID")) {
            return;
        }
        JSONObject b = WebUtil.readJson(req);
        if ("sweep".equals(b.optString("action", ""))) {
            int n = engine.upgradeSweep();
            ok(resp, "超时扫描完成，升级 " + n + " 个事件");
            return;
        }
        long id = b.optLong("eventId", 0);
        ok(resp, engine.manualUpgrade(id));
    }

    private JSONObject chainDetail(String chainId) {
        JSONObject o = new JSONObject();
        o.put("chainId", chainId);
        List<ResponseEvent> events = dao.listByChain(chainId);
        JSONArray arr = JsonUtil.fromList(events);
        for (int i = 0; i < arr.length(); i++) {
            enrich(arr.getJSONObject(i));
        }
        o.put("events", arr);
        // 同链路的外呼记录
        JSONArray calls = new JSONArray();
        for (ResponseEvent e : events) {
            if (e.callRecordId != null && calls.length() < 5) {
                CallRecord c = dao.findCall(e.callRecordId);
                if (c != null) {
                    calls.put(JsonUtil.fromBean(c));
                }
            }
        }
        o.put("calls", calls);
        return o;
    }

    private void enrich(JSONObject o) {
        Elderly e = elderlyDao.findById(o.optLong("elderlyId", 0));
        o.put("elderlyName", e == null ? "" : e.getName());
        o.put("address", e == null ? "" : e.getAddress());
        if (!o.isNull("callRecordId") && o.optLong("callRecordId", 0) > 0) {
            CallRecord c = dao.findCall(o.getLong("callRecordId"));
            if (c != null) {
                o.put("asrText", c.asrText);
                o.put("dtmfKey", c.dtmfKey);
                o.put("answerType", c.answerType);
            }
        }
    }
}
