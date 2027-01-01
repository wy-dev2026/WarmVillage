package com.community.servlet;

import com.community.dao.LogDao;
import com.community.dao.UserDao;
import com.community.entity.User;
import com.community.util.SecurityUtil;
import com.community.util.WebUtil;
import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/** 登录：失败限速 + 会话固定防护 + 历史口令平滑升级。 */
@WebServlet("/api/auth/login")
public class LoginServlet extends BaseServlet {

    private final UserDao userDao = new UserDao();
    private final LogDao logDao = new LogDao();

    private static final int MAX_FAIL = 5;
    private static final long LOCK_MS = 60_000L;
    private static final ConcurrentHashMap<String, FailRecord> FAILS = new ConcurrentHashMap<String, FailRecord>();

    private static class FailRecord {
        final AtomicInteger count = new AtomicInteger();
        volatile long lockedUntil;
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        JSONObject body = WebUtil.readJson(req);
        String username = str(body, req, "username");
        String password = str(body, req, "password");
        if (username.isEmpty() || password.isEmpty()) {
            fail(resp, 400, "请输入账号与密码");
            return;
        }

        String key = WebUtil.ip(req) + "|" + username.toLowerCase();
        FailRecord rec = FAILS.get(key);
        if (rec != null && rec.lockedUntil > System.currentTimeMillis()) {
            fail(resp, 429, "失败次数过多，请 " + ((rec.lockedUntil - System.currentTimeMillis()) / 1000 + 1) + " 秒后重试");
            return;
        }

        User u = userDao.findByUsername(username);
        if (u == null || !SecurityUtil.matches(password, u.getPassword())) {
            markFail(key);
            fail(resp, 401, "账号或密码错误");
            return;
        }
        if (u.getStatus() != null && u.getStatus() == 0) {
            fail(resp, 403, "账号已被停用，请联系社区管理员");
            return;
        }

        FAILS.remove(key);
        // 会话固定防护：认证成功后作废旧 session，重建新会话
        HttpSession old = req.getSession(false);
        if (old != null) {
            old.invalidate();
        }
        // 存量 MD5 口令在成功登录后平滑升级为 PBKDF2
        if (SecurityUtil.isLegacy(u.getPassword())) {
            userDao.updatePassword(u.getId(), SecurityUtil.hash(password));
        }
        WebUtil.setUser(req, WebUtil.toBrief(u));
        logDao.audit(u.getId(), "LOGIN", "登录成功", WebUtil.ip(req));
        okData(resp, WebUtil.toBrief(u));
    }

    private void markFail(String key) {
        FailRecord rec = FAILS.get(key);
        if (rec == null) {
            rec = new FailRecord();
            FailRecord existed = FAILS.putIfAbsent(key, rec);
            if (existed != null) {
                rec = existed;
            }
        }
        if (rec.count.incrementAndGet() >= MAX_FAIL) {
            rec.count.set(0);
            rec.lockedUntil = System.currentTimeMillis() + LOCK_MS;
        }
    }

    private String str(JSONObject body, HttpServletRequest req, String key) {
        String v = body.optString(key, "");
        return v == null || v.isEmpty() ? WebUtil.param(req, key, "") : v.trim();
    }
}
