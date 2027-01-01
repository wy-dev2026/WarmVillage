package com.community.dao;

import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 邻里互助（居民点单 · 社区派单 · 能人接单）：
 * 求助单流转、社区能人库、15 分钟接单超时、回访统计数据。
 */
public class NeighborDao extends BaseDao {

    /** 便民求助类型 / 能人技能（两者使用同一套字典，便于按技能接单与派单）。 */
    public static final List<String> CATEGORIES = Arrays.asList("维修", "陪诊", "理发", "代买", "陪伴", "物品借用", "其他");

    /** 公共报修：居民随手拍上报，管理员受理后派给网格员，网格员处理完回传照片。 */
    public static final String PUBLIC_REPAIR = "公共报修";

    /** 居民端可提交的全部求助类型 = 便民求助 + 公共报修。 */
    public static final List<String> REQUEST_CATEGORIES = buildRequestCategories();

    private static List<String> buildRequestCategories() {
        List<String> list = new ArrayList<String>(CATEGORIES);
        list.add(PUBLIC_REPAIR);
        return Collections.unmodifiableList(list);
    }

    /** 审核通过后 15 分钟无人接单，转管理员兜底派单。 */
    public static final int TIMEOUT_MINUTES = 15;

    private static final String SELECT =
            "SELECT r.id, r.request_no, r.user_id, r.elderly_id, r.requester_name, r.contact_phone, "
          + "r.proxy_type, r.proxy_by, r.category, r.title, r.content, r.address, r.preferred_time, "
          + "r.before_photo, r.after_photo, r.grid_id, r.grid_name, r.grid_phone, r.handle_note, "
          + "DATE_FORMAT(r.handled_at, '%Y-%m-%d %H:%i:%s') AS handled_at, "
          + "r.status, r.reject_reason, r.expert_id, r.expert_name, r.expert_phone, r.dispatch_type, "
          + "DATE_FORMAT(r.approved_at, '%Y-%m-%d %H:%i:%s') AS approved_at, "
          + "DATE_FORMAT(r.accepted_at, '%Y-%m-%d %H:%i:%s') AS accepted_at, "
          + "r.service_record, r.service_summary, "
          + "DATE_FORMAT(r.completed_at, '%Y-%m-%d %H:%i:%s') AS completed_at, "
          + "r.rating, r.evaluate, "
          + "DATE_FORMAT(r.confirmed_at, '%Y-%m-%d %H:%i:%s') AS confirmed_at, "
          + "r.revisit_result, r.revisit_note, r.revisited_by, "
          + "DATE_FORMAT(r.revisited_at, '%Y-%m-%d %H:%i:%s') AS revisited_at, "
          + "DATE_FORMAT(r.created_at, '%Y-%m-%d %H:%i:%s') AS created_at, "
          + "TIMESTAMPDIFF(SECOND, NOW(), DATE_ADD(r.approved_at, INTERVAL " + TIMEOUT_MINUTES + " MINUTE)) AS remain_seconds "
          + "FROM neighbor_request r ";

    private static final String EXPERT_SELECT =
            "SELECT e.id, e.user_id, e.name, e.phone, e.skills, e.intro, e.service_area, e.status, "
          + "u.username AS account, "
          + "DATE_FORMAT(e.created_at, '%Y-%m-%d %H:%i:%s') AS created_at "
          + "FROM community_expert e LEFT JOIN user u ON u.id = e.user_id ";

    // ---------------- 居民端 ----------------

    public List<Map<String, Object>> listByUser(long userId, Long elderlyId) {
        if (elderlyId != null && elderlyId > 0) {
            return decorate(queryList(SELECT + "WHERE (r.user_id=? OR r.elderly_id=?) ORDER BY r.id DESC LIMIT 100",
                    NeighborDao::row, userId, elderlyId));
        }
        return decorate(queryList(SELECT + "WHERE r.user_id=? ORDER BY r.id DESC LIMIT 100",
                NeighborDao::row, userId));
    }

    public Map<String, Object> find(long id) {
        Map<String, Object> m = queryOne(SELECT + "WHERE r.id=?", NeighborDao::row, id);
        return m == null ? null : decorateOne(m);
    }

    public long insert(long userId, Long elderlyId, String requesterName, String contactPhone, String proxyType,
                       String proxyBy, String requestNo, String category, String title, String content,
                       String address, String preferredTime, String beforePhoto) {
        return insert("INSERT INTO neighbor_request(request_no, user_id, elderly_id, requester_name, contact_phone, "
                        + "proxy_type, proxy_by, category, title, content, address, preferred_time, before_photo, status) "
                        + "VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,'待审核')",
                requestNo, userId, elderlyId, requesterName, contactPhone, proxyType, proxyBy, category, title,
                content, address, preferredTime, beforePhoto);
    }

