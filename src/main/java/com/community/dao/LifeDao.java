package com.community.dao;

import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 社区直办工单 DAO：工单主表、各类型明细、流程日志与统计查询。 */
public class LifeDao extends BaseDao {

    /** 通用行映射：列名 -> 值（时间字段在 SQL 中已格式化为字符串）。 */
    public static Map<String, Object> row(ResultSet rs) throws SQLException {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        ResultSetMetaData md = rs.getMetaData();
        for (int i = 1; i <= md.getColumnCount(); i++) {
            m.put(md.getColumnLabel(i), rs.getObject(i));
        }
        return m;
    }

    private static final String BASE_COLS =
            "r.id, r.type, r.title, r.content, r.address, r.point, r.status, r.status_group,"
            + " r.priority, r.source, r.reporter_id, r.elderly_id,"
            + " DATE_FORMAT(r.created_at,'%Y-%m-%d %H:%i:%s') AS created_at,"
            + " DATE_FORMAT(r.closed_at,'%Y-%m-%d %H:%i:%s') AS closed_at,"
            + " u.real_name AS reporter_name, e.name AS elderly_name";

    private static final String BASE_FROM =
            " FROM life_request r"
            + " LEFT JOIN user u ON u.id = r.reporter_id"
            + " LEFT JOIN elderly e ON e.id = r.elderly_id";

    /** 工单列表：reporterId 为空表示不限提交人。 */
    public List<Map<String, Object>> listRequests(Long reporterId, String type, boolean onlyOpen) {
        StringBuilder sql = new StringBuilder("SELECT " + BASE_COLS + BASE_FROM + " WHERE 1=1");
        List<Object> args = new ArrayList<Object>();
        if (reporterId != null) {
            sql.append(" AND r.reporter_id=?");
            args.add(reporterId);
        }
        if (type != null && type.length() > 0) {
            sql.append(" AND r.type=?");
            args.add(type);
        }
        if (onlyOpen) {
            sql.append(" AND r.status_group<>'DONE'");
        }
        sql.append(" ORDER BY r.id DESC LIMIT 100");
        return queryList(sql.toString(), LifeDao::row, args.toArray());
    }

    /** 未闭环工单（用于 SLA 超时计算与构成统计）。 */
    public List<Map<String, Object>> listOpen() {
        return queryList("SELECT " + BASE_COLS + BASE_FROM + " WHERE r.status_group<>'DONE' ORDER BY r.id DESC",
                LifeDao::row);
    }

    public Map<String, Object> findRequest(long id) {
        return queryOne("SELECT " + BASE_COLS + BASE_FROM + " WHERE r.id=?", LifeDao::row, id);
    }

    public long insertRequest(String type, String title, String content, Long reporterId, Long elderlyId,
                              String address, String point, String status, String group, String priority,
                              String source) {
        return insert("INSERT INTO life_request(type,title,content,reporter_id,elderly_id,address,point,"
                        + "status,status_group,priority,source) VALUES(?,?,?,?,?,?,?,?,?,?,?)",
                type, title, content, reporterId, elderlyId, address, point, status, group, priority, source);
    }

    public int updateStatus(long id, String status, String group, boolean close) {
        return update("UPDATE life_request SET status=?, status_group=?, closed_at="
                + (close ? "NOW()" : "NULL") + " WHERE id=?", status, group, id);
    }

    // ---------------- 明细 ----------------

    public void addMeal(long rid, String date, String mealType, int portions, String taboo, String address) {
        update("INSERT INTO life_detail_meal(request_id,meal_date,meal_type,portions,taboo,address)"
                + " VALUES(?,?,?,?,?,?)", rid, date, mealType, portions, taboo, address);
    }

    public void addRepair(long rid, String category, String expectTime) {
        update("INSERT INTO life_detail_repair(request_id,category,expect_time) VALUES(?,?,?)",
                rid, category, expectTime);
    }

    public void addHazard(long rid, String category, String level, int hours) {
        update("INSERT INTO life_detail_hazard(request_id,category,level_,deadline)"
                + " VALUES(?,?,?,DATE_ADD(NOW(), INTERVAL ? HOUR))", rid, category, level, hours);
    }

    public Map<String, Object> findDetail(String table, long rid) {
        return queryOne("SELECT * FROM " + table + " WHERE request_id=? ORDER BY id DESC LIMIT 1",
                LifeDao::row, rid);
    }

