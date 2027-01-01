package com.community.engine;

import com.community.dao.CanteenDao;
import com.community.dao.DailyReportDao;
import com.community.dao.ElderlyDao;
import com.community.entity.Elderly;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 老人专属智能日报引擎：
 * 1) 按 elderly_id + 日期汇总平安守护、健康用药、食堂消费/预约、养老服务、活动报名等事实；
 * 2) 规则引擎判定风险等级、状态标签、智能建议与明日提醒，并生成模板摘要；
 * 3) 配置大模型时仅对摘要做自然语言润色（脱敏事实、校验数字防编造），失败或未配置时回退模板；
 * 4) 结果落库 elderly_daily_report（同一老人同一天唯一），当天日报每次实时重建以反映最新订单/健康等数据，历史日报直接复用。
 */
public class DailyReportService {

    private final DailyReportDao dao = new DailyReportDao();
    private final ElderlyDao elderlyDao = new ElderlyDao();
    private final CanteenDao canteenDao = new CanteenDao();

    private final String llmUrl;
    private final String llmKey;
    private final String llmModel;

    public DailyReportService(String llmUrl, String llmKey, String llmModel) {
        this.llmUrl = trim(llmUrl);
        this.llmKey = trim(llmKey);
        this.llmModel = trim(llmModel).isEmpty() ? "gpt-4o-mini" : trim(llmModel);
    }

    public boolean llmEnabled() {
        return !llmKey.isEmpty();
    }

    /** 获取日报：当天每次实时重建（保证刚下的订单、健康记录等立即体现），历史日期已有结果直接复用、缺失时补生成并落库。 */
    public JSONObject getReport(long elderlyId, String elderlyName, String relation, String date) {
        String today = fmt(new Date(), "yyyy-MM-dd");
        Map<String, Object> existing = dao.findReport(elderlyId, date);
        boolean isToday = date.equals(today);
        if (existing != null && !isToday) {
            return toApiJson(existing, elderlyId, elderlyName, relation);
        }
        // 聚合前先把超过取餐时段仍未核销的预约记为爽约，保证日报里的消费/服务数据准确
        try {
            canteenDao.markNoShowExpired();
        } catch (Exception ignored) {
            // 预约表尚未升级时不影响日报其它模块
        }
        Map<String, Object> built = build(elderlyId, date, isToday);
        if (built == null) {
            return null;
        }
        JSONArray tags = (JSONArray) built.get("tags");
        JSONObject consumption = (JSONObject) built.get("consumption");
        JSONObject service = (JSONObject) built.get("service");
        JSONArray advice = (JSONArray) built.get("advice");
        JSONArray todos = (JSONArray) built.get("todos");
        JSONObject snapshot = new JSONObject();
        snapshot.put("basis", built.get("basis"));
        dao.upsertReport(elderlyId, date,
                String.valueOf(built.get("riskLevel")),
                String.valueOf(built.get("summary")),
                tags.toString(), consumption.toString(), service.toString(),
                advice.toString(), todos.toString(), snapshot.toString(),
                String.valueOf(built.get("source")),
                String.valueOf(built.get("model") == null ? "" : built.get("model")));
        Map<String, Object> saved = dao.findReport(elderlyId, date);
        if (saved != null) {
            return toApiJson(saved, elderlyId, elderlyName, relation);
        }
        return null;
    }

    // ==================== 日报构建 ====================

