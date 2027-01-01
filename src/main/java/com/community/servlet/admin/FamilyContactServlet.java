package com.community.servlet.admin;

import com.community.dao.ElderlyDao;
import com.community.entity.FamilyContact;
import com.community.servlet.BaseServlet;
import com.community.util.WebUtil;
import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/** 家属联系人管理。 */
@WebServlet("/api/admin/contacts")
public class FamilyContactServlet extends BaseServlet {

    private final ElderlyDao dao = new ElderlyDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN", "GRID")) {
            return;
        }
        Long elderlyId = WebUtil.paramLong(req, "elderlyId", 0);
        okData(resp, dao.contacts(elderlyId));
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN", "GRID")) {
            return;
        }
        JSONObject b = WebUtil.readJson(req);
        FamilyContact c = new FamilyContact();
        c.elderlyId = b.optLong("elderlyId", 0);
        c.userId = b.has("userId") && !b.isNull("userId") ? b.getLong("userId") : null;
        c.name = b.optString("name", "");
        c.relation = b.optString("relation", "");
        c.phone = b.optString("phone", "");
        c.priority = b.optInt("priority", 1);
        c.isPrimary = b.optInt("isPrimary", 0);
        if (c.elderlyId <= 0 || c.name.isEmpty() || c.phone.isEmpty()) {
            fail(resp, 400, "老人、姓名、电话不能为空");
            return;
        }
        dao.addContact(c);
        ok(resp, "家属联系人已新增");
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN", "GRID")) {
            return;
        }
        JSONObject b = WebUtil.readJson(req);
        FamilyContact c = dao.findContact(b.optLong("id", 0));
        if (c == null) {
            fail(resp, 404, "联系人不存在");
            return;
        }
        c.name = b.optString("name", c.name);
        c.relation = b.optString("relation", c.relation);
        c.phone = b.optString("phone", c.phone);
        c.priority = b.optInt("priority", c.priority);
        c.isPrimary = b.optInt("isPrimary", c.isPrimary);
        dao.updateContact(c);
        ok(resp, "联系人已更新");
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN", "GRID")) {
            return;
        }
        dao.deleteContact(WebUtil.paramLong(req, "id", 0));
        ok(resp, "联系人已删除");
    }
}
