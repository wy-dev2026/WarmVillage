package com.community.dao;

import com.community.entity.HealthReminder;
import com.community.entity.ReminderTask;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

/** 健康提醒周期引擎 DAO。 */
public class ReminderDao extends BaseDao {

    public static final String R_COLS = "id,elderly_id,type,content,repeat_rule,effective_from,effective_to,"
            + "voice_enabled,enabled,next_trigger_time,created_at";

    public static HealthReminder mapReminder(ResultSet rs) throws SQLException {
        HealthReminder r = new HealthReminder();
        r.id = getLong(rs, "id");
        r.elderlyId = getLong(rs, "elderly_id");
        r.type = rs.getString("type");
        r.content = rs.getString("content");
        r.repeatRule = rs.getString("repeat_rule");
        r.effectiveFrom = rs.getDate("effective_from");
        r.effectiveTo = rs.getDate("effective_to");
        r.voiceEnabled = getInt(rs, "voice_enabled");
        r.enabled = getInt(rs, "enabled");
        r.nextTriggerTime = rs.getTimestamp("next_trigger_time");
        r.createdAt = rs.getTimestamp("created_at");
        return r;
    }

    public static ReminderTask mapTask(ResultSet rs) throws SQLException {
        ReminderTask t = new ReminderTask();
        t.id = getLong(rs, "id");
        t.reminderId = getLong(rs, "reminder_id");
        t.elderlyId = getLong(rs, "elderly_id");
        t.planTime = rs.getTimestamp("plan_time");
        t.pushTime = rs.getTimestamp("push_time");
        t.channel = rs.getString("channel");
        t.playStatus = rs.getString("play_status");
        t.confirmStatus = rs.getString("confirm_status");
        t.remark = rs.getString("remark");
        t.createdAt = rs.getTimestamp("created_at");
        return t;
    }

    // -------------------- 规则 --------------------

    public HealthReminder findById(Long id) {
        return queryOne("SELECT " + R_COLS + " FROM health_reminder WHERE id=?", ReminderDao::mapReminder, id);
    }

    public List<HealthReminder> list(Long elderlyId, Integer pageNum, Integer pageSize) {
        StringBuilder sql = new StringBuilder("SELECT " + R_COLS + " FROM health_reminder WHERE 1=1");
        java.util.List<Object> args = new java.util.ArrayList<Object>();
        if (elderlyId != null) {
            sql.append(" AND elderly_id=?");
            args.add(elderlyId);
        }
        sql.append(" ORDER BY id DESC");
        return queryList(limit(sql.toString(), pageNum, pageSize), ReminderDao::mapReminder, args.toArray());
    }

    /** 扫描到点的启用规则（生成实例用）。 */
    public List<HealthReminder> findDue(java.util.Date now) {
        return queryList("SELECT " + R_COLS + " FROM health_reminder WHERE enabled=1 "
                + "AND next_trigger_time IS NOT NULL AND next_trigger_time<=? ORDER BY next_trigger_time ASC",
                ReminderDao::mapReminder, now);
    }

    public long insert(HealthReminder r) {
        return insert("INSERT INTO health_reminder(elderly_id,type,content,repeat_rule,effective_from,effective_to,"
                        + "voice_enabled,enabled,next_trigger_time) VALUES(?,?,?,?,?,?,?,?,?)",
                r.elderlyId, r.type, r.content, r.repeatRule, r.effectiveFrom, r.effectiveTo,
                r.voiceEnabled == null ? 1 : r.voiceEnabled, r.enabled == null ? 1 : r.enabled, r.nextTriggerTime);
    }

    public int update(HealthReminder r) {
        return update("UPDATE health_reminder SET type=?,content=?,repeat_rule=?,effective_from=?,effective_to=?,"
                        + "voice_enabled=?,enabled=?,next_trigger_time=? WHERE id=?",
                r.type, r.content, r.repeatRule, r.effectiveFrom, r.effectiveTo, r.voiceEnabled,
                r.enabled, r.nextTriggerTime, r.id);
    }

