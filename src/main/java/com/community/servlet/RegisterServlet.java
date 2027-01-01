package com.community.servlet;

import com.community.dao.UserDao;
import com.community.entity.User;
import com.community.util.SecurityUtil;
import com.community.util.WebUtil;
import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/** 注册：居民、家属或老人。 */
@WebServlet("/api/auth/register")
public class RegisterServlet extends BaseServlet {

    private final UserDao userDao = new UserDao();

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        JSONObject b = WebUtil.readJson(req);
        String username = pick(b, req, "username");
        String password = pick(b, req, "password");
        String realName = pick(b, req, "realName");
        String phone = pick(b, req, "phone");
        String role = pick(b, req, "role");
        if (username.isEmpty() || password.isEmpty() || realName.isEmpty()) {
            fail(resp, 400, "账号、密码、姓名不能为空");
            return;
        }
        // 仅允许自助注册为居民/志愿者；家属与老人账号由社区管理员或网格员在管理端创建并绑定，
        // 防止任意注册者自选敏感角色访问健康档案与平安守护数据。
        role = "VOLUNTEER";
        if (userDao.existsUsername(username)) {
            fail(resp, 409, "该账号已存在");
            return;
        }
        User u = new User();
        u.username = username;
        u.password = SecurityUtil.hash(password);
        u.realName = realName;
        u.phone = phone;
        u.role = role;
        u.status = 1;
        userDao.insert(u);
        ok(resp, "注册成功，请登录");
    }

    private String pick(JSONObject body, HttpServletRequest req, String key) {
        String v = body.optString(key, "");
        return v == null || v.isEmpty() ? WebUtil.param(req, key, "").trim() : v.trim();
    }
}
