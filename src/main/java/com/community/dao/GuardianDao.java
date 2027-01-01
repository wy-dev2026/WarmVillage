package com.community.dao;

import com.community.entity.CallRecord;
import com.community.entity.EmergencyTicket;
import com.community.entity.ResponseEvent;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** AI 平安守护核心 DAO：外呼记录、响应事件（升级链路）、急救工单。 */
public class GuardianDao extends BaseDao {

    public static final String C_COLS = "id,elderly_id,call_no,start_time,end_time,attempt,answer_type,asr_text,"
            + "dtmf_key,judged_status,response_level,recording_url,created_at";

    public static final String E_COLS = "id,chain_id,parent_event_id,call_record_id,elderly_id,level,path,"
            + "trigger_condition,target_type,target_id,status,notify_time,deadline,handler_id,handle_result,"
            + "closed_at,version,created_at";

    public static CallRecord mapCall(ResultSet rs) throws SQLException {
        CallRecord c = new CallRecord();
        c.id = getLong(rs, "id");
        c.elderlyId = getLong(rs, "elderly_id");
        c.callNo = rs.getString("call_no");
        c.startTime = rs.getTimestamp("start_time");
        c.endTime = rs.getTimestamp("end_time");
        c.attempt = getInt(rs, "attempt");
        c.answerType = rs.getString("answer_type");
        c.asrText = rs.getString("asr_text");
        c.dtmfKey = rs.getString("dtmf_key");
        c.judgedStatus = rs.getString("judged_status");
        c.responseLevel = getInt(rs, "response_level");
        c.recordingUrl = rs.getString("recording_url");
        c.createdAt = rs.getTimestamp("created_at");
        return c;
    }

    public static ResponseEvent mapEvent(ResultSet rs) throws SQLException {
        ResponseEvent e = new ResponseEvent();
        e.id = getLong(rs, "id");
        e.chainId = rs.getString("chain_id");
        e.parentEventId = getLong(rs, "parent_event_id");
        e.callRecordId = getLong(rs, "call_record_id");
        e.elderlyId = getLong(rs, "elderly_id");
        e.level = getInt(rs, "level");
        e.path = rs.getString("path");
        e.triggerCondition = rs.getString("trigger_condition");
        e.targetType = rs.getString("target_type");
        e.targetId = getLong(rs, "target_id");
        e.status = rs.getString("status");
        e.notifyTime = rs.getTimestamp("notify_time");
        e.deadline = rs.getTimestamp("deadline");
        e.handlerId = getLong(rs, "handler_id");
        e.handleResult = rs.getString("handle_result");
        e.closedAt = rs.getTimestamp("closed_at");
        e.version = getInt(rs, "version");
        e.createdAt = rs.getTimestamp("created_at");
        return e;
    }

    public static EmergencyTicket mapTicket(ResultSet rs) throws SQLException {
        EmergencyTicket t = new EmergencyTicket();
        t.id = getLong(rs, "id");
        t.elderlyId = getLong(rs, "elderly_id");
        t.callRecordId = getLong(rs, "call_record_id");
        t.triggerDesc = rs.getString("trigger_desc");
        t.notifyFamilyTime = rs.getTimestamp("notify_family_time");
        t.notifyGridTime = rs.getTimestamp("notify_grid_time");
        t.decision = rs.getString("decision");
        if (t.decision == null) {
            // 兼容旧数据：老版本把决策写在 family_decision
            t.decision = rs.getString("family_decision");
        }
        t.decisionBy = rs.getString("decision_by");
        t.decisionTime = rs.getTimestamp("decision_time");
        t.decisionMethod = rs.getString("decision_method");
        t.status = rs.getString("status");
        t.closedAt = rs.getTimestamp("closed_at");
        t.createdAt = rs.getTimestamp("created_at");
        t.deadline = rs.getTimestamp("deadline");
        t.escalateLevel = getInt(rs, "escalate_level");
        t.escalateNote = rs.getString("escalate_note");
        t.familyVerify = rs.getString("family_verify");
        t.familyVerifyTime = rs.getTimestamp("family_verify_time");
        t.gridVerify = rs.getString("grid_verify");
        t.gridVerifyTime = rs.getTimestamp("grid_verify_time");
        t.revoked = getInt(rs, "revoked");
        t.revokeReason = rs.getString("revoke_reason");
        t.revokeBy = rs.getString("revoke_by");
        t.revokeTime = rs.getTimestamp("revoke_time");
        t.revokeRequestBy = rs.getString("revoke_request_by");
        t.revokeRequestReason = rs.getString("revoke_request_reason");
        t.revokeRequestTime = rs.getTimestamp("revoke_request_time");
        return t;
    }

