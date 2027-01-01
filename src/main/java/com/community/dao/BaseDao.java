package com.community.dao;

import com.community.util.DbUtil;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

/**
 * DAO 基类：封装增删改查与分页。
 * 各模块 DAO 只需编写 SQL 与 {@link RowMapper} 即可。
 */
public class BaseDao {

    /** 执行 UPDATE/DELETE/INSERT（非自增主键场景），返回受影响行数。 */
    public int update(String sql, Object... args) {
        Connection conn = null;
        try {
            conn = DbUtil.getConnection();
            return update(conn, sql, args);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        } finally {
            DbUtil.close(conn, null, null);
        }
    }

    /** 在指定连接上执行 UPDATE/DELETE/INSERT（事务内复用连接）。 */
    public int update(Connection conn, String sql, Object... args) throws SQLException {
        PreparedStatement ps = conn.prepareStatement(sql);
        try {
            DbUtil.fill(ps, args);
            return ps.executeUpdate();
        } finally {
            ps.close();
        }
    }

    /** 执行 INSERT 并返回自增主键。 */
    public long insert(String sql, Object... args) {
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DbUtil.getConnection();
            ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            DbUtil.fill(ps, args);
            ps.executeUpdate();
            rs = ps.getGeneratedKeys();
            if (rs.next()) {
                return rs.getLong(1);
            }
            return 0L;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        } finally {
            DbUtil.close(conn, ps, rs);
        }
    }

    /** 查询单条记录。 */
    public <T> T queryOne(String sql, RowMapper<T> mapper, Object... args) {
        List<T> list = queryList(sql, mapper, args);
        return list.isEmpty() ? null : list.get(0);
    }

    /** 在指定连接上执行 INSERT 并返回自增主键（事务内复用连接）。 */
    public long insert(Connection conn, String sql, Object... args) throws SQLException {
        PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
        ResultSet rs = null;
        try {
            DbUtil.fill(ps, args);
            ps.executeUpdate();
            rs = ps.getGeneratedKeys();
            return rs.next() ? rs.getLong(1) : 0L;
        } finally {
            if (rs != null) rs.close();
            ps.close();
        }
    }

    /**
     * 给查询 SQL 追加安全的 LIMIT 子句；pageNum/pageSize 为空时不限制。
     * 供各 DAO 的 list(..., pageNum, pageSize) 使用，避免参数被忽略导致全表返回。
     */
    protected static String limit(String sql, Integer pageNum, Integer pageSize) {
        if (pageNum == null || pageSize == null) {
            return sql;
        }
        int pn = Math.max(1, pageNum);
        int ps = Math.min(200, Math.max(1, pageSize));
        return sql + " LIMIT " + ((pn - 1) * ps) + "," + ps;
    }

    /** 查询列表。 */
    public <T> List<T> queryList(String sql, RowMapper<T> mapper, Object... args) {
        Connection conn = null;
        try {
            conn = DbUtil.getConnection();
            return queryList(conn, sql, mapper, args);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        } finally {
            DbUtil.close(conn, null, null);
        }
    }

    /** 在指定连接上查询列表（事务内复用连接）。 */
    public <T> List<T> queryList(Connection conn, String sql, RowMapper<T> mapper, Object... args) throws SQLException {
        PreparedStatement ps = conn.prepareStatement(sql);
        ResultSet rs = null;
        try {
            DbUtil.fill(ps, args);
            rs = ps.executeQuery();
            List<T> list = new ArrayList<T>();
            while (rs.next()) {
                list.add(mapper.map(rs));
            }
            return list;
        } finally {
            if (rs != null) rs.close();
            ps.close();
        }
    }

    /** 统计行数。 */
    public long count(String sql, Object... args) {
        return DbUtil.scalar(sql, args);
    }

    /**
     * 通用分页查询：自动拼接 LIMIT。
     *
     * @param baseSql 不含 LIMIT 的 SQL
     * @param counter 计数 SQL
     */
    public <T> PageResultHolder<T> page(String baseSql, String counter, RowMapper<T> mapper,
                                       int pageNum, int pageSize, Object... args) {
        long total = count(counter, args);
        int pn = pageNum < 1 ? 1 : pageNum;
        int ps = pageSize < 1 ? 10 : (pageSize > 200 ? 200 : pageSize);
        String sql = baseSql + " LIMIT " + ((pn - 1) * ps) + "," + ps;
        List<T> list = queryList(sql, mapper, args);
        return new PageResultHolder<T>(total, list, pn, ps);
    }

    /** 分页结果持有类。 */
    public static class PageResultHolder<T> {
        public long total;
        public List<T> list;
        public int pageNum;
        public int pageSize;

        public PageResultHolder(long total, List<T> list, int pageNum, int pageSize) {
            this.total = total;
            this.list = list;
            this.pageNum = pageNum;
            this.pageSize = pageSize;
        }
    }

    // ---------------- 常用类型安全读取方法（供 RowMapper 使用） ----------------

    public static Long getLong(ResultSet rs, String col) throws SQLException {
        long v = rs.getLong(col);
        return rs.wasNull() ? null : v;
    }

    public static Integer getInt(ResultSet rs, String col) throws SQLException {
        int v = rs.getInt(col);
        return rs.wasNull() ? null : v;
    }

    public static Double getDouble(ResultSet rs, String col) throws SQLException {
        double v = rs.getDouble(col);
        return rs.wasNull() ? null : v;
    }
}
