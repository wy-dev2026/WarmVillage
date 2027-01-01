package com.community.dao;

import com.community.entity.Elderly;
import com.community.entity.FamilyContact;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 老人档案与家属联系人 DAO。 */
public class ElderlyDao extends BaseDao {

    public static final String COLS = "id,name,gender,birth_date,phone,address,grid_id,health_tags,living_status,source,status,created_at";

    public static Elderly map(ResultSet rs) throws SQLException {
        Elderly e = new Elderly();
        e.id = getLong(rs, "id");
        e.name = rs.getString("name");
        e.gender = rs.getString("gender");
        e.birthDate = rs.getDate("birth_date");
        e.phone = rs.getString("phone");
        e.address = rs.getString("address");
        e.gridId = getLong(rs, "grid_id");
        e.healthTags = rs.getString("health_tags");
        e.livingStatus = rs.getString("living_status");
        e.source = rs.getString("source");
        e.status = getInt(rs, "status");
        e.createdAt = rs.getTimestamp("created_at");
        return e;
    }

    public static FamilyContact mapContact(ResultSet rs) throws SQLException {
        FamilyContact c = new FamilyContact();
        c.id = getLong(rs, "id");
        c.elderlyId = getLong(rs, "elderly_id");
        c.userId = getLong(rs, "user_id");
        c.name = rs.getString("name");
        c.relation = rs.getString("relation");
        c.phone = rs.getString("phone");
        c.priority = getInt(rs, "priority");
        c.isPrimary = getInt(rs, "is_primary");
        c.createdAt = rs.getTimestamp("created_at");
        return c;
    }

    // -------------------- 老人档案 --------------------

    public Elderly findById(Long id) {
        return queryOne("SELECT " + COLS + " FROM elderly WHERE id=?", ElderlyDao::map, id);
    }

    public Elderly findByPhone(String phone) {
        return queryOne("SELECT " + COLS + " FROM elderly WHERE phone=? LIMIT 1", ElderlyDao::map, phone);
    }

    public List<Elderly> list(String keyword, Long gridId, Integer pageNum, Integer pageSize) {
        StringBuilder sql = new StringBuilder("SELECT " + COLS + " FROM elderly WHERE 1=1");
        java.util.List<Object> args = new java.util.ArrayList<Object>();
        if (keyword != null && keyword.trim().length() > 0) {
            sql.append(" AND (name LIKE ? OR phone LIKE ? OR address LIKE ?)");
            String k = "%" + keyword.trim() + "%";
            args.add(k); args.add(k); args.add(k);
        }
        if (gridId != null) {
            sql.append(" AND grid_id=?");
            args.add(gridId);
        }
        sql.append(" ORDER BY id ASC");
        return queryList(limit(sql.toString(), pageNum, pageSize), ElderlyDao::map, args.toArray());
    }

    /** 批量取老人姓名，避免统计接口对每条记录单独查询（N+1）。 */
    public Map<Long, String> nameMap(Collection<Long> ids) {
        Map<Long, String> map = new HashMap<Long, String>();
        if (ids == null || ids.isEmpty()) {
            return map;
        }
        StringBuilder sql = new StringBuilder("SELECT id,name FROM elderly WHERE id IN (");
        int i = 0;
        for (Long ignored : ids) {
            if (i++ > 0) {
                sql.append(",");
            }
            sql.append("?");
        }
        sql.append(")");
        List<Object[]> rows = queryList(sql.toString(),
                rs -> new Object[] { getLong(rs, "id"), rs.getString("name") }, ids.toArray());
        for (Object[] r : rows) {
            map.put((Long) r[0], (String) r[1]);
        }
        return map;
    }

    public List<Elderly> listAllActive() {
        return queryList("SELECT " + COLS + " FROM elderly WHERE status=1 ORDER BY id", ElderlyDao::map);
    }

