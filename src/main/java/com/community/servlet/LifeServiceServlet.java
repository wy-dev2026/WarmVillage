package com.community.servlet;

import com.community.dao.LifeDao;
import com.community.util.WebUtil;
import org.json.JSONArray;
import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 社区直办工单：一句话识别（AI 规则）、直接提交需求、我的工单、
 * 管理端工单列表与「社区治理 · 问题清单」统计。
 */
@WebServlet({"/api/life/ai", "/api/life/options", "/api/life/requests",
        "/api/life/request", "/api/life/detail", "/api/life/move", "/api/life/dashboard"})
public class LifeServiceServlet extends BaseServlet {

    private final LifeDao dao = new LifeDao();

    private static final Map<String, String> TYPE_NAME = new LinkedHashMap<String, String>();
    private static final Map<String, String> STATUS_NAME = new HashMap<String, String>();
    private static final Map<String, Integer> SLA = new HashMap<String, Integer>();
    private static final Map<String, String[]> TYPE_WORDS = new LinkedHashMap<String, String[]>();

    /** 居民端「直接提交需求」展示顺序（社区直办五类） */
    private static final String[] TYPE_ORDER = {"REPAIR", "ENV", "HELP", "GOV", "SAFE"};

    static {
        TYPE_NAME.put("MEAL", "助餐");
        TYPE_NAME.put("REPAIR", "报修类");
        TYPE_NAME.put("ENV", "环境类");
        TYPE_NAME.put("HELP", "帮扶类");
        TYPE_NAME.put("GOV", "政务协助");
        TYPE_NAME.put("SAFE", "安全类");
        TYPE_NAME.put("ERRAND", "代办");
        TYPE_NAME.put("HAZARD", "隐患");
        TYPE_NAME.put("CARE", "平安守护");

        STATUS_NAME.put("PENDING", "待处理");
        STATUS_NAME.put("ACCEPTED", "已接单");
        STATUS_NAME.put("ONSITE", "已上门");
        STATUS_NAME.put("FIXING", "处理中");
        STATUS_NAME.put("DELIVERING", "配送中");
        STATUS_NAME.put("DELIVERED", "已送达");
        STATUS_NAME.put("WAIT_CONFIRM", "待确认");
        STATUS_NAME.put("DONE", "已闭环");
        STATUS_NAME.put("CANCELLED", "已取消");
        STATUS_NAME.put("REJECTED", "已驳回");
        STATUS_NAME.put("CHECKED", "已核查");
        STATUS_NAME.put("WAIT_RECHECK", "待复查");
        STATUS_NAME.put("NORMAL", "正常");
        STATUS_NAME.put("NOANSWER", "未接通");
        STATUS_NAME.put("ESCALATED", "已升级家属");
        STATUS_NAME.put("VISIT", "已派上门");
        STATUS_NAME.put("SAFE", "确认安全");
        STATUS_NAME.put("NEED120", "建议转120");

        SLA.put("MEAL", 1);
        SLA.put("REPAIR", 24);
        SLA.put("ENV", 48);
        SLA.put("HELP", 48);
        SLA.put("GOV", 72);
        SLA.put("SAFE", 12);
        SLA.put("ERRAND", 48);
        SLA.put("HAZARD", 72);
        SLA.put("CARE", 1);

        TYPE_WORDS.put("REPAIR", new String[]{"修", "坏", "漏", "堵", "不亮", "跳闸", "水管", "龙头", "电路", "空调", "洗衣机", "电梯", "门禁", "灯"});
        TYPE_WORDS.put("ENV", new String[]{"垃圾", "堆物", "小广告", "广告", "绿化", "噪音", "吵", "宠物", "粪便", "卫生", "异味"});
        TYPE_WORDS.put("HELP", new String[]{"探访", "独居", "纠纷", "调解", "邻里", "帮扶", "照顾", "陪伴"});
        TYPE_WORDS.put("GOV", new String[]{"证明", "居住证", "亲属", "补贴", "医保", "报销", "材料", "政策", "咨询"});
        TYPE_WORDS.put("SAFE", new String[]{"消防", "通道", "电动车", "充电", "反诈", "诈骗", "隐患", "燃气", "漏电"});
    }