    // ==================== 外呼记录 ====================

    public long addCall(CallRecord c) {
        return insert("INSERT INTO call_record(elderly_id,call_no,start_time,end_time,attempt,answer_type,asr_text,"
                        + "dtmf_key,judged_status,response_level,recording_url) VALUES(?,?,?,?,?,?,?,?,?,?,?)",
                c.elderlyId, c.callNo, c.startTime, c.endTime, c.attempt == null ? 1 : c.attempt,
                c.answerType, c.asrText, c.dtmfKey,
                c.judgedStatus == null ? "待判定" : c.judgedStatus, c.responseLevel, c.recordingUrl);
    }

    public CallRecord findCall(Long id) {
        return queryOne("SELECT " + C_COLS + " FROM call_record WHERE id=?", GuardianDao::mapCall, id);
    }

    public CallRecord findCallByNo(String callNo) {
        return queryOne("SELECT " + C_COLS + " FROM call_record WHERE call_no=?", GuardianDao::mapCall, callNo);
    }

    public List<CallRecord> listCalls(Long elderlyId, String judgedStatus, Integer pageNum, Integer pageSize) {
        return listCalls(elderlyId, judgedStatus, null, pageNum, pageSize);
    }

    public List<CallRecord> listCalls(Long elderlyId, String judgedStatus, Integer days,
                                     Integer pageNum, Integer pageSize) {
        List<Object> args = new ArrayList<Object>();
        String where = callWhere(elderlyId, judgedStatus, days, args);
        return queryList(limit("SELECT " + C_COLS + " FROM call_record" + where + " ORDER BY id DESC",
                pageNum, pageSize), GuardianDao::mapCall, args.toArray());
    }

    public long countCalls(Long elderlyId, String judgedStatus, Integer days) {
        List<Object> args = new ArrayList<Object>();
        String where = callWhere(elderlyId, judgedStatus, days, args);
        return count("SELECT COUNT(1) FROM call_record" + where, args.toArray());
    }

    private static String callWhere(Long elderlyId, String judgedStatus, Integer days, List<Object> args) {
        StringBuilder sql = new StringBuilder(" WHERE 1=1");
        if (elderlyId != null) { sql.append(" AND elderly_id=?"); args.add(elderlyId); }
        if (judgedStatus != null && judgedStatus.trim().length() > 0) {
            sql.append(" AND judged_status=?"); args.add(judgedStatus.trim());
        }
        appendDays(sql, args, days);
        return sql.toString();
    }

    /** 相对当前时间的最近 N 天过滤（用于列表时间范围筛选）。 */
    private static void appendDays(StringBuilder sql, List<Object> args, Integer days) {
        if (days != null && days > 0) {
            sql.append(" AND created_at>=?");
            args.add(new Timestamp(System.currentTimeMillis() - days * 24L * 60L * 60L * 1000L));
        }
    }

    /** 回写外呼结果（ASR/按键/未接）。 */
    public int updateCallResult(Long id, String answerType, String asrText, String dtmfKey, Date endTime) {
        return update("UPDATE call_record SET answer_type=?,asr_text=?,dtmf_key=?,end_time=? WHERE id=?",
                answerType, asrText, dtmfKey, endTime, id);
    }

