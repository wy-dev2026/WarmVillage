package com.community.servlet.admin;

import com.community.dao.NursingDao;
import com.community.servlet.BaseServlet;
import com.community.util.WebUtil;
import org.json.JSONArray;
import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

/**
 * 管理端社区嵌入式养老服务中心：
 * 预约服务闭环（确认/取消/开始服务签到/完成服务小结）、统一服务清单维护、政策速查维护、统计。
 * GET  /api/admin/nursing/overview
 * POST /api/admin/nursing/action  visit/confirm | visit/cancel | visit/start | visit/complete
 *                                  | service/save | service/delete | policy/save | policy/delete
 */
@WebServlet({"/api/admin/nursing/overview", "/api/admin/nursing/action"})
public class NursingAdminServlet extends BaseServlet {

    private final NursingDao dao = new NursingDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN")) {
            return;
        }
        if (!"/api/admin/nursing/overview".equals(req.getServletPath())) {
            fail(resp, 404, "接口不存在");
            return;
        }
        String status = req.getParameter("status");
        if (status != null) {
            status = status.trim();
        }
        Map<String, Object> center = dao.center();
        JSONObject data = new JSONObject();
        data.put("center", center == null ? new JSONObject() : sanitizeCenter(center));
        data.put("visits", toArray(dao.allVisits(status)));
        data.put("services", toArray(dao.services()));
        data.put("statusCounts", new JSONObject(dao.statusCounts()));
        data.put("avgRating", dao.avgRating());
        data.put("policies", toArray(dao.listAllPolicies()));
        data.put("conditions", new JSONArray(NursingDao.CONDITIONS));
        data.put("timeSlots", new JSONArray(NursingDao.TIME_SLOTS));
        data.put("serveModes", new JSONArray(NursingDao.SERVE_MODES));
        data.put("serviceCategories", new JSONArray(NursingDao.SERVICE_CATEGORIES));
        okData(resp, data);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN")) {
            return;
        }
        if (!"/api/admin/nursing/action".equals(req.getServletPath())) {
            fail(resp, 404, "接口不存在");
            return;
        }
        WebUtil.UserBrief u = currentUser(req);
        String by = u.realName == null || u.realName.isEmpty() ? u.username : u.realName;
        JSONObject b = WebUtil.readJson(req);
        String action = b.optString("action", "");
        if ("visit/confirm".equals(action)) {
            confirmVisit(resp, b, by);
        } else if ("visit/cancel".equals(action)) {
            cancelVisit(resp, b, by);
        } else if ("visit/start".equals(action)) {
            startVisit(resp, b, by);
        } else if ("visit/complete".equals(action)) {
            completeVisit(resp, b, by);
        } else if ("service/save".equals(action)) {
            saveService(resp, b);
        } else if ("service/delete".equals(action)) {
            deleteService(resp, b);
        } else if ("policy/save".equals(action)) {
            savePolicy(resp, b);
        } else if ("policy/delete".equals(action)) {
            deletePolicy(resp, b);
        } else {
            fail(resp, 400, "不支持的操作");
        }
    }

    private JSONObject sanitizeCenter(Map<String, Object> center) {
        JSONObject c = new JSONObject();
        c.put("id", center.get("id"));
        c.put("name", center.get("name"));
        c.put("tagline", center.get("tagline") == null ? "" : center.get("tagline"));
        c.put("intro", center.get("intro") == null ? "" : center.get("intro"));
        c.put("address", center.get("address") == null ? "" : center.get("address"));
        c.put("phone", center.get("phone") == null ? "" : center.get("phone"));
        return c;
    }

    private void confirmVisit(HttpServletResponse resp, JSONObject b, String by) throws IOException {
        long id = b.optLong("id", 0);
        Map<String, Object> visit = id > 0 ? dao.findVisit(id) : null;
        if (visit == null) {
            fail(resp, 404, "服务预约不存在");
            return;
        }
        if (!"待确认".equals(visit.get("status"))) {
            fail(resp, 409, "仅待确认的预约可以确认安排");
            return;
        }
        String serviceName = visit.get("service_name") == null ? "" : String.valueOf(visit.get("service_name"));
        String serviceDate = b.optString("serviceDate", "").trim();
        if (serviceDate.isEmpty()) {
            serviceDate = String.valueOf(visit.get("service_date"));
        }
        if (!serviceDate.matches("\\d{4}-\\d{2}-\\d{2}")) {
            fail(resp, 400, "服务日期格式不正确");
            return;
        }
        String endDate = null;
        if ("喘息服务".equals(serviceName)) {
            endDate = b.optString("endDate", "").trim();
            if (endDate.isEmpty()) {
                Object oldEnd = visit.get("end_date");
                endDate = oldEnd == null ? "" : String.valueOf(oldEnd);
            }
            if (!endDate.matches("\\d{4}-\\d{2}-\\d{2}")) {
                fail(resp, 400, "喘息服务需填写结束日期");
                return;
            }
            try {
                LocalDate sd = LocalDate.parse(serviceDate);
                LocalDate ed = LocalDate.parse(endDate);
                if (ed.isBefore(sd)) {
                    fail(resp, 400, "结束日期不能早于开始日期");
                    return;
                }
                if (ChronoUnit.DAYS.between(sd, ed) + 1 > 30) {
                    fail(resp, 400, "单次喘息托养一般不超过 30 天");
                    return;
                }
            } catch (Exception ex) {
                fail(resp, 400, "日期格式不正确");
                return;
            }
        }
        String timeSlot = b.optString("timeSlot", "").trim();
        if (timeSlot.isEmpty()) {
            timeSlot = String.valueOf(visit.get("time_slot"));
        }
        if (!NursingDao.TIME_SLOTS.contains(timeSlot)) {
            fail(resp, 400, "服务时段不在可选范围内");
            return;
        }
        String serveMode = b.optString("serveMode", "").trim();
        if (serveMode.isEmpty()) {
            serveMode = visit.get("serve_mode") == null ? "到点服务" : String.valueOf(visit.get("serve_mode"));
        }
        if (!NursingDao.SERVE_MODES.contains(serveMode)) {
            fail(resp, 400, "服务方式不在可选范围内");
            return;
        }
        if ("喘息服务".equals(serviceName) && !"到点服务".equals(serveMode)) {
            fail(resp, 400, "喘息服务为短期托养，需到点服务");
            return;
        }
        String note = b.optString("note", "").trim();
        if (note.isEmpty()) {
            note = "已确认服务安排，中心将按时提供" + ("上门服务".equals(serveMode) ? "上门服务" : "到点服务");
        }
        if (note.length() > 300) {
            note = note.substring(0, 300);
        }
        int rows = dao.confirmVisit(id, serviceDate, endDate, timeSlot, serveMode, note, by);
        if (rows == 0) {
            fail(resp, 409, "预约状态已变更，请刷新后重试");
            return;
        }
        okData(resp, new JSONObject().put("id", id).put("status", "已安排"));
    }

    private void cancelVisit(HttpServletResponse resp, JSONObject b, String by) throws IOException {
        long id = b.optLong("id", 0);
        Map<String, Object> visit = id > 0 ? dao.findVisit(id) : null;
        if (visit == null) {
            fail(resp, 404, "服务预约不存在");
            return;
        }
        String st = String.valueOf(visit.get("status"));
        if (!"待确认".equals(st) && !"已安排".equals(st)) {
            fail(resp, 409, "仅待确认或已安排的预约可以取消");
            return;
        }
        String note = b.optString("note", "").trim();
        if (note.isEmpty()) {
            note = "管理员已取消预约";
        }
        if (note.length() > 300) {
            note = note.substring(0, 300);
        }
        int rows = dao.cancelVisit(id, note, by);
        if (rows == 0) {
            fail(resp, 409, "预约状态已变更，请刷新后重试");
            return;
        }
        okData(resp, new JSONObject().put("id", id).put("status", "已取消"));
    }

    private void startVisit(HttpServletResponse resp, JSONObject b, String by) throws IOException {
        long id = b.optLong("id", 0);
        Map<String, Object> visit = id > 0 ? dao.findVisit(id) : null;
        if (visit == null) {
            fail(resp, 404, "服务预约不存在");
            return;
        }
        if (!"已安排".equals(visit.get("status"))) {
            fail(resp, 409, "仅已安排的预约可以开始服务并签到");
            return;
        }
        String record = b.optString("serviceRecord", "").trim();
        if (record.isEmpty()) {
            record = "中心已签到，开始" + (visit.get("serve_mode") == null ? "到点服务" : String.valueOf(visit.get("serve_mode")));
        }
        if (record.length() > 500) {
            record = record.substring(0, 500);
        }
        int rows = dao.startVisit(id, record, by);
        if (rows == 0) {
            fail(resp, 409, "预约状态已变更，请刷新后重试");
            return;
        }
        okData(resp, new JSONObject().put("id", id).put("status", "服务中"));
    }

    private void completeVisit(HttpServletResponse resp, JSONObject b, String by) throws IOException {
        long id = b.optLong("id", 0);
        Map<String, Object> visit = id > 0 ? dao.findVisit(id) : null;
        if (visit == null) {
            fail(resp, 404, "服务预约不存在");
            return;
        }
        if (!"服务中".equals(visit.get("status"))) {
            fail(resp, 409, "仅服务中的预约可以填写小结并完成");
            return;
        }
        String summary = b.optString("serviceSummary", "").trim();
        if (summary.isEmpty()) {
            fail(resp, 400, "请填写服务小结");
            return;
        }
        if (summary.length() > 500) {
            summary = summary.substring(0, 500);
        }
        int rows = dao.completeVisit(id, summary, by);
        if (rows == 0) {
            fail(resp, 409, "预约状态已变更，请刷新后重试");
            return;
        }
        okData(resp, new JSONObject().put("id", id).put("status", "已完成"));
    }

    private void saveService(HttpServletResponse resp, JSONObject b) throws IOException {
        long id = b.optLong("id", 0);
        String category = b.optString("category", "").trim();
        if (!NursingDao.SERVICE_CATEGORIES.contains(category)) {
            fail(resp, 400, "请选择服务类别");
            return;
        }
        String name = b.optString("name", "").trim();
        if (name.isEmpty() || name.length() > 100) {
            fail(resp, 400, "请填写服务项目名称（100 字以内）");
            return;
        }
        String content = b.optString("content", "").trim();
        if (content.isEmpty() || content.length() > 500) {
            fail(resp, 400, "请填写服务内容（500 字以内）");
            return;
        }
        String duration = b.optString("duration", "").trim();
        if (duration.isEmpty() || duration.length() > 50) {
            fail(resp, 400, "请填写服务时长（50 字以内）");
            return;
        }
        String suitable = b.optString("suitable", "").trim();
        if (suitable.isEmpty() || suitable.length() > 200) {
            fail(resp, 400, "请填写适合人群（200 字以内）");
            return;
        }
        String notice = b.optString("notice", "").trim();
        if (notice.isEmpty() || notice.length() > 500) {
            fail(resp, 400, "请填写注意事项（500 字以内）");
            return;
        }
        String icon = b.optString("icon", "").trim();
        if (icon.isEmpty()) {
            icon = name.substring(0, 1);
        }
        if (icon.length() > 10) {
            icon = icon.substring(0, 10);
        }
        int sortNo = b.optInt("sortNo", 99);
        long savedId;
        if (id > 0) {
            Map<String, Object> exist = dao.findService(id);
            if (exist == null) {
                fail(resp, 404, "服务项目不存在");
                return;
            }
            dao.updateService(id, category, name, content, duration, suitable, notice, icon, sortNo);
            savedId = id;
        } else {
            savedId = dao.insertService(category, name, content, duration, suitable, notice, icon, sortNo);
        }
        okData(resp, new JSONObject().put("id", savedId));
    }

    private void deleteService(HttpServletResponse resp, JSONObject b) throws IOException {
        long id = b.optLong("id", 0);
        Map<String, Object> exist = id > 0 ? dao.findService(id) : null;
        if (exist == null) {
            fail(resp, 404, "服务项目不存在");
            return;
        }
        dao.deleteService(id);
        okData(resp, new JSONObject().put("id", id));
    }

    private void savePolicy(HttpServletResponse resp, JSONObject b) throws IOException {
        long id = b.optLong("id", 0);
        String title = b.optString("title", "").trim();
        if (title.isEmpty() || title.length() > 100) {
            fail(resp, 400, "请填写政策名称（100 字以内）");
            return;
        }
        String category = b.optString("category", "").trim();
        if (category.isEmpty()) {
            category = "养老补贴";
        }
        if (category.length() > 30) {
            category = category.substring(0, 30);
        }
        String icon = b.optString("icon", "").trim();
        if (icon.isEmpty()) {
            icon = title.substring(0, 1);
        }
        if (icon.length() > 10) {
            icon = icon.substring(0, 10);
        }
        int ageMin = b.optInt("ageMin", 60);
        int ageMax = b.optInt("ageMax", 120);
        if (ageMin < 0 || ageMax > 120 || ageMax < ageMin) {
            fail(resp, 400, "年龄范围需在 0-120 周岁之间，且最大年龄不小于最小年龄");
            return;
        }
        String statuses = b.optString("suitableStatuses", "").trim();
        if (statuses.isEmpty()) {
            statuses = "不限";
        }
        if (!"不限".equals(statuses)) {
            StringBuilder normalized = new StringBuilder();
            for (String s : statuses.split(",")) {
                String one = s.trim();
                if (one.isEmpty()) {
                    continue;
                }
                if (!NursingDao.CONDITIONS.contains(one)) {
                    fail(resp, 400, "适用身体状态仅支持：不限 或 自理/半失能/失能/术后康复");
                    return;
                }
                if (normalized.length() > 0) {
                    normalized.append(",");
                }
                normalized.append(one);
            }
            statuses = normalized.length() == 0 ? "不限" : normalized.toString();
        }
        String summary = b.optString("summary", "").trim();
        String benefit = b.optString("benefit", "").trim();
        String materials = b.optString("materials", "").trim();
        String channel = b.optString("channel", "").trim();
        String notice = b.optString("notice", "").trim();
        if (summary.length() > 300 || benefit.length() > 300 || channel.length() > 300 || notice.length() > 300) {
            fail(resp, 400, "政策简介/待遇标准/办理渠道/温馨提示均需 300 字以内");
            return;
        }
        if (materials.length() > 500) {
            materials = materials.substring(0, 500);
        }
        if (summary.isEmpty() || benefit.isEmpty() || materials.isEmpty() || channel.isEmpty()) {
            fail(resp, 400, "请完整填写政策简介、待遇标准、所需材料与办理渠道");
            return;
        }
        String status = b.optString("status", "启用").trim();
        if (!"启用".equals(status) && !"停用".equals(status)) {
            status = "启用";
        }
        int sortNo = b.optInt("sortNo", 99);
        long savedId;
        if (id > 0) {
            Map<String, Object> exist = dao.findPolicy(id);
            if (exist == null) {
                fail(resp, 404, "政策不存在");
                return;
            }
            dao.updatePolicy(id, title, category, icon, ageMin, ageMax, statuses, summary, benefit, materials,
                    channel, notice, sortNo, status);
            savedId = id;
        } else {
            savedId = dao.insertPolicy(title, category, icon, ageMin, ageMax, statuses, summary, benefit, materials,
                    channel, notice, sortNo, status);
        }
        okData(resp, new JSONObject().put("id", savedId));
    }

    private void deletePolicy(HttpServletResponse resp, JSONObject b) throws IOException {
        long id = b.optLong("id", 0);
        Map<String, Object> exist = id > 0 ? dao.findPolicy(id) : null;
        if (exist == null) {
            fail(resp, 404, "政策不存在");
            return;
        }
        dao.deletePolicy(id);
        okData(resp, new JSONObject().put("id", id));
    }

    private static JSONArray toArray(List<Map<String, Object>> list) {
        JSONArray arr = new JSONArray();
        for (Map<String, Object> m : list) {
            arr.put(new JSONObject(m));
        }
        return arr;
    }
}
