package com.community.servlet.admin;

import com.community.dao.ConvenienceDao;
import com.community.servlet.BaseServlet;
import com.community.util.WebUtil;
import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;

/** 管理端便民电话维护（仅管理员）。 */
@WebServlet("/api/admin/convenience/contacts")
public class ConvenienceAdminServlet extends BaseServlet {

    private final ConvenienceDao dao = new ConvenienceDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN")) {
            return;
        }
        okData(resp, dao.list(false));
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN")) {
            return;
        }
        JSONObject b = WebUtil.readJson(req);
        if (save(req, resp, b, 0)) {
            ok(resp, "已新增便民电话");
        }
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN")) {
            return;
        }
        JSONObject b = WebUtil.readJson(req);
        long id = b.optLong("id", 0);
        if (id <= 0 || dao.findById(id) == null) {
            fail(resp, 404, "电话记录不存在");
            return;
        }
        if (save(req, resp, b, id)) {
            ok(resp, "已更新便民电话");
        }
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN")) {
            return;
        }
        long id = WebUtil.paramLong(req, "id", 0);
        if (id <= 0) {
            fail(resp, 400, "缺少 id");
            return;
        }
        dao.delete(id);
        ok(resp, "已删除");
    }

    private boolean save(HttpServletRequest req, HttpServletResponse resp, JSONObject b, long id) throws IOException {
        String name = clip(b.optString("name", ""), 60);
        String phone = clip(b.optString("phone", ""), 30);
        if (name.isEmpty()) {
            fail(resp, 400, "请填写电话名称");
            return false;
        }
        if (phone.isEmpty()) {
            fail(resp, 400, "请填写电话号码");
            return false;
        }
        if (!phone.matches("[0-9+\\-() ]{3,30}")) {
            fail(resp, 400, "电话号码格式不正确");
            return false;
        }
        String category = clip(b.optString("category", "社区服务"), 20);
        if (category.isEmpty()) {
            category = "社区服务";
        }
        String org = clip(b.optString("org", ""), 100);
        String serviceArea = clip(b.optString("serviceArea", ""), 100);
        String remark = clip(b.optString("remark", ""), 255);
        int sortNo = b.optInt("sortNo", 10);
        if (sortNo < 0) {
            sortNo = 0;
        }
        String status = "停用".equals(b.optString("status", "启用")) ? "停用" : "启用";
        if (id > 0) {
            Map<String, Object> old = dao.findById(id);
            if (old != null) {
                if (!b.has("org") && old.get("org") != null) {
                    org = String.valueOf(old.get("org"));
                }
                if (!b.has("serviceArea") && old.get("service_area") != null) {
                    serviceArea = String.valueOf(old.get("service_area"));
                }
                if (!b.has("remark") && old.get("remark") != null) {
                    remark = String.valueOf(old.get("remark"));
                }
            }
            dao.update(id, name, category, phone, org, serviceArea, remark, sortNo, status);
        } else {
            dao.add(name, category, phone, org, serviceArea, remark, sortNo, status);
        }
        return true;
    }

    private static String clip(String s, int max) {
        if (s == null) {
            return "";
        }
        s = s.trim();
        return s.length() > max ? s.substring(0, max) : s;
    }
}