    /** 回写判定结果。 */
    public int updateJudged(Long id, String status, Integer level) {
        return update("UPDATE call_record SET judged_status=?,response_level=? WHERE id=?", status, level, id);
    }

    /** 某时间段内某位老人是否已经主动报过平安（SAFE- 流水号或旧版“主动报平安”文本）。 */
    public boolean hasReportedSafe(long elderlyId, Date from, Date to) {
        return count("SELECT COUNT(1) FROM call_record WHERE elderly_id=? AND created_at>=? AND created_at<? "
                        + "AND (call_no LIKE 'SAFE-%' OR asr_text LIKE '%主动报平安%')",
                elderlyId, from, to) > 0;
    }

    /** 查询某时间段内所有主动报平安记录（按最新在前）。 */
    public List<CallRecord> listSafeReports(Date from, Date to) {
        return queryList("SELECT " + C_COLS + " FROM call_record WHERE created_at>=? AND created_at<? "
                        + "AND (call_no LIKE 'SAFE-%' OR asr_text LIKE '%主动报平安%') ORDER BY id DESC",
                GuardianDao::mapCall, from, to);
    }

    /** 当日是否存在异常外呼判定（关注 / 无回应 / 紧急）。 */
    public boolean hasAbnormalCallToday(Long elderlyId, Date from, Date to) {
        return count("SELECT COUNT(1) FROM call_record WHERE elderly_id=? AND created_at>=? AND created_at<? "
                        + "AND judged_status IN ('关注','无回应','紧急')",
                elderlyId, from, to) > 0;
    }

    /** 当日是否已生成过“双信号交叉验证”异常事件，避免重复生成。 */
    public boolean existsCrossEventToday(Long elderlyId, Date from, Date to) {
        return count("SELECT COUNT(1) FROM response_event WHERE elderly_id=? AND created_at>=? AND created_at<? "
                        + "AND trigger_condition LIKE '【双信号】%'",
                elderlyId, from, to) > 0;
    }

    // ==================== 响应事件 ====================

    public long addEvent(ResponseEvent e) {
        return insert("INSERT INTO response_event(chain_id,parent_event_id,call_record_id,elderly_id,level,path,"
                        + "trigger_condition,target_type,target_id,status,notify_time,deadline,version) "
                        + "VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)",
                e.chainId, e.parentEventId, e.callRecordId, e.elderlyId, e.level, e.path,
                e.triggerCondition, e.targetType, e.targetId, e.status == null ? ResponseEvent.ST_PENDING_NOTIFY : e.status,
                e.notifyTime, e.deadline, e.version == null ? 0 : e.version);
    }

    public ResponseEvent findEvent(Long id) {
        return queryOne("SELECT " + E_COLS + " FROM response_event WHERE id=?", GuardianDao::mapEvent, id);
    }

    public List<ResponseEvent> listEvents(Long elderlyId, String status, String path, Integer pageNum, Integer pageSize) {
        return listEvents(elderlyId, status, path, null, pageNum, pageSize);
    }

    public List<ResponseEvent> listEvents(Long elderlyId, String status, String path, Integer days,
                                         Integer pageNum, Integer pageSize) {
        List<Object> args = new ArrayList<Object>();
        String where = eventWhere(elderlyId, status, path, days, args);
        return queryList(limit("SELECT " + E_COLS + " FROM response_event" + where + " ORDER BY id DESC",
                pageNum, pageSize), GuardianDao::mapEvent, args.toArray());
    }

    public long countEvents(Long elderlyId, String status, String path, Integer days) {
        List<Object> args = new ArrayList<Object>();
        String where = eventWhere(elderlyId, status, path, days, args);
        return count("SELECT COUNT(1) FROM response_event" + where, args.toArray());
    }