    /** 居民确认并评价：待确认 → 已完成（关闭求助）。 */
    public int confirm(long id, long userId, Long elderlyId, int rating, String evaluate) {
        if (elderlyId != null && elderlyId > 0) {
            return update("UPDATE neighbor_request SET status='已完成', rating=?, evaluate=?, confirmed_at=NOW() "
                            + "WHERE id=? AND status='待确认' AND (user_id=? OR elderly_id=?)",
                    rating, evaluate, id, userId, elderlyId);
        }
        return update("UPDATE neighbor_request SET status='已完成', rating=?, evaluate=?, confirmed_at=NOW() "
                        + "WHERE id=? AND status='待确认' AND user_id=?",
                rating, evaluate, id, userId);
    }

    public Map<String, Object> myCounts(long userId, Long elderlyId) {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        boolean withElder = elderlyId != null && elderlyId > 0;
        String owner = withElder ? "(user_id=? OR elderly_id=?)" : "user_id=?";
        Object[] args = withElder ? new Object[]{userId, elderlyId} : new Object[]{userId};
        m.put("total", count("SELECT COUNT(*) FROM neighbor_request WHERE " + owner, args));
        m.put("doing", count("SELECT COUNT(*) FROM neighbor_request WHERE status IN ('待审核','待接单','服务中','待确认') AND "
                + owner, args));
        m.put("done", count("SELECT COUNT(*) FROM neighbor_request WHERE status='已完成' AND " + owner, args));
        m.put("rejected", count("SELECT COUNT(*) FROM neighbor_request WHERE status='已驳回' AND " + owner, args));
        return m;
    }

    // ---------------- 管理员审核 / 派单 / 回访 ----------------

    public List<Map<String, Object>> listAll(String status) {
        if (status != null && !status.isEmpty()) {
            return decorate(queryList(SELECT + "WHERE r.status=? ORDER BY r.id DESC LIMIT 200",
                    NeighborDao::row, status));
        }
        return decorate(queryList(SELECT + "ORDER BY r.id DESC LIMIT 200", NeighborDao::row));
    }

    /** 审核通过：待审核 → 待接单，记录 approved_at 用于 15 分钟超时。 */
    public int approve(long id) {
        return update("UPDATE neighbor_request SET status='待接单', approved_at=NOW() "
                + "WHERE id=? AND status='待审核'", id);
    }

    /** 审核驳回：待审核 → 已驳回，必须写明原因。 */
    public int reject(long id, String reason) {
        return update("UPDATE neighbor_request SET status='已驳回', reject_reason=? "
                + "WHERE id=? AND status='待审核'", reason, id);
    }

    /** 社区能人接单：待接单 → 服务中。 */
    public int accept(long id, long expertId, String expertName, String expertPhone) {
        return update("UPDATE neighbor_request SET status='服务中', expert_id=?, expert_name=?, expert_phone=?, "
                        + "dispatch_type='能人接单', accepted_at=NOW() WHERE id=? AND status='待接单'",
                expertId, expertName, expertPhone, id);
    }

    /** 管理员兜底派单：待接单（超时）→ 服务中。 */
    public int adminDispatch(long id, long expertId, String expertName, String expertPhone) {
        return update("UPDATE neighbor_request SET status='服务中', expert_id=?, expert_name=?, expert_phone=?, "
                        + "dispatch_type='管理员兜底派单', accepted_at=NOW() WHERE id=? AND status='待接单'",
                expertId, expertName, expertPhone, id);
    }

    /** 能人上门服务后上传记录与小结：服务中 → 待确认。 */
    public int submitService(long id, long expertId, String record, String summary) {
        return update("UPDATE neighbor_request SET status='待确认', service_record=?, service_summary=?, "
                        + "completed_at=NOW() WHERE id=? AND expert_id=? AND status='服务中'",
                record, summary, id, expertId);
    }

    // ---------------- 随手拍公共报修（管理员派网格员 → 网格员处理回传照片） ----------------

    /** 在岗网格员账号列表，供管理员受理公共报修时选择。 */
    public List<Map<String, Object>> listGrids() {
        return queryList("SELECT id, COALESCE(NULLIF(real_name,''), username) AS name, phone, username, grid_name "
                + "FROM user WHERE role='GRID' AND status=1 ORDER BY id", NeighborDao::row);
    }

    public Map<String, Object> findGrid(long id) {
        return queryOne("SELECT id, COALESCE(NULLIF(real_name,''), username) AS name, phone, username, grid_name "
                + "FROM user WHERE id=? AND role='GRID' AND status=1", NeighborDao::row, id);
    }

