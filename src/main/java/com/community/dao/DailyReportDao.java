package com.community.dao;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

/**
 * 老人专属智能日报：按 elderly_id + 日期汇总平安守护、健康用药、食堂消费、养老服务与活动数据，
 * 并读写 elderly_daily_report 表。
 */
public class DailyReportDao extends BaseDao {

    private static final String REPORT_SELECT =
            "SELECT id, elderly_id, DATE_FORMAT(report_date, '%Y-%m-%d') AS report_date, risk_level, summary, "
          + "status_json, consumption_json, service_json, advice_json, todos_json, snapshot_json, source, model, "
          + "DATE_FORMAT(generated_at, '%Y-%m-%d %H:%i:%s') AS generated_at, "
          + "DATE_FORMAT(created_at, '%Y-%m-%d %H:%i:%s') AS created_at, "
          + "DATE_FORMAT(updated_at, '%Y-%m-%d %H:%i:%s') AS updated_at "
          + "FROM elderly_daily_report ";

    /** 老人本人登录账号 id（按手机号匹配），用于归集“本人下单/本人报名”的数据。 */
    public Long findUserIdByPhone(String phone) {
        if (phone == null || phone.trim().isEmpty()) {
            return null;
        }
        return queryOne("SELECT id FROM user WHERE phone=? ORDER BY id LIMIT 1", rs -> {
            long v = rs.getLong(1);
            return rs.wasNull() ? null : v;
        }, phone.trim());
    }

    // ---------------- 平安守护 ----------------

    public List<Map<String, Object>> listCalls(long elderlyId, String date) {
        return queryList("SELECT id, TIME_FORMAT(COALESCE(start_time, created_at), '%H:%i') AS call_time, "
                        + "answer_type, dtmf_key, judged_status, response_level "
                        + "FROM call_record WHERE elderly_id=? AND DATE(COALESCE(start_time, created_at))=? "
                        + "ORDER BY COALESCE(start_time, created_at), id",
                CanteenDao::row, elderlyId, date);
    }

    /** 当日事件 + 仍未关闭的历史事件（便于提示待处理事项）。 */
    public List<Map<String, Object>> listEvents(long elderlyId, String date) {
        return queryList("SELECT id, level, path, trigger_condition, status, "
                        + "DATE_FORMAT(created_at, '%m-%d %H:%i') AS created_at, "
                        + "DATE_FORMAT(closed_at, '%m-%d %H:%i') AS closed_at, "
                        + "(DATE(created_at)=?) AS created_today "
                        + "FROM response_event WHERE elderly_id=? "
                        + "AND (DATE(created_at)=? OR status NOT IN ('已关闭', '已过期')) "
                        + "ORDER BY id DESC LIMIT 30",
                CanteenDao::row, date, elderlyId, date);
    }

    public List<Map<String, Object>> listTickets(long elderlyId, String date) {
        return queryList("SELECT id, trigger_desc, status, decision, "
                        + "DATE_FORMAT(created_at, '%m-%d %H:%i') AS created_at, "
                        + "DATE_FORMAT(closed_at, '%m-%d %H:%i') AS closed_at "
                        + "FROM emergency_ticket WHERE elderly_id=? "
                        + "AND (DATE(created_at)=? OR status='未闭环') ORDER BY id DESC LIMIT 10",
                CanteenDao::row, elderlyId, date);
    }

    public List<Map<String, Object>> listFallEvents(long elderlyId, String date) {
        return queryList("SELECT id, status, verify_result, TIME_FORMAT(created_at, '%H:%i') AS created_time "
                        + "FROM fall_event WHERE elderly_id=? AND DATE(created_at)=? ORDER BY id DESC LIMIT 10",
                CanteenDao::row, elderlyId, date);
    }

    // ---------------- 健康 / 用药 ----------------