    // ---------------- 路由 ----------------

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        String path = req.getServletPath();
        if ("/api/life/ai".equals(path)) {
            ai(req, resp);
        } else if ("/api/life/options".equals(path)) {
            options(req, resp);
        } else if ("/api/life/requests".equals(path)) {
            list(req, resp);
        } else if ("/api/life/detail".equals(path)) {
            detail(req, resp);
        } else if ("/api/life/dashboard".equals(path)) {
            dashboard(req, resp);
        } else {
            fail(resp, 404, "接口不存在");
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        if (!"/api/life/request".equals(req.getServletPath())) {
            fail(resp, 404, "接口不存在");
            return;
        }
        create(req, resp);
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        if (!"/api/life/move".equals(req.getServletPath())) {
            fail(resp, 404, "接口不存在");
            return;
        }
        move(req, resp);
    }

    // ---------------- 一句话识别 ----------------

    private void ai(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String text = WebUtil.param(req, "text", "");
        if (text.isEmpty()) {
            fail(resp, 400, "请输入需求描述");
            return;
        }
        String best = "REPAIR";
        int bestN = 0;
        int total = 0;
        for (Map.Entry<String, String[]> e : TYPE_WORDS.entrySet()) {
            int n = 0;
            for (String w : e.getValue()) {
                if (text.contains(w)) {
                    n++;
                }
            }
            total += n;
            if (n > bestN) {
                bestN = n;
                best = e.getKey();
            }
        }
        double conf = total == 0 ? 0.35 : Math.min(0.95, 0.45 + 0.2 * total);

        JSONObject fields = new JSONObject();
        if ("REPAIR".equals(best)) {
            for (String c : new String[]{"水管", "龙头", "电路", "空调", "洗衣机", "马桶", "灯", "电梯", "门禁"}) {
                if (text.contains(c)) {
                    fields.put("故障类型", c);
                    break;
                }
            }
            fields.put("紧急度", text.contains("急") || text.contains("马上") ? "紧急" : "一般");
        } else if ("ENV".equals(best)) {
            for (String c : new String[]{"垃圾", "堆物", "小广告", "广告", "绿化", "噪音", "宠物", "粪便"}) {
                if (text.contains(c)) {
                    fields.put("环境问题", c);
                    break;
                }
            }
        } else if ("HELP".equals(best)) {
            fields.put("帮扶事项", text.contains("纠纷") || text.contains("调解") ? "邻里纠纷调解" : "独居老人探访");
        } else if ("GOV".equals(best)) {
            String c = "补贴政策咨询";
            if (text.contains("医保") || text.contains("报销")) {
                c = "医保报销材料咨询";
            } else if (text.contains("证明")) {
                c = "证明开具协助";
            }
            fields.put("协助事项", c);
        } else if ("SAFE".equals(best)) {
            for (String c : new String[]{"消防", "电动车", "充电", "反诈", "诈骗", "燃气", "漏电"}) {
                if (text.contains(c)) {
                    fields.put("安全类别", c);
                    break;
                }
            }
            fields.put("紧急度", text.contains("急") || text.contains("马上") ? "紧急" : "一般");
        }

        JSONObject data = new JSONObject();
        data.put("type", best);
        data.put("typeName", typeName(best));
        data.put("confidence", Math.round(conf * 100));
        data.put("fields", fields);
        data.put("raw", text);
        okData(resp, data);
    }

    // ---------------- 表单选项 ----------------

    private void options(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        WebUtil.UserBrief u = currentUser(req);
        String phone = ("ELDER".equals(u.role) || "FAMILY".equals(u.role)) ? u.phone : null;

        JSONArray types = new JSONArray();
        for (String key : TYPE_ORDER) {
            String name = TYPE_NAME.get(key);
            if (name == null) {
                continue;
            }
            JSONObject t = new JSONObject();
            t.put("key", key);
            t.put("name", name);
            types.put(t);
        }
        JSONObject data = new JSONObject();
        data.put("types", types);
        data.put("locations", new JSONArray(dao.distinctAddresses(phone)));
        Long myElderly = dao.firstElderlyIdByPhone(u.phone);
        data.put("elderlyId", myElderly == null ? 0 : myElderly.longValue());
        okData(resp, data);
    }

    // ---------------- 工单列表 ----------------

