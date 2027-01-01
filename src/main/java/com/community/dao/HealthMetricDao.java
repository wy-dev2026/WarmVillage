package com.community.dao;

import com.community.entity.HealthMetric;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/** 健康指标档案 DAO。 */
public class HealthMetricDao extends BaseDao {

    public static final String COLS = "id,elderly_id,metric_type,systolic,diastolic,pulse,glucose,measure_time,"
            + "abnormal,abnormal_desc,recorder_id,recorder_name,recorder_role,remark,created_at";

    public static HealthMetric map(ResultSet rs) throws SQLException {
        HealthMetric m = new HealthMetric();
        m.id = getLong(rs, "id");
        m.elderlyId = getLong(rs, "elderly_id");
        m.metricType = rs.getString("metric_type");
        m.systolic = getInt(rs, "systolic");
        m.diastolic = getInt(rs, "diastolic");
        m.pulse = getInt(rs, "pulse");
        m.glucose = getDouble(rs, "glucose");
        m.measureTime = rs.getTimestamp("measure_time");
        m.abnormal = getInt(rs, "abnormal");
        m.abnormalDesc = rs.getString("abnormal_desc");
        m.recorderId = getLong(rs, "recorder_id");
        m.recorderName = rs.getString("recorder_name");
        m.recorderRole = rs.getString("recorder_role");
        m.remark = rs.getString("remark");
        m.createdAt = rs.getTimestamp("created_at");
        return m;
    }

    public long insert(HealthMetric m) {
        return insert("INSERT INTO health_metric(elderly_id,metric_type,systolic,diastolic,pulse,glucose,"
                        + "measure_time,abnormal,abnormal_desc,recorder_id,recorder_name,recorder_role,remark) "
                        + "VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)",
                m.elderlyId, m.metricType, m.systolic, m.diastolic, m.pulse, m.glucose, m.measureTime,
                m.abnormal == null ? 0 : m.abnormal, m.abnormalDesc, m.recorderId,
                m.recorderName, m.recorderRole, m.remark);
    }

    public HealthMetric findById(Long id) {
        return queryOne("SELECT " + COLS + " FROM health_metric WHERE id=?", HealthMetricDao::map, id);
    }

    /** 按时间区间查询（倒序，最新在前）。 */
    public List<HealthMetric> listByRange(Long elderlyId, String metricType, Date from, Date to, int limit) {
        StringBuilder sql = new StringBuilder("SELECT " + COLS + " FROM health_metric WHERE elderly_id=?");
        List<Object> args = new ArrayList<Object>();
        args.add(elderlyId);
        if (metricType != null && metricType.length() > 0) {
            sql.append(" AND metric_type=?");
            args.add(metricType);
        }
        if (from != null) {
            sql.append(" AND measure_time>=?");
            args.add(from);
        }
        if (to != null) {
            sql.append(" AND measure_time<=?");
            args.add(to);
        }
        sql.append(" ORDER BY measure_time DESC, id DESC LIMIT ").append(limit <= 0 ? 200 : limit);
        return queryList(sql.toString(), HealthMetricDao::map, args.toArray());
    }

    /** 最近一条记录（用于录入后快速回显）。 */
    public HealthMetric latest(Long elderlyId, String metricType) {
        List<HealthMetric> list = listByRange(elderlyId, metricType, null, null, 1);
        return list.isEmpty() ? null : list.get(0);
    }

    public int delete(Long id) {
        return update("DELETE FROM health_metric WHERE id=?", id);
    }
}
