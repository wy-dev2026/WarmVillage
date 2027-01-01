package com.community.dao;

import com.community.entity.MedicineAlarm;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Date;
import java.util.List;

/** 吃药定点闹钟 DAO。 */
public class MedicineAlarmDao extends BaseDao {

    public static final String COLS = "id,elderly_id,alarm_time,medicine_name,enabled,last_fired_date,"
            + "confirmed_at,created_at";

    public static MedicineAlarm map(ResultSet rs) throws SQLException {
        MedicineAlarm a = new MedicineAlarm();
        a.id = getLong(rs, "id");
        a.elderlyId = getLong(rs, "elderly_id");
        a.alarmTime = rs.getString("alarm_time");
        a.medicineName = rs.getString("medicine_name");
        a.enabled = getInt(rs, "enabled");
        a.lastFiredDate = rs.getDate("last_fired_date");
        a.confirmedAt = rs.getTimestamp("confirmed_at");
        a.createdAt = rs.getTimestamp("created_at");
        return a;
    }

    public List<MedicineAlarm> listByElderly(Long elderlyId) {
        return queryList("SELECT " + COLS + " FROM medicine_alarm WHERE elderly_id=? ORDER BY alarm_time ASC",
                MedicineAlarmDao::map, elderlyId);
    }

    public MedicineAlarm findById(Long id) {
        return queryOne("SELECT " + COLS + " FROM medicine_alarm WHERE id=?", MedicineAlarmDao::map, id);
    }

    public boolean existsSameTime(Long elderlyId, String alarmTime) {
        return count("SELECT COUNT(1) FROM medicine_alarm WHERE elderly_id=? AND alarm_time=?",
                elderlyId, alarmTime) > 0;
    }

    public long insert(MedicineAlarm a) {
        return insert("INSERT INTO medicine_alarm(elderly_id,alarm_time,medicine_name,enabled) VALUES(?,?,?,?)",
                a.elderlyId, a.alarmTime, a.medicineName, a.enabled == null ? 1 : a.enabled);
    }

    public int toggle(Long id, int enabled) {
        return update("UPDATE medicine_alarm SET enabled=? WHERE id=?", enabled, id);
    }

    /** 到点确认吃药：记录最近响铃日期与确认时间。 */
    public int markFired(Long id) {
        return update("UPDATE medicine_alarm SET last_fired_date=CURDATE(), confirmed_at=NOW() WHERE id=?", id);
    }

    public int delete(Long id) {
        return update("DELETE FROM medicine_alarm WHERE id=?", id);
    }

    /** 今日已确认的闹钟数量。 */
    public long countFiredToday(Long elderlyId, Date today) {
        java.sql.Date d = new java.sql.Date(today.getTime());
        return count("SELECT COUNT(1) FROM medicine_alarm WHERE elderly_id=? AND last_fired_date=?", elderlyId, d);
    }
}