    public int delete(Long id) {
        return update("DELETE FROM health_reminder WHERE id=?", id);
    }

    /** 幂等去重：同一规则在 since 之后是否已生成实例。 */
    public boolean existsRecentTask(Long reminderId, java.util.Date since) {
        return count("SELECT COUNT(1) FROM reminder_task WHERE reminder_id=? AND plan_time>=?", reminderId, since) > 0;
    }

    /** 更新下次触发时间（周期推进）。 */
    public int updateNextTime(Long id, java.util.Date next) {
        return update("UPDATE health_reminder SET next_trigger_time=? WHERE id=?", next, id);
    }

    /** 自动停用已过生效区间的规则。 */
    public int disable(Long id) {
        return update("UPDATE health_reminder SET enabled=0 WHERE id=?", id);
    }

    // -------------------- 实例 --------------------

    public long addTask(ReminderTask t) {
        return insert("INSERT INTO reminder_task(reminder_id,elderly_id,plan_time,push_time,channel,play_status,"
                + "confirm_status,remark) VALUES(?,?,?,?,?,?,?,?)",
                t.reminderId, t.elderlyId, t.planTime, t.pushTime, t.channel,
                t.playStatus == null ? "待播放" : t.playStatus,
                t.confirmStatus == null ? "未确认" : t.confirmStatus, t.remark);
    }

    public ReminderTask findTask(Long id) {
        return queryOne("SELECT * FROM reminder_task WHERE id=?", ReminderDao::mapTask, id);
    }

    public List<ReminderTask> listTasks(Long elderlyId, Long reminderId, Integer limit) {
        StringBuilder sql = new StringBuilder("SELECT * FROM reminder_task WHERE 1=1");
        java.util.List<Object> args = new java.util.ArrayList<Object>();
        if (elderlyId != null) { sql.append(" AND elderly_id=?"); args.add(elderlyId); }
        if (reminderId != null) { sql.append(" AND reminder_id=?"); args.add(reminderId); }
        sql.append(" ORDER BY id DESC");
        if (limit != null && limit > 0) {
            sql.append(" LIMIT ").append(limit);
        }
        return queryList(sql.toString(), ReminderDao::mapTask, args.toArray());
    }

    public int confirmTask(Long id) {
        return update("UPDATE reminder_task SET confirm_status='已确认' WHERE id=?", id);
    }

    public int updateTask(ReminderTask t) {
        return update("UPDATE reminder_task SET plan_time=?,confirm_status=?,remark=? WHERE id=?",
                t.planTime, t.confirmStatus, t.remark, t.id);
    }

    public int deleteTask(Long id) {
        return update("DELETE FROM reminder_task WHERE id=?", id);
    }

    /** 当日有“未确认”的吃药提醒的老人（用于与外呼异常交叉验证，不单独升级）。 */
    public java.util.List<Long> listUnconfirmedMedicineElderly(java.util.Date dayStart, java.util.Date dayEnd) {
        String sql = "SELECT DISTINCT t.elderly_id FROM reminder_task t JOIN health_reminder r ON r.id=t.reminder_id "
                + "WHERE r.type='吃药' AND t.confirm_status='未确认' AND t.plan_time>=? AND t.plan_time<?";
        return queryList(sql, rs -> rs.getLong(1), dayStart, dayEnd);
    }

    /** 老人当日是否有“未确认”的吃药提醒（用于与外呼异常交叉验证，不单独升级）。 */
    public boolean hasUnconfirmedMedicineToday(Long elderlyId, java.util.Date dayStart, java.util.Date dayEnd) {
        String sql = "SELECT COUNT(1) FROM reminder_task t JOIN health_reminder r ON r.id=t.reminder_id "
                + "WHERE t.elderly_id=? AND r.type='吃药' AND t.confirm_status='未确认' "
                + "AND t.plan_time>=? AND t.plan_time<?";
        return count(sql, elderlyId, dayStart, dayEnd) > 0;
    }
}
