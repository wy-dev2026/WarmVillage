package com.community.servlet.admin;

import com.community.dao.ElderlyDao;
import com.community.entity.Elderly;
import com.community.servlet.BaseServlet;
import com.community.util.WebUtil;
import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.List;

/** 老人档案管理（网格员录入 + 家属代填入口复用）。 */
@WebServlet("/api/admin/elderly")
public class ElderlyServlet extends BaseServlet {

    private final ElderlyDao dao = new ElderlyDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN", "GRID", "FAMILY")) {
            return;
        }
        String keyword = WebUtil.param(req, "keyword", null);
        Long gridId = WebUtil.paramLong(req, "gridId", 0);
        int pageNum = WebUtil.paramInt(req, "pageNum", 1);
        int pageSize = WebUtil.paramInt(req, "pageSize", 200);
        List<Elderly> list = dao.list(keyword, gridId > 0 ? gridId : null, pageNum, pageSize);
        okData(resp, list);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN", "GRID", "FAMILY")) {
            return;
        }
        JSONObject b = WebUtil.readJson(req);
        Elderly e = new Elderly();
        e.name = b.optString("name", "");
        e.gender = b.optString("gender", "");
        e.birthDate = date(b.optString("birthDate", ""));
        e.phone = b.optString("phone", "");
        e.address = b.optString("address", "");
        e.gridId = b.has("gridId") && !b.isNull("gridId") ? b.getLong("gridId") : null;
        e.healthTags = b.optString("healthTags", "");
        e.livingStatus = b.optString("livingStatus", "");
        e.source = b.optString("source", "网格员录入");
        if (e.name.isEmpty()) {
            fail(resp, 400, "姓名不能为空");
            return;
        }
        dao.insert(e);
        ok(resp, "档案已新增");
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN", "GRID")) {
            return;
        }
        JSONObject b = WebUtil.readJson(req);
        Elderly e = dao.findById(b.optLong("id", 0));
        if (e == null) {
            fail(resp, 404, "档案不存在");
            return;
        }
        if (b.has("name")) e.name = b.optString("name", e.name);
        if (b.has("gender")) e.gender = b.optString("gender", e.gender);
        if (b.has("birthDate")) e.birthDate = date(b.optString("birthDate", ""));
        if (b.has("phone")) e.phone = b.optString("phone", e.phone);
        if (b.has("address")) e.address = b.optString("address", e.address);
        if (b.has("gridId")) e.gridId = b.isNull("gridId") ? null : b.getLong("gridId");
        if (b.has("healthTags")) e.healthTags = b.optString("healthTags", e.healthTags);
        if (b.has("livingStatus")) e.livingStatus = b.optString("livingStatus", e.livingStatus);
        if (b.has("status")) e.status = b.optInt("status", 1);
        dao.update(e);
        ok(resp, "档案已更新");
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN", "GRID")) {
            return;
        }
        long id = WebUtil.paramLong(req, "id", 0);
        if (id <= 0) {
            fail(resp, 400, "缺少档案 ID");
            return;
        }
        dao.delete(id);
        ok(resp, "档案已删除");
    }

    private static java.util.Date date(String s) {
        if (s == null || s.trim().isEmpty()) {
            return null;
        }
        try {
            return new SimpleDateFormat("yyyy-MM-dd").parse(s.trim());
        } catch (Exception e) {
            return null;
        }
    }
}