    public void addAi(long rid, String suggestion, double confidence, String humanFix) {
        update("INSERT INTO life_ai(request_id,task,model_version,confidence,suggestion,human_fix)"
                + " VALUES(?,'CLASSIFY','rule-v1',?,?,?)", rid, confidence, suggestion, humanFix);
    }

    public void addLog(long rid, String from, String to, String operator, String note) {
        update("INSERT INTO life_log(request_id,from_status,to_status,operator,note) VALUES(?,?,?,?,?)",
                rid, from, to, operator, note);
    }

    public List<Map<String, Object>> listLogs(long rid) {
        return queryList("SELECT id,from_status,to_status,operator,note,"
                + "DATE_FORMAT(created_at,'%Y-%m-%d %H:%i:%s') AS created_at"
                + " FROM life_log WHERE request_id=? ORDER BY id", LifeDao::row, rid);
    }

    // ---------------- 统计 ----------------

    public long countToday() {
        return count("SELECT COUNT(*) FROM life_request WHERE created_at>=CURDATE()");
    }

    public long countOpen() {
        return count("SELECT COUNT(*) FROM life_request WHERE status_group<>'DONE'");
    }

    public long countCareToday() {
        return count("SELECT COUNT(*) FROM life_request WHERE type='CARE' AND created_at>=CURDATE()");
    }

    public long countCareAnsweredToday() {
        return count("SELECT COUNT(DISTINCT c.request_id) FROM life_care_call c"
                + " JOIN life_request r ON r.id=c.request_id"
                + " WHERE c.answer='NORMAL' AND r.created_at>=CURDATE()");
    }

    public long countElderly() {
        return count("SELECT COUNT(*) FROM elderly WHERE status=1");
    }

    /** 未闭环工单按类型分组（构成图）。 */
    public List<Map<String, Object>> countOpenByType() {
        return queryList("SELECT type, COUNT(*) AS c FROM life_request WHERE status_group<>'DONE'"
                + " GROUP BY type ORDER BY COUNT(*) DESC", LifeDao::row);
    }

    /** 重复点位：同一公共点位的隐患 >=2 次。 */
    public List<Map<String, Object>> repeatPoints() {
        return queryList("SELECT point, COUNT(*) AS c FROM life_request WHERE type='HAZARD'"
                + " AND point IS NOT NULL AND point<>'' GROUP BY point HAVING COUNT(*)>=2"
                + " ORDER BY COUNT(*) DESC", LifeDao::row);
    }

    /** 老人最近 3 次平安守护状态（用于重点关注名单）。 */
    public List<Map<String, Object>> lastCareStatuses(Long elderlyId) {
        return queryList("SELECT status FROM life_request WHERE type='CARE' AND elderly_id=?"
                + " ORDER BY id DESC LIMIT 3", LifeDao::row, elderlyId);
    }

    public List<Map<String, Object>> elderlyWithCare() {
        return queryList("SELECT DISTINCT r.elderly_id, e.name FROM life_request r"
                + " JOIN elderly e ON e.id=r.elderly_id WHERE r.type='CARE'", LifeDao::row);
    }

    /** 住址下拉：reporterPhone 非空时只取该用户绑定老人的住址。 */
    public List<String> distinctAddresses(String reporterPhone) {
        List<Object> args = new ArrayList<Object>();
        StringBuilder sql = new StringBuilder("SELECT DISTINCT address FROM elderly"
                + " WHERE status=1 AND address IS NOT NULL AND address<>''");
        if (reporterPhone != null && reporterPhone.length() > 0) {
            sql.append(" AND phone=?");
            args.add(reporterPhone);
        }
        sql.append(" ORDER BY id LIMIT 60");
        return queryList(sql.toString(), new RowMapper<String>() {
            public String map(ResultSet rs) throws SQLException {
                return rs.getString(1);
            }
        }, args.toArray());
    }

    /** 取该用户手机号绑定的第一位老人 id。 */
    public Long firstElderlyIdByPhone(String phone) {
        if (phone == null || phone.length() == 0) {
            return null;
        }
        Map<String, Object> m = queryOne("SELECT id FROM elderly WHERE status=1 AND phone=? ORDER BY id LIMIT 1",
                LifeDao::row, phone);
        if (m == null || m.get("id") == null) {
            return null;
        }
        return ((Number) m.get("id")).longValue();
    }
}
