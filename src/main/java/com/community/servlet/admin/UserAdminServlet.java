package com.community.servlet.admin;

import com.community.dao.UserDao;
import com.community.entity.User;
import com.community.servlet.BaseServlet;
import com.community.util.SecurityUtil;
import com.community.util.WebUtil;
import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;

/** 用户与角色管理（RBAC）。 */
@WebServlet("/api/admin/users")
public class UserAdminServlet extends BaseServlet {

    private final UserDao dao = new UserDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN")) {
            return;
        }
        String keyword = WebUtil.param(req, "keyword", "");
        String role = WebUtil.param(req, "role", "");
        List<User> list = dao.list(keyword, role, 1, 200);
        for (User u : list) {
            u.password = null;
        }
        okData(resp, list);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN")) {
            return;
        }
        JSONObject b = WebUtil.readJson(req);
        User u = new User();
        u.username = b.optString("username", "").trim();
        u.password = SecurityUtil.hash(b.optString("password", ""));
        u.realName = b.optString("realName", "");
        u.phone = b.optString("phone", "");
        u.role = b.optString("role", "VOLUNTEER");
        u.gridName = b.optString("gridName", "");
        u.status = b.optInt("status", 1);
        if (u.username.isEmpty() || b.optString("password", "").isEmpty()) {
            fail(resp, 400, "账号与初始密码不能为空");
            return;
        }
        if (dao.existsUsername(u.username)) {
            fail(resp, 409, "账号已存在");
            return;
        }
        dao.insert(u);
        ok(resp, "用户已创建");
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN")) {
            return;
        }
        JSONObject b = WebUtil.readJson(req);
        User u = dao.findById(b.optLong("id", 0));
        if (u == null) {
            fail(resp, 404, "用户不存在");
            return;
        }
        if (b.has("realName")) u.realName = b.optString("realName", u.realName);
        if (b.has("phone")) u.phone = b.optString("phone", u.phone);
        if (b.has("role")) u.role = b.optString("role", u.role);
        if (b.has("gridName")) u.gridName = b.optString("gridName", u.gridName);
        if (b.has("status")) u.status = b.optInt("status", u.status);
        if (b.has("password") && !b.optString("password", "").isEmpty()) {
            u.password = SecurityUtil.hash(b.optString("password", ""));
            dao.updatePassword(u.id, u.password);
        }
        dao.update(u);
        ok(resp, "用户已更新");
    }
}
