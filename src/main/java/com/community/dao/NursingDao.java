package com.community.dao;

import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 社区嵌入式养老服务中心：
 * 统一服务清单（日间照料/助浴/康复护理/助餐/陪伴读报/喘息服务）、
 * 预约服务闭环（待确认→已安排→服务中→已完成→已评价，另有已取消）、政策速查。
 */
public class NursingDao extends BaseDao {

    /** 社区嵌入式养老服务中心固定档案 id（nursing_home 中唯一中心）。 */
    public static final long CENTER_ID = 1L;

    public static final List<String> CONDITIONS = Arrays.asList("自理", "半失能", "失能", "术后康复");
    public static final List<String> SERVE_MODES = Arrays.asList("到点服务", "上门服务");
    public static final List<String> TIME_SLOTS = Arrays.asList("上午 09:00-11:00", "下午 14:30-16:30", "全天 08:30-17:00");
    public static final List<String> SERVICE_CATEGORIES = Arrays.asList(
            "日间照料", "助浴", "康复护理", "助餐", "陪伴读报", "喘息服务", "其他");
    public static final List<String> STATUSES = Arrays.asList("待确认", "已安排", "服务中", "已完成", "已评价", "已取消");

    private static final String CENTER_SELECT =
            "SELECT id, name, tagline, intro, address, phone, status FROM nursing_home WHERE id=? LIMIT 1";

    private static final String SERVICE_SELECT =
            "SELECT id, home_id, category, name, content, duration, suitable, notice, icon, sort_no, "
          + "DATE_FORMAT(created_at, '%Y-%m-%d %H:%i:%s') AS created_at FROM nursing_service ";

    private static final String VISIT_SELECT =
            "SELECT v.id, v.home_id, h.name AS home_name, v.service_id, v.service_name, v.serve_mode, "
          + "v.user_id, v.elderly_id, v.elderly_name, v.contact_name, v.contact_phone, "
          + "DATE_FORMAT(v.visit_date, '%Y-%m-%d') AS service_date, "
          + "DATE_FORMAT(v.end_date, '%Y-%m-%d') AS end_date, v.time_slot, v.visitors, v.note, v.status, "
          + "v.review_note, v.reviewed_by, "
          + "DATE_FORMAT(v.confirmed_at, '%Y-%m-%d %H:%i:%s') AS confirmed_at, "
          + "DATE_FORMAT(v.visited_at, '%Y-%m-%d %H:%i:%s') AS visited_at, "
          + "v.service_record, v.service_summary, v.completed_by, "
          + "DATE_FORMAT(v.completed_at, '%Y-%m-%d %H:%i:%s') AS completed_at, "
          + "v.rating, v.evaluate, DATE_FORMAT(v.evaluated_at, '%Y-%m-%d %H:%i:%s') AS evaluated_at, "
          + "DATE_FORMAT(v.created_at, '%Y-%m-%d %H:%i:%s') AS created_at "
          + "FROM nursing_home_visit v LEFT JOIN nursing_home h ON h.id = v.home_id ";

    // ---------------- 中心与服务清单 ----------------

    public Map<String, Object> center() {
        return queryOne(CENTER_SELECT, NursingDao::row, CENTER_ID);
    }

    public List<Map<String, Object>> services() {
        return queryList(SERVICE_SELECT + "WHERE home_id=? ORDER BY sort_no, id", NursingDao::row, CENTER_ID);
    }

    public Map<String, Object> findService(long id) {
        return queryOne(SERVICE_SELECT + "WHERE id=?", NursingDao::row, id);
    }

    public long insertService(String category, String name, String content, String duration,
                              String suitable, String notice, String icon, int sortNo) {
        return insert("INSERT INTO nursing_service(home_id, category, name, content, duration, suitable, notice, icon, sort_no) "
                        + "VALUES(?,?,?,?,?,?,?,?,?)",
                CENTER_ID, category, name, content, duration, suitable, notice, icon, sortNo);
    }

    public int updateService(long id, String category, String name, String content, String duration,
                             String suitable, String notice, String icon, int sortNo) {
        return update("UPDATE nursing_service SET category=?, name=?, content=?, duration=?, suitable=?, "
                        + "notice=?, icon=?, sort_no=? WHERE id=? AND home_id=?",
                category, name, content, duration, suitable, notice, icon, sortNo, id, CENTER_ID);
    }

