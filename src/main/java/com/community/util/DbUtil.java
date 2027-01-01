package com.community.util;

import com.alibaba.druid.pool.DruidDataSourceFactory;

import javax.sql.DataSource;
import java.io.InputStream;
import java.sql.*;
import java.util.Properties;

/**
 * 数据库连接工具：基于 Druid 连接池。
 * 配置读取顺序：JVM 参数(-Ddb.url 等) > classpath:druid.properties。
 */
public final class DbUtil {

    private static volatile DataSource dataSource;

    /** 当前线程绑定的事务连接；非空时所有 DAO 调用复用该连接并加入同一事务。 */
    private static final ThreadLocal<Connection> TX_CONNECTION = new ThreadLocal<Connection>();

    private DbUtil() {
    }

    public static synchronized DataSource getDataSource() {
        if (dataSource == null) {
            try {
                Properties p = new Properties();
                InputStream in = DbUtil.class.getClassLoader().getResourceAsStream("druid.properties");
                if (in != null) {
                    p.load(in);
                    in.close();
                }
                // JVM 参数覆盖，便于部署时切换数据库
                override(p, "url", "db.url");
                override(p, "username", "db.username");
                override(p, "password", "db.password");
                override(p, "driverClassName", "db.driver");
                dataSource = DruidDataSourceFactory.createDataSource(p);
            } catch (Exception e) {
                throw new RuntimeException("初始化数据源失败：" + e.getMessage(), e);
            }
        }
        return dataSource;
    }

    private static void override(Properties p, String key, String sysKey) {
        String v = System.getProperty(sysKey);
        if (v != null && v.trim().length() > 0) {
            p.setProperty(key, v.trim());
        }
    }

    public static Connection getConnection() throws SQLException {
        Connection bound = TX_CONNECTION.get();
        if (bound != null) {
            return bound;
        }
        return getDataSource().getConnection();
    }

    /** 当前线程是否处于事务中（供需要区分行为的调用方判断）。 */
    public static boolean inTx() {
        return TX_CONNECTION.get() != null;
    }

    public static void close(Connection conn, Statement st, ResultSet rs) {
        try { if (rs != null) rs.close(); } catch (SQLException ignored) {}
        try { if (st != null) st.close(); } catch (SQLException ignored) {}
        // 事务连接由 inTransaction 统一归还，DAO 的 close 不得提前关闭它
        if (conn != null && conn != TX_CONNECTION.get()) {
            try { conn.close(); } catch (SQLException ignored) {}
        }
    }

    /** 开启事务 */
    public static void begin(Connection conn) throws SQLException {
        if (conn != null) conn.setAutoCommit(false);
    }

    public static void commit(Connection conn) throws SQLException {
        if (conn != null) {
            conn.commit();
            conn.setAutoCommit(true);
        }
    }

    public static void rollback(Connection conn) {
        if (conn != null) {
            try {
                conn.rollback();
                conn.setAutoCommit(true);
            } catch (SQLException ignored) {
                // 回滚失败仅记录，不掩盖原始异常
                System.err.println("[DbUtil] 事务回滚失败：" + ignored.getMessage());
            }
        }
    }

    /**
     * 事务模板：在单条连接上执行一段逻辑，成功提交、异常回滚，始终归还连接。
     * 调用方通过返回的 Connection 执行多个 DAO 操作（需使用 BaseDao 的 connection 重载）。
     */
    public interface TxAction<T> {
        T run(Connection conn) throws Exception;
    }

    public static <T> T inTransaction(TxAction<T> action) {
        // 已在外层事务中：直接加入，由外层统一提交/回滚
        Connection existing = TX_CONNECTION.get();
        if (existing != null) {
            try {
                return action.run(existing);
            } catch (Exception e) {
                if (e instanceof RuntimeException) {
                    throw (RuntimeException) e;
                }
                throw new RuntimeException("事务执行失败：" + e.getMessage(), e);
            }
        }
        Connection conn = null;
        try {
            conn = getDataSource().getConnection();
            TX_CONNECTION.set(conn);
            conn.setAutoCommit(false);
            T result = action.run(conn);
            TX_CONNECTION.remove();
            conn.commit();
            return result;
        } catch (Exception e) {
            TX_CONNECTION.remove();
            if (conn != null) {
                try { conn.rollback(); } catch (SQLException ignored) {}
            }
            if (e instanceof RuntimeException) {
                throw (RuntimeException) e;
            }
            throw new RuntimeException("事务执行失败：" + e.getMessage(), e);
        } finally {
            TX_CONNECTION.remove();
            if (conn != null) {
                try { conn.setAutoCommit(true); } catch (SQLException ignored) {}
                try { conn.close(); } catch (SQLException ignored) {}
            }
        }
    }

    /** 查询单个标量（COUNT / SUM 等） */
    public static long scalar(String sql, Object... args) {
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = getConnection();
            ps = conn.prepareStatement(sql);
            fill(ps, args);
            rs = ps.executeQuery();
            if (rs.next()) {
                return rs.getLong(1);
            }
            return 0L;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        } finally {
            close(conn, ps, rs);
        }
    }

    public static void fill(PreparedStatement ps, Object... args) throws SQLException {
        if (args == null) {
            return;
        }
        for (int i = 0; i < args.length; i++) {
            ps.setObject(i + 1, args[i]);
        }
    }
}