    private static String eventWhere(Long elderlyId, String status, String path, Integer days, List<Object> args) {
        StringBuilder sql = new StringBuilder(" WHERE 1=1");
        if (elderlyId != null) { sql.append(" AND elderly_id=?"); args.add(elderlyId); }
        if (status != null && status.trim().length() > 0) { sql.append(" AND status=?"); args.add(status.trim()); }
        if (path != null && path.trim().length() > 0) { sql.append(" AND path=?"); args.add(path.trim()); }
        appendDays(sql, args, days);
        return sql.toString();
    }

    /** 某位老人当前仍处于未关闭状态的响应事件。 */
    public List<ResponseEvent> listOpenEventsByElderly(Long elderlyId) {
        return queryList("SELECT " + E_COLS + " FROM response_event WHERE elderly_id=? AND status IN (?,?,?) "
                        + "ORDER BY id DESC", GuardianDao::mapEvent, elderlyId,
                ResponseEvent.ST_PENDING_NOTIFY, ResponseEvent.ST_NOTIFIED, ResponseEvent.ST_PENDING_RECEIPT);
    }

    public List<ResponseEvent> listByChain(String chainId) {
        return queryList("SELECT " + E_COLS + " FROM response_event WHERE chain_id=? ORDER BY id ASC",
                GuardianDao::mapEvent, chainId);
    }

    /** 超时未回执事件（状态=待回执 且 deadline < now）。 */
    public List<ResponseEvent> listTimeoutPending(Date now) {
        return queryList("SELECT " + E_COLS + " FROM response_event WHERE status=? AND deadline IS NOT NULL "
                + "AND deadline<? ORDER BY deadline ASC", GuardianDao::mapEvent, ResponseEvent.ST_PENDING_RECEIPT, now);
    }

    public int markNotified(Long id, Date notifyTime) {
        return update("UPDATE response_event SET status=?,notify_time=? WHERE id=? AND status=?",
                ResponseEvent.ST_NOTIFIED, notifyTime, id, ResponseEvent.ST_PENDING_NOTIFY);
    }

    /** 标记为待回执。 */
    public int markPendingReceipt(Long id, Date deadline) {
        return update("UPDATE response_event SET status=?,deadline=? WHERE id=? AND status IN (?,?)",
                ResponseEvent.ST_PENDING_RECEIPT, deadline, id,
                ResponseEvent.ST_PENDING_NOTIFY, ResponseEvent.ST_NOTIFIED);
    }

    /** 乐观锁回执确认：版本一致才更新，避免与定时升级并发时重复处理。 */
    public int confirmWithLock(Long id, Long handlerId, String result, int expectVersion) {
        return update("UPDATE response_event SET status=?,handler_id=?,handle_result=?,closed_at=?,version=version+1 "
                        + "WHERE id=? AND version=? AND status IN (?,?,?)",
                ResponseEvent.ST_CLOSED, handlerId, result, new Date(), id, expectVersion,
                ResponseEvent.ST_PENDING_NOTIFY, ResponseEvent.ST_NOTIFIED, ResponseEvent.ST_PENDING_RECEIPT);
    }

    /** 升级时把旧事件置为“已升级”（仅当仍处于未关闭状态，保证幂等）。 */
    public int markUpgraded(Long id) {
        return update("UPDATE response_event SET status=? WHERE id=? AND status IN (?,?,?)",
                ResponseEvent.ST_UPGRADED, id, ResponseEvent.ST_PENDING_NOTIFY,
                ResponseEvent.ST_NOTIFIED, ResponseEvent.ST_PENDING_RECEIPT);
    }

    /** 定时升级专用：仅当仍是“待回执”才升级为“已升级”，返回 1 表示抢到升级权。 */
    public int markUpgradedIfPendingReceipt(Long id) {
        return update("UPDATE response_event SET status=?,version=version+1 WHERE id=? AND status=?",
                ResponseEvent.ST_UPGRADED, id, ResponseEvent.ST_PENDING_RECEIPT);
    }

