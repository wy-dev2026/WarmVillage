package com.community.util;

import org.json.JSONObject;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintWriter;

/** Web 层通用工具：参数读取、JSON 输出、会话用户。 */
public final class WebUtil {

    public static final String SESSION_USER = "loginUser";

    private WebUtil() {
    }

    public static JSONObject readJson(HttpServletRequest req) throws IOException {
        StringBuilder sb = new StringBuilder();
        BufferedReader br = req.getReader();
        String line;
        while ((line = br.readLine()) != null) {
            sb.append(line);
        }
        if (sb.length() == 0) {
            return new JSONObject();
        }
        return new JSONObject(sb.toString());
    }

    public static void writeJson(HttpServletResponse resp, Object data) throws IOException {
        resp.setContentType("application/json;charset=UTF-8");
        PrintWriter out = resp.getWriter();
        if (data instanceof JSONObject || data instanceof org.json.JSONArray) {
            out.write(data.toString());
        } else {
            out.write(JsonUtil.toJsonStr(data));
        }
        out.flush();
    }

    public static void writeOk(HttpServletResponse resp, String msg) throws IOException {
        JSONObject o = new JSONObject();
        o.put("code", 0);
        o.put("msg", msg == null ? "ok" : msg);
        writeJson(resp, o);
    }

    public static void writeErr(HttpServletResponse resp, int code, String msg) throws IOException {
        JSONObject o = new JSONObject();
        o.put("code", code);
        o.put("msg", msg);
        writeJson(resp, o);
    }

    public static String param(HttpServletRequest req, String name, String def) {
        String v = req.getParameter(name);
        return v == null || v.trim().isEmpty() ? def : v.trim();
    }

    public static int paramInt(HttpServletRequest req, String name, int def) {
        String v = req.getParameter(name);
        if (v == null || v.trim().isEmpty()) {
            return def;
        }
        try {
            return Integer.parseInt(v.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    public static long paramLong(HttpServletRequest req, String name, long def) {
        String v = req.getParameter(name);
        if (v == null || v.trim().isEmpty()) {
            return def;
        }
        try {
            return Long.parseLong(v.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    public static HttpSession session(HttpServletRequest req) {
        return req.getSession(true);
    }

    public static UserBrief getUser(HttpServletRequest req) {
        HttpSession s = req.getSession(false);
        if (s == null) {
            return null;
        }
        Object o = s.getAttribute(SESSION_USER);
        return o instanceof UserBrief ? (UserBrief) o : null;
    }

    public static void setUser(HttpServletRequest req, UserBrief u) {
        req.getSession(true).setAttribute(SESSION_USER, u);
    }

    public static void removeUser(HttpServletRequest req) {
        HttpSession s = req.getSession(false);
        if (s != null) {
            s.removeAttribute(SESSION_USER);
        }
    }

    public static String ip(HttpServletRequest req) {
        String xff = req.getHeader("X-Forwarded-For");
        if (xff != null && xff.length() > 0) {
            return xff.split(",")[0].trim();
        }
        return req.getRemoteAddr();
    }

    /** 登录用户摘要（避免把密码带进会话）。 */
    public static class UserBrief {
        public Long id;
        public String username;
        public String realName;
        public String phone;
        public String role;
        public String gridName;

        public boolean is(String role) {
            return role != null && role.equals(this.role);
        }
    }

    /** 实体转会话摘要。 */
    public static UserBrief toBrief(com.community.entity.User u) {
        UserBrief b = new UserBrief();
        if (u == null) {
            return null;
        }
        b.id = u.id;
        b.username = u.username;
        b.realName = u.realName;
        b.phone = u.phone;
        b.role = u.role;
        b.gridName = u.gridName;
        return b;
    }
}
