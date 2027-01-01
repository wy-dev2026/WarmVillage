package com.community.servlet.admin;

import com.community.dao.ReminderDao;
import com.community.engine.CronEngine;
import com.community.engine.ReminderEngine;
import com.community.entity.HealthReminder;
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

/** 健康提醒规则管理（周期 + 全局语音）。 */
@WebServlet("/api/admin/reminders")
public class ReminderServlet extends BaseServlet {

    private final ReminderDao dao = new ReminderDao();
    private final ReminderEngine engine = new ReminderEngine();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN", "GRID")) {
            return;
        }
        Long elderlyId = WebUtil.paramLong(req, "elderlyId", 0);
        List<HealthReminder> list = dao.list(elderlyId > 0 ? elderlyId : null, 1, 200);
        okData(resp, list);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN", "GRID")) {
            return;
        }
        JSONObject b = WebUtil.readJson(req);
        // 兼容两种传参：管理端通过 JSON body 传 action，旧调用方通过 URL 参数传 action
        String action = b.optString("action", WebUtil.param(req, "action", ""));
        if ("dispatch".equals(action)) {
            int n = engine.dispatchDue();
            ok(resp, "扫描完成，生成提醒实例 " + n + " 条");
            return;
        }
        HealthReminder r = new HealthReminder();
        r.elderlyId = b.optLong("elderlyId", 0);
        r.type = b.optString("type", "吃药");
        r.content = b.optString("content", "");
        r.repeatRule = b.optString("repeatRule", "0 0 8 * * ?");
        r.effectiveFrom = date(b.optString("effectiveFrom", ""));
        r.effectiveTo = date(b.optString("effectiveTo", ""));
        r.voiceEnabled = b.optInt("voiceEnabled", 1);
        r.enabled = b.optInt("enabled", 1);
        if (r.elderlyId <= 0 || r.content.isEmpty()) {
            fail(resp, 400, "老人与提醒内容不能为空");
            return;
        }
        r.nextTriggerTime = CronEngine.next(r.repeatRule, new Date());
        dao.insert(r);
        ok(resp, "提醒规则已创建，下次触发：" + r.nextTriggerTime);
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN", "GRID")) {
            return;
        }
        JSONObject b = WebUtil.readJson(req);
        HealthReminder r = dao.findById(b.optLong("id", 0));
        if (r == null) {
            fail(resp, 404, "提醒规则不存在");
            return;
        }
        if (b.has("type")) r.type = b.optString("type", r.type);
        if (b.has("content")) r.content = b.optString("content", r.content);
        if (b.has("repeatRule") && !b.optString("repeatRule", "").isEmpty()) {
            r.repeatRule = b.optString("repeatRule");
            r.nextTriggerTime = CronEngine.next(r.repeatRule, new Date());
        }
        if (b.has("effectiveFrom")) r.effectiveFrom = date(b.optString("effectiveFrom", ""));
        if (b.has("effectiveTo")) r.effectiveTo = date(b.optString("effectiveTo", ""));
        if (b.has("voiceEnabled")) r.voiceEnabled = b.optInt("voiceEnabled", 1);
        if (b.has("enabled")) r.enabled = b.optInt("enabled", 1);
        if (r.nextTriggerTime == null) {
            r.nextTriggerTime = CronEngine.next(r.repeatRule, new Date());
        }
        dao.update(r);
        ok(resp, "提醒规则已更新");
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN", "GRID")) {
            return;
        }
        dao.delete(WebUtil.paramLong(req, "id", 0));
        ok(resp, "提醒规则已删除");
    }

    private static Date date(String s) {
        if (s == null || s.trim().isEmpty()) {
            return null;
        }
        try {
            return new SimpleDateFormat("yyyy-MM-dd").parse(s.trim());
        } catch (Exception e) {
            return null;
        }
    }
}