    /** 级联关闭：同 chain_id 下所有未关闭事件一并关闭。 */
    public int cascadeClose(String chainId, Date closedAt) {
        return update("UPDATE response_event SET status=?,closed_at=? WHERE chain_id=? AND status IN (?,?,?)",
                ResponseEvent.ST_CLOSED, closedAt, chainId, ResponseEvent.ST_PENDING_NOTIFY,
                ResponseEvent.ST_NOTIFIED, ResponseEvent.ST_PENDING_RECEIPT);
    }

    /** 工单闭环/撤销后，同步关闭关联的告警事件（路径 B 的 L4 事件），避免事件永远挂在「待通知/已通知」。 */
    public int closeLinkedEvents(Long ticketId, String result, Date closedAt) {
        return update("UPDATE response_event SET status=?,handle_result=?,closed_at=?,version=version+1 "
                        + "WHERE target_type=? AND target_id=? AND status IN (?,?,?)",
                ResponseEvent.ST_CLOSED, result, closedAt, "急救工单", ticketId,
                ResponseEvent.ST_PENDING_NOTIFY, ResponseEvent.ST_NOTIFIED, ResponseEvent.ST_PENDING_RECEIPT);
    }

    public int countOpenByChain(String chainId) {
        return (int) count("SELECT COUNT(1) FROM response_event WHERE chain_id=? AND status IN (?,?,?)",
                chainId, ResponseEvent.ST_PENDING_NOTIFY, ResponseEvent.ST_NOTIFIED, ResponseEvent.ST_PENDING_RECEIPT);
    }

    // ==================== 急救工单 ====================

    public long addTicket(EmergencyTicket t) {
        return insert("INSERT INTO emergency_ticket(elderly_id,call_record_id,trigger_desc,notify_family_time,"
                        + "notify_grid_time,decision,status,deadline) VALUES(?,?,?,?,?,?,?,?)",
                t.elderlyId, t.callRecordId, t.triggerDesc, t.notifyFamilyTime, t.notifyGridTime,
                t.decision == null ? "未决策" : t.decision, t.status == null ? "未闭环" : t.status,
                t.deadline);
    }

    public EmergencyTicket findTicket(Long id) {
        return queryOne("SELECT * FROM emergency_ticket WHERE id=?", GuardianDao::mapTicket, id);
    }

    /** 某位老人当前仍未闭环的急救工单。 */
    public List<EmergencyTicket> listOpenTicketsByElderly(Long elderlyId) {
        return queryList("SELECT * FROM emergency_ticket WHERE elderly_id=? AND status='未闭环' ORDER BY id DESC",
                GuardianDao::mapTicket, elderlyId);
    }

    public List<EmergencyTicket> listTickets(Long elderlyId, Integer pageNum, Integer pageSize) {
        return listTickets(elderlyId, null, null, pageNum, pageSize);
    }

    public List<EmergencyTicket> listTickets(Long elderlyId, String status, Integer days,
                                            Integer pageNum, Integer pageSize) {
        List<Object> args = new ArrayList<Object>();
        String where = ticketWhere(elderlyId, status, days, args);
        return queryList(limit("SELECT * FROM emergency_ticket" + where + " ORDER BY id DESC",
                pageNum, pageSize), GuardianDao::mapTicket, args.toArray());
    }

    public long countTickets(Long elderlyId, String status, Integer days) {
        List<Object> args = new ArrayList<Object>();
        String where = ticketWhere(elderlyId, status, days, args);
        return count("SELECT COUNT(1) FROM emergency_ticket" + where, args.toArray());
    }

