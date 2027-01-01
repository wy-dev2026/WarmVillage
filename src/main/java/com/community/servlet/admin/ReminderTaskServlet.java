package com.community.servlet.admin;

import com.community.dao.ReminderDao;
import com.community.entity.Elderly;
import com.community.entity.FamilyContact;
import com.community.entity.ReminderTask;
import com.community.gateway.SmsGateway;
import com.community.servlet.BaseServlet;
import com.community.util.JsonUtil;
import com.community.util.WebUtil;
import org.json.JSONArray;
import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Date;
import java.util.List;

/** 提醒实例查询与软提示。 */
@WebServlet("/api/admin/reminders/tasks")
public class ReminderTaskServlet extends BaseServlet {

    private final ReminderDao dao = new ReminderDao();
    private final com.community.dao.ElderlyDao elderlyDao = new com.community.dao.ElderlyDao();
    private final SmsGateway sms = SmsGateway.getInstance();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN", "GRID")) {
            return;
        }
        Long elderlyId = WebUtil.paramLong(req, "elderlyId", 0);
        Long reminderId = WebUtil.paramLong(req, "reminderId", 0);
        List<ReminderTask> list = dao.listTasks(elderlyId > 0 ? elderlyId : null,
                reminderId > 0 ? reminderId : null, 500);
        JSONArray arr = JsonUtil.fromList(list);
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            Elderly e = elderlyDao.findById(o.optLong("elderlyId", 0));
            o.put("elderlyName", e == null ? "" : e.getName());
        }
        okData(resp, arr);
    }

    /** 家属端软提示：提醒未确认仅做提示，不自动升级平安守护事件。 */
    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN", "GRID", "FAMILY")) {
            return;
        }
        JSONObject b = WebUtil.readJson(req);
        // 兼容 taskId（管理端/家属端）与 id（旧调用方）
        Long id = b.optLong("taskId", b.optLong("id", 0));
        ReminderTask t = dao.findTask(id);
        if (t == null) {
            fail(resp, 404, "提醒实例不存在");
            return;
        }
        Elderly e = elderlyDao.findById(t.getElderlyId());
        if ("confirm".equals(b.optString("action", ""))) {
            dao.confirmTask(id);
            ok(resp, "已确认");
            return;
        }
        // 软提示：给主家属发短信，仅提醒，不生成事件
        List<FamilyContact> contacts = elderlyDao.contacts(t.getElderlyId());
        String text = "【健康提醒】" + (e == null ? "" : e.getName()) + " 的「" + t.getRemark()
                + "」提醒尚未确认，请协助关注。";
        for (FamilyContact c : contacts) {
            sms.send(c.phone, "提醒软提示", text);
        }
        ok(resp, "已向 " + contacts.size() + " 位家属发送软提示");
    }
}
