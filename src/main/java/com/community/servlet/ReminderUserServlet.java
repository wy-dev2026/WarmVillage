package com.community.servlet;

import com.community.dao.ElderlyDao;
import com.community.dao.ReminderDao;
import com.community.engine.CronEngine;
import com.community.entity.Elderly;
import com.community.entity.HealthReminder;
import com.community.entity.ReminderTask;
import com.community.util.JsonUtil;
import com.community.util.WebUtil;
import org.json.JSONArray;
import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/** 用户端健康提醒：查看本人提醒规则与实例、确认。 */
@WebServlet("/api/user/reminders")
public class ReminderUserServlet extends BaseServlet {

    private final ReminderDao dao = new ReminderDao();
    private final ElderlyDao elderlyDao = new ElderlyDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        WebUtil.UserBrief u = currentUser(req);
        Long elderlyId = WebUtil.paramLong(req, "elderlyId", 0);
        if (elderlyId <= 0 && ("ADMIN".equals(u.role) || "GRID".equals(u.role))) {
            okData(resp, new JSONArray());
            return;
        }
        if (elderlyId <= 0) {
            elderlyId = firstElderly(u);
        }
        JSONObject data = new JSONObject();
        data.put("reminders", JsonUtil.fromList(dao.list(elderlyId, 1, 200)));
        data.put("tasks", JsonUtil.fromList(dao.listTasks(elderlyId, null, 100)));
        // 软提示标记：当日是否有未确认的吃药提醒（不自动升级，仅提示）
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.set(java.util.Calendar.HOUR_OF_DAY, 0);
        c.set(java.util.Calendar.MINUTE, 0);
        c.set(java.util.Calendar.SECOND, 0);
        java.util.Date start = c.getTime();
        java.util.Date end = new java.util.Date(start.getTime() + 24 * 3600_000L);
        data.put("unconfirmedMedicineToday", dao.hasUnconfirmedMedicineToday(elderlyId, start, end));
        okData(resp, data);
    }

    /** 确认提醒 / 家属软提示。 */
    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        JSONObject b = WebUtil.readJson(req);
        long taskId = b.optLong("taskId", 0);
        if (taskId <= 0) {
            fail(resp, 400, "缺少提醒实例 ID");
            return;
        }
        dao.confirmTask(taskId);
        ok(resp, "已确认");
    }

    /** 修改本人或已关联老人的提醒规则、当天提醒任务。 */
    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        WebUtil.UserBrief u = currentUser(req);
        JSONObject b = WebUtil.readJson(req);
        if (b.optLong("taskId", 0) > 0) {
            updateTask(u, b, resp);
            return;
        }
        HealthReminder r = dao.findById(b.optLong("id", 0));
        if (r == null) {
            fail(resp, 404, "提醒规则不存在");
            return;
        }
        boolean staff = "ADMIN".equals(u.role) || "GRID".equals(u.role);
        if (!staff && !allowedElderlyIds(u).contains(r.elderlyId)) {
            fail(resp, 403, "无权修改该提醒规则");
            return;
        }

        String type = b.optString("type", r.type).trim();
        String content = b.optString("content", r.content).trim();
        String repeatRule = b.optString("repeatRule", r.repeatRule).trim();
        if (type.isEmpty() || content.isEmpty()) {
            fail(resp, 400, "提醒类型和内容不能为空");
            return;
        }
        if (type.length() > 20 || content.length() > 200) {
            fail(resp, 400, "提醒类型不能超过 20 字，内容不能超过 200 字");
            return;
        }
        Date next = CronEngine.next(repeatRule, new Date());
        if (next == null) {
            fail(resp, 400, "提醒周期或时间不正确，请重新选择");
            return;
        }
        r.type = type;
        r.content = content;
        r.repeatRule = repeatRule;
        r.enabled = b.optInt("enabled", r.enabled) == 1 ? 1 : 0;
        r.nextTriggerTime = next;
        dao.update(r);
        ok(resp, "提醒规则已保存");
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        WebUtil.UserBrief u = currentUser(req);
        boolean staff = "ADMIN".equals(u.role) || "GRID".equals(u.role);
        long taskId = WebUtil.paramLong(req, "taskId", 0);
        if (taskId > 0) {
            ReminderTask t = dao.findTask(taskId);
            if (t == null) {
                fail(resp, 404, "今日提醒不存在");
                return;
            }
            if (!staff && !allowedElderlyIds(u).contains(t.elderlyId)) {
                fail(resp, 403, "无权删除该今日提醒");
                return;
            }
            dao.deleteTask(taskId);
            ok(resp, "今日提醒已删除");
            return;
        }

        long id = WebUtil.paramLong(req, "id", 0);
        HealthReminder r = dao.findById(id);
        if (r == null) {
            fail(resp, 404, "提醒规则不存在");
            return;
        }
        if (!staff && !allowedElderlyIds(u).contains(r.elderlyId)) {
            fail(resp, 403, "无权删除该提醒规则");
            return;
        }
        dao.delete(id);
        ok(resp, "长期提醒规则已删除");
    }

    private void updateTask(WebUtil.UserBrief u, JSONObject b, HttpServletResponse resp) throws IOException {
        ReminderTask t = dao.findTask(b.optLong("taskId", 0));
        if (t == null) {
            fail(resp, 404, "今日提醒不存在");
            return;
        }
        boolean staff = "ADMIN".equals(u.role) || "GRID".equals(u.role);
        if (!staff && !allowedElderlyIds(u).contains(t.elderlyId)) {
            fail(resp, 403, "无权修改该今日提醒");
            return;
        }
        String raw = b.optString("planTime", "").trim().replace('T', ' ');
        Date planTime;
        try {
            SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
            f.setLenient(false);
            planTime = f.parse(raw);
        } catch (Exception e) {
            fail(resp, 400, "提醒时间格式不正确");
            return;
        }
        String originalDay = new SimpleDateFormat("yyyy-MM-dd").format(t.planTime);
        if (!raw.startsWith(originalDay)) {
            fail(resp, 400, "只能调整这条提醒当天的时间");
            return;
        }
        String status = b.optString("confirmStatus", t.confirmStatus);
        if (!"未确认".equals(status) && !"已确认".equals(status)) {
            fail(resp, 400, "确认状态不正确");
            return;
        }
        String medicineName = b.optString("medicineName", t.remark == null ? "" : t.remark).trim();
        if (medicineName.isEmpty() || medicineName.length() > 60) {
            fail(resp, 400, "药品名称不能为空，且不能超过 60 字");
            return;
        }
        t.planTime = planTime;
        t.confirmStatus = status;
        t.remark = medicineName;
        dao.updateTask(t);
        ok(resp, "今日提醒已保存");
    }

    private List<Long> allowedElderlyIds(WebUtil.UserBrief u) {
        List<Long> ids = new ArrayList<Long>();
        if (u.phone == null || u.phone.trim().isEmpty()) {
            return ids;
        }
        for (Elderly e : elderlyDao.list(u.phone, null, 1, 100)) {
            ids.add(e.getId());
        }
        return ids;
    }

    private Long firstElderly(WebUtil.UserBrief u) {
        if (u.phone != null) {
            Elderly e = elderlyDao.findByPhone(u.phone);
            if (e != null) {
                return e.getId();
            }
        }
        List<Elderly> list = elderlyDao.list("", null, 1, 1);
        return list.isEmpty() ? 0L : list.get(0).getId();
    }
}