    private void list(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        WebUtil.UserBrief u = currentUser(req);
        Long reporterId = null;
        if (!isStaff(u.role)) {
            reporterId = u.id;
        }
        String type = WebUtil.param(req, "type", "");
        boolean onlyOpen = "1".equals(WebUtil.param(req, "onlyopen", ""));
        List<Map<String, Object>> rows = dao.listRequests(reporterId, type, onlyOpen);
        decorate(rows);
        okData(resp, new JSONArray(rows));
    }

    // ---------------- 工单详情 ----------------

    private void detail(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        WebUtil.UserBrief u = currentUser(req);
        long id = WebUtil.paramLong(req, "id", 0);
        Map<String, Object> r = dao.findRequest(id);
        if (r == null) {
            fail(resp, 404, "工单不存在");
            return;
        }
        if (!isStaff(u.role) && !String.valueOf(u.id).equals(String.valueOf(r.get("reporter_id")))) {
            fail(resp, 403, "无权查看该工单");
            return;
        }
        decorate(java.util.Collections.singletonList(r));
        String type = String.valueOf(r.get("type"));

        List<Map<String, Object>> kv = new ArrayList<Map<String, Object>>();
        if ("MEAL".equals(type)) {
            Map<String, Object> d = dao.findDetail("life_detail_meal", id);
            if (d != null) {
                kv(kv, "餐次", d.get("meal_type"));
                kv(kv, "用餐日期", d.get("meal_date"));
                kv(kv, "份数", d.get("portions"));
                kv(kv, "忌口", d.get("taboo"));
                kv(kv, "送餐地址", d.get("address"));
            }
        } else if ("REPAIR".equals(type) || "ERRAND".equals(type)
                || "HELP".equals(type) || "GOV".equals(type)) {
            Map<String, Object> d = dao.findDetail("life_detail_repair", id);
            if (d != null) {
                kv(kv, "REPAIR".equals(type) ? "故障类型" : "事项类别", d.get("category"));
                kv(kv, "期望时间", d.get("expect_time"));
            }
        } else if ("HAZARD".equals(type) || "ENV".equals(type) || "SAFE".equals(type)) {
            Map<String, Object> d = dao.findDetail("life_detail_hazard", id);
            if (d != null) {
                kv(kv, "隐患类别", d.get("category"));
                kv(kv, "等级", d.get("level_"));
                kv(kv, "整改期限", d.get("deadline"));
                kv(kv, "复查结论", d.get("recheck"));
            }
        } else if ("CARE".equals(type)) {
            Map<String, Object> d = dao.findDetail("life_care_call", id);
            if (d != null) {
                kv(kv, "呼叫日期", d.get("call_date"));
                kv(kv, "应答结果", d.get("answer"));
                kv(kv, "呼叫次数", d.get("attempt_no"));
                kv(kv, "是否转120", num(d.get("need_120")).intValue() == 1 ? "是" : "否");
            }
        }

        JSONObject data = new JSONObject();
        data.put("request", new JSONObject(r));
        data.put("detail", new JSONArray(kv));
        data.put("logs", new JSONArray(dao.listLogs(id)));
        okData(resp, data);
    }

    // ---------------- 新建工单 ----------------

    private void create(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        WebUtil.UserBrief u = currentUser(req);
        JSONObject b = WebUtil.readJson(req);

        String type = b.optString("type", "REPAIR");
        if (!TYPE_NAME.containsKey(type)) {
            fail(resp, 400, "未知的需求类型");
            return;
        }
        String title = b.optString("title", "").trim();
        if (title.isEmpty()) {
            title = "未命名需求";
        }
        String priority = "URGENT".equals(b.optString("priority", "NORMAL")) ? "URGENT" : "NORMAL";
        String source = b.optString("source", "APP");
        if (source.isEmpty()) {
            source = "APP";
        }
        Long elderlyId = b.optLong("elderlyId", 0);
        if (elderlyId <= 0) {
            elderlyId = dao.firstElderlyIdByPhone(u.phone);
        }
        String address = trimToNull(b.optString("address", ""));
        String point = trimToNull(b.optString("point", ""));

        long rid = dao.insertRequest(type, title, b.optString("content", ""), u.id, elderlyId,
                address, point, "PENDING", "OPEN", priority, source);

        if ("MEAL".equals(type)) {
            dao.addMeal(rid, b.optString("mealDate", ""), b.optString("mealType", "午餐"),
                    b.optInt("portions", 1), b.optString("taboo", ""),
                    address == null ? "" : address);
        } else if ("REPAIR".equals(type) || "ERRAND".equals(type)
                || "HELP".equals(type) || "GOV".equals(type)) {
            dao.addRepair(rid, b.optString("category", ""), b.optString("expectTime", ""));
        } else if ("HAZARD".equals(type) || "ENV".equals(type) || "SAFE".equals(type)) {
            String level = b.optString("level", "一般");
            dao.addHazard(rid, b.optString("category", ""), level, "紧急".equals(level) ? 24 : 72);
        }

        String aiType = b.optString("aiType", "");
        if (!aiType.isEmpty()) {
            dao.addAi(rid, aiType, b.optDouble("aiConf", 0.0), aiType.equals(type) ? null : "改为" + type);
        }
        dao.addLog(rid, "", "PENDING", u.realName == null ? u.username : u.realName,
                "提交需求（来源：" + source + "）");

        JSONObject data = new JSONObject();
        data.put("id", rid);
        okData(resp, data);
    }