    private static String ticketWhere(Long elderlyId, String status, Integer days, List<Object> args) {
        StringBuilder sql = new StringBuilder(" WHERE 1=1");
        if (elderlyId != null) { sql.append(" AND elderly_id=?"); args.add(elderlyId); }
        if (status != null && status.trim().length() > 0) { sql.append(" AND status=?"); args.add(status.trim()); }
        appendDays(sql, args, days);
        return sql.toString();
    }

    /** ④ 决策：二选一后写决策结果，同时记录决策人、时间、方式。 */
    public int updateDecision(Long id, String decision, String status, Date closedAt,
                              String decisionBy, String decisionMethod) {
        return update("UPDATE emergency_ticket SET decision=?,status=?,closed_at=?,"
                        + "decision_by=?,decision_method=?,decision_time=? WHERE id=?",
                decision, status, closedAt, decisionBy, decisionMethod, new Date(), id);
    }

    /** ③ 核实：历史字段获取/兼容保留，现行流程统一由管理员核实并写入 grid_verify。 */
    public int updateFamilyVerify(Long id, String result, Date time) {
        return update("UPDATE emergency_ticket SET family_verify=?,family_verify_time=? WHERE id=?",
                result, time, id);
    }

    /** ③ 核实：管理员核实结果回填（只写核实字段，不动状态）。 */
    public int updateGridVerify(Long id, String result, Date time) {
        return update("UPDATE emergency_ticket SET grid_verify=?,grid_verify_time=? WHERE id=?",
                result, time, id);
    }

    /** ⑤ 第一层：家属/网格员现场核实后申请撤销误报，只登记申请，状态仍为未闭环，待管理员复核。 */
    public int requestRevoke(Long id, String reason, String by, Date time) {
        return update("UPDATE emergency_ticket SET revoke_request_by=?,revoke_request_reason=?,revoke_request_time=? "
                        + "WHERE id=? AND status='未闭环'",
                by, reason, time, id);
    }

    /** ⑤ 第二/三层：管理员复核后执行撤销，撤销原因、复核人、时间全部留痕，记录不删除。 */
    public int revoke(Long id, String reason, String by, Date time) {
        return update("UPDATE emergency_ticket SET status='已撤销',revoked=1,revoke_reason=?,"
                        + "revoke_by=?,revoke_time=? WHERE id=?",
                reason, by, time, id);
    }

    /** 超时扫描：未闭环且已过核实时限、尚未升到顶级的工单。 */
    public List<EmergencyTicket> listEscalatable() {
        return queryList("SELECT * FROM emergency_ticket WHERE status='未闭环' "
                        + "AND deadline IS NOT NULL AND deadline<? AND escalate_level<2",
                GuardianDao::mapTicket, new Date());
    }

    public int updateEscalation(Long id, int level, String note) {
        return update("UPDATE emergency_ticket SET escalate_level=?,escalate_note=? WHERE id=?",
                level, note, id);
    }

    // ==================== 台账统计 ====================

    public long countCalls(Date from, Date to) {
        return count("SELECT COUNT(1) FROM call_record WHERE created_at>=? AND created_at<?", from, to);
    }

    public long countAnswers(Date from, Date to) {
        return count("SELECT COUNT(1) FROM call_record WHERE answer_type IN ('语音','按键') "
                + "AND created_at>=? AND created_at<?", from, to);
    }

    public long countAbnormal(Date from, Date to) {
        return count("SELECT COUNT(1) FROM call_record WHERE judged_status IN ('关注','无回应','紧急') "
                + "AND created_at>=? AND created_at<?", from, to);
    }

    public Integer maxLevel(Date from, Date to) {
        List<Integer> list = queryList("SELECT MAX(response_level) m FROM call_record WHERE created_at>=? AND created_at<?",
                rs -> getInt(rs, "m"), from, to);
        return list.isEmpty() ? null : list.get(0);
    }

    public long countHandled(Date from, Date to) {
        return count("SELECT COUNT(1) FROM response_event WHERE status='已关闭' AND closed_at>=? AND closed_at<?",
                from, to);
    }

