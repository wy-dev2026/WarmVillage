package com.community.servlet.admin;

import com.community.dao.BaseDao;
import com.community.dao.GuardianDao;
import com.community.engine.LedgerEngine;
import com.community.servlet.BaseServlet;
import com.community.util.JsonUtil;
import org.json.JSONArray;
import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Calendar;
import java.util.Date;
import java.util.Map;

/**
 * 管理驾驶舱统计（ECharts 数据源）。
 * 设计要点：卡片/趋势/分布统一时间窗；待处理事件由后端按状态筛选直出；
 * 一次请求共 4 条查询（卡片聚合、按天分组、判定分组、待处理联表）。
 */
@WebServlet("/api/admin/stats")
public class StatsServlet extends BaseServlet {

    private final GuardianDao guardianDao = new GuardianDao();
    private final BaseDao baseDao = new BaseDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN", "GRID")) {
            return;
        }
        Date now = new Date();
        Date todayStart = LedgerEngine.dayStart(now);
        Date tomorrowStart = LedgerEngine.addDays(todayStart, 1);
        Date weekStart = LedgerEngine.addDays(todayStart, -6);

        JSONObject data = new JSONObject();
        data.put("cards", cards(todayStart, tomorrowStart));
        data.put("trend", trend(weekStart, tomorrowStart));
        data.put("judgeDist", judgeDist(weekStart, tomorrowStart));
        data.put("pendingEvents", JsonUtil.fromList(guardianDao.listPendingEvents(20)));
        okData(resp, data);
    }

    /** 8 个统计卡片：一条 SQL 的标量子查询聚合，避免多次往返。 */
    private JSONObject cards(Date todayStart, Date todayEnd) {
        String sql = "SELECT "
                + "(SELECT COUNT(1) FROM elderly) AS elderly,"
                + "(SELECT COUNT(1) FROM activity WHERE status='报名中') AS activities,"
                + "(SELECT COUNT(1) FROM sms_log) AS sms,"
                + "(SELECT COUNT(1) FROM tts_log) AS tts,"
                + "(SELECT COUNT(1) FROM response_event WHERE status IN ('待通知','已通知','待回执')) AS open_events,"
                + "(SELECT COUNT(1) FROM emergency_ticket WHERE created_at>=? AND created_at<?) AS today_tickets,"
                + "(SELECT COUNT(1) FROM call_record WHERE created_at>=? AND created_at<?) AS today_calls,"
                + "(SELECT COUNT(1) FROM call_record WHERE created_at>=? AND created_at<? "
                + " AND answer_type IN ('语音','按键')) AS today_answers,"
                + "(SELECT COUNT(1) FROM call_record WHERE created_at>=? AND created_at<? "
                + " AND judged_status IN ('关注','无回应','紧急')) AS today_abnormal";
        return baseDao.queryOne(sql, rs -> {
            JSONObject o = new JSONObject();
            o.put("elderly", rs.getLong("elderly"));
            o.put("todayCalls", rs.getLong("today_calls"));
            o.put("todayAnswers", rs.getLong("today_answers"));
            o.put("todayAbnormal", rs.getLong("today_abnormal"));
            o.put("openEvents", rs.getLong("open_events"));
            o.put("todayTickets", rs.getLong("today_tickets"));
            o.put("activities", rs.getLong("activities"));
            o.put("sms", rs.getLong("sms"));
            o.put("tts", rs.getLong("tts"));
            return o;
        }, todayStart, todayEnd, todayStart, todayEnd, todayStart, todayEnd, todayStart, todayEnd);
    }

    /** 近 7 日趋势：按天分组一次查询，缺失日期补 0。 */
    private JSONObject trend(Date weekStart, Date tomorrowStart) {
        JSONArray days = new JSONArray();
        JSONArray calls = new JSONArray();
        JSONArray answers = new JSONArray();
        JSONArray abnormal = new JSONArray();
        Map<String, long[]> stats = guardianDao.dailyStats(weekStart, tomorrowStart);
        java.text.SimpleDateFormat keyFmt = new java.text.SimpleDateFormat("yyyy-MM-dd");
        java.text.SimpleDateFormat labelFmt = new java.text.SimpleDateFormat("MM-dd");
        Calendar c = Calendar.getInstance();
        c.setTime(weekStart);
        for (int i = 0; i < 7; i++) {
            Date d = c.getTime();
            days.put(labelFmt.format(d));
            long[] row = stats.get(keyFmt.format(d));
            calls.put(row == null ? 0 : row[0]);
            answers.put(row == null ? 0 : row[1]);
            abnormal.put(row == null ? 0 : row[2]);
            c.add(Calendar.DAY_OF_MONTH, 1);
        }
        JSONObject o = new JSONObject();
        o.put("days", days);
        o.put("calls", calls);
        o.put("answers", answers);
        o.put("abnormal", abnormal);
        return o;
    }

    /** 外呼判定分布：与趋势使用同一近 7 日时间窗，避免饼图与折线口径不一致。 */
    private JSONArray judgeDist(Date from, Date to) {
        Map<String, Long> counts = guardianDao.judgedStatusCounts(from, to);
        JSONArray arr = new JSONArray();
        for (String s : new String[] { "正常", "关注", "无回应", "紧急", "待判定" }) {
            Long n = counts.get(s);
            JSONObject item = new JSONObject();
            item.put("name", s);
            item.put("value", n == null ? 0 : n.longValue());
            arr.put(item);
        }
        return arr;
    }
}
