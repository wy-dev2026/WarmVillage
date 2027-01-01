package com.community.servlet.admin;

import com.community.dao.ActivityDao;
import com.community.dao.ElderlyDao;
import com.community.entity.Activity;
import com.community.entity.ActivitySignup;
import com.community.servlet.BaseServlet;
import com.community.util.JsonUtil;
import com.community.util.WebUtil;
import org.json.JSONArray;
import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;

/** 活动报名与二维码签到结果统计。 */
@WebServlet("/api/admin/signups")
public class SignupAdminServlet extends BaseServlet {

    private final ActivityDao activityDao = new ActivityDao();
    private final ElderlyDao elderlyDao = new ElderlyDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN", "GRID")) {
            return;
        }
        Long activityId = WebUtil.paramLong(req, "activityId", 0);
        List<ActivitySignup> list = activityDao.listSignups(activityId > 0 ? activityId : null, null);
        JSONArray arr = JsonUtil.fromList(list);
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            Activity a = activityDao.findById(o.optLong("activityId", 0));
            o.put("activityTitle", a == null ? "" : a.getTitle());
            if (!o.isNull("elderlyId") && o.optLong("elderlyId", 0) > 0) {
                o.put("elderlyName", elderlyDao.findById(o.getLong("elderlyId")).getName());
            }
            o.put("signinCount", activityDao.countSigned(activityId));
        }
        okData(resp, arr);
    }

    /** 扫码签到：回调传入报名 ID。 */
    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN", "GRID")) {
            return;
        }
        JSONObject b = WebUtil.readJson(req);
        long id = b.optLong("signupId", 0);
        if (id <= 0) {
            fail(resp, 400, "缺少报名 ID");
            return;
        }
        activityDao.signin(id);
        ok(resp, "签到成功");
    }
}
