package com.community.dao;

import com.community.entity.FallEvent;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

/** 跌倒检测事件 DAO。 */
public class FallEventDao extends BaseDao {

    public static final String COLS = "id,elderly_id,motion_fall,vision_posture,vision_mock,torso_angle,hip_ratio,"
            + "verify_result,status,photo_url,ticket_id,event_id,handled,handle_result,created_at";

    public static FallEvent map(ResultSet rs) throws SQLException {
        FallEvent f = new FallEvent();
        f.id = getLong(rs, "id");
        f.elderlyId = getLong(rs, "elderly_id");
        f.motionFall = getInt(rs, "motion_fall");
        f.visionPosture = rs.getString("vision_posture");
        f.visionMock = getInt(rs, "vision_mock");
        f.torsoAngle = getDouble(rs, "torso_angle");
        f.hipRatio = getDouble(rs, "hip_ratio");
        f.verifyResult = rs.getString("verify_result");
        f.status = rs.getString("status");
        f.photoUrl = rs.getString("photo_url");
        f.ticketId = getLong(rs, "ticket_id");
        f.eventId = getLong(rs, "event_id");
        f.handled = getInt(rs, "handled");
        f.handleResult = rs.getString("handle_result");
        f.createdAt = rs.getTimestamp("created_at");
        return f;
    }

    public long add(FallEvent f) {
        return insert("INSERT INTO fall_event(elderly_id,motion_fall,vision_posture,vision_mock,torso_angle,hip_ratio,"
                        + "verify_result,status,photo_url,ticket_id,event_id,handled) VALUES(?,?,?,?,?,?,?,?,?,?,?,?)",
                f.elderlyId, f.motionFall, f.visionPosture, f.visionMock, f.torsoAngle, f.hipRatio,
                f.verifyResult, f.status, f.photoUrl, f.ticketId, f.eventId, f.handled == null ? 0 : f.handled);
    }

    public FallEvent findById(Long id) {
        return queryOne("SELECT " + COLS + " FROM fall_event WHERE id=?", FallEventDao::map, id);
    }

    /**
     * 查询跌倒事件。
     *
     * @param elderlyIds    老人范围（空表示不限）
     * @param sinceId       只取 id 大于该值的事件（轮询用）
     * @param onlyUnhandled true 表示只看未处理
     */
    public List<FallEvent> list(List<Long> elderlyIds, Long sinceId, boolean onlyUnhandled, int limit) {
        int lim = limit < 1 ? 50 : Math.min(limit, 200);
        return list(elderlyIds, sinceId, onlyUnhandled, null, null, 1, lim);
    }

    public List<FallEvent> list(List<Long> elderlyIds, Long sinceId, boolean onlyUnhandled,
                                String status, Integer days, Integer pageNum, Integer pageSize) {
        List<Object> args = new ArrayList<Object>();
        String where = buildWhere(elderlyIds, sinceId, onlyUnhandled, status, days, args);
        return queryList(limit("SELECT " + COLS + " FROM fall_event" + where + " ORDER BY id DESC",
                pageNum, pageSize), FallEventDao::map, args.toArray());
    }

    public long count(List<Long> elderlyIds, Long sinceId, boolean onlyUnhandled, String status, Integer days) {
        List<Object> args = new ArrayList<Object>();
        String where = buildWhere(elderlyIds, sinceId, onlyUnhandled, status, days, args);
        return count("SELECT COUNT(1) FROM fall_event" + where, args.toArray());
    }

    private static String buildWhere(List<Long> elderlyIds, Long sinceId, boolean onlyUnhandled,
                                     String status, Integer days, List<Object> args) {
        StringBuilder sql = new StringBuilder(" WHERE 1=1");
        if (elderlyIds != null && !elderlyIds.isEmpty()) {
            sql.append(" AND elderly_id IN (");
            for (int i = 0; i < elderlyIds.size(); i++) {
                sql.append(i == 0 ? "?" : ",?");
                args.add(elderlyIds.get(i));
            }
            sql.append(")");
        }
        if (sinceId != null && sinceId > 0) {
            sql.append(" AND id>?");
            args.add(sinceId);
        }
        if (onlyUnhandled) {
            sql.append(" AND handled=0");
        }
        if (status != null && status.trim().length() > 0) {
            sql.append(" AND status=?");
            args.add(status.trim());
        }
        if (days != null && days > 0) {
            sql.append(" AND created_at>=?");
            args.add(new Timestamp(System.currentTimeMillis() - days * 24L * 60L * 60L * 1000L));
        }
        return sql.toString();
    }

    public int markHandled(Long id, Long handlerId, String result) {
        return update("UPDATE fall_event SET handled=1,handle_result=? WHERE id=?",
                "操作人" + (handlerId == null ? "" : " " + handlerId) + "：" + result, id);
    }

    /** 急救工单闭环/撤销后，把由它触发的跌倒记录一并标记已处理。 */
    public int markHandledByTicket(Long ticketId, String result) {
        return update("UPDATE fall_event SET handled=1,handle_result=? WHERE ticket_id=? AND handled=0",
                "系统：" + result, ticketId);
    }
}
