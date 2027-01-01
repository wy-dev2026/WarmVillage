package com.community.task;

import com.community.dao.CanteenDao;
import com.community.engine.GuardianService;
import com.community.engine.LedgerEngine;
import com.community.engine.ReminderEngine;

import java.util.Calendar;
import java.util.Date;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * 定时调度器：提醒扫描、超时升级、每日外呼、日/周台账物化。
 * 生产环境建议替换为 XXL-JOB / Quartz 并接入 Redis 分布式锁与去重；
 * 课程设计使用单节点 ScheduledExecutorService，错峰与去重逻辑等价实现。
 */
public class GuardianScheduler {

    private ScheduledExecutorService executor;
    private ReminderEngine reminderEngine;
    private GuardianService guardianService;
    private LedgerEngine ledgerEngine;
    private CanteenDao canteenDao;

    private volatile long lastMinuteRun = 0L;
    private volatile String lastDailyCallDay = "";
    private volatile String lastLedgerDay = "";
    private volatile String lastLedgerWeek = "";

    private String dailyCallTime = "09:00";
    private String ledgerDailyTime = "23:30";
    private String ledgerWeeklyTime = "23:59";
    private boolean dailyCallEnabled = true;

    public void init(String callTime, String ledgerTime, String weeklyTime, boolean callEnabled) {
        if (callTime != null && !callTime.trim().isEmpty()) {
            this.dailyCallTime = callTime.trim();
        }
        if (ledgerTime != null && !ledgerTime.trim().isEmpty()) {
            this.ledgerDailyTime = ledgerTime.trim();
        }
        if (weeklyTime != null && !weeklyTime.trim().isEmpty()) {
            this.ledgerWeeklyTime = weeklyTime.trim();
        }
        this.dailyCallEnabled = callEnabled;
        this.reminderEngine = new ReminderEngine();
        this.guardianService = new GuardianService();
        this.ledgerEngine = new LedgerEngine();
        this.canteenDao = new CanteenDao();
    }

    public void start() {
        executor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "guardian-scheduler");
            t.setDaemon(true);
            return t;
        });
        // 每 30 秒一个 tick，内部按阈值触发各类任务
        executor.scheduleAtFixedRate(this::tick, 5, 30, TimeUnit.SECONDS);
        System.out.println("[GuardianScheduler] 已启动");
    }

    public void stop() {
        if (executor != null) {
            executor.shutdownNow();
        }
    }

    private void tick() {
        try {
            Date now = new Date();
            long minuteKey = now.getTime() / 60_000L;
            if (minuteKey != lastMinuteRun) {
                lastMinuteRun = minuteKey;
                reminderEngine.dispatchDue(now);
                guardianService.upgradeSweep();
                guardianService.escalateEmergencySweep();
                guardianService.crossCheckMedicine(null);
                // 食堂预约：超过取餐时段仍未核销的预约自动记爽约
                try {
                    canteenDao.markNoShowExpired();
                } catch (Exception e) {
                    System.err.println("[GuardianScheduler] 食堂预约爽约扫描异常：" + e.getMessage());
                }
            }
            int nowMin = minutesOfDay(now);
            String day = dayStr(now);
            if (dailyCallEnabled && !day.equals(lastDailyCallDay)
                    && nowMin >= minutesOfDay(dailyCallTime) && nowMin - minutesOfDay(dailyCallTime) <= 30) {
                lastDailyCallDay = day;
                GuardianService.BatchResult r = guardianService.dispatch(null);
                System.out.println("[GuardianScheduler] 每日外呼完成：" + r.summary());
            }
            if (!day.equals(lastLedgerDay) && nowMin >= minutesOfDay(ledgerDailyTime)
                    && nowMin - minutesOfDay(ledgerDailyTime) <= 30) {
                lastLedgerDay = day;
                ledgerEngine.generateDaily(now);
            }
            if (Calendar.getInstance().get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY
                    && !weekKey(now).equals(lastLedgerWeek)
                    && nowMin >= minutesOfDay(ledgerWeeklyTime)
                    && nowMin - minutesOfDay(ledgerWeeklyTime) <= 30) {
                lastLedgerWeek = weekKey(now);
                ledgerEngine.generateWeekly(startOfWeek(now));
            }
        } catch (Exception e) {
            System.err.println("[GuardianScheduler] tick 异常：" + e.getMessage());
        }
    }

    private int minutesOfDay(String hm) {
        String[] sp = hm.split(":");
        return Integer.parseInt(sp[0]) * 60 + Integer.parseInt(sp[1]);
    }

    private int minutesOfDay(Date d) {
        Calendar c = Calendar.getInstance();
        c.setTime(d);
        return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
    }

    private String dayStr(Date d) {
        Calendar c = Calendar.getInstance();
        c.setTime(d);
        return c.get(Calendar.YEAR) + "-" + (c.get(Calendar.MONTH) + 1) + "-" + c.get(Calendar.DAY_OF_MONTH);
    }

    private String weekKey(Date d) {
        Calendar c = Calendar.getInstance();
        c.setTime(d);
        return c.get(Calendar.YEAR) + "-W" + c.get(Calendar.WEEK_OF_YEAR);
    }

    private Date startOfWeek(Date d) {
        Calendar c = Calendar.getInstance();
        c.setTime(d);
        int dow = c.get(Calendar.DAY_OF_WEEK);
        int diff = dow == Calendar.SUNDAY ? -6 : (Calendar.MONDAY - dow);
        c.add(Calendar.DAY_OF_MONTH, diff);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTime();
    }
}
