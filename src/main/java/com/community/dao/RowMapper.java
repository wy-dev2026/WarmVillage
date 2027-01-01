package com.community.dao;

import java.sql.ResultSet;
import java.sql.SQLException;

/** 行映射器：把 ResultSet 的一行转换为对象。 */
@FunctionalInterface
public interface RowMapper<T> {
    T map(ResultSet rs) throws SQLException;
}