    /** 管理员受理公共报修并派给网格员：待审核 → 服务中。 */
    public int dispatchGrid(long id, long gridId, String gridName, String gridPhone) {
        return update("UPDATE neighbor_request SET status='服务中', grid_id=?, grid_name=?, grid_phone=?, "
                        + "dispatch_type='管理员派网格员', approved_at=NOW(), accepted_at=NOW() "
                        + "WHERE id=? AND status='待审核' AND category=?",
                gridId, gridName, gridPhone, id, PUBLIC_REPAIR);
    }

    /** 网格员处理完成回传处理说明与照片：服务中 → 待确认。 */
    public int gridHandle(long id, long gridId, String afterPhoto, String note) {
        return update("UPDATE neighbor_request SET status='待确认', after_photo=?, handle_note=?, "
                        + "service_record=?, service_summary='网格员已回传处理照片', handled_at=NOW(), completed_at=NOW() "
                        + "WHERE id=? AND grid_id=? AND status='服务中' AND category=?",
                afterPhoto, note, note, id, gridId, PUBLIC_REPAIR);
    }

    /** 管理员回访：仅已完成的求助。 */
    public int revisit(long id, String result, String note, String by) {
        return update("UPDATE neighbor_request SET revisit_result=?, revisit_note=?, revisited_by=?, revisited_at=NOW() "
                + "WHERE id=? AND status='已完成'", result, note, by, id);
    }

    // ---------------- 社区能人 ----------------

    public List<Map<String, Object>> listPoolForSkills(List<String> skills) {
        if (skills == null || skills.isEmpty()) {
            return new ArrayList<Map<String, Object>>();
        }
        StringBuilder in = new StringBuilder();
        for (int i = 0; i < skills.size(); i++) {
            if (i > 0) {
                in.append(',');
            }
            in.append('?');
        }
        List<Object> args = new ArrayList<Object>(skills);
        String sql = SELECT + "WHERE r.status='待接单' AND r.category IN (" + in + ") "
                + "ORDER BY r.approved_at ASC, r.id ASC LIMIT 100";
        return decorate(queryList(sql, NeighborDao::row, args.toArray()));
    }

    public List<Map<String, Object>> listByExpert(long expertId) {
        return decorate(queryList(SELECT + "WHERE r.expert_id=? AND r.status IN ('服务中','待确认','已完成') "
                + "ORDER BY FIELD(r.status,'服务中','待确认','已完成'), r.id DESC LIMIT 100", NeighborDao::row, expertId));
    }

    public List<Map<String, Object>> listExperts() {
        return queryList("SELECT e.id, e.user_id, e.name, e.phone, e.skills, e.intro, e.service_area, e.status, "
                        + "u.username AS account, "
                        + "COALESCE(x.assigned, 0) AS assigned, COALESCE(x.finished, 0) AS finished, "
                        + "ROUND(x.avg_rating, 1) AS avg_rating "
                        + "FROM community_expert e LEFT JOIN user u ON u.id = e.user_id "
                        + "LEFT JOIN (SELECT expert_id, COUNT(*) AS assigned, "
                        + "SUM(CASE WHEN status IN ('待确认','已完成') THEN 1 ELSE 0 END) AS finished, "
                        + "AVG(rating) AS avg_rating FROM neighbor_request WHERE expert_id IS NOT NULL GROUP BY expert_id) x "
                        + "ON x.expert_id = e.id ORDER BY e.id", NeighborDao::row);
    }

    public List<Map<String, Object>> listActiveExperts() {
        return queryList(EXPERT_SELECT + "WHERE e.status='在岗' ORDER BY e.id", NeighborDao::row);
    }

    public Map<String, Object> findExpert(long id) {
        return queryOne(EXPERT_SELECT + "WHERE e.id=?", NeighborDao::row, id);
    }

    public Map<String, Object> findExpertByUser(long userId) {
        return queryOne(EXPERT_SELECT + "WHERE e.user_id=?", NeighborDao::row, userId);
    }

    public long insertExpert(long userId, String name, String phone, String skills, String intro, String area, String status) {
        return insert("INSERT INTO community_expert(user_id, name, phone, skills, intro, service_area, status) "
                        + "VALUES(?,?,?,?,?,?,?)", userId, name, phone, skills, intro, area, status);
    }

    public int updateExpert(long id, String name, String phone, String skills, String intro, String area, String status) {
        return update("UPDATE community_expert SET name=?, phone=?, skills=?, intro=?, service_area=?, status=? WHERE id=?",
                name, phone, skills, intro, area, status, id);
    }

