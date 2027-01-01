package com.community.dao;

import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 邻里互助留言板数据访问。 */
public class CommunityDao extends BaseDao {

    private static final String BASE_COLS =
            "p.id, p.category, p.content, p.contact, p.community, p.status, p.user_id, "
          + "DATE_FORMAT(p.created_at, '%Y-%m-%d %H:%i:%s') AS created_at, u.real_name ";

    private static final String BASE_FROM =
            " FROM community_post p LEFT JOIN user u ON u.id = p.user_id ";

    /** 最新留言（按时间倒序，最多 100 条）。 */
    public List<Map<String, Object>> list(int limit) {
        int n = Math.max(1, Math.min(limit, 100));
        String sql = "SELECT " + BASE_COLS + BASE_FROM + "ORDER BY p.id DESC LIMIT " + n;
        return queryList(sql, new RowMapper<Map<String, Object>>() {
            public Map<String, Object> map(ResultSet rs) throws SQLException {
                return row(rs);
            }
        });
    }

    public long insertPost(long userId, String category, String content, String contact, String community) {
        return insert("INSERT INTO community_post(user_id, category, content, contact, community) "
                        + "VALUES(?,?,?,?,?)",
                userId, category, content, contact, community);
    }

    public long countToday() {
        return count("SELECT COUNT(*) FROM community_post WHERE DATE(created_at) = CURDATE()");
    }

    public long countAll() {
        return count("SELECT COUNT(*) FROM community_post");
    }

    public long countMine(long userId) {
        return count("SELECT COUNT(*) FROM community_post WHERE user_id = ?", userId);
    }

    /** 整行转 Map，便于直接拼 JSON。 */
    private static Map<String, Object> row(ResultSet rs) throws SQLException {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        ResultSetMetaData md = rs.getMetaData();
        for (int i = 1; i <= md.getColumnCount(); i++) {
            m.put(md.getColumnLabel(i), rs.getObject(i));
        }
        return m;
    }
}
