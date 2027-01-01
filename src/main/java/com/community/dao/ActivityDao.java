package com.community.dao;

import com.community.entity.Activity;
import com.community.entity.ActivitySignup;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

/** 社区活动与报名签到 DAO。 */
public class
































                                                                                                                                                                                                                                                                                                                                                                                                                                ActivityDao extends BaseDao {

    public static final String A_COLS = "id,title,type,content,cover,start_time,end_time,place,quota,signup_count,status,created_at";

    public static Activity mapActivity(ResultSet rs) throws SQLException {
        Activity a = new Activity();
        a.id = getLong(rs, "id");
        a.title = rs.getString("title");
        a.type = rs.getString("type");
        a.content = rs.getString("content");
        a.cover = rs.getString("cover");
        a.startTime = rs.getTimestamp("start_time");
        a.endTime = rs.getTimestamp("end_time");
        a.place = rs.getString("place");
        a.quota = getInt(rs, "quota");
        a.signupCount = getInt(rs, "signup_count");
        a.status = rs.getString("status");
        a.createdAt = rs.getTimestamp("created_at");
        return a;
    }

    public static ActivitySignup mapSignup(ResultSet rs) throws SQLException {
        ActivitySignup s = new ActivitySignup();
        s.id = getLong(rs, "id");
        s.activityId = getLong(rs, "activity_id");
        s.userId = getLong(rs, "user_id");
        s.elderlyId = getLong(rs, "elderly_id");
        s.signTime = rs.getTimestamp("sign_time");
        s.signinStatus = rs.getString("signin_status");
        return s;
    }

    public Activity findById(Long id) {
        return queryOne("SELECT " + A_COLS + " FROM activity WHERE id=?", ActivityDao::mapActivity, id);
    }

    public List<Activity> list(String type, String status, Integer pageNum, Integer pageSize) {
        StringBuilder sql = new StringBuilder("SELECT " + A_COLS + " FROM activity WHERE 1=1");
        java.util.List<Object> args = new java.util.ArrayList<Object>();
        if (type != null && type.trim().length() > 0) { sql.append(" AND type=?"); args.add(type.trim()); }
        if (status != null && status.trim().length() > 0) { sql.append(" AND status=?"); args.add(status.trim()); }
        sql.append(" ORDER BY start_time DESC");
        return queryList(limit(sql.toString(), pageNum, pageSize), ActivityDao::mapActivity, args.toArray());
    }

    public long add(Activity a) {
        return insert("INSERT INTO activity(title,type,content,cover,start_time,end_time,place,quota,signup_count,status) "
                        + "VALUES(?,?,?,?,?,?,?,?,?,?)",
                a.title, a.type, a.content, a.cover, a.startTime, a.endTime, a.place,
                a.quota == null ? 50 : a.quota, a.signupCount == null ? 0 : a.signupCount,
                a.status == null ? "报名中" : a.status);
    }

    public int update(Activity a) {
        return update("UPDATE activity SET title=?,type=?,content=?,cover=?,start_time=?,end_time=?,place=?,"
                        + "quota=?,status=? WHERE id=?",
                a.title, a.type, a.content, a.cover, a.startTime, a.endTime, a.place, a.quota, a.status, a.id);
    }

    public int delete(Long id) {
        return update("DELETE FROM activity WHERE id=?", id);
    }

    /** 名额占用：仅在未达上限时自增。 */
    public int occupy(Long id, int quota) {
        return update("UPDATE activity SET signup_count=signup_count+1 WHERE id=? AND signup_count<?"
                + " AND status='报名中'", id, quota);
    }

    public int release(Long id) {
        return update("UPDATE activity SET signup_count=signup_count-1 WHERE id=? AND signup_count>0", id);
    }

    // -------------------- 报名 --------------------

    public long addSignup(ActivitySignup s) {
        return insert("INSERT INTO activity_signup(activity_id,user_id,elderly_id,sign_time,signin_status) "
                        + "VALUES(?,?,?,?,?)",
                s.activityId, s.userId, s.elderlyId, s.signTime == null ? new java.util.Date() : s.signTime,
                s.signinStatus == null ? "未签到" : s.signinStatus);
    }

    public ActivitySignup findSignup(Long activityId, Long userId) {
        return queryOne("SELECT * FROM activity_signup WHERE activity_id=? AND user_id=?",
                ActivityDao::mapSignup, activityId, userId);
    }

    public List<ActivitySignup> listSignups(Long activityId, Long userId) {
        StringBuilder sql = new StringBuilder("SELECT * FROM activity_signup WHERE 1=1");
        java.util.List<Object> args = new java.util.ArrayList<Object>();
        if (activityId != null) { sql.append(" AND activity_id=?"); args.add(activityId); }
        if (userId != null) { sql.append(" AND user_id=?"); args.add(userId); }
        sql.append(" ORDER BY id DESC");
        return queryList(sql.toString(), ActivityDao::mapSignup, args.toArray());
    }

    public int signin(Long id) {
        return update("UPDATE activity_signup SET signin_status='已签到' WHERE id=?", id);
    }

    public int cancelSignup(Long activityId, Long userId) {
        return update("DELETE FROM activity_signup WHERE activity_id=? AND user_id=?", activityId, userId);
    }

    public long countSigned(Long activityId) {
        return count("SELECT COUNT(1) FROM activity_signup WHERE activity_id=? AND signin_status='已签到'", activityId);
    }
}
