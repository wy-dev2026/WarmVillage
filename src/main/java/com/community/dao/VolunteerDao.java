package com.community.dao;

import java.sql.Date;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 志愿者档案、服务记录与证书 DAO。 */
public class VolunteerDao extends BaseDao {

    private static final String V_COLS = "id,user_id,name,phone,skill,total_hours,status,created_at";
    private static final String R_COLS = "id,volunteer_id,title,service_date,hours,content,status,"
            + "verifier,verify_note,verified_at,created_at";
    private static final String R_COLS_JOIN = "r.id,r.volunteer_id,r.title,r.service_date,r.hours,r.content,"
            + "r.status,r.verifier,r.verify_note,r.verified_at,r.created_at";
    private static final String C_COLS_JOIN = "c.id,c.cert_no,c.volunteer_id,c.title,c.hours,c.issue_date,"
            + "c.file_path,c.created_at";

    /** 按列名通用映射，避免为每个表重复写 RowMapper。 */
    private static Map<String, Object> row(ResultSet rs) throws SQLException {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        ResultSetMetaData md = rs.getMetaData();
        for (int i = 1; i <= md.getColumnCount(); i++) {
            Object v = rs.getObject(i);
            if (v instanceof java.sql.Timestamp) {
                v = new java.util.Date(((java.sql.Timestamp) v).getTime());
            }
            m.put(md.getColumnLabel(i), v);
        }
        return m;
    }

    // ==================== 志愿者档案 ====================

    public Map<String, Object> find(Long id) {
        return queryOne("SELECT " + V_COLS + " FROM volunteer WHERE id=?", VolunteerDao::row, id);
    }

    public Map<String, Object> findByUserId(Long userId) {
        return queryOne("SELECT " + V_COLS + " FROM volunteer WHERE user_id=? ORDER BY id DESC LIMIT 1",
                VolunteerDao::row, userId);
    }

    public Map<String, Object> findByPhone(String phone) {
        return queryOne("SELECT " + V_COLS + " FROM volunteer WHERE phone=? ORDER BY id DESC LIMIT 1",
                VolunteerDao::row, phone);
    }

    public long insert(Long userId, String name, String phone, String skill) {
        return insert("INSERT INTO volunteer(user_id,name,phone,skill,total_hours,status) VALUES(?,?,?,?,0,'在册')",
                userId, name, phone, skill);
    }

    public int updateProfile(long id, String name, String phone, String skill) {
        return update("UPDATE volunteer SET name=?,phone=?,skill=? WHERE id=?", name, phone, skill, id);
    }

    public List<Map<String, Object>> listAll(String keyword, Integer pageNum, Integer pageSize) {
        StringBuilder sql = new StringBuilder("SELECT " + V_COLS + " FROM volunteer WHERE 1=1");
        java.util.List<Object> args = new java.util.ArrayList<Object>();
        if (keyword != null && !keyword.trim().isEmpty()) {
            sql.append(" AND (name LIKE ? OR phone LIKE ? OR skill LIKE ?)");
            String k = "%" + keyword.trim() + "%";
            args.add(k); args.add(k); args.add(k);
        }
        sql.append(" ORDER BY id DESC");
        return queryList(limit(sql.toString(), pageNum, pageSize), VolunteerDao::row, args.toArray());
    }

    public long countAll() {
        return count("SELECT COUNT(1) FROM volunteer");
    }

    // ==================== 服务记录 ====================

    public List<Map<String, Object>> listRecords(Long volunteerId, String status,
                                                 Integer pageNum, Integer pageSize) {
        StringBuilder sql = new StringBuilder("SELECT " + R_COLS_JOIN
                + ",v.name AS volunteer_name FROM volunteer_record r "
                + "LEFT JOIN volunteer v ON v.id=r.volunteer_id WHERE 1=1");
        java.util.List<Object> args = new java.util.ArrayList<Object>();
        if (volunteerId != null) {
            sql.append(" AND r.volunteer_id=?");
            args.add(volunteerId);
        }
        if (status != null && !status.trim().isEmpty()) {
            sql.append(" AND r.status=?");
            args.add(status.trim());
        }
        sql.append(" ORDER BY r.id DESC");
        return queryList(limit(sql.toString(), pageNum, pageSize), VolunteerDao::row, args.toArray());
    }

    public Map<String, Object> findRecord(Long id) {
        return queryOne("SELECT " + R_COLS + " FROM volunteer_record WHERE id=?", VolunteerDao::row, id);
    }

    public long addRecord(long volunteerId, String title, Date serviceDate, double hours, String content) {
        return insert("INSERT INTO volunteer_record(volunteer_id,title,service_date,hours,content,status) "
                        + "VALUES(?,?,?,?,?,'待认证')",
                volunteerId, title, serviceDate, hours, content);
    }

    /** 认证/驳回：仅待认证记录可处理，返回受影响行数用于幂等判断。 */
    public int reviewRecord(long recordId, String status, String verifier, String note) {
        return update("UPDATE volunteer_record SET status=?,verifier=?,verify_note=?,verified_at=? "
                        + "WHERE id=? AND status='待认证'",
                status, verifier, note, new java.util.Date(), recordId);
    }

    /** 重新累计该志愿者已认证时长，返回最新累计值。 */
    public double recalcHours(long volunteerId) {
        List<Double> list = queryList(
                "SELECT COALESCE(SUM(hours),0) h FROM volunteer_record WHERE volunteer_id=? AND status='已认证'",
                rs -> rs.getDouble("h"), volunteerId);
        double hours = list.isEmpty() ? 0 : list.get(0);
        update("UPDATE volunteer SET total_hours=? WHERE id=?", hours, volunteerId);
        return hours;
    }

    // ==================== 证书 ====================

    public List<Map<String, Object>> listCertificates(Long volunteerId) {
        StringBuilder sql = new StringBuilder("SELECT " + C_COLS_JOIN
                + ",v.name AS volunteer_name FROM certificate c "
                + "LEFT JOIN volunteer v ON v.id=c.volunteer_id WHERE 1=1");
        java.util.List<Object> args = new java.util.ArrayList<Object>();
        if (volunteerId != null) {
            sql.append(" AND c.volunteer_id=?");
            args.add(volunteerId);
        }
        sql.append(" ORDER BY c.id DESC");
        return queryList(sql.toString(), VolunteerDao::row, args.toArray());
    }

    public long insertCertificate(String certNo, long volunteerId, String title, double hours,
                                  Date issueDate, String filePath) {
        return insert("INSERT INTO certificate(cert_no,volunteer_id,title,hours,issue_date,file_path) "
                        + "VALUES(?,?,?,?,?,?)",
                certNo, volunteerId, title, hours, issueDate, filePath);
    }
}
