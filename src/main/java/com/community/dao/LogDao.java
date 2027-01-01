package com.community.dao;

import com.community.entity.AiQuestionLog;
import com.community.entity.AuditLog;
import com.community.entity.SmsLog;
import com.community.entity.TtsLog;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

/** 日志类 DAO：审计、短信（模拟）、语音播报、智能客服问答。 */
public class LogDao extends BaseDao {

    public static AuditLog mapAudit(ResultSet rs) throws SQLException {
        AuditLog a = new AuditLog();
        a.id = getLong(rs, "id");
        a.userId = getLong(rs, "user_id");
        a.action = rs.getString("action");
        a.detail = rs.getString("detail");
        a.ip = rs.getString("ip");
        a.createdAt = rs.getTimestamp("created_at");
        return a;
    }

    public static SmsLog mapSms(ResultSet rs) throws SQLException {
        SmsLog s = new SmsLog();
        s.id = getLong(rs, "id");
        s.phone = rs.getString("phone");
        s.scene = rs.getString("scene");
        s.content = rs.getString("content");
        s.status = rs.getString("status");
        s.createdAt = rs.getTimestamp("created_at");
        return s;
    }

    public static TtsLog mapTts(ResultSet rs) throws SQLException {
        TtsLog t = new TtsLog();
        t.id = getLong(rs, "id");
        t.elderlyId = getLong(rs, "elderly_id");
        t.text = rs.getString("text");
        t.channel = rs.getString("channel");
        t.status = rs.getString("status");
        t.createdAt = rs.getTimestamp("created_at");
        return t;
    }

    public static AiQuestionLog mapAi(ResultSet rs) throws SQLException {
        AiQuestionLog a = new AiQuestionLog();
        a.id = getLong(rs, "id");
        a.userId = getLong(rs, "user_id");
        a.question = rs.getString("question");
        a.answer = rs.getString("answer");
        a.hitType = rs.getString("hit_type");
        a.createdAt = rs.getTimestamp("created_at");
        return a;
    }

    // ---------------- 写入 ----------------

    public void audit(Long userId, String action, String detail, String ip) {
        update("INSERT INTO audit_log(user_id,action,detail,ip) VALUES(?,?,?,?)", userId, action, detail, ip);
    }

    /** 便捷重载（IP 缺省）。 */
    public void audit(Long userId, String action, String detail) {
        audit(userId, action, detail, "-");
    }

    public long sms(String phone, String scene, String content) {
        return insert("INSERT INTO sms_log(phone,scene,content,status) VALUES(?,?,?,?)",
                phone, scene, content, "已发送（模拟）");
    }

    public long tts(Long elderlyId, String text, String channel) {
        return insert("INSERT INTO tts_log(elderly_id,text,channel,status) VALUES(?,?,?,?)",
                elderlyId, text, channel == null ? "MockTTS" : channel, "已播报（模拟）");
    }

    public long aiQuestion(Long userId, String question, String answer, String hitType) {
        return insert("INSERT INTO ai_question_log(user_id,question,answer,hit_type) VALUES(?,?,?,?)",
                userId, question, answer, hitType);
    }

    // ---------------- 查询 ----------------

    public List<AuditLog> listAudit(int limit) {
        return queryList("SELECT * FROM audit_log ORDER BY id DESC LIMIT " + Math.min(limit, 200), LogDao::mapAudit);
    }

    public List<SmsLog> listSms(int limit) {
        return queryList("SELECT * FROM sms_log ORDER BY id DESC LIMIT " + Math.min(limit, 200), LogDao::mapSms);
    }

    public List<TtsLog> listTts(int limit) {
        return queryList("SELECT * FROM tts_log ORDER BY id DESC LIMIT " + Math.min(limit, 200), LogDao::mapTts);
    }

    public List<AiQuestionLog> listAiQuestions(int limit) {
        return queryList("SELECT * FROM ai_question_log ORDER BY id DESC LIMIT " + Math.min(limit, 200), LogDao::mapAi);
    }

    public long countSms() { return count("SELECT COUNT(1) FROM sms_log"); }
    public long countTts() { return count("SELECT COUNT(1) FROM tts_log"); }
    public long countAi() { return count("SELECT COUNT(1) FROM ai_question_log"); }
}
