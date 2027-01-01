package com.community.servlet.admin;

import com.community.dao.ActivityDao;
import com.community.entity.Activity;
import com.community.servlet.BaseServlet;
import com.community.util.WebUtil;
import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;

/** 社区活动发布与反诈科普管理。 */
@WebServlet("/api/admin/activities")
public class ActivityAdminServlet extends BaseServlet {

    private final ActivityDao dao = new ActivityDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN", "GRID")) {
            return;
        }
        String type = WebUtil.param(req, "type", "");
        String status = WebUtil.param(req, "status", "");
        okData(resp, dao.list(type, status, 1, 200));
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN")) {
            return;
        }
        JSONObject b = WebUtil.readJson(req);
        Activity a = new Activity();
        a.title = b.optString("title", "");
        a.type = b.optString("type", "社区活动");
        a.content = b.optString("content", "");
        a.cover = b.optString("cover", "");
        a.startTime = dt(b.optString("startTime", ""));
        a.endTime = dt(b.optString("endTime", ""));
        a.place = b.optString("place", "");
        a.quota = b.optInt("quota", 50);
        a.status = b.optString("status", "报名中");
        if (a.title.isEmpty()) {
            fail(resp, 400, "活动标题不能为空");
            return;
        }
        dao.add(a);
        ok(resp, "活动已发布");
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN")) {
            return;
        }
        JSONObject b = WebUtil.readJson(req);
        Activity a = dao.findById(b.optLong("id", 0));
        if (a == null) {
            fail(resp, 404, "活动不存在");
            return;
        }
        if (b.has("title")) a.title = b.optString("title", a.title);
        if (b.has("type")) a.type = b.optString("type", a.type);
        if (b.has("content")) a.content = b.optString("content", a.content);
        if (b.has("cover")) a.cover = b.optString("cover", a.cover);
        if (b.has("startTime")) a.startTime = dt(b.optString("startTime", ""));
        if (b.has("endTime")) a.endTime = dt(b.optString("endTime", ""));
        if (b.has("place")) a.place = b.optString("place", a.place);
        if (b.has("quota")) a.quota = b.optInt("quota", a.quota);
        if (b.has("status")) a.status = b.optString("status", a.status);
        dao.update(a);
        ok(resp, "活动已更新");
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN")) {
            return;
        }
        dao.delete(WebUtil.paramLong(req, "id", 0));
        ok(resp, "活动已删除");
    }

    private static Date dt(String s) {        if (s == null || s.trim().isEmpty()) {
            return null;
        }
        try {
            return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").parse(s.trim().replace("T", " "));
        } catch (Exception e) {
            return null;
        }
    }
}
