package com.community.servlet;

import com.community.dao.VolunteerDao;
import com.community.util.JsonUtil;
import com.community.util.WebUtil;
import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.sql.Date;
import java.util.Map;

/** 居民端志愿服务：注册、提交服务记录、查看认证与证书。 */
@WebServlet("/api/volunteer")
public class VolunteerServlet extends BaseServlet {

    private final VolunteerDao dao = new VolunteerDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        WebUtil.UserBrief u = currentUser(req);
        String type = WebUtil.param(req, "type", "profile");
        Map<String, Object> v = resolve(u);

        if ("profile".equals(type)) {
            JSONObject data = new JSONObject();
            data.put("registered", v != null);
            if (v != null) {
                data.put("profile", JsonUtil.fromBean(v));
            }
            okData(resp, data);
            return;
        }
        if (v == null) {
            fail(resp, 400, "请先注册成为志愿者");
            return;
        }
        long vid = ((Number) v.get("id")).longValue();
        if ("records".equals(type)) {
            JSONObject data = new JSONObject();
            data.put("list", JsonUtil.fromList(dao.listRecords(vid, null, 1, 200)));
            okData(resp, data);
            return;
        }
        if ("certs".equals(type)) {
            JSONObject data = new JSONObject();
            data.put("list", JsonUtil.fromList(dao.listCertificates(vid)));
            okData(resp, data);
            return;
        }
        fail(resp, 400, "不支持的查询类型");
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        WebUtil.UserBrief u = currentUser(req);
        JSONObject b = WebUtil.readJson(req);
        String action = b.optString("action", "");
        Map<String, Object> v = resolve(u);

        if ("register".equals(action)) {
            if (v != null) {
                fail(resp, 409, "您已注册志愿者，无需重复注册");
                return;
            }
            String name = trimTo(b.optString("name", u.realName), 50);
            String phone = trimTo(b.optString("phone", u.phone), 20);
            if (name.isEmpty() || phone.isEmpty()) {
                fail(resp, 400, "请填写姓名与联系电话");
                return;
            }
            String skill = trimTo(b.optString("skill", ""), 200);
            long id = dao.insert(u.id, name, phone, skill);
            okData(resp, new JSONObject().put("id", id));
            return;
        }

        if ("record".equals(action)) {
            if (v == null) {
                fail(resp, 400, "请先注册成为志愿者");
                return;
            }
            String title = trimTo(b.optString("title", ""), 120);
            if (title.isEmpty()) {
                fail(resp, 400, "请填写服务内容");
                return;
            }
            double hours = b.optDouble("hours", 0);
            if (hours <= 0 || hours > 1000) {
                fail(resp, 400, "服务时长应在 0 到 1000 小时之间");
                return;
            }
            Date serviceDate;
            String rawDate = b.optString("serviceDate", "").trim();
            try {
                serviceDate = rawDate.isEmpty() ? new Date(System.currentTimeMillis())
                        : Date.valueOf(rawDate.substring(0, Math.min(10, rawDate.length())));
            } catch (IllegalArgumentException ex) {
                fail(resp, 400, "服务日期格式应为 yyyy-MM-dd");
                return;
            }
            String content = trimTo(b.optString("content", ""), 500);
            long id = dao.addRecord(((Number) v.get("id")).longValue(), title, serviceDate, hours, content);
            okData(resp, new JSONObject().put("id", id));
            return;
        }
        fail(resp, 400, "不支持的操作");
    }

    /** 志愿者身份：优先按登录账号关联，兼容按手机号关联的历史档案。 */
    private Map<String, Object> resolve(WebUtil.UserBrief u) {
        Map<String, Object> v = dao.findByUserId(u.id);
        if (v == null && u.phone != null && !u.phone.trim().isEmpty()) {
            v = dao.findByPhone(u.phone.trim());
        }
        return v;
    }

    private static String trimTo(String s, int max) {
        String v = s == null ? "" : s.trim();
        return v.length() > max ? v.substring(0, max) : v;
    }
}