    // ---------------- 状态流转 ----------------

    private void move(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN", "GRID")) {
            return;
        }
        WebUtil.UserBrief u = currentUser(req);
        JSONObject b = WebUtil.readJson(req);
        long id = b.optLong("id", 0);
        String to = b.optString("to", "");
        Map<String, Object> r = dao.findRequest(id);
        if (r == null) {
            fail(resp, 404, "工单不存在");
            return;
        }
        String from = String.valueOf(r.get("status"));
        if (!"ACCEPTED".equals(to) && !"DONE".equals(to)) {
            fail(resp, 400, "不支持的状态");
            return;
        }
        if ("ACCEPTED".equals(to) && !"PENDING".equals(from)) {
            fail(resp, 400, "只有待处理工单可以接单");
            return;
        }
        if ("DONE".equals(to) && "DONE".equals(from)) {
            fail(resp, 400, "工单已闭环");
            return;
        }
        dao.updateStatus(id, to, groupOf(to), "DONE".equals(to));
        dao.addLog(id, from, to, u.realName == null ? u.username : u.realName, b.optString("note", ""));
        ok(resp, "已更新为「" + statusLabel(String.valueOf(r.get("type")), to) + "」");
    }

    // ---------------- 治理问题清单 ----------------

    private void dashboard(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN", "GRID")) {
            return;
        }
        List<Map<String, Object>> open = dao.listOpen();
        decorate(open);

        List<Map<String, Object>> overdue = new ArrayList<Map<String, Object>>();
        for (Map<String, Object> r : open) {
            if (Boolean.TRUE.equals(r.get("overdue"))) {
                overdue.add(r);
            }
        }
        int overdueCount = overdue.size();
        List<Map<String, Object>> topOverdue = overdue.size() > 10 ? overdue.subList(0, 10) : overdue;

        List<String> watch = new ArrayList<String>();
        for (Map<String, Object> e : dao.elderlyWithCare()) {
            Object eid = e.get("elderly_id");
            if (eid == null) {
                continue;
            }
            List<Map<String, Object>> last = dao.lastCareStatuses(((Number) eid).longValue());
            if (last.size() == 3) {
                boolean allBad = true;
                for (Map<String, Object> x : last) {
                    if (!Arrays.asList("NOANSWER", "ESCALATED").contains(String.valueOf(x.get("status")))) {
                        allBad = false;
                    }
                }
                if (allBad) {
                    watch.add(String.valueOf(e.get("name")));
                }
            }
        }

        List<Map<String, Object>> byType = new ArrayList<Map<String, Object>>();
        int max = 1;
        for (Map<String, Object> t : dao.countOpenByType()) {
            Map<String, Object> m = new LinkedHashMap<String, Object>();
            String type = String.valueOf(t.get("type"));
            int c = num(t.get("c")).intValue();
            m.put("type", type);
            m.put("typeText", typeName(type));
            m.put("c", c);
            byType.add(m);
            max = Math.max(max, c);
        }

        JSONObject counts = new JSONObject();
        counts.put("todayTotal", dao.countToday());
        counts.put("openTotal", dao.countOpen());
        counts.put("overdue", overdueCount);
        counts.put("careToday", dao.countCareToday());
        counts.put("careOk", dao.countCareAnsweredToday());
        counts.put("elderlyTotal", dao.countElderly());

        JSONObject data = new JSONObject();
        data.put("counts", counts);
        data.put("overdue", new JSONArray(topOverdue));
        data.put("overdueCount", overdueCount);
        data.put("watch", new JSONArray(watch));
        data.put("byType", new JSONArray(byType));
        data.put("maxc", max);
        data.put("repeat", new JSONArray(dao.repeatPoints()));
        okData(resp, data);
    }

    // ---------------- 通用 ----------------

    private void decorate(List<Map<String, Object>> rows) {
        for (Map<String, Object> r : rows) {
            String type = String.valueOf(r.get("type"));
            String status = String.valueOf(r.get("status"));
            r.put("typeText", typeName(type));
            r.put("statusText", statusLabel(type, status));
            r.put("sla", slaText(type, status, r.get("created_at"), String.valueOf(r.get("priority"))));
            r.put("overdue", isOverdue(type, status, r.get("created_at"), String.valueOf(r.get("priority"))));
            String addr = r.get("address") == null ? "" : String.valueOf(r.get("address"));
            String point = r.get("point") == null ? "" : String.valueOf(r.get("point"));
            r.put("addr", addr.isEmpty() ? point : addr);
        }
    }

    private boolean isStaff(String role) {
        return "ADMIN".equals(role) || "GRID".equals(role) || "PROVIDER".equals(role);
    }

    private static String typeName(String type) {
        String s = TYPE_NAME.get(type);
        return s == null ? type : s;
    }

    private static String statusLabel(String type, String status) {
        if ("HAZARD".equals(type) && "PENDING".equals(status)) {
            return "待核查";
        }
        String s = STATUS_NAME.get(status);
        return s == null ? status : s;
    }

    private static String groupOf(String status) {
        if (Arrays.asList("DONE", "CANCELLED", "REJECTED", "NORMAL", "SAFE").contains(status)) {
            return "DONE";
        }
        if (Arrays.asList("WAIT_CONFIRM", "WAIT_RECHECK", "ESCALATED", "NOANSWER", "NEED120").contains(status)) {
            return "WAIT";
        }
        if (Arrays.asList("ACCEPTED", "ONSITE", "FIXING", "DELIVERING", "VISIT").contains(status)) {
            return "DOING";
        }
        return "OPEN";
    }

    private static boolean isOverdue(String type, String status, Object createdAt, String priority) {
        if ("DONE".equals(groupOf(status)) || createdAt == null) {
            return false;
        }
        Integer limit = SLA.get(type);
        int hours = limit == null ? 24 : limit.intValue();
        if ("HAZARD".equals(type)) {
            hours = "URGENT".equals(priority) ? 24 : 72;
        }
        Date created = parse(createdAt);
        return created != null && System.currentTimeMillis() > created.getTime() + hours * 3600L * 1000;
    }

    private static String slaText(String type, String status, Object createdAt, String priority) {
        if ("DONE".equals(groupOf(status)) || createdAt == null) {
            return "—";
        }
        Integer limit = SLA.get(type);
        int hours = limit == null ? 24 : limit.intValue();
        if ("HAZARD".equals(type)) {
            hours = "URGENT".equals(priority) ? 24 : 72;
        }
        Date created = parse(createdAt);
        if (created == null) {
            return "—";
        }
        long minutes = (created.getTime() + hours * 3600L * 1000 - System.currentTimeMillis()) / 60000L;
        if (minutes < 0) {
            long m = -minutes;
            return "超时 " + (m >= 60 ? String.format("%.1f", m / 60.0) + "h" : m + "m");
        }
        return "剩余 " + (minutes >= 60 ? String.format("%.1f", minutes / 60.0) + "h" : minutes + "m");
    }

    private static Date parse(Object v) {
        if (v == null) {
            return null;
        }
        try {
            return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").parse(String.valueOf(v));
        } catch (Exception e) {
            return null;
        }
    }

    private static Number num(Object o) {
        return o instanceof Number ? (Number) o : 0;
    }

    private static String trimToNull(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }

    private static void kv(List<Map<String, Object>> list, String k, Object v) {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("k", k);
        m.put("v", v == null ? "-" : String.valueOf(v));
        list.add(m);
    }
}