    private Map<String, Object> build(long elderlyId, String date, boolean isToday) {
        Elderly e = elderlyDao.findById(elderlyId);
        if (e == null) {
            return null;
        }
        Long elderUserObj = dao.findUserIdByPhone(e.phone);
        long elderUserId = elderUserObj == null ? 0L : elderUserObj;

        // ---------- 平安守护 ----------
        List<Map<String, Object>> calls = dao.listCalls(elderlyId, date);
        List<Map<String, Object>> events = dao.listEvents(elderlyId, date);
        List<Map<String, Object>> tickets = dao.listTickets(elderlyId, date);
        List<Map<String, Object>> falls = dao.listFallEvents(elderlyId, date);

        JSONArray basis = new JSONArray();
        boolean anyAnswered = false;
        boolean anyMissed = false;
        String answeredTime = "";
        String answeredJudged = "";
        int callAbnormalCount = 0;
        for (Map<String, Object> c : calls) {
            String at = str(c.get("answer_type"));
            String judged = str(c.get("judged_status"));
            boolean answered = !at.isEmpty() && !"未接".equals(at) && !"未接听".equals(at);
            if (answered) {
                if (!anyAnswered) {
                    answeredTime = str(c.get("call_time"));
                    answeredJudged = judged;
                }
                anyAnswered = true;
            } else if ("未接".equals(at) || "未接听".equals(at)) {
                anyMissed = true;
            }
            if ("关注".equals(judged) || "无回应".equals(judged) || "紧急".equals(judged)) {
                callAbnormalCount++;
            }
            basis.put("问安：" + str(c.get("call_time")) + " " + (at.isEmpty() ? "未记录方式" : at)
                    + (judged.isEmpty() ? "" : " · " + judged));
        }

        int todayEventMaxLevel = 0;
        int todayAbnormalEvents = 0;
        int openEvents = 0;
        int pendingReceipt = 0;
        for (Map<String, Object> ev : events) {
            boolean todayFlag = flag(ev.get("created_today"));
            String st = str(ev.get("status"));
            int lv = num(ev.get("level"));
            boolean open = !"已关闭".equals(st) && !"已过期".equals(st);
            if (open) {
                openEvents++;
            }
            if ("待回执".equals(st)) {
                pendingReceipt++;
            }
            if (todayFlag) {
                if (lv > todayEventMaxLevel) {
                    todayEventMaxLevel = lv;
                }
                if (lv > 1) {
                    todayAbnormalEvents++;
                }
            }
            if (todayFlag || open) {
                basis.put("事件：" + str(ev.get("created_at")) + " "
                        + clip(str(ev.get("trigger_condition")), 50) + "（" + st + "）");
            }
        }

        int openTickets = 0;
        for (Map<String, Object> t : tickets) {
            String st = str(t.get("status"));
            if ("未闭环".equals(st)) {
                openTickets++;
            }
            basis.put("急救工单：" + str(t.get("created_at")) + " "
                    + clip(str(t.get("trigger_desc")), 40) + "（" + st + "）");
        }

        int activeFalls = 0;
        for (Map<String, Object> f : falls) {
            String st = str(f.get("status"));
            if (!"已排除".equals(st)) {
                activeFalls++;
                basis.put("跌倒检测：" + str(f.get("created_time")) + " " + st + " "
                        + str(f.get("verify_result")));
            }
        }

        // ---------- 健康指标 ----------
        List<Map<String, Object>> metrics = dao.listHealthMetrics(elderlyId, date);
        Map<String, Object> lastBp = null;
        Map<String, Object> lastGlucose = null;
        int abnormalMetrics = 0;
        List<String> abnormalHealthDesc = new ArrayList<String>();
        for (Map<String, Object> m : metrics) {
            String type = str(m.get("metric_type"));
            int ab = num(m.get("abnormal"));
            if ("血压".equals(type)) {
                lastBp = m;
            } else if ("血糖".equals(type)) {
                lastGlucose = m;
            }
            boolean abn = ab != 0;
            if (abn) {
                abnormalMetrics++;
                String desc = str(m.get("abnormal_desc"));
                abnormalHealthDesc.add(type + (desc.isEmpty() ? "异常" : "：" + desc));
            }
            String abText = ab == 0 ? "正常" : (ab == 1 ? "偏高" : "异常");
            String desc = str(m.get("abnormal_desc"));
            basis.put(type + "：" + str(m.get("measure_time")) + " " + metricText(m)
                    + "（" + (abn && !desc.isEmpty() ? desc : abText) + "）");
        }

        // ---------- 用药提醒 ----------
        List<Map<String, Object>> alarms = dao.listMedicineAlarms(elderlyId);
        List<String> medPending = new ArrayList<String>();
        List<String> medConfirmed = new ArrayList<String>();
        List<String> alarmBriefs = new ArrayList<String>();
        for (Map<String, Object> a : alarms) {
            String fired = str(a.get("last_fired_date"));
            String conf = str(a.get("confirmed_at"));
            boolean confirmed = fired.startsWith(date) || conf.startsWith(date);
            String name = str(a.get("medicine_name"));
            if (name.isEmpty()) {
                name = "吃药";
            }
            String time = str(a.get("alarm_time"));
            String brief = name + "（" + time + "）";
            if (confirmed) {
                medConfirmed.add(brief);
            } else {
                medPending.add(brief);
            }
            alarmBriefs.add(time + " " + name);
            basis.put("吃药：" + time + " " + name + (confirmed ? " 已确认" : " 待确认"));
        }
        long reminderUnconfirmed = dao.countUnconfirmedReminderTasks(elderlyId, date);

        // ---------- 食堂订单 / 预约 ----------
        List<Map<String, Object>> orderRows = dao.listCanteenOrders(elderlyId, elderUserId, date);
        JSONArray ordersJson = new JSONArray();
        double orderPaidAmount = 0;
        double unpaidAmount = 0;
        List<String> orderBriefs = new ArrayList<String>();
        for (Map<String, Object> o : orderRows) {
            long oid = toLong(o.get("id"));
            List<Map<String, Object>> itemRows = dao.canteenItems(oid);
            JSONArray itemsJson = new JSONArray();
            StringBuilder dishes = new StringBuilder();
            for (Map<String, Object> it : itemRows) {
                int qty = num(it.get("quantity"));
                String dn = str(it.get("dish_name"));
                if (dishes.length() > 0) {
                    dishes.append("、");
                }
                dishes.append(dn).append("×").append(qty);
                JSONObject ij = new JSONObject();
                ij.put("dishName", dn);
                ij.put("quantity", qty);
                ij.put("price", dbl(it.get("price")));
                ij.put("amount", dbl(it.get("amount")));
                itemsJson.put(ij);
            }
            double amt = dbl(o.get("total_amount"));
            String payStatus = str(o.get("pay_status"));
            String status = str(o.get("status"));
            boolean paid = "已支付".equals(payStatus);
            boolean canceled = "已取消".equals(status);
            if (paid && !canceled) {
                orderPaidAmount += amt;
            } else if (!paid && !canceled) {
                unpaidAmount += amt;
            }
            String orderType = str(o.get("order_type"));
            JSONObject oj = new JSONObject();
            oj.put("id", oid);
            oj.put("orderNo", str(o.get("order_no")));
            oj.put("orderType", orderType);
            oj.put("orderTypeText", "DELIVERY".equals(orderType) ? "送餐上门" : "到店就餐");
            oj.put("mealTime", str(o.get("meal_time")));
            oj.put("slotTime", str(o.get("slot_time")));
            oj.put("items", itemsJson);
            oj.put("amount", round2(amt));
            oj.put("payStatus", payStatus);
            oj.put("status", status);
            oj.put("createdTime", str(o.get("created_time")));
            oj.put("paid", paid);
            ordersJson.put(oj);
            basis.put("食堂订单：" + str(o.get("created_time")) + " " + str(o.get("meal_time")) + " "
                    + dishes + " ¥" + money(amt) + " " + payStatus + " · " + status);
            if (!canceled) {
                orderBriefs.add(str(o.get("meal_time")) + "点了" + dishes + "，共 ¥" + money(amt)
                        + "（" + payStatus + " · " + status + "）");
            }
        }

        List<Map<String, Object>> reserveRows = dao.listCanteenReservations(elderlyId, elderUserId, date);
        JSONArray reservationsJson = new JSONArray();
        double reservePickedAmount = 0;
        int reserveActive = 0;
        int reservePicked = 0;
        int reserveNoShow = 0;
        String firstReserveSummary = "";
        for (Map<String, Object> r : reserveRows) {
            String status = str(r.get("status"));
            String dish = str(r.get("dish_name"));
            int qty = num(r.get("qty"));
            double amt = dbl(r.get("amount"));
            if ("已核销".equals(status)) {
                reservePickedAmount += amt;
                reservePicked++;
            } else if ("已预约".equals(status)) {
                reserveActive++;
            } else if ("已爽约".equals(status)) {
                reserveNoShow++;
            }
            JSONObject rj = new JSONObject();
            rj.put("id", toLong(r.get("id")));
            rj.put("reservationNo", str(r.get("reservation_no")));
            rj.put("dishName", dish);
            rj.put("mealType", str(r.get("meal_type")));
            rj.put("quantity", qty);
            rj.put("unitPrice", round2(dbl(r.get("unit_price"))));
            rj.put("amount", round2(amt));
            rj.put("status", status);
            rj.put("pickupStart", str(r.get("pickup_start")));
            rj.put("pickupEnd", str(r.get("pickup_end")));
            reservationsJson.put(rj);
            basis.put("食堂预约：" + dish + "×" + qty + (str(r.get("pickup_start")).isEmpty() ? ""
                    : " " + str(r.get("pickup_start")) + "-" + str(r.get("pickup_end"))) + " " + status);
            if (!"已取消".equals(status) && firstReserveSummary.isEmpty()) {
                firstReserveSummary = "食堂预约" + dish + "×" + qty + "（" + status + "）";
            }
        }
        double totalConsumption = round2(orderPaidAmount + reservePickedAmount);
        unpaidAmount = round2(unpaidAmount);
        JSONObject consumption = new JSONObject();
        consumption.put("orders", ordersJson);
        consumption.put("reservations", reservationsJson);
        consumption.put("orderPaidAmount", round2(orderPaidAmount));
        consumption.put("reserveAmount", round2(reservePickedAmount));
        consumption.put("unpaidAmount", unpaidAmount);
        consumption.put("totalAmount", totalConsumption);

        // ---------- 养老服务预约 ----------
        List<Map<String, Object>> visits = dao.listNursingVisits(elderlyId, elderUserId, date);
        JSONArray nursingJson = new JSONArray();
        List<String> nursingBriefs = new ArrayList<String>();
        for (Map<String, Object> v : visits) {
            String status = str(v.get("status"));
            String serviceName = str(v.get("service_name"));
            String serveMode = str(v.get("serve_mode"));
            String timeSlot = str(v.get("time_slot"));
            String serviceDate = str(v.get("service_date"));
            String endDate = str(v.get("end_date"));
            JSONObject nj = new JSONObject();
            nj.put("id", toLong(v.get("id")));
            nj.put("serviceName", serviceName);
            nj.put("serveMode", serveMode);
            nj.put("serviceDate", serviceDate);
            nj.put("endDate", endDate);
            nj.put("timeSlot", timeSlot);
            nj.put("status", status);
            nj.put("rating", v.get("rating") == null ? 0 : num(v.get("rating")));
            nj.put("evaluate", str(v.get("evaluate")));
            nursingJson.put(nj);
            String span = endDate.isEmpty() || endDate.equals(serviceDate) ? serviceDate : serviceDate + " 至 " + endDate;
            basis.put("养老预约：" + serviceName + "（" + serveMode + "）" + span + " " + timeSlot + " " + status);
            String brief = "养老预约" + serviceName + "（" + serveMode + "）" + timeSlot + " " + status;
            if (!brief.isEmpty()) {
                nursingBriefs.add(brief);
            }
        }

        // ---------- 活动报名 ----------
        List<Map<String, Object>> acts = dao.listActivitySignups(elderlyId, elderUserId, date);
        JSONArray activitiesJson = new JSONArray();
        List<String> activityBriefs = new ArrayList<String>();
        for (Map<String, Object> a : acts) {
            boolean signedToday = flag(a.get("signed_today"));
            boolean startsToday = flag(a.get("starts_today"));
            String title = str(a.get("title"));
            String place = str(a.get("place"));
            String startTime = str(a.get("start_time"));
            String startHm = str(a.get("start_hm"));
            String status = str(a.get("status"));
            String signinStatus = str(a.get("signin_status"));
            JSONObject aj = new JSONObject();
            aj.put("id", toLong(a.get("id")));
            aj.put("title", title);
            aj.put("place", place);
            aj.put("startTime", startTime);
            aj.put("startHm", startHm);
            aj.put("status", status);
            aj.put("signinStatus", signinStatus);
            aj.put("signedToday", signedToday);
            aj.put("startsToday", startsToday);
            activitiesJson.put(aj);
            basis.put("活动报名：" + title + " " + startTime + " " + status + " " + signinStatus);
            if (signedToday) {
                activityBriefs.add("活动报名「" + title + "」" + startTime + "（已报名）");
            } else if (startsToday) {
                activityBriefs.add("今天有活动「" + title + "」" + startHm + (signinStatus.isEmpty() ? "" : "，" + signinStatus));
            }
        }
        JSONObject service = new JSONObject();
        service.put("nursing", nursingJson);
        service.put("activities", activitiesJson);

        // ---------- 风险等级 ----------
        boolean hasAlert = openTickets > 0 || todayEventMaxLevel >= 4 || "紧急".equals(answeredJudged);
        boolean needsAttention = hasAlert || openEvents > 0 || todayAbnormalEvents > 0 || activeFalls > 0
                || callAbnormalCount > 0 || abnormalMetrics > 0 || (!anyAnswered && anyMissed);
        String riskLevel = hasAlert ? "有异常" : (needsAttention ? "需关注" : "平稳");

        // ---------- 今日状态标签 ----------
        JSONArray tags = new JSONArray();

        JSONObject guardianTag = new JSONObject();
        guardianTag.put("key", "guardian");
        guardianTag.put("label", "问安");
        if (anyAnswered) {
            String st = "ok";
            String text = "已接通";
            if ("紧急".equals(answeredJudged)) {
                st = "alert";
                text = "已接通·紧急";
            } else if ("关注".equals(answeredJudged) || "无回应".equals(answeredJudged)) {
                st = "warn";
                text = "已接通·" + answeredJudged;
            }
            guardianTag.put("state", st);
            guardianTag.put("text", text);
        } else if (anyMissed) {
            guardianTag.put("state", "warn");
            guardianTag.put("text", "未接通");
        } else {
            guardianTag.put("state", "pending");
            guardianTag.put("text", isToday ? "待问安" : "未问安");
        }
        tags.put(guardianTag);

        JSONObject healthTag = new JSONObject();
        healthTag.put("key", "health");
        if (lastBp != null) {
            int ab = num(lastBp.get("abnormal"));
            String desc = str(lastBp.get("abnormal_desc"));
            healthTag.put("label", "血压");
            healthTag.put("text", ab == 0 ? metricText(lastBp)
                    : (desc.isEmpty() ? (ab == 1 ? "偏高 " : "异常 ") + metricText(lastBp) : desc));
            healthTag.put("state", ab == 0 ? "ok" : "warn");
        } else if (lastGlucose != null) {
            int ab = num(lastGlucose.get("abnormal"));
            String desc = str(lastGlucose.get("abnormal_desc"));
            healthTag.put("label", "血糖");
            healthTag.put("text", ab == 0 ? metricText(lastGlucose)
                    : (desc.isEmpty() ? "偏高 " + metricText(lastGlucose) : desc));
            healthTag.put("state", ab == 0 ? "ok" : "warn");
        } else {
            healthTag.put("label", "血压");
            healthTag.put("text", "未记录");
            healthTag.put("state", "pending");
        }
        tags.put(healthTag);

        JSONObject medTag = new JSONObject();
        medTag.put("key", "medicine");
        medTag.put("label", "用药");
        if (alarms.isEmpty() && reminderUnconfirmed == 0) {
            medTag.put("state", "pending");
            medTag.put("text", "未设置");
        } else if (medPending.isEmpty() && reminderUnconfirmed == 0) {
            medTag.put("state", "ok");
            medTag.put("text", "已确认");
        } else {
            medTag.put("state", "warn");
            medTag.put("text", "待确认");
        }
        tags.put(medTag);

        JSONObject safetyTag = new JSONObject();
        safetyTag.put("key", "safety");
        safetyTag.put("label", "异常");
        if (openTickets > 0) {
            safetyTag.put("state", "alert");
            safetyTag.put("text", openTickets + " 项急救待闭环");
        } else if (todayEventMaxLevel >= 4) {
            safetyTag.put("state", "alert");
            safetyTag.put("text", "紧急事件");
        } else if (todayAbnormalEvents > 0) {
            safetyTag.put("state", "warn");
            safetyTag.put("text", todayAbnormalEvents + " 条异常");
        } else if (activeFalls > 0) {
            safetyTag.put("state", "warn");
            safetyTag.put("text", "跌倒待核实");
        } else if (openEvents > 0) {
            safetyTag.put("state", "warn");
            safetyTag.put("text", openEvents + " 项待处理");
        } else {
            safetyTag.put("state", "ok");
            safetyTag.put("text", "无");
        }
        tags.put(safetyTag);

        // ---------- 明日提醒 ----------
        JSONArray todos = new JSONArray();
        String nextDate = addDays(date, 1);
        List<Map<String, Object>> tomorrowVisits = dao.listNursingVisitsOn(elderlyId, elderUserId, nextDate, true);
        for (Map<String, Object> v : tomorrowVisits) {
            todos.put("明天 " + str(v.get("time_slot")) + " 有" + str(v.get("service_name"))
                    + "（" + str(v.get("serve_mode")) + "），请提前做好准备。");
        }
        List<Map<String, Object>> tomorrowActs = dao.listActivitySignupsOn(elderlyId, elderUserId, nextDate);
        for (Map<String, Object> a : tomorrowActs) {
            String place = str(a.get("place"));
            todos.put("明天 " + str(a.get("start_hm")) + " 有社区活动「" + str(a.get("title")) + "」"
                    + (place.isEmpty() ? "" : "（" + place + "）") + "，记得参加。");
        }
        if (!alarmBriefs.isEmpty()) {
            todos.put("明天用药：" + join(alarmBriefs, "、") + "，记得按时服用并确认。");
        }

        // ---------- 智能建议 ----------
        String dayWord = isToday ? "今天" : "当天";
        List<String> adviceList = new ArrayList<String>();
        if (hasAlert) {
            adviceList.add(dayWord + "有紧急或未闭环事项，请及时联系社区网格员确认处理进度。");
        } else if (openEvents > 0 || pendingReceipt > 0) {
            adviceList.add("还有 " + Math.max(openEvents, pendingReceipt)
                    + " 项事件在跟进中，请保持电话畅通，社区网格员会及时联系。");
        }
        if (!anyAnswered && anyMissed) {
            adviceList.add(dayWord + "问安未接通，建议联系老人确认情况；如一直联系不上，请联系社区网格员。");
        }
        if (abnormalMetrics > 0) {
            adviceList.add(dayWord + join(abnormalHealthDesc, "、") + "，建议复测并联系网格员或医生。");
        }
        if (!medPending.isEmpty() || reminderUnconfirmed > 0) {
            String names;
            if (!medPending.isEmpty()) {
                names = join(medPending.subList(0, Math.min(2, medPending.size())), "、");
            } else {
                names = reminderUnconfirmed + " 项吃药提醒";
            }
            adviceList.add("还有" + names + "未确认，记得按时服药并确认；家属可电话提醒。");
        }
        if (lastBp == null && lastGlucose == null) {
            adviceList.add(dayWord + "还没有记录血压/血糖，建议方便时测一次。");
        }
        if (unpaidAmount > 0) {
            adviceList.add("食堂有 ¥" + money(unpaidAmount) + " 订单待支付，请及时完成支付。");
        }
        if (adviceList.isEmpty()) {
            adviceList.add(dayWord + "整体平稳，继续保持规律作息和清淡饮食。");
        }
        if (adviceList.size() > 3) {
            adviceList = new ArrayList<String>(adviceList.subList(0, 3));
        }
        JSONArray advice = new JSONArray();
        for (String s : adviceList) {
            advice.put(s);
        }

        // ---------- 模板摘要 ----------
        List<String> parts = new ArrayList<String>();
        parts.add(dayWord + ("有异常".equals(riskLevel) ? "有异常情况，需要及时关注"
                : ("需关注".equals(riskLevel) ? "有需要关注的情况" : "整体平稳")));
        if (anyAnswered) {
            String extra = ("关注".equals(answeredJudged) || "无回应".equals(answeredJudged) || "紧急".equals(answeredJudged))
                    ? "（" + answeredJudged + "）" : "";
            parts.add(periodOf(answeredTime) + "问安已接通" + extra);
        } else if (anyMissed) {
            parts.add(dayWord + "问安未接通");
        } else {
            parts.add(isToday ? "今日尚未问安" : "当日未问安");
        }
        if (openTickets > 0) {
            parts.add("有 " + openTickets + " 项急救工单待闭环");
        } else if (openEvents > 0) {
            parts.add("有 " + openEvents + " 项事件待处理");
        } else if (todayAbnormalEvents > 0) {
            parts.add(dayWord + "有 " + todayAbnormalEvents + " 条异常事件");
        } else if (activeFalls > 0) {
            parts.add("有跌倒检测待核实");
        }
        if (lastBp != null) {
            parts.add("血压 " + metricText(lastBp) + " " + metricStateText(lastBp));
        }
        if (lastGlucose != null) {
            parts.add("血糖 " + metricText(lastGlucose) + " " + metricStateText(lastGlucose));
        }
        if (lastBp == null && lastGlucose == null) {
            parts.add("暂未记录血压");
        }
        if (!alarms.isEmpty()) {
            if (!medPending.isEmpty()) {
                parts.add("还有" + join(medPending.subList(0, Math.min(2, medPending.size())), "、") + "未确认");
            } else if (reminderUnconfirmed > 0) {
                parts.add("还有" + reminderUnconfirmed + "项吃药提醒未确认");
            } else {
                parts.add("用药已确认");
            }
        } else if (reminderUnconfirmed > 0) {
            parts.add("还有" + reminderUnconfirmed + "项吃药提醒未确认");
        }
        if (!orderBriefs.isEmpty()) {
            String s = orderBriefs.get(0);
            if (orderBriefs.size() > 1) {
                s = s + "，另 " + (orderBriefs.size() - 1) + " 笔";
            }
            parts.add(s);
        }
        if (!firstReserveSummary.isEmpty()) {
            parts.add(firstReserveSummary);
        }
        if (orderBriefs.isEmpty() && firstReserveSummary.isEmpty()) {
            parts.add("暂无食堂订餐");
        }
        if (!nursingBriefs.isEmpty()) {
            parts.add(nursingBriefs.get(0));
        }
        if (!activityBriefs.isEmpty()) {
            parts.add(activityBriefs.get(0));
        }
        String templateSummary = clip(join(parts, "；") + "。", 480);

        // ---------- 大模型润色（只改摘要措辞，数字必须来自事实） ----------
        String source = "模板";
        String usedModel = "";
        String summary = templateSummary;
        if (llmEnabled()) {
            try {
                JSONObject facts = new JSONObject();
                facts.put("template", templateSummary);
                facts.put("riskLevel", riskLevel);
                facts.put("callAnswered", anyAnswered);
                facts.put("callJudged", answeredJudged.isEmpty() ? "未判定" : answeredJudged);
                facts.put("callMissed", anyMissed);
                facts.put("openEvents", openEvents);
                facts.put("todayAbnormalEvents", todayAbnormalEvents);
                facts.put("openTickets", openTickets);
                facts.put("bloodPressure", lastBp == null ? "" : metricText(lastBp));
                facts.put("bloodPressureAbnormal", lastBp != null && num(lastBp.get("abnormal")) != 0);
                facts.put("bloodGlucose", lastGlucose == null ? "" : metricText(lastGlucose));
                facts.put("bloodGlucoseAbnormal", lastGlucose != null && num(lastGlucose.get("abnormal")) != 0);
                facts.put("medicinePending", new JSONArray(medPending));
                facts.put("medicineConfirmedCount", medConfirmed.size());
                facts.put("unconfirmedMedicineReminders", reminderUnconfirmed);
                facts.put("orders", ordersJson);
                facts.put("reservations", reservationsJson);
                facts.put("totalCanteenAmount", totalConsumption);
                facts.put("nursing", nursingJson);
                facts.put("activities", activitiesJson);
                String polished = polishSummary(facts);
                if (polished != null && polished.length() >= 8 && polished.length() <= 280
                        && numbersAllowed(polished, facts.toString())) {
                    summary = polished;
                    source = "AI";
                    usedModel = llmModel;
                }
            } catch (Exception ignored) {
                // 大模型异常时保持模板摘要
            }
        }

        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("riskLevel", riskLevel);
        result.put("summary", summary);
        result.put("tags", tags);
        result.put("consumption", consumption);
        result.put("service", service);
        result.put("advice", advice);
        result.put("todos", todos);
        result.put("basis", basis);
        result.put("source", source);
        result.put("model", usedModel);
        return result;
    }