    public int deleteService(long id) {
        return update("DELETE FROM nursing_service WHERE id=? AND home_id=?", id, CENTER_ID);
    }

    // ---------------- 预约服务 ----------------

    public List<Map<String, Object>> visitsByUser(long userId) {
        return queryList(VISIT_SELECT + "WHERE v.user_id=? ORDER BY v.id DESC LIMIT 100", NursingDao::row, userId);
    }

    public List<Map<String, Object>> allVisits(String status) {
        if (status != null && !status.isEmpty()) {
            return queryList(VISIT_SELECT + "WHERE v.status=? ORDER BY v.id DESC LIMIT 200", NursingDao::row, status);
        }
        return queryList(VISIT_SELECT + "ORDER BY v.id DESC LIMIT 200", NursingDao::row);
    }

    public Map<String, Object> findVisit(long id) {
        return queryOne(VISIT_SELECT + "WHERE v.id=?", NursingDao::row, id);
    }

    public long createVisit(long serviceId, String serviceName, long userId, Long elderlyId, String elderlyName,
                            String contactName, String contactPhone, String serveMode, String serviceDate,
                            String endDate, String timeSlot, String note) {
        return insert("INSERT INTO nursing_home_visit(home_id, service_id, service_name, serve_mode, user_id, elderly_id, "
                        + "elderly_name, contact_name, contact_phone, visit_date, end_date, time_slot, visitors, note, status) "
                        + "VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,'待确认')",
                CENTER_ID, serviceId, serviceName, serveMode, userId, elderlyId, elderlyName, contactName,
                contactPhone, serviceDate, endDate, timeSlot, 1, note);
    }

    /** 管理员确认并安排服务：待确认 → 已安排。 */
    public int confirmVisit(long id, String serviceDate, String endDate, String timeSlot, String serveMode,
                            String note, String by) {
        return update("UPDATE nursing_home_visit SET status='已安排', visit_date=?, end_date=?, time_slot=?, serve_mode=?, "
                        + "review_note=?, reviewed_by=?, confirmed_at=NOW() WHERE id=? AND status='待确认'",
                serviceDate, endDate, timeSlot, serveMode, note, by, id);
    }

    /** 取消预约：待确认/已安排 → 已取消。 */
    public int cancelVisit(long id, String note, String by) {
        return update("UPDATE nursing_home_visit SET status='已取消', review_note=?, reviewed_by=? "
                + "WHERE id=? AND status IN ('待确认','已安排')", note, by, id);
    }

    /** 中心开始执行并签到：已安排 → 服务中。 */
    public int startVisit(long id, String serviceRecord, String by) {
        return update("UPDATE nursing_home_visit SET status='服务中', visited_at=NOW(), "
                        + "service_record=COALESCE(NULLIF(?, ''), service_record), reviewed_by=? "
                        + "WHERE id=? AND status='已安排'", serviceRecord, by, id);
    }

    /** 中心完成服务并填写小结：服务中 → 已完成（等待家属评价）。 */
    public int completeVisit(long id, String summary, String by) {
        return update("UPDATE nursing_home_visit SET status='已完成', service_summary=?, completed_by=?, "
                        + "completed_at=NOW() WHERE id=? AND status='服务中'", summary, by, id);
    }

    /** 家属评价：已完成 → 已评价。 */
    public int evaluateVisit(long id, long userId, int rating, String evaluate) {
        return update("UPDATE nursing_home_visit SET status='已评价', rating=?, evaluate=?, evaluated_at=NOW() "
                + "WHERE id=? AND user_id=? AND status='已完成'", rating, evaluate, id, userId);
    }

    // ---------------- 政策速查 ----------------

    private static final String POLICY_SELECT =
            "SELECT id, title, category, icon, age_min, age_max, suitable_statuses, summary, benefit, materials, "
          + "channel, notice, sort_no, status, DATE_FORMAT(created_at, '%Y-%m-%d %H:%i:%s') AS created_at "
          + "FROM elderly_policy ";

    public List<Map<String, Object>> listAllPolicies() {
        return queryList(POLICY_SELECT + "ORDER BY sort_no, id", NursingDao::row);
    }

