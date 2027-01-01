package com.community.servlet.admin;

import com.community.dao.NoticeDao;
import com.community.entity.Notice;
import com.community.servlet.BaseServlet;
import com.community.util.WebUtil;
import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/** 通知公告与政务宣传管理（支持停水停电/社区通知、等级、生效时间、影响范围、置顶、状态）。 */
@WebServlet("/api/admin/notices")
public class NoticeAdminServlet extends BaseServlet {

    private final NoticeDao dao = new NoticeDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN")) {
            return;
        }
        okData(resp, dao.list(WebUtil.param(req, "type", ""), 1, 200));
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN")) {
            return;
        }
        JSONObject b = WebUtil.readJson(req);
        Notice n = new Notice();
        n.title = b.optString("title", "").trim();
        if (n.title.isEmpty()) {
            fail(resp, 400, "标题不能为空");
            return;
        }
        n.type = type(b.optString("type", "社区通知"));
        n.level = level(b.optString("level", "普通"));
        n.content = b.optString("content", "");
        n.cover = clip(b.optString("cover", ""), 255);
        n.issuer = clip(b.optString("issuer", ""), 100);
        n.docNo = clip(b.optString("docNo", ""), 60);
        n.pubDate = clip(b.optString("pubDate", ""), 10);
        n.effectiveStart = dateTime(b.optString("effectiveStart", "").trim());
        n.effectiveEnd = dateTime(b.optString("effectiveEnd", "").trim());
        n.area = clip(b.optString("area", ""), 120);
        n.pinned = bool(b.opt("pinned")) ? 1 : 0;
        n.status = status(b.optString("status", "已发布"));
        if (!timeRangeOk(n, resp)) {
            return;
        }
        WebUtil.UserBrief u = currentUser(req);
        n.publisherId = u == null ? null : u.id;
        dao.add(n);
        ok(resp, "已发布");
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN")) {
            return;
        }
        JSONObject b = WebUtil.readJson(req);
        Notice n = dao.findById(b.optLong("id", 0));
        if (n == null) {
            fail(resp, 404, "公告不存在");
            return;
        }
        // 数据库查询结果按分钟格式化，先补秒，避免部分更新时被时间格式校验误判
        n.effectiveStart = dateTime(n.effectiveStart == null ? "" : n.effectiveStart.trim());
        n.effectiveEnd = dateTime(n.effectiveEnd == null ? "" : n.effectiveEnd.trim());
        if (b.has("title")) {
            String t = b.optString("title", "").trim();
            if (t.isEmpty()) {
                fail(resp, 400, "标题不能为空");
                return;
            }
            n.title = t;
        }
        if (b.has("type")) n.type = type(b.optString("type", n.type));
        if (b.has("level")) n.level = level(b.optString("level", n.level));
        if (b.has("content")) n.content = b.optString("content", n.content);
        if (b.has("cover")) n.cover = clip(b.optString("cover", n.cover), 255);
        if (b.has("issuer")) n.issuer = clip(b.optString("issuer", n.issuer), 100);
        if (b.has("docNo")) n.docNo = clip(b.optString("docNo", n.docNo), 60);
        if (b.has("pubDate")) n.pubDate = clip(b.optString("pubDate", n.pubDate), 10);
        if (b.has("effectiveStart")) n.effectiveStart = dateTime(b.optString("effectiveStart", "").trim());
        if (b.has("effectiveEnd")) n.effectiveEnd = dateTime(b.optString("effectiveEnd", "").trim());
        if (b.has("area")) n.area = clip(b.optString("area", n.area), 120);
        if (b.has("pinned")) n.pinned = bool(b.opt("pinned")) ? 1 : 0;
        if (b.has("status")) n.status = status(b.optString("status", n.status));
        if (!timeRangeOk(n, resp)) {
            return;
        }
        dao.update(n);
        ok(resp, "已更新");
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN")) {
            return;
        }
        dao.delete(WebUtil.paramLong(req, "id", 0));
        ok(resp, "已删除");
    }

    private static String type(String s) {
        s = clip(s, 20);
        return s.isEmpty() ? "社区通知" : s;
    }

    private static String level(String s) {
        if ("重要".equals(s) || "紧急".equals(s) || "普通".equals(s)) {
            return s;
        }
        return "普通";
    }

    private static String status(String s) {
        if ("草稿".equals(s) || "已下架".equals(s) || "已发布".equals(s)) {
            return s;
        }
        return "已发布";
    }

    private static String dateTime(String s) {
        if (s == null || s.isEmpty()) {
            return "";
        }
        if (s.matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}")) {
            return s + ":00";
        }
        return s;
    }

    private boolean timeRangeOk(Notice n, HttpServletResponse resp) throws IOException {
        n.effectiveStart = dateTime(n.effectiveStart == null ? "" : n.effectiveStart.trim());
        n.effectiveEnd = dateTime(n.effectiveEnd == null ? "" : n.effectiveEnd.trim());
        for (String t : new String[]{n.effectiveStart, n.effectiveEnd}) {
            if (t != null && !t.isEmpty() && !t.matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}")) {
                fail(resp, 400, "生效时间格式应为 yyyy-MM-dd HH:mm");
                return false;
            }
        }
        if (n.effectiveStart != null && !n.effectiveStart.isEmpty()
                && n.effectiveEnd != null && !n.effectiveEnd.isEmpty()
                && n.effectiveStart.compareTo(n.effectiveEnd) >= 0) {
            fail(resp, 400, "生效结束时间必须晚于开始时间");
            return false;
        }
        return true;
    }

    private static boolean bool(Object v) {
        if (v instanceof Boolean) {
            return (Boolean) v;
        }
        if (v instanceof Number) {
            return ((Number) v).intValue() != 0;
        }
        String s = String.valueOf(v);
        return "1".equals(s) || "true".equalsIgnoreCase(s);
    }

    private static String clip(String s, int max) {
        if (s == null) {
            return "";
        }
        s = s.trim();
        return s.length() > max ? s.substring(0, max) : s;
    }
}