    // ==================== 大模型（OpenAI 兼容） ====================

    private static final String SYSTEM_DAILY = "你是幸福里社区养老服务的日报助手，面向老人和家属。"
            + "请把给定的【模板日报】改写得更自然、温和、通俗，控制在 2-4 句话、160 字以内。"
            + "必须只使用事实数据中已有的内容：不得新增或改动金额、菜名、数量、药品、时间、服务名称等任何信息，"
            + "不得编造未发生的事，不做疾病诊断和用药建议，不改变风险结论。"
            + "只输出改写后的日报正文，不要标题、不要分点、不要解释。";

    private String polishSummary(JSONObject facts) {
        try {
            JSONArray messages = new JSONArray();
            JSONObject sys = new JSONObject();
            sys.put("role", "system");
            sys.put("content", SYSTEM_DAILY);
            messages.put(sys);
            JSONObject user = new JSONObject();
            user.put("role", "user");
            user.put("content", "以下是脱敏后的日报事实数据（JSON）：\n" + facts.toString());
            messages.put(user);

            JSONObject body = new JSONObject();
            body.put("model", llmModel);
            body.put("messages", messages);
            body.put("temperature", 0.3);
            body.put("max_tokens", 400);

            String url = llmUrl;
            if (!url.endsWith("/chat/completions")) {
                url = url.endsWith("/") ? url + "chat/completions" : url + "/chat/completions";
            }
            HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(15000);
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            conn.setRequestProperty("Authorization", "Bearer " + llmKey);
            conn.setDoOutput(true);
            OutputStream os = conn.getOutputStream();
            os.write(body.toString().getBytes(StandardCharsets.UTF_8));
            os.close();
            int code = conn.getResponseCode();
            InputStream in = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
            if (in == null) {
                return null;
            }
            BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            StringBuilder resp = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) {
                resp.append(line);
            }
            br.close();
            if (code >= 400) {
                return null;
            }
            JSONObject o = new JSONObject(resp.toString());
            JSONArray choices = o.optJSONArray("choices");
            if (choices == null || choices.length() == 0) {
                return null;
            }
            JSONObject msg = choices.getJSONObject(0).optJSONObject("message");
            if (msg == null) {
                return null;
            }
            String text = msg.optString("content", "").trim();
            text = text.replaceAll("^[\"“]+|[\"”]+$", "").replaceAll("\\s+", "");
            return text;
        } catch (Exception e) {
            return null;
        }
    }

    /** 校验大模型输出里的数字全部来自事实/模板，避免编造金额、数量、时间等。 */
    private static boolean numbersAllowed(String output, String facts) {
        Set<String> allowed = new HashSet<String>();
        Matcher m = Pattern.compile("\\d+(?:\\.\\d+)?").matcher(facts);
        while (m.find()) {
            allowed.add(m.group());
        }
        Matcher mo = Pattern.compile("\\d+(?:\\.\\d+)?").matcher(output);
        while (mo.find()) {
            if (!allowed.contains(mo.group())) {
                return false;
            }
        }
        return true;
    }

    // ==================== 输出 & 工具 ====================

    private JSONObject toApiJson(Map<String, Object> row, long elderlyId, String elderlyName, String relation) {
        JSONObject o = new JSONObject();
        o.put("elderlyId", elderlyId);
        o.put("elderlyName", elderlyName == null ? "" : elderlyName);
        o.put("relation", relation == null ? "" : relation);
        o.put("reportDate", str(row.get("report_date")));
        o.put("riskLevel", str(row.get("risk_level")));
        o.put("summary", str(row.get("summary")));
        o.put("tags", parseArray(str(row.get("status_json"))));
        o.put("consumption", parseObject(str(row.get("consumption_json"))));
        o.put("service", parseObject(str(row.get("service_json"))));
        o.put("advice", parseArray(str(row.get("advice_json"))));
        o.put("todos", parseArray(str(row.get("todos_json"))));
        JSONObject snapshot = parseObject(str(row.get("snapshot_json")));
        JSONArray basis = snapshot.optJSONArray("basis");
        o.put("basis", basis == null ? new JSONArray() : basis);
        o.put("generatedBy", "AI".equals(str(row.get("source"))) ? "AI" : "模板");
        o.put("model", str(row.get("model")));
        o.put("generatedAt", str(row.get("generated_at")));
        return o;
    }

    private static JSONArray parseArray(String s) {
        try {
            return s == null || s.trim().isEmpty() ? new JSONArray() : new JSONArray(s);
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    private static JSONObject parseObject(String s) {
        try {
            return s == null || s.trim().isEmpty() ? new JSONObject() : new JSONObject(s);
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    private static String metricText(Map<String, Object> m) {
        String type = str(m.get("metric_type"));
        if ("血压".equals(type)) {
            return num(m.get("systolic")) + "/" + num(m.get("diastolic"));
        }
        return String.format(Locale.ROOT, "%.1f", dbl(m.get("glucose"))) + " mmol/L";
    }

    private static String metricStateText(Map<String, Object> m) {
        int ab = num(m.get("abnormal"));
        String desc = str(m.get("abnormal_desc"));
        if (ab == 0) {
            return "正常";
        }
        return desc.isEmpty() ? (ab == 1 ? "偏高" : "异常") : desc;
    }

    private static String periodOf(String hm) {
        try {
            int hour = Integer.parseInt(hm.split(":")[0]);
            if (hour < 12) {
                return "上午";
            }
            if (hour < 18) {
                return "下午";
            }
            return "晚上";
        } catch (Exception e) {
            return "今日";
        }
    }

    private static String join(List<String> list, String sep) {
        StringBuilder sb = new StringBuilder();
        for (String s : list) {
            if (s == null || s.isEmpty()) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(sep);
            }
            sb.append(s);
        }
        return sb.toString();
    }

    private static String addDays(String date, int days) {
        try {
            Calendar c = Calendar.getInstance();
            c.setTime(new SimpleDateFormat("yyyy-MM-dd").parse(date));
            c.add(Calendar.DAY_OF_MONTH, days);
            return new SimpleDateFormat("yyyy-MM-dd").format(c.getTime());
        } catch (Exception e) {
            return date;
        }
    }

    private static String fmt(Date d, String pattern) {
        return new SimpleDateFormat(pattern).format(d);
    }

    private static String clip(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() > max ? s.substring(0, max) + "…" : s;
    }

    private static String money(double v) {
        return String.format(Locale.ROOT, "%.2f", v);
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private static boolean flag(Object v) {
        if (v instanceof Boolean) {
            return (Boolean) v;
        }
        if (v instanceof Number) {
            return ((Number) v).intValue() != 0;
        }
        String s = String.valueOf(v);
        return "1".equals(s) || "true".equalsIgnoreCase(s);
    }

    private static int num(Object v) {
        if (v instanceof Number) {
            return ((Number) v).intValue();
        }
        try {
            return (int) Double.parseDouble(String.valueOf(v));
        } catch (Exception e) {
            return 0;
        }
    }

    private static long toLong(Object v) {
        if (v instanceof Number) {
            return ((Number) v).longValue();
        }
        try {
            return Long.parseLong(String.valueOf(v));
        } catch (Exception e) {
            return 0L;
        }
    }

    private static double dbl(Object v) {
        if (v instanceof Number) {
            return ((Number) v).doubleValue();
        }
        try {
            return Double.parseDouble(String.valueOf(v));
        } catch (Exception e) {
            return 0.0;
        }
    }

    private static String str(Object v) {
        return v == null ? "" : String.valueOf(v).trim();
    }

    private static String trim(String s) {
        return s == null ? "" : s.trim();
    }
}