    public List<Map<String, Object>> listEnabledPolicies() {
        return queryList(POLICY_SELECT + "WHERE status='启用' ORDER BY sort_no, id", NursingDao::row);
    }

    public Map<String, Object> findPolicy(long id) {
        return queryOne(POLICY_SELECT + "WHERE id=?", NursingDao::row, id);
    }

    public long insertPolicy(String title, String category, String icon, int ageMin, int ageMax, String statuses,
                             String summary, String benefit, String materials, String channel, String notice,
                             int sortNo, String status) {
        return insert("INSERT INTO elderly_policy(title, category, icon, age_min, age_max, suitable_statuses, summary, "
                        + "benefit, materials, channel, notice, sort_no, status) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)",
                title, category, icon, ageMin, ageMax, statuses, summary, benefit, materials, channel, notice, sortNo, status);
    }

    public int updatePolicy(long id, String title, String category, String icon, int ageMin, int ageMax,
                            String statuses, String summary, String benefit, String materials, String channel,
                            String notice, int sortNo, String status) {
        return update("UPDATE elderly_policy SET title=?, category=?, icon=?, age_min=?, age_max=?, suitable_statuses=?, "
                        + "summary=?, benefit=?, materials=?, channel=?, notice=?, sort_no=?, status=? WHERE id=?",
                title, category, icon, ageMin, ageMax, statuses, summary, benefit, materials, channel, notice, sortNo, status, id);
    }

    public int deletePolicy(long id) {
        return update("DELETE FROM elderly_policy WHERE id=?", id);
    }

    /** 按老人年龄和身体状态筛选可能可享受的政策。 */
    public List<Map<String, Object>> queryPolicies(int age, String condition) {
        List<Map<String, Object>> result = new ArrayList<Map<String, Object>>();
        for (Map<String, Object> p : listEnabledPolicies()) {
            int min = toInt(p.get("age_min"));
            int max = toInt(p.get("age_max"));
            if (max <= 0) {
                max = 120;
            }
            if (age < min || age > max) {
                continue;
            }
            String st = p.get("suitable_statuses") == null ? "不限" : String.valueOf(p.get("suitable_statuses"));
            if (!"不限".equals(st)) {
                boolean hit = false;
                for (String s : st.split(",")) {
                    if (s.trim().equals(condition)) {
                        hit = true;
                        break;
                    }
                }
                if (!hit) {
                    continue;
                }
            }
            result.add(p);
        }
        return result;
    }

    // ---------------- 统计 ----------------

    public Map<String, Object> statusCounts() {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        for (String s : STATUSES) {
            m.put(s, count("SELECT COUNT(*) FROM nursing_home_visit WHERE status=?", s));
        }
        m.put("总预约", count("SELECT COUNT(*) FROM nursing_home_visit"));
        return m;
    }

    public double avgRating() {
        Number n = queryOne("SELECT AVG(rating) FROM nursing_home_visit WHERE rating IS NOT NULL", rs -> {
            Object v = rs.getObject(1);
            return v instanceof Number ? (Number) v : Double.valueOf(0);
        });
        double v = n == null ? 0.0 : n.doubleValue();
        return Math.round(v * 10.0) / 10.0;
    }

    // ---------------- 工具 ----------------

    public static Map<String, Object> row(ResultSet rs) throws SQLException {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        ResultSetMetaData md = rs.getMetaData();
        for (int i = 1; i <= md.getColumnCount(); i++) {
            m.put(md.getColumnLabel(i), rs.getObject(i));
        }
        return m;
    }

    public static int toInt(Object v) {
        if (v instanceof Number) {
            return ((Number) v).intValue();
        }
        try {
            return Integer.parseInt(String.valueOf(v));
        } catch (Exception e) {
            return 0;
        }
    }

    public static long toLong(Object v) {
        if (v instanceof Number) {
            return ((Number) v).longValue();
        }
        try {
            return Long.parseLong(String.valueOf(v));
        } catch (Exception e) {
            return 0L;
        }
    }

    public static double toDouble(Object v) {
        if (v instanceof Number) {
            return ((Number) v).doubleValue();
        }
        try {
            return Double.parseDouble(String.valueOf(v));
        } catch (Exception e) {
            return 0.0;
        }
    }
}
