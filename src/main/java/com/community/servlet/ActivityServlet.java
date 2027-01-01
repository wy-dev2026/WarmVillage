package com.community.servlet;

import com.community.dao.ActivityDao;
import com.community.dao.ElderlyDao;
import com.community.entity.Activity;
import com.community.entity.ActivitySignup;
import com.community.util.DbUtil;
import com.community.util.JsonUtil;
import com.community.util.WebUtil;
import org.json.JSONArray;
import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;

/** 社区活动：浏览、报名、取消、签到。 */
@WebServlet("/api/activities")
public class ActivityServlet extends BaseServlet {

    private final ActivityDao dao = new ActivityDao();
    private final ElderlyDao elderlyDao = new ElderlyDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String type = WebUtil.param(req, "type", "");
        String status = WebUtil.param(req, "status", "");
        Long id = WebUtil.paramLong(req, "id", 0);
        if (id > 0) {
            Activity a = dao.findById(id);
            if (a == null) {
                fail(resp, 404, "活动不存在");
                return;
            }
            okData(resp, JsonUtil.fromBean(a));
            return;
        }
        List<Activity> list = dao.list(type.isEmpty() ? null : type,
                status.isEmpty() ? null : status, 1, 200);
        JSONArray arr = JsonUtil.fromList(list);
        WebUtil.UserBrief u = currentUser(req);
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            long aid = o.optLong("id", 0);
            o.put("remain", Math.max(0, o.optInt("quota", 0) - o.optInt("signupCount", 0)));
            if (u != null) {
                ActivitySignup s = dao.findSignup(aid, u.id);
                o.put("signed", s != null);
                o.put("signupId", s == null ? 0 : s.getId());
                o.put("signinStatus", s == null ? "" : s.getSigninStatus());
            }
        }
        okData(resp, arr);
    }

    /** 报名（名额占用 + 防重复）。 */
    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        WebUtil.UserBrief u = currentUser(req);
        JSONObject b = WebUtil.readJson(req);
        String action = b.optString("action", "signup");
        if ("cancel".equals(action)) {
            long activityId = b.optLong("activityId", 0);
            ActivitySignup s = dao.findSignup(activityId, u.id);
            if (s == null) {
                fail(resp, 404, "未报名该活动");
                return;
            }
            DbUtil.inTransaction(conn -> {
                dao.cancelSignup(activityId, u.id);
                dao.release(activityId);
                return null;
            });
            ok(resp, "已取消报名并释放名额");
            return;
        }
        if ("signin".equals(action)) {
            if (!"ADMIN".equals(u.role) && !"GRID".equals(u.role)) {
                fail(resp, 403, "仅网格员可扫码签到");
                return;
            }
            dao.signin(b.optLong("signupId", 0));
            ok(resp, "签到成功");
            return;
        }
        long activityId = b.optLong("activityId", 0);
        Activity a = dao.findById(activityId);
        if (a == null) {
            fail(resp, 404, "活动不存在");
            return;
        }
        if (!"报名中".equals(a.status)) {
            fail(resp, 400, "活动当前不在报名中");
            return;
        }
        if (dao.findSignup(activityId, u.id) != null) {
            fail(resp, 409, "您已报名该活动，请勿重复报名");
            return;
        }
        ActivitySignup s = new ActivitySignup();
        s.activityId = activityId;
        s.userId = u.id;
        s.elderlyId = b.has("elderlyId") && !b.isNull("elderlyId") ? b.getLong("elderlyId") : null;
        if (s.elderlyId != null && s.elderlyId <= 0) {
            s.elderlyId = null;
        }
        final int quota = a.quota == null ? Integer.MAX_VALUE : a.quota;
        boolean success = DbUtil.inTransaction(conn -> {
            int rows = dao.occupy(activityId, quota);
            if (rows == 0) {
                return false;
            }
            dao.addSignup(s);
            return true;
        });
        if (!success) {
            fail(resp, 409, "名额已满");
            return;
        }
        ok(resp, "报名成功");
    }
}
