package com.community.engine;

import com.community.dao.ElderlyDao;
import com.community.dao.ReminderDao;
import com.community.entity.Elderly;
import com.community.entity.HealthReminder;
import com.community.entity.ReminderTask;
import com.community.gateway.SmsGateway;
import com.community.gateway.TtsGateway;
import com.community.util.DbUtil;

import java.util.Date;
import java.util.List;

/**
 * 健康提醒周期引擎：到点生成提醒实例并推送（短信 + 全局语音播报）。
 * 发送成功后由后台自动标记为“已确认”（短信或语音任一通道成功即算送达），无需管理员逐条点击确认；
 * 仅当所有通道都发送失败时才保持“未确认”。
 * 若“今日吃药提醒未确认”且“当日外呼异常”两个独立信号同时成立，由 GuardianService 交叉验证生成异常事件；
 * 单独的“未确认”不会升级为平安守护事件。
 */
public class ReminderEngine {

    private final ReminderDao reminderDao = new ReminderDao();
    private final ElderlyDao elderlyDao = new ElderlyDao();
    private final SmsGateway sms = SmsGateway.getInstance();
    private final TtsGateway tts = TtsGateway.getInstance();

    /** 扫描并推送到期提醒，返回生成的实例数。 */
    public int dispatchDue() {
        return dispatchDue(new Date());
    }

    public int dispatchDue(Date now) {
        List<HealthReminder> due = reminderDao.findDue(now);
        int created = 0;
        for (HealthReminder r : due) {
            try {
                if (createTask(r, now)) {
                    created++;
                }
            } catch (Exception ex) {
                System.err.println("[ReminderEngine] 规则 " + r.getId() + " 处理失败：" + ex.getMessage());
            }
        }
        return created;
    }

    private boolean createTask(HealthReminder r, Date now) {
        return DbUtil.inTransaction(conn -> doCreateTask(r, now));
    }

    private boolean doCreateTask(HealthReminder r, Date now) {
        // 生效区间校验
        Date from = r.getEffectiveFrom();
        Date to = r.getEffectiveTo();
        if (from != null && now.before(from)) {
            Date next = CronEngine.next(r.getRepeatRule(), new Date(from.getTime() - 1000L));
            reminderDao.updateNextTime(r.getId(), next);
            return false;
        }
        if (to != null && now.after(to)) {
            reminderDao.disable(r.getId());
            return false;
        }
        // 幂等：同一规则 1 分钟内只生成一次实例
        if (reminderDao.existsRecentTask(r.getId(), new Date(now.getTime() - 60_000L))) {
            reminderDao.updateNextTime(r.getId(), CronEngine.next(r.getRepeatRule(), now));
            return false;
        }

        Elderly e = elderlyDao.findById(r.getElderlyId());
        String text = "【健康提醒】" + (e == null ? "" : e.getName()) + "：" + r.getContent();

        // 先推送：短信 + 语音播报；发送成功后后台自动确认，不需要管理员或老人手动点确认
        boolean smsSent = false;
        if (e != null && e.getPhone() != null) {
            smsSent = sms.send(e.getPhone(), "健康提醒", text);
        }
        boolean voiceSent = false;
        if (r.getVoiceEnabled() != null && r.getVoiceEnabled() == 1) {
            voiceSent = tts.speak(r.getElderlyId(), text);
        }
        boolean delivered = smsSent || voiceSent;

        ReminderTask task = new ReminderTask();
        task.reminderId = r.getId();
        task.elderlyId = r.getElderlyId();
        task.planTime = now;
        task.pushTime = now;
        task.channel = "短信";
        task.playStatus = delivered ? "已播报" : "待播放";
        task.confirmStatus = delivered ? "已确认" : "未确认";
        task.remark = r.getType();
        reminderDao.addTask(task);
        reminderDao.updateNextTime(r.getId(), CronEngine.next(r.getRepeatRule(), now));
        return true;
    }
}
