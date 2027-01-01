package com.community.servlet;

import com.community.dao.CommunityDao;
import com.community.util.WebUtil;
import org.json.JSONArray;
import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * 邻里互助留言板：居民发布求助/互助/活动/留言，并留下联系方式方便邻里沟通。
 * GET  /api/community/posts  最新 50 条 + 统计
 * POST /api/community/posts  发布留言
 */
@WebServlet("/api/community/posts")
public class CommunityServlet extends BaseServlet {

    private static final List<String> CATEGORIES = Arrays.asList("HELP", "SHARE", "ACTIVITY", "TALK");

    private final CommunityDao dao = new CommunityDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        WebUtil.UserBrief u = currentUser(req);
        if (u == null) {
            fail(resp, 401, "未登录或会话已过期");
            return;
        }
        JSONArray arr = new JSONArray();
        for (Map<String, Object> r : dao.list(50)) {
            JSONObject o = new JSONObject(r);
            o.put("author", mask(str(r.get("real_name"))));
            o.put("contact", str(r.get("contact")));
            o.put("mine", u.id == num(r.get("user_id")));
            arr.put(o);
        }
        JSONObject stats = new JSONObject();
        stats.put("today", dao.countToday());
        stats.put("total", dao.countAll());
        stats.put("mine", dao.countMine(u.id));

        JSONObject data = new JSONObject();
        data.put("list", arr);
        data.put("stats", stats);
        data.put("myContact", u.phone == null ? "" : u.phone);
        data.put("myCommunity", u.gridName == null || u.gridName.isEmpty() ? "幸福里社区" : u.gridName);
        okData(resp, data);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        WebUtil.UserBrief u = currentUser(req);
        if (u == null) {
            fail(resp, 401, "未登录或会话已过期");
            return;
        }
        JSONObject b = WebUtil.readJson(req);
        String content = b.optString("content", "").trim();
        if (content.isEmpty()) {
            fail(resp, 400, "请填写留言内容");
            return;
        }
        if (content.length() > 500) {
            content = content.substring(0, 500);
        }
        String category = b.optString("category", "HELP");
        if (!CATEGORIES.contains(category)) {
            category = "HELP";
        }
        String contact = b.optString("contact", "").trim();
        if (contact.isEmpty()) {
            contact = u.phone == null ? "" : u.phone;
        }
        String community = b.optString("community", "").trim();
        if (community.isEmpty()) {
            community = u.gridName == null || u.gridName.isEmpty() ? "幸福里社区" : u.gridName;
        }
        long id = dao.insertPost(u.id, category, content, contact, community);
        JSONObject data = new JSONObject();
        data.put("id", id);
        okData(resp, data);
    }

    private static String mask(String name) {
        if (name == null || name.isEmpty()) {
            return "热心居民";
        }
        return name.substring(0, 1) + "**";
    }

    private static String str(Object v) {
        return v == null ? "" : String.valueOf(v);
    }

    private static long num(Object v) {
        if (v instanceof Number) {
            return ((Number) v).longValue();
        }
        try {
            return Long.parseLong(String.valueOf(v));
        } catch (Exception e) {
            return 0L;
        }
    }
}