    public List<Map<String, Object>> listHealthMetrics(long elderlyId, String date) {
        return queryList("SELECT id, metric_type, systolic, diastolic, pulse, glucose, abnormal, abnormal_desc, "
                        + "TIME_FORMAT(measure_time, '%H:%i') AS measure_time, remark "
                        + "FROM health_metric WHERE elderly_id=? AND DATE(measure_time)=? "
                        + "ORDER BY measure_time, id",
                CanteenDao::row, elderlyId, date);
    }

    public List<Map<String, Object>> listMedicineAlarms(long elderlyId) {
        return queryList("SELECT id, alarm_time, medicine_name, enabled, last_fired_date, "
                        + "DATE_FORMAT(confirmed_at, '%Y-%m-%d %H:%i') AS confirmed_at "
                        + "FROM medicine_alarm WHERE elderly_id=? AND enabled=1 ORDER BY alarm_time, id",
                CanteenDao::row, elderlyId);
    }

    public long countUnconfirmedReminderTasks(long elderlyId, String date) {
        return count("SELECT COUNT(*) FROM reminder_task t JOIN health_reminder r ON r.id=t.reminder_id "
                        + "WHERE t.elderly_id=? AND r.type='吃药' AND t.confirm_status='未确认' AND DATE(t.plan_time)=?",
                elderlyId, date);
    }

    // ---------------- 食堂消费 / 预约 ----------------

    public List<Map<String, Object>> listCanteenOrders(long elderlyId, long elderUserId, String date) {
        return queryList("SELECT o.id, o.order_no, o.order_type, o.meal_time, o.slot_time, o.total_amount, "
                        + "o.pay_status, o.status, TIME_FORMAT(o.created_at, '%H:%i') AS created_time "
                        + "FROM canteen_order o WHERE DATE(o.created_at)=? "
                        + "AND (o.elderly_id=? OR (o.elderly_id IS NULL AND o.user_id=?)) "
                        + "ORDER BY o.created_at DESC, o.id DESC",
                CanteenDao::row, date, elderlyId, elderUserId);
    }

    public List<Map<String, Object>> canteenItems(long orderId) {
        return queryList("SELECT dish_id, dish_name, price, quantity, amount FROM canteen_order_item "
                + "WHERE order_id=? ORDER BY id", CanteenDao::row, orderId);
    }

    public List<Map<String, Object>> listCanteenReservations(long elderlyId, long elderUserId, String date) {
        return queryList("SELECT r.id, r.reservation_no, r.dish_name, r.meal_type, r.qty, r.unit_price, r.amount, "
                        + "r.status, m.pickup_start, m.pickup_end "
                        + "FROM canteen_reservation r LEFT JOIN canteen_menu m ON m.id=r.menu_id "
                        + "WHERE r.menu_date=? "
                        + "AND (r.elderly_id=? OR (r.elderly_id IS NULL AND r.user_id=?)) "
                        + "ORDER BY r.id DESC",
                CanteenDao::row, date, elderlyId, elderUserId);
    }

    // ---------------- 养老服务 / 活动 ----------------

    public List<Map<String, Object>> listNursingVisits(long elderlyId, long elderUserId, String date) {
        return queryList("SELECT v.id, v.service_name, v.serve_mode, "
                        + "DATE_FORMAT(v.visit_date, '%Y-%m-%d') AS service_date, "
                        + "DATE_FORMAT(v.end_date, '%Y-%m-%d') AS end_date, v.time_slot, v.status, "
                        + "v.rating, v.evaluate "
                        + "FROM nursing_home_visit v "
                        + "WHERE (v.elderly_id=? OR (v.elderly_id IS NULL AND v.user_id=?)) "
                        + "AND v.status <> '已取消' "
                        + "AND (v.visit_date=? OR (v.end_date IS NOT NULL AND ? BETWEEN v.visit_date AND v.end_date)) "
                        + "ORDER BY v.visit_date, v.id",
                CanteenDao::row, elderlyId, elderUserId, date, date);
    }

