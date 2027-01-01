package com.community.servlet;

import com.community.dao.ElderlyDao;
import com.community.dao.NursingDao;
import com.community.entity.Elderly;
import com.community.entity.FamilyContact;
import com.community.util.WebUtil;
import org.json.JSONArray;
import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * 居民端社区嵌入式养老服务中心：
 * 统一服务清单（含喘息服务）+ 预约服务（待确认→已安排→服务中→已完成→已评价）+ 政策速查。
 * GET  /api/nursing/home       中心信息、服务清单、我的预约/服务记录、绑定老人
 * GET  /api/policy/query       政策速查（age/condition）
 * POST /api/nursing/action     visit/create | visit/evaluate
 */
@WebServlet({"/api/nursing/home", "/api/nursing/action", "/api/policy/query"})
public class NursingServlet extends BaseServlet {

    private final NursingDao dao = new NursingDao();
    private final ElderlyDao elderlyDao = new ElderlyDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        WebUtil.UserBrief u = currentUser(req);
        String path = req.getServletPath();
        if ("/api/nursing/home".equals(path)) {
            Map<String, Object> center = dao.center();
            JSONObject c = new JSONObject();
            if (center != null) {
                c.put("id", center.get("id"));
                c.put("name", center.get("name"));
                c.put("tagline", center.get("tagline") == null ? "" : center.get("tagline"));
                c.put("intro", center.get("intro") == null ? "" : center.get("intro"));
                c.put("address", center.get("address") == null ? "" : center.get("address"));
                c.put("phone", center.get("phone") == null ? "" : center.get("phone"));
            }
            JSONObject data = new JSONObject();
            data.put("center", c);
            data.put("services", toArray(dao.services()));
            data.put("visits", toArray(dao.visitsByUser(u.id)));
            data.put("linkedElderly", linkedElderly(u));
            data.put("serveModes", new JSONArray(NursingDao.SERVE_MODES));
            data.put("timeSlots", new JSONArray(NursingDao.TIME_SLOTS));
            JSONObject me = new JSONObject();
            me.put("name", u.realName == null || u.realName.isEmpty() ? u.username : u.realName);
            me.put("phone", u.phone == null ? "" : u.phone);
            data.put("me", me);
            okData(resp, data);
        } else if ("/api/policy/query".equals(path)) {
            int age;
            try {
                age = Integer.parseInt(req.getParameter("age"));
            } catch (Exception e) {
                fail(resp, 400, "请填写老人年龄（周岁）");
                return;
            }
            if (age < 0 || age > 120) {
                fail(resp, 400, "老人年龄需在 0-120 周岁之间");
                return;
            }
            String condition = req.getParameter("condition");
            if (condition == null || condition.trim().isEmpty()) {
                condition = "自理";
            }
            if (!NursingDao.CONDITIONS.contains(condition)) {
                fail(resp, 400, "身体状态不在可选范围内");
                return;
            }
            JSONObject data = new JSONObject();
            data.put("policies", toArray(dao.queryPolicies(age, condition)));
            data.put("age", age);
            data.put("condition", condition);
            okData(resp, data);
        } else {
            fail(resp, 404, "接口不存在");
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        if (!"/api/nursing/action".equals(req.getServletPath())) {
            fail(resp, 404, "接口不存在");
            return;
        }
        WebUtil.UserBrief u = currentUser(req);
        JSONObject b = WebUtil.readJson(req);
        String action = b.optString("action", "");
        if ("visit/create".equals(action)) {
            createVisit(resp, u, b);
        } else if ("visit/evaluate".equals(action)) {
            evaluateVisit(resp, u, b);
        } else {
            fail(resp, 400, "不支持的操作");
        }
    }

