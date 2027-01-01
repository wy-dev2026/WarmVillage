package com.community.dao;

import com.community.entity.LedgerDaily;
import com.community.entity.LedgerWeekly;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Date;
import java.util.List;

/** 台账 DAO：日台账 / 周台账（定时物化，保留历史快照）。 */
public class LedgerDao extends BaseDao {

    public static final String D_COLS = "id,stat_date,call_count,answer_count,abnormal_count,max_response_level,"
            + "handled_count,unclosed_count,content_snapshot,generated_at";
    public static final String W_COLS = "id,week_start,week_end,call_count,answer_count,abnormal_count,"
            + "max_response_level,handled_count,unclosed_count,generated_at";

    public static LedgerDaily mapDaily(ResultSet rs) throws SQLException {
        LedgerDaily d = new LedgerDaily();
        d.id = getLong(rs, "id");
        d.statDate = rs.getDate("stat_date");
        d.callCount = getInt(rs, "call_count");
        d.answerCount = getInt(rs, "answer_count");
        d.abnormalCount = getInt(rs, "abnormal_count");
        d.maxResponseLevel = getInt(rs, "max_response_level");
        d.handledCount = getInt(rs, "handled_count");
        d.unclosedCount = getInt(rs, "unclosed_count");
        d.contentSnapshot = rs.getString("content_snapshot");
        d.generatedAt = rs.getTimestamp("generated_at");
        return d;
    }

    public static LedgerWeekly mapWeekly(ResultSet rs) throws SQLException {
        LedgerWeekly w = new LedgerWeekly();
        w.id = getLong(rs, "id");
        w.weekStart = rs.getDate("week_start");
        w.weekEnd = rs.getDate("week_end");
        w.callCount = getInt(rs, "call_count");
        w.answerCount = getInt(rs, "answer_count");
        w.abnormalCount = getInt(rs, "abnormal_count");
        w.maxResponseLevel = getInt(rs, "max_response_level");
        w.handledCount = getInt(rs, "handled_count");
        w.unclosedCount = getInt(rs, "unclosed_count");
        w.generatedAt = rs.getTimestamp("generated_at");
        return w;
    }

    /** 物化日台账：按日期 upsert。 */
    public int upsertDaily(Date statDate, long callCount, long answerCount, long abnormalCount,
                           Integer maxLevel, long handled, long unclosed, String snapshot) {
        Date now = new Date();
        return update("INSERT INTO ledger_daily(stat_date,call_count,answer_count,abnormal_count,max_response_level,"
                        + "handled_count,unclosed_count,content_snapshot,generated_at) VALUES(?,?,?,?,?,?,?,?,?) "
                        + "ON DUPLICATE KEY UPDATE call_count=VALUES(call_count),answer_count=VALUES(answer_count),"
                        + "abnormal_count=VALUES(abnormal_count),max_response_level=VALUES(max_response_level),"
                        + "handled_count=VALUES(handled_count),unclosed_count=VALUES(unclosed_count),"
                        + "content_snapshot=VALUES(content_snapshot),generated_at=VALUES(generated_at)",
                statDate, callCount, answerCount, abnormalCount, maxLevel, handled, unclosed, snapshot, now);
    }

    public int upsertWeekly(Date weekStart, Date weekEnd, long callCount, long answerCount, long abnormalCount,
                            Integer maxLevel, long handled, long unclosed) {
        return update("INSERT INTO ledger_weekly(week_start,week_end,call_count,answer_count,abnormal_count,"
                        + "max_response_level,handled_count,unclosed_count,generated_at) VALUES(?,?,?,?,?,?,?,?,?) "
                        + "ON DUPLICATE KEY UPDATE week_end=VALUES(week_end),call_count=VALUES(call_count),"
                        + "answer_count=VALUES(answer_count),abnormal_count=VALUES(abnormal_count),"
                        + "max_response_level=VALUES(max_response_level),handled_count=VALUES(handled_count),"
                        + "unclosed_count=VALUES(unclosed_count),generated_at=VALUES(generated_at)",
                weekStart, weekEnd, callCount, answerCount, abnormalCount, maxLevel, handled, unclosed, new Date());
    }

    public LedgerDaily findDaily(Date statDate) {
        return queryOne("SELECT " + D_COLS + " FROM ledger_daily WHERE stat_date=?", LedgerDao::mapDaily, statDate);
    }

    public List<LedgerDaily> listDaily(Date from, Date to) {
        if (from == null || to == null) {
            return queryList("SELECT " + D_COLS + " FROM ledger_daily ORDER BY stat_date DESC LIMIT 60",
                    LedgerDao::mapDaily);
        }
        return queryList("SELECT " + D_COLS + " FROM ledger_daily WHERE stat_date>=? AND stat_date<=? "
                + "ORDER BY stat_date ASC", LedgerDao::mapDaily, from, to);
    }

    public List<LedgerWeekly> listWeekly() {
        return queryList("SELECT " + W_COLS + " FROM ledger_weekly ORDER BY week_start DESC LIMIT 20",
                LedgerDao::mapWeekly);
    }

    public long countDaily() {
        return count("SELECT COUNT(1) FROM ledger_daily");
    }
}