    public List<Map<String, Object>> listNursingVisitsOn(long elderlyId, long elderUserId, String date, boolean upcomingOnly) {
        String extra = upcomingOnly ? "AND v.status IN ('待确认', '已安排') " : "";
        return queryList("SELECT v.id, v.service_name, v.serve_mode, v.time_slot, v.status "
                        + "FROM nursing_home_visit v "
                        + "WHERE (v.elderly_id=? OR (v.elderly_id IS NULL AND v.user_id=?)) "
                        + "AND v.visit_date=? " + extra + " ORDER BY v.time_slot, v.id",
                CanteenDao::row, elderlyId, elderUserId, date);
    }

    public List<Map<String, Object>> listActivitySignups(long elderlyId, long elderUserId, String date) {
        return queryList("SELECT a.id, a.title, a.place, "
                        + "DATE_FORMAT(a.start_time, '%Y-%m-%d %H:%i') AS start_time, "
                        + "TIME_FORMAT(a.start_time, '%H:%i') AS start_hm, a.status, s.signin_status, "
                        + "TIME_FORMAT(s.sign_time, '%H:%i') AS sign_time, "
                        + "(DATE(a.start_time)=?) AS starts_today, (DATE(s.sign_time)=?) AS signed_today "
                        + "FROM activity_signup s JOIN activity a ON a.id=s.activity_id "
                        + "WHERE (s.elderly_id=? OR (s.elderly_id IS NULL AND s.user_id=?)) "
                        + "AND a.status <> '已取消' AND (DATE(a.start_time)=? OR DATE(s.sign_time)=?) "
                        + "ORDER BY a.start_time, a.id",
                CanteenDao::row, date, date, elderlyId, elderUserId, date, date);
    }

    public List<Map<String, Object>> listActivitySignupsOn(long elderlyId, long elderUserId, String date) {
        return queryList("SELECT a.id, a.title, a.place, "
                        + "DATE_FORMAT(a.start_time, '%Y-%m-%d %H:%i') AS start_time, "
                        + "TIME_FORMAT(a.start_time, '%H:%i') AS start_hm, a.status, s.signin_status "
                        + "FROM activity_signup s JOIN activity a ON a.id=s.activity_id "
                        + "WHERE (s.elderly_id=? OR (s.elderly_id IS NULL AND s.user_id=?)) "
                        + "AND a.status <> '已取消' AND DATE(a.start_time)=? ORDER BY a.start_time, a.id",
                CanteenDao::row, elderlyId, elderUserId, date);
    }

    // ---------------- 日报存取 ----------------

    public Map<String, Object> findReport(long elderlyId, String date) {
        return queryOne(REPORT_SELECT + "WHERE elderly_id=? AND report_date=?", CanteenDao::row, elderlyId, date);
    }

    public void upsertReport(long elderlyId, String date, String riskLevel, String summary,
                             String statusJson, String consumptionJson, String serviceJson,
                             String adviceJson, String todosJson, String snapshotJson,
                             String source, String model) {
        update("INSERT INTO elderly_daily_report(elderly_id, report_date, risk_level, summary, status_json, "
                        + "consumption_json, service_json, advice_json, todos_json, snapshot_json, source, model, generated_at) "
                        + "VALUES(?,?,?,?,?,?,?,?,?,?,?,?,NOW()) "
                        + "ON DUPLICATE KEY UPDATE risk_level=VALUES(risk_level), summary=VALUES(summary), "
                        + "status_json=VALUES(status_json), consumption_json=VALUES(consumption_json), "
                        + "service_json=VALUES(service_json), advice_json=VALUES(advice_json), "
                        + "todos_json=VALUES(todos_json), snapshot_json=VALUES(snapshot_json), "
                        + "source=VALUES(source), model=VALUES(model), generated_at=NOW()",
                elderlyId, date, riskLevel, summary, statusJson, consumptionJson, serviceJson,
                adviceJson, todosJson, snapshotJson, source, model);
    }

    /** 某日期下所有老人的日报（用于后续扩展，当前按老人逐个查询）。 */
    public List<Map<String, Object>> listReportsByDate(String date) {
        return queryList(REPORT_SELECT + "WHERE report_date=? ORDER BY elderly_id", CanteenDao::row, date);
    }
}