    public long countUnclosed(Date from, Date to) {
        return count("SELECT COUNT(1) FROM response_event WHERE created_at>=? AND created_at<? "
                + "AND status IN ('待通知','已通知','待回执','已过期')", from, to);
    }

    /** 一次查询取出指定时间窗内各判定状态的数量，替代逐状态 COUNT（N+1）。 */
    public Map<String, Long> judgedStatusCounts(Date from, Date to) {
        List<Object[]> rows = queryList(
                "SELECT judged_status s, COUNT(1) c FROM call_record "
                        + "WHERE created_at>=? AND created_at<? GROUP BY judged_status",
                rs -> new Object[] { rs.getString("s"), rs.getLong("c") }, from, to);
        Map<String, Long> map = new HashMap<String, Long>();
        for (Object[] r : rows) {
            map.put(String.valueOf(r[0]), (Long) r[1]);
        }
        return map;
    }

    /**
     * 待处理事件（未闭环）：仅取 待通知/已通知/待回执，联表带出老人姓名，
     * 按超时时间升序（无 deadline 的排后），供驾驶舱列表直接展示。
     */
    public List<Map<String, Object>> listPendingEvents(int limit) {
        int lim = limit < 1 ? 20 : Math.min(limit, 200);
        return queryList(
                "SELECT e.id,e.elderly_id,e.level,e.path,e.trigger_condition,e.target_type,"
                        + "e.status,e.deadline,el.name AS elderly_name "
                        + "FROM response_event e LEFT JOIN elderly el ON el.id=e.elderly_id "
                        + "WHERE e.status IN (?,?,?) "
                        + "ORDER BY (e.deadline IS NULL) ASC, e.deadline ASC, e.id DESC LIMIT " + lim,
                rs -> {
                    Map<String, Object> m = new LinkedHashMap<String, Object>();
                    m.put("id", getLong(rs, "id"));
                    m.put("elderlyId", getLong(rs, "elderly_id"));
                    String name = rs.getString("elderly_name");
                    m.put("elderlyName", name == null ? "" : name);
                    m.put("level", getInt(rs, "level"));
                    m.put("path", rs.getString("path"));
                    m.put("triggerCondition", rs.getString("trigger_condition"));
                    m.put("targetType", rs.getString("target_type"));
                    m.put("status", rs.getString("status"));
                    m.put("deadline", rs.getTimestamp("deadline"));
                    return m;
                },
                ResponseEvent.ST_PENDING_NOTIFY, ResponseEvent.ST_NOTIFIED, ResponseEvent.ST_PENDING_RECEIPT);
    }

    /**
     * 一次查询取出按天分组的应呼/接通/异常数量，替代近 7 天每天 3 次 COUNT（N+1）。
     * 返回数组下标：0=应呼，1=接通，2=异常。
     */
    public Map<String, long[]> dailyStats(Date from, Date to) {
        List<Object[]> rows = queryList(
                "SELECT DATE_FORMAT(created_at,'%Y-%m-%d') d, COUNT(1) calls, "
                        + "COALESCE(SUM(CASE WHEN answer_type IN ('语音','按键') THEN 1 ELSE 0 END),0) answers, "
                        + "COALESCE(SUM(CASE WHEN judged_status IN ('关注','无回应','紧急') THEN 1 ELSE 0 END),0) abnormal "
                        + "FROM call_record WHERE created_at>=? AND created_at<? "
                        + "GROUP BY DATE_FORMAT(created_at,'%Y-%m-%d')",
                rs -> new Object[] { rs.getString("d"), rs.getLong("calls"), rs.getLong("answers"), rs.getLong("abnormal") },
                from, to);
        Map<String, long[]> map = new HashMap<String, long[]>();
        for (Object[] r : rows) {
            map.put((String) r[0], new long[] { (Long) r[1], (Long) r[2], (Long) r[3] });
        }
        return map;
    }
}
