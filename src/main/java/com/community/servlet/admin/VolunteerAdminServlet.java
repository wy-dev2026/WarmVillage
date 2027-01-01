package com.community.servlet.admin;

import com.community.dao.VolunteerDao;
import com.community.servlet.BaseServlet;
import com.community.util.JsonUtil;
import com.community.util.WebUtil;
import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;

/** 管理端志愿服务：志愿者名册、服务记录认证与驳回。 */
@WebServlet("/api/admin/volunteers")
public class VolunteerAdminServlet extends BaseServlet {

    private final VolunteerDao dao = new VolunteerDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN", "GRID")) {
            return;
        }
        JSONObject data = new JSONObject();
        String type = WebUtil.param(req, "type", "");
        int pageNum = WebUtil.paramInt(req, "pageNum", 1);
        int pageSize = WebUtil.paramInt(req, "pageSize", 200);
        if ("records".equals(type)) {
            long volunteerId = WebUtil.paramLong(req, "volunteerId", 0);
            String status = WebUtil.param(req, "status", "");
            data.put("list", JsonUtil.fromList(dao.listRecords(
                    volunteerId > 0 ? volunteerId : null,
                    status.isEmpty() ? null : status, pageNum, pageSize)));
        } else {
            data.put("list", JsonUtil.fromList(dao.listAll(
                    WebUtil.param(req, "keyword", ""), pageNum, pageSize)));
            data.put("total", dao.countAll());
        }
        okData(resp, data);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN")) {
            return;
        }
        JSONObject b = WebUtil.readJson(req);
        long recordId = b.optLong("recordId", 0);
        String status = b.optString("status", "").trim();
        if (!"已认证".equals(status) && !"已驳回".equals(status)) {
            fail(resp, 400, "认证结果只能为 已认证 或 已驳回");
            return;
        }
        Map<String, Object> record = dao.findRecord(recordId);
        if (record == null) {
            fail(resp, 404, "服务记录不存在");
            return;
        }
        WebUtil.UserBrief u = currentUser(req);
        String by = u.realName == null || u.realName.isEmpty() ? u.username : u.realName;
        String note = b.optString("note", "").trim();
        if (note.length() > 200) {
            note = note.substring(0, 200);
        }
        int rows = dao.reviewRecord(recordId, status, by, note);
        if (rows == 0) {
            fail(resp, 409, "该记录已处理，请刷新后重试");
            return;
        }
        long volunteerId = ((Number) record.get("volunteer_id")).longValue();
        double hours = dao.recalcHours(volunteerId);
        JSONObject data = new JSONObject();
        data.put("hours", hours);
        okData(resp, data);
    }
}
