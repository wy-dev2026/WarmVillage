package com.community.servlet;

import com.community.dao.ElderlyDao;
import com.community.dao.MedicineAlarmDao;
import com.community.entity.Elderly;
import com.community.entity.MedicineAlarm;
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

/**
 * 吃药定点闹钟：老人/家属把吃药时间设成具体时间点（如 08:00、12:30、20:00），
 * 到点由居民端弹窗 + 语音播报提醒，确认后记录今日已吃药。
 */
@WebServlet("/api/user/medicine-alarms")
public class MedicineAlarmServlet extends BaseServlet {

    private final MedicineAlarmDao dao = new MedicineAlarmDao();
    private final ElderlyDao elderlyDao = new ElderlyDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        WebUtil.UserBrief u = currentUser(req);
        Long elderlyId = resolveElderly(u, WebUtil.paramLong(req, "elderlyId", 0));
        if (elderlyId == null || elderlyId <= 0) {
            fail(resp, 400, "未找到老人档案，请联系社区网格员核对手机号");
            return;
        }
        String today = new SimpleDateFormat("yyyy-MM-dd").format(new Date());
        JSONArray arr = new JSONArray();
        int confirmed = 0;
        for (MedicineAlarm a : dao.listByElderly(elderlyId)) {
            JSONObject o = new JSONObject();
            o.put("id", a.id);
            o.put("alarmTime", a.alarmTime);
            o.put("medicineName", a.medicineName == null ? "" : a.medicineName);
            o.put("enabled", a.enabled == null ? 1 : a.enabled);
            String firedDate = a.lastFiredDate == null ? ""
                    : new SimpleDateFormat("yyyy-MM-dd").format(a.lastFiredDate);
            boolean firedToday = today.equals(firedDate);
            if (firedToday) {
                confirmed++;
            }
            o.put("firedToday", firedToday);
            o.put("confirmedAt", a.confirmedAt == null ? JSONObject.NULL
                    : new SimpleDateFormat("yyyy-MM-dd HH:mm").format(a.confirmedAt));
            arr.put(o);
        }
        Elderly e = elderlyDao.findById(elderlyId);
        JSONObject data = new JSONObject();
        data.put("elderlyId", elderlyId);
        data.put("elderlyName", e == null || e.getName() == null ? "" : e.getName());
        data.put("today", today);
        data.put("confirmedToday", confirmed);
        data.put("alarms", arr);
        okData(resp, data);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        WebUtil.UserBrief u = currentUser(req);
        JSONObject b = WebUtil.readJson(req);
        Long elderlyId = resolveElderly(u, b.optLong("elderlyId", 0));
        if (elderlyId == null || elderlyId <= 0) {
            fail(resp, 400, "未找到老人档案，无法设置闹钟");
            return;
        }
        String time = normalizeTime(b.optString("alarmTime", ""));
        if (time == null) {
            fail(resp, 400, "闹钟时间格式应为 HH:mm，例如 08:00");
            return;
        }
        if (dao.existsSameTime(elderlyId, time)) {
            fail(resp, 400, time + " 已经设置过闹钟了");
            return;
        }
        MedicineAlarm a = new MedicineAlarm();
        a.elderlyId = elderlyId;
        a.alarmTime = time;
        String name = b.optString("medicineName", "").trim();
        a.medicineName = name.isEmpty() ? "降压药" : (name.length() > 60 ? name.substring(0, 60) : name);
        a.enabled = 1;
        dao.insert(a);
        ok(resp, "已添加 " + time + " 吃药闹钟");
    }

    /** ?id=&action=toggle 切换启停；?id=&action=fired 记录到点已吃药。 */
    protected void doPatch(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        WebUtil.UserBrief u = currentUser(req);
        long id = WebUtil.paramLong(req, "id", 0);
        MedicineAlarm a = id > 0 ? dao.findById(id) : null;
        if (a == null) {
            fail(resp, 404, "闹钟不存在");
            return;
        }
        if (!canAccess(u, a.elderlyId)) {
            fail(resp, 403, "无权操作该闹钟");
            return;
        }
        String action = WebUtil.param(req, "action", "toggle");
        if ("fired".equals(action)) {
            dao.markFired(id);
            ok(resp, "已记录吃药确认");
            return;
        }
        int enabled = (a.enabled != null && a.enabled == 1) ? 0 : 1;
        dao.toggle(id, enabled);
        ok(resp, enabled == 1 ? "闹钟已启用" : "闹钟已停用");
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        WebUtil.UserBrief u = currentUser(req);
        long id = WebUtil.paramLong(req, "id", 0);
        MedicineAlarm a = id > 0 ? dao.findById(id) : null;
        if (a == null) {
            fail(resp, 404, "闹钟不存在");
            return;
        }
        if (!canAccess(u, a.elderlyId)) {
            fail(resp, 403, "无权删除该闹钟");
            return;
        }
        dao.delete(id);
        ok(resp, "已删除该闹钟");
    }

    // ---------------- 内部工具 ----------------

    /** Servlet 3.0 的 HttpServlet 未提供 doPatch，在此显式承接 PATCH。 */
    @Override
    protected void service(HttpServletRequest req, HttpServletResponse resp)
            throws javax.servlet.ServletException, IOException {
        if ("PATCH".equalsIgnoreCase(req.getMethod())) {
            doPatch(req, resp);
        } else {
            super.service(req, resp);
        }
    }

    /** 兼容 8:00 / 08:00 / 08：00 等写法，统一为 HH:mm。 */
    private String normalizeTime(String raw) {
        if (raw == null) {
            return null;
        }
        String v = raw.trim().replace('：', ':');
        String[] parts = v.split(":");
        if (parts.length < 2) {
            return null;
        }
        try {
            int h = Integer.parseInt(parts[0].trim());
            int mi = Integer.parseInt(parts[1].trim());
            if (h < 0 || h > 23 || mi < 0 || mi > 59) {
                return null;
            }
            return (h < 10 ? "0" + h : "" + h) + ":" + (mi < 10 ? "0" + mi : "" + mi);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private boolean canAccess(WebUtil.UserBrief u, Long elderlyId) {
        if ("ADMIN".equals(u.role) || "GRID".equals(u.role)) {
            return true;
        }
        return allowedElderlyIds(u).contains(elderlyId);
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

    private Long resolveElderly(WebUtil.UserBrief u, long requested) {
        boolean staff = "ADMIN".equals(u.role) || "GRID".equals(u.role);
        if (staff) {
            if (requested > 0) {
                return requested;
            }
            List<Elderly> all = elderlyDao.list("", null, 1, 1);
            return all.isEmpty() ? 0L : all.get(0).getId();
        }
        List<Long> ids = allowedElderlyIds(u);
        if (requested > 0) {
            return ids.contains(requested) ? requested : 0L;
        }
        return ids.isEmpty() ? 0L : ids.get(0);
    }
}
