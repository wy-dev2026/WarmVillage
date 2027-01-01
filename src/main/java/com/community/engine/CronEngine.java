package com.community.engine;

import java.util.*;

/**
 * 周期规则引擎：解析 Spring 风格 6 段式 Cron（秒 分 时 日 月 周），计算下次触发时间。
 * 示例：
 *   0 0 8 * * ?        每天 8:00
 *   0 0 8 ? * MON,WED,FRI  每周一三五 8:00
 *   0 0 8 1 * ?        每月 1 号 8:00
 *   0 0 7,12,18 * * ?  每天 7/12/18 点
 */
public class CronEngine {

    private final List<Set<Integer>> fields = new ArrayList<Set<Integer>>(6);
    private final boolean domRestricted;
    private final boolean dowRestricted;

    private static final String[] MONTH_NAMES = {"JAN", "FEB", "MAR", "APR", "MAY", "JUN",
            "JUL", "AUG", "SEP", "OCT", "NOV", "DEC"};
    // 约定：1=周一 ... 7=周日
    private static final String[] DOW_NAMES = {"", "MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN"};

    public CronEngine(String expression) {
        if (expression == null || expression.trim().isEmpty()) {
            throw new IllegalArgumentException("Cron 表达式不能为空");
        }
        String[] parts = expression.trim().split("\\s+");
        if (parts.length < 6) {
            throw new IllegalArgumentException("Cron 表达式至少需要 6 段：" + expression);
        }
        int[] limits = {59, 59, 23, 31, 12, 7};
        boolean[] restricted = new boolean[6];
        for (int i = 0; i < 6; i++) {
            Set<Integer> set = parseField(parts[i], limits[i], i);
            fields.add(set);
            String raw = parts[i].trim();
            restricted[i] = !(raw.equals("*") || raw.equals("?"));
        }
        this.domRestricted = restricted[3];
        this.dowRestricted = restricted[5];
    }

    private Set<Integer> parseField(String field, int max, int index) {
        Set<Integer> set = new TreeSet<Integer>();
        for (String token : field.split(",")) {
            String t = token.trim().toUpperCase();
            if (t.isEmpty()) {
                continue;
            }
            int step = 1;
            if (t.contains("/")) {
                String[] sp = t.split("/");
                step = Integer.parseInt(sp[1].trim());
                t = sp[0].trim();
            }
            int from;
            int to;
            if (t.equals("*") || t.equals("?")) {
                from = index == 3 ? 1 : (index == 5 ? 1 : 0);
                to = max;
            } else if (t.contains("-")) {
                String[] sp = t.split("-");
                from = parseValue(sp[0].trim(), index);
                to = parseValue(sp[1].trim(), index);
            } else {
                int v = parseValue(t, index);
                if (step > 1) {
                    from = v;
                    to = max;
                } else {
                    set.add(v);
                    continue;
                }
            }
            for (int v = from; v <= to; v += step) {
                set.add(v);
            }
        }
        if (set.isEmpty()) {
            throw new IllegalArgumentException("非法 Cron 字段：" + field);
        }
        return set;
    }

    private int parseValue(String v, int index) {
        if (index == 4) {
            for (int i = 0; i < MONTH_NAMES.length; i++) {
                if (MONTH_NAMES[i].equals(v)) {
                    return i + 1;
                }
            }
        }
        if (index == 5) {
            for (int i = 1; i < DOW_NAMES.length; i++) {
                if (DOW_NAMES[i].equals(v)) {
                    return i;
                }
            }
        }
        try {
            return Integer.parseInt(v);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("非法 Cron 值：" + v);
        }
    }

    /** 计算 base 之后的下一次触发时间。 */
    public Date nextAfter(Date base) {
        Calendar cal = Calendar.getInstance();
        cal.setTime(base);
        cal.set(Calendar.MILLISECOND, 0);
        cal.add(Calendar.SECOND, 1);

        Calendar dayCal = Calendar.getInstance();
        dayCal.set(Calendar.MILLISECOND, 0);

        for (int d = 0; d < 800; d++) {
            dayCal.setTime(cal.getTime());
            dayCal.add(Calendar.DAY_OF_MONTH, d);
            int month = dayCal.get(Calendar.MONTH) + 1;
            if (!fields.get(4).contains(month)) {
                continue;
            }
            int dom = dayCal.get(Calendar.DAY_OF_MONTH);
            int ourDow = ourDow(dayCal.get(Calendar.DAY_OF_WEEK));
            boolean domOk = fields.get(3).contains(dom);
            boolean dowOk = fields.get(5).contains(ourDow);
            boolean dayMatch;
            if (domRestricted && dowRestricted) {
                dayMatch = domOk || dowOk;      // 标准 Cron 语义：两者都受限时取并集
            } else if (dowRestricted) {
                dayMatch = dowOk;
            } else {
                dayMatch = !domRestricted || domOk;
            }
            if (!dayMatch) {
                continue;
            }
            for (int h : fields.get(2)) {
                for (int mi : fields.get(1)) {
                    for (int s : fields.get(0)) {
                        Calendar cand = Calendar.getInstance();
                        cand.set(dayCal.get(Calendar.YEAR), dayCal.get(Calendar.MONTH),
                                dayCal.get(Calendar.DAY_OF_MONTH), h, mi, s);
                        cand.set(Calendar.MILLISECOND, 0);
                        if (cand.getTime().after(cal.getTime())) {
                            return cand.getTime();
                        }
                    }
                }
            }
        }
        return null;
    }

    private int ourDow(int calendarDow) {
        // Calendar: SUN=1 ... SAT=7；转换为 1=周一 ... 7=周日
        return calendarDow == Calendar.SUNDAY ? 7 : calendarDow - 1;
    }

    /** 便捷方法：计算下次触发时间，非法表达式返回 null。 */
    public static Date next(String expression, Date base) {
        try {
            return new CronEngine(expression).nextAfter(base);
        } catch (Exception e) {
            System.err.println("[CronEngine] " + e.getMessage());
            return null;
        }
    }
}
