package com.community.dao;

import com.community.entity.User;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

/** 用户与权限 DAO。 */
public class UserDao extends BaseDao {

    public static final String COLS = "id,username,password,real_name,phone,role,grid_name,status,created_at";

    public static User map(ResultSet rs) throws SQLException {
        User u = new User();
        u.id = getLong(rs, "id");
        u.username = rs.getString("username");
        u.password = rs.getString("password");
        u.realName = rs.getString("real_name");
        u.phone = rs.getString("phone");
        u.role = rs.getString("role");
        u.gridName = rs.getString("grid_name");
        u.status = getInt(rs, "status");
        u.createdAt = rs.getTimestamp("created_at");
        return u;
    }

    public User findByUsername(String username) {
        return queryOne("SELECT " + COLS + " FROM user WHERE username=?", UserDao::map, username);
    }

    public User findById(Long id) {
        return queryOne("SELECT " + COLS + " FROM user WHERE id=?", UserDao::map, id);
    }

    public User findByPhone(String phone, String role) {
        if (phone == null || phone.trim().isEmpty()) {
            return null;
        }
        if (role == null || role.trim().isEmpty()) {
            return queryOne("SELECT " + COLS + " FROM user WHERE phone=? ORDER BY id ASC LIMIT 1",
                    UserDao::map, phone.trim());
        }
        return queryOne("SELECT " + COLS + " FROM user WHERE phone=? AND role=? ORDER BY id ASC LIMIT 1",
                UserDao::map, phone.trim(), role.trim());
    }

    public List<User> list(String keyword, String role, int pageNum, int pageSize) {
        StringBuilder sql = new StringBuilder("SELECT " + COLS + " FROM user WHERE 1=1");
        java.util.List<Object> args = new java.util.ArrayList<Object>();
        if (keyword != null && keyword.trim().length() > 0) {
            sql.append(" AND (username LIKE ? OR real_name LIKE ? OR phone LIKE ?)");
            String k = "%" + keyword.trim() + "%";
            args.add(k); args.add(k); args.add(k);
        }
        if (role != null && role.trim().length() > 0) {
            sql.append(" AND role=?");
            args.add(role.trim());
        }
        sql.append(" ORDER BY id ASC");
        return queryList(limit(sql.toString(), pageNum, pageSize), UserDao::map, args.toArray());
    }

    public long insert(User u) {
        return insert("INSERT INTO user(username,password,real_name,phone,role,grid_name,status) VALUES(?,?,?,?,?,?,?)",
                u.username, u.password, u.realName, u.phone, u.role, u.gridName,
                u.status == null ? 1 : u.status);
    }

    public int update(User u) {
        return update("UPDATE user SET real_name=?,phone=?,role=?,grid_name=?,status=? WHERE id=?",
                u.realName, u.phone, u.role, u.gridName, u.status, u.id);
    }

    public int updatePassword(Long id, String hash) {
        return update("UPDATE user SET password=? WHERE id=?", hash, id);
    }

    public boolean existsUsername(String username) {
        return count("SELECT COUNT(1) FROM user WHERE username=?", username) > 0;
    }

    /** 网格员列表（用于派单）。 */
    public List<User> listGridWorkers() {
        return queryList("SELECT " + COLS + " FROM user WHERE role='GRID' AND status=1 ORDER BY id", UserDao::map);
    }

    public long countAll() {
        return count("SELECT COUNT(1) FROM user");
    }
}