    public long insert(Elderly e) {
        return insert("INSERT INTO elderly(name,gender,birth_date,phone,address,grid_id,health_tags,living_status,source,status) "
                        + "VALUES(?,?,?,?,?,?,?,?,?,?)",
                e.name, e.gender, e.birthDate, e.phone, e.address, e.gridId, e.healthTags,
                e.livingStatus, e.source, e.status == null ? 1 : e.status);
    }

    public int[] batchInsert(List<Elderly> list) {
        if (list == null || list.isEmpty()) {
            return new int[0];
        }
        java.sql.Connection conn = null;
        java.sql.PreparedStatement ps = null;
        try {
            conn = com.community.util.DbUtil.getConnection();
            ps = conn.prepareStatement("INSERT INTO elderly(name,gender,birth_date,phone,address,grid_id,health_tags,"
                    + "living_status,source,status) VALUES(?,?,?,?,?,?,?,?,?,?)");
            for (Elderly e : list) {
                com.community.util.DbUtil.fill(ps, e.name, e.gender, e.birthDate, e.phone, e.address, e.gridId,
                        e.healthTags, e.livingStatus, e.source == null ? "批量导入" : e.source, 1);
                ps.addBatch();
            }
            return ps.executeBatch();
        } catch (java.sql.SQLException ex) {
            throw new RuntimeException(ex);
        } finally {
            com.community.util.DbUtil.close(conn, ps, null);
        }
    }

    public int update(Elderly e) {
        return update("UPDATE elderly SET name=?,gender=?,birth_date=?,phone=?,address=?,grid_id=?,"
                        + "health_tags=?,living_status=?,source=?,status=? WHERE id=?",
                e.name, e.gender, e.birthDate, e.phone, e.address, e.gridId, e.healthTags,
                e.livingStatus, e.source, e.status, e.id);
    }

    public int delete(Long id) {
        return update("DELETE FROM elderly WHERE id=?", id);
    }

    public long countAll() {
        return count("SELECT COUNT(1) FROM elderly");
    }

    // -------------------- 家属联系人 --------------------

    public List<FamilyContact> contacts(Long elderlyId) {
        return queryList("SELECT * FROM family_contact WHERE elderly_id=? ORDER BY priority ASC,id ASC",
                ElderlyDao::mapContact, elderlyId);
    }

    public FamilyContact findContact(Long id) {
        return queryOne("SELECT * FROM family_contact WHERE id=?", ElderlyDao::mapContact, id);
    }

    public FamilyContact findContactByUser(Long elderlyId, Long userId) {
        return queryOne("SELECT * FROM family_contact WHERE elderly_id=? AND user_id=? ORDER BY id ASC LIMIT 1",
                ElderlyDao::mapContact, elderlyId, userId);
    }

    public FamilyContact findContactByPhone(Long elderlyId, String phone) {
        return queryOne("SELECT * FROM family_contact WHERE elderly_id=? AND phone=? ORDER BY id ASC LIMIT 1",
                ElderlyDao::mapContact, elderlyId, phone);
    }

    public List<FamilyContact> contactsByUser(Long userId) {
        return queryList("SELECT * FROM family_contact WHERE user_id=? ORDER BY priority ASC,id ASC",
                ElderlyDao::mapContact, userId);
    }

    public long addContact(FamilyContact c) {
        return insert("INSERT INTO family_contact(elderly_id,user_id,name,relation,phone,priority,is_primary) "
                        + "VALUES(?,?,?,?,?,?,?)",
                c.elderlyId, c.userId, c.name, c.relation, c.phone,
                c.priority == null ? 1 : c.priority, c.isPrimary == null ? 0 : c.isPrimary);
    }

    public int updateContact(FamilyContact c) {
        return update("UPDATE family_contact SET name=?,relation=?,phone=?,priority=?,is_primary=? WHERE id=?",
                c.name, c.relation, c.phone, c.priority, c.isPrimary, c.id);
    }

    public int deleteContact(Long id) {
        return update("DELETE FROM family_contact WHERE id=?", id);
    }
}
