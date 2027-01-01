package com.community.dao;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

/** 便民电话簿 DAO。 */
public class ConvenienceDao extends BaseDao {

    private static final String COLS =
            "id,name,category,phone,org,service_area,remark,sort_no,status";

    public List<Map<String, Object>> list(boolean onlyEnabled) {
        String sql = "SELECT " + COLS + " FROM convenience_contact ";
        if (onlyEnabled) {
            sql += "WHERE status='启用' ";
        }
        sql += "ORDER BY sort_no, id";
        return queryList(sql, ConvenienceDao::row);
    }

    public Map<String, Object> findById(long id) {
        return queryOne("SELECT " + COLS + " FROM convenience_contact WHERE id=?", ConvenienceDao::row, id);
    }

    public long add(String name, String category, String phone, String org,
                    String serviceArea, String remark, int sortNo, String status) {
        return insert("INSERT INTO convenience_contact(name,category,phone,org,service_area,remark,sort_no,status) "
                        + "VALUES(?,?,?,?,?,?,?,?)",
                name, category, phone, org, serviceArea, remark, sortNo, status);
    }

    public int update(long id, String name, String category, String phone, String org,
                      String serviceArea, String remark, int sortNo, String status) {
        return update("UPDATE convenience_contact SET name=?,category=?,phone=?,org=?,service_area=?,remark=?,sort_no=?,status=? WHERE id=?",
                name, category, phone, org, serviceArea, remark, sortNo, status, id);
    }

    public int delete(long id) {
        return update("DELETE FROM convenience_contact WHERE id=?", id);
    }

    public static Map<String, Object> row(ResultSet rs) throws SQLException {
        Map<String, Object> m = new java.util.LinkedHashMap<String, Object>();
        java.sql.ResultSetMetaData md = rs.getMetaData();
        for (int i = 1; i <= md.getColumnCount(); i++) {
            m.put(md.getColumnLabel(i), rs.getObject(i));
        }
        return m;
    }
}
