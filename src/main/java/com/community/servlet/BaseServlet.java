package com.community.servlet;

import com.community.util.WebUtil;

import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/** Servlet 基类：统一登录校验、角色校验与响应输出。 */
public abstract class BaseServlet extends HttpServlet {

    protected WebUtil.UserBrief currentUser(HttpServletRequest req) {
        return WebUtil.getUser(req);
    }

    /** 已登录返回 true；未登录写出 401 并返回 false。 */
    protected boolean requireLogin(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (WebUtil.getUser(req) == null) {
            WebUtil.writeErr(resp, 401, "未登录或会话已过期");
            return false;
        }
        return true;
    }

    /** 校验角色，任一满足即可。 */
    protected boolean requireRole(HttpServletRequest req, HttpServletResponse resp, String... roles) throws IOException {
        WebUtil.UserBrief u = WebUtil.getUser(req);
        if (u == null) {
            WebUtil.writeErr(resp, 401, "未登录或会话已过期");
            return false;
        }
        if (roles != null && roles.length > 0) {
            for (String r : roles) {
                if (r.equals(u.role)) {
                    return true;
                }
            }
            WebUtil.writeErr(resp, 403, "无权访问该资源");
            return false;
        }
        return true;
    }

    protected void ok(HttpServletResponse resp, String msg) throws IOException {
        WebUtil.writeOk(resp, msg);
    }

    protected void okData(HttpServletResponse resp, Object data) throws IOException {
        org.json.JSONObject o = new org.json.JSONObject();
        o.put("code", 0);
        o.put("msg", "ok");
        if (data == null) {
            o.put("data", org.json.JSONObject.NULL);
        } else if (data instanceof org.json.JSONArray || data instanceof org.json.JSONObject) {
            o.put("data", data);
        } else if (data instanceof Iterable || data.getClass().isArray()) {
            o.put("data", com.community.util.JsonUtil.fromList(toList(data)));
        } else {
            o.put("data", com.community.util.JsonUtil.fromBean(data));
        }
        WebUtil.writeJson(resp, o);
    }

    private java.util.List<Object> toList(Object data) {
        java.util.List<Object> list = new java.util.ArrayList<Object>();
        if (data instanceof Iterable) {
            for (Object o : (Iterable<?>) data) {
                list.add(o);
            }
        } else if (data != null) {
            int len = java.lang.reflect.Array.getLength(data);
            for (int i = 0; i < len; i++) {
                list.add(java.lang.reflect.Array.get(data, i));
            }
        }
        return list;
    }

    protected void fail(HttpServletResponse resp, int code, String msg) throws IOException {
        WebUtil.writeErr(resp, code, msg);
    }

    protected void fail(HttpServletResponse resp, String msg) throws IOException {
        WebUtil.writeErr(resp, 500, msg);
    }

    /** 是否请求分页结构（管理端列表用；老调用方不传时仍返回原数组，保持兼容）。 */
    protected boolean isPaged(HttpServletRequest req) {
        return "1".equals(WebUtil.param(req, "paged", "0"));
    }

    /** days>0 返回天数，否则返回 null（不限时间）。 */
    protected Integer daysParam(HttpServletRequest req) {
        int days = WebUtil.paramInt(req, "days", 0);
        return days > 0 ? Math.min(days, 3650) : null;
    }

    protected int pageParam(HttpServletRequest req) {
        return Math.max(1, WebUtil.paramInt(req, "page", 1));
    }

    protected int pageSizeParam(HttpServletRequest req, int def) {
        int ps = WebUtil.paramInt(req, "pageSize", def);
        return Math.min(200, Math.max(1, ps));
    }

    /** 列表分页返回体：{list, total, page, pageSize}。 */
    protected org.json.JSONObject pagedData(org.json.JSONArray list, long total, int page, int pageSize) {
        org.json.JSONObject o = new org.json.JSONObject();
        o.put("list", list);
        o.put("total", total);
        o.put("page", page);
        o.put("pageSize", pageSize);
        return o;
    }
}
