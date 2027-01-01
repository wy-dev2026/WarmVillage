package com.community.engine;

import com.community.dao.GuardianDao;
import com.community.dao.LedgerDao;
import com.community.util.DbUtil;

import java.util.Calendar;
import java.util.Date;

/**
 * 台账引擎：日台账 / 周台账定时物化。
 * 生成时落库统计快照值，历史不随明细变化漂移；明细仍可通过外呼/事件表追溯。
 */
public class LedgerEngine {

    private final GuardianDao guardianDao = new GuardianDao();
    private final LedgerDao ledgerDao = new LedgerDao();

    public static Date dayStart(Date d) {
        Calendar c = Calendar.getInstance();
        c.setTime(d);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTime();
    }

    public static Date addDays(Date d, int days) {
        Calendar c = Calendar.getInstance();
        c.setTime(d);
        c.add(Calendar.DAY_OF_MONTH, days);
        return c.getTime();
    }

    /** 生成指定日期的日台账。 */
    public void generateDaily(Date statDate) {
        DbUtil.inTransaction(conn -> {
            doGenerateDaily(statDate);
            return null;
        });
    }

    private void doGenerateDaily(Date statDate) {
        Date day = dayStart(statDate);
        Date next = addDays(day, 1);
        long calls = guardianDao.countCalls(day, next);
        long answers = guardianDao.countAnswers(day, next);
        long abnormal = guardianDao.countAbnormal(day, next);
        Integer maxLevel = guardianDao.maxLevel(day, next);
        long handled = guardianDao.countHandled(day, next);
        long unclosed = guardianDao.countUnclosed(day, next);

        String snapshot = "应呼 " + calls + " 人，接通 " + answers + " 人，异常 " + abnormal + " 例"
                + "（最高级别 " + (maxLevel == null ? 0 : maxLevel) + "），处置完成 " + handled
                + " 起，未闭环 " + unclosed + " 起。";
        ledgerDao.upsertDaily(day, calls, answers, abnormal, maxLevel, handled, unclosed, snapshot);
        System.out.println("[LedgerEngine] 日台账 " + day + " -> " + snapshot);
    }

    /** 生成以 weekStart 起的一周的周台账。 */
    public void generateWeekly(Date weekStart) {
        DbUtil.inTransaction(conn -> {
            doGenerateWeekly(weekStart);
            return null;
        });
    }

    private void doGenerateWeekly(Date weekStart) {
        Date start = dayStart(weekStart);
        Date end = addDays(start, 7);
        long calls = guardianDao.countCalls(start, end);
        long answers = guardianDao.countAnswers(start, end);
        long abnormal = guardianDao.countAbnormal(start, end);
        Integer maxLevel = guardianDao.maxLevel(start, end);
        long handled = guardianDao.countHandled(start, end);
        long unclosed = guardianDao.countUnclosed(start, end);

        ledgerDao.upsertWeekly(start, addDays(start, 6), calls, answers, abnormal, maxLevel, handled, unclosed);
        System.out.println("[LedgerEngine] 周台账 " + start + "~" + addDays(start, 6)
                + " 应呼 " + calls + " 异常 " + abnormal + " 处置 " + handled);
    }
}