    public int updateExpertStatus(long id, String status) {
        return update("UPDATE community_expert SET status=? WHERE id=?", status, id);
    }

    public long countExpertByPhone(String phone, long excludeId) {
        if (phone == null || phone.isEmpty()) {
            return 0;
        }
        return count("SELECT COUNT(*) FROM community_expert WHERE phone=? AND id<>?", phone, excludeId);
    }

    public int syncExpertUser(long expertId, String name, String phone, int userStatus) {
        return update("UPDATE user u JOIN community_expert e ON e.user_id = u.id "
                + "SET u.real_name=?, u.phone=?, u.status=? WHERE e.id=?", name, phone, userStatus, expertId);
    }

    public int setExpertUserStatus(long userId, int status) {
        return update("UPDATE user SET status=? WHERE id=?", status, userId);
    }

    // ---------------- 统计 ----------------

    public Map<String, Object> statusCounts() {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        for (String s : new String[]{"待审核", "待接单", "服务中", "待确认", "已完成", "已驳回"}) {
            m.put(s, count("SELECT COUNT(*) FROM neighbor_request WHERE status=?", s));
        }
        m.put("超时未接", count("SELECT COUNT(*) FROM neighbor_request WHERE status='待接单' AND approved_at IS NOT NULL "
                + "AND approved_at <= DATE_SUB(NOW(), INTERVAL " + TIMEOUT_MINUTES + " MINUTE)"));
        m.put("总数", count("SELECT COUNT(*) FROM neighbor_request"));
        return m;
    }

    public Map<String, Object> summaryStats() {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("total", count("SELECT COUNT(*) FROM neighbor_request"));
        m.put("done", count("SELECT COUNT(*) FROM neighbor_request WHERE status='已完成'"));
        m.put("rejected", count("SELECT COUNT(*) FROM neighbor_request WHERE status='已驳回'"));
        m.put("fallback", count("SELECT COUNT(*) FROM neighbor_request WHERE dispatch_type='管理员兜底派单'"));
        m.put("revisited", count("SELECT COUNT(*) FROM neighbor_request WHERE revisit_result IS NOT NULL"));
        m.put("avgRating", round2(queryDouble("SELECT AVG(rating) FROM neighbor_request WHERE rating IS NOT NULL")));
        m.put("avgAcceptSeconds", Math.round(queryDouble("SELECT AVG(TIMESTAMPDIFF(SECOND, approved_at, accepted_at)) "
                + "FROM neighbor_request WHERE approved_at IS NOT NULL AND accepted_at IS NOT NULL")));
        m.put("avgServiceSeconds", Math.round(queryDouble("SELECT AVG(TIMESTAMPDIFF(SECOND, accepted_at, completed_at)) "
                + "FROM neighbor_request WHERE accepted_at IS NOT NULL AND completed_at IS NOT NULL")));
        m.put("categoryStats", queryList("SELECT category, COUNT(*) AS total, "
                + "SUM(CASE WHEN status='已完成' THEN 1 ELSE 0 END) AS done "
                + "FROM neighbor_request GROUP BY category ORDER BY total DESC, category", NeighborDao::row));
        m.put("expertStats", listExperts());
        return m;
    }

    private double queryDouble(String sql) {
        Number n = queryOne(sql, rs -> {
            Object v = rs.getObject(1);
            return v instanceof Number ? (Number) v : Double.valueOf(0);
        });
        return n == null ? 0.0 : n.doubleValue();
    }

    private static double round2(double v) {
        return Math.round(v * 10.0) / 10.0;
    }

    // ---------------- 工具 ----------------

    private static List<Map<String, Object>> decorate(List<Map<String, Object>> list) {
        for (Map<String, Object> m : list) {
            decorateOne(m);
        }
        return list;
    }

    private static Map<String, Object> decorateOne(Map<String, Object> m) {
        boolean waiting = "待接单".equals(String.valueOf(m.get("status")));
        long remain = 0;
        Object rs = m.get("remain_seconds");
        if (rs instanceof Number) {
            remain = ((Number) rs).longValue();
        }
        boolean overdue = waiting && rs != null && remain <= 0;
        m.put("overdue", overdue);
        m.put("is_public_repair", PUBLIC_REPAIR.equals(String.valueOf(m.get("category"))));
        return m;
    }

    public static Map<String, Object> row(ResultSet rs) throws SQLException {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        ResultSetMetaData md = rs.getMetaData();
        for (int i = 1; i <= md.getColumnCount(); i++) {
            m.put(md.getColumnLabel(i), rs.getObject(i));
        }
        return m;
    }
}