    private void createVisit(HttpServletResponse resp, WebUtil.UserBrief u, JSONObject b) throws IOException {
        long serviceId = b.optLong("serviceId", 0);
        Map<String, Object> service = serviceId > 0 ? dao.findService(serviceId) : null;
        if (service == null) {
            fail(resp, 400, "请选择要预约的服务项目");
            return;
        }
        String serviceName = service.get("name") == null ? "" : String.valueOf(service.get("name"));
        String serveMode = b.optString("serveMode", "").trim();
        if (!NursingDao.SERVE_MODES.contains(serveMode)) {
            fail(resp, 400, "请选择服务方式：到点服务或上门服务");
            return;
        }
        if ("喘息服务".equals(serviceName) && !"到点服务".equals(serveMode)) {
            fail(resp, 400, "喘息服务为短期托养，请选择到点服务");
            return;
        }
        String serviceDate = b.optString("serviceDate", "").trim();
        if (!serviceDate.matches("\\d{4}-\\d{2}-\\d{2}")) {
            fail(resp, 400, "请选择服务日期");
            return;
        }
        String today = new SimpleDateFormat("yyyy-MM-dd").format(new Date());
        if (serviceDate.compareTo(today) < 0) {
            fail(resp, 400, "服务日期不能早于今天");
            return;
        }
        String timeSlot = b.optString("timeSlot", "").trim();
        if (!NursingDao.TIME_SLOTS.contains(timeSlot)) {
            fail(resp, 400, "请选择服务时段");
            return;
        }
        String endDate = null;
        if ("喘息服务".equals(serviceName)) {
            endDate = b.optString("endDate", "").trim();
            if (!endDate.matches("\\d{4}-\\d{2}-\\d{2}")) {
                fail(resp, 400, "请选择喘息服务结束日期");
                return;
            }
            LocalDate sd;
            LocalDate ed;
            try {
                sd = LocalDate.parse(serviceDate);
                ed = LocalDate.parse(endDate);
            } catch (Exception ex) {
                fail(resp, 400, "日期格式不正确");
                return;
            }
            if (ed.isBefore(sd)) {
                fail(resp, 400, "结束日期不能早于开始日期");
                return;
            }
            if (ChronoUnit.DAYS.between(sd, ed) + 1 > 30) {
                fail(resp, 400, "单次喘息托养一般不超过 30 天，请缩短日期范围");
                return;
            }
        }
        String contactName = b.optString("contactName", "").trim();
        if (contactName.isEmpty()) {
            contactName = u.realName == null || u.realName.isEmpty() ? u.username : u.realName;
        }
        String contactPhone = b.optString("contactPhone", "").trim();
        if (contactPhone.isEmpty()) {
            contactPhone = u.phone == null ? "" : u.phone;
        }
        if (contactPhone.isEmpty() || !contactPhone.matches("\\d{6,20}")) {
            fail(resp, 400, "请填写正确的联系电话");
            return;
        }
        String note = b.optString("note", "").trim();
        if (note.length() > 300) {
            note = note.substring(0, 300);
        }
        long elderlyId = b.optLong("elderlyId", 0);
        String elderlyName = "";
        if ("ELDER".equals(u.role) && elderlyId <= 0) {
            Elderly self = elderlyDao.findByPhone(u.phone);
            if (self != null) {
                elderlyId = self.id;
                elderlyName = self.name == null ? "" : self.name;
            }
        }
        if (elderlyId <= 0) {
            fail(resp, 400, "请选择需要预约服务的老人");
            return;
        }
        Elderly e = resolveAllowedElderly(u, elderlyId);
        if (e == null) {
            fail(resp, 403, "只能为本人或已绑定的老人预约服务");
            return;
        }
        elderlyName = e.name == null ? "" : e.name;
        long id = dao.createVisit(serviceId, serviceName, u.id, elderlyId, elderlyName,
                contactName, contactPhone, serveMode, serviceDate, endDate, timeSlot, note);
        JSONObject data = new JSONObject();
        data.put("id", id);
        data.put("status", "待确认");
        okData(resp, data);
    }

    private void evaluateVisit(HttpServletResponse resp, WebUtil.UserBrief u, JSONObject b) throws IOException {
        long id = b.optLong("id", 0);
        Map<String, Object> visit = id > 0 ? dao.findVisit(id) : null;
        if (visit == null) {
            fail(resp, 404, "服务预约记录不存在");
            return;
        }
        if (NursingDao.toLong(visit.get("user_id")) != u.id) {
            fail(resp, 403, "只能评价自己的服务预约");
            return;
        }
        if (!"已完成".equals(visit.get("status"))) {
            fail(resp, 409, "当前状态不可评价，需中心完成服务并填写小结后才能评价");
            return;
        }
        int rating = b.optInt("rating", 0);
        if (rating < 1 || rating > 5) {
            fail(resp, 400, "请选择 1-5 星评价");
            return;
        }
        String evaluate = b.optString("evaluate", "").trim();
        if (evaluate.isEmpty()) {
            fail(resp, 400, "请填写服务评价");
            return;
        }
        if (evaluate.length() > 300) {
            evaluate = evaluate.substring(0, 300);
        }
        int rows = dao.evaluateVisit(id, u.id, rating, evaluate);
        if (rows == 0) {
            fail(resp, 409, "评价失败，预约状态已变更");
            return;
        }
        okData(resp, new JSONObject().put("id", id).put("status", "已评价"));
    }

    private Elderly resolveAllowedElderly(WebUtil.UserBrief u, long elderlyId) {
        Elderly e = elderlyDao.findById(elderlyId);
        if (e == null) {
            return null;
        }
        if ("ELDER".equals(u.role)) {
            return (u.phone != null && u.phone.equals(e.getPhone())) ? e : null;
        }
        if ("FAMILY".equals(u.role)) {
            for (FamilyContact c : elderlyDao.contactsByUser(u.id)) {
                if (c.elderlyId != null && c.elderlyId == elderlyId) {
                    return e;
                }
            }
        }
        return null;
    }

    private JSONArray linkedElderly(WebUtil.UserBrief u) {
        JSONArray arr = new JSONArray();
        if ("ELDER".equals(u.role)) {
            Elderly self = elderlyDao.findByPhone(u.phone);
            if (self != null) {
                JSONObject o = new JSONObject();
                o.put("id", self.id);
                o.put("name", self.name);
                o.put("relation", "本人");
                arr.put(o);
            }
        } else if ("FAMILY".equals(u.role)) {
            for (FamilyContact c : elderlyDao.contactsByUser(u.id)) {
                Elderly e = elderlyDao.findById(c.elderlyId);
                if (e != null) {
                    JSONObject o = new JSONObject();
                    o.put("id", e.id);
                    o.put("name", e.name);
                    o.put("relation", c.relation == null ? "家人" : c.relation);
                    arr.put(o);
                }
            }
        }
        return arr;
    }

    private static JSONArray toArray(List<Map<String, Object>> list) {
        JSONArray arr = new JSONArray();
        for (Map<String, Object> m : list) {
            arr.put(new JSONObject(m));
        }
        return arr;
    }
}
