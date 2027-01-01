package com.community.servlet;

import com.community.dao.ElderlyDao;
import com.community.dao.HealthMetricDao;
import com.community.entity.Elderly;
import com.community.entity.HealthMetric;
import com.community.util.JsonUtil;
import com.community.util.WebUtil;
import org.json.JSONArray;
import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;

/**
 * 健康指标趋势档案：老人/家属真实录入血压、血糖，按天回传折线图数据。
 * 异常值（高血压、低/高血糖）在服务端判定并标记，前端红点提醒。
 */
@WebServlet("/api/user/health-metrics")
public class HealthMetricServlet extends BaseServlet {

    private final HealthMetricDao dao = new HealthMetricDao();
    private final ElderlyDao elderlyDao = new ElderlyDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        WebUtil.UserBrief u = currentUser(req);
        Long elderlyId = resolveElderly(u, WebUtil.paramLong(req, "elderlyId", 0));
        if (elderlyId == null || elderlyId <= 0) {
            fail(resp, 400, "未找到可查看的老人档案，请联系社区网格员核对手机号");
            return;
        }
        int days = WebUtil.paramInt(req, "days", 30);
        if (days != 7 && days != 30 && days != 90) {
            days = 30;
        }
        String type = WebUtil.param(req, "type", "");
        if (!"血压".equals(type) && !"血糖".equals(type)) {
            type = "";
        }

        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        c.add(Calendar.DAY_OF_MONTH, -(days - 1));
        Date from = c.getTime();
        Date to = new Date();

        List<HealthMetric> list = dao.listByRange(elderlyId, type.isEmpty() ? null : type, from, to, 400);
        JSONArray records = JsonUtil.fromList(list);

        Elderly e = elderlyDao.findById(elderlyId);
        JSONObject data = new JSONObject();
        data.put("elderlyId", elderlyId);
        data.put("elderlyName", e == null || e.getName() == null ? "" : e.getName());
        data.put("days", days);
        data.put("type", type);
        data.put("records", records);
        data.put("summary", summary(list));
        okData(resp, data);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        WebUtil.UserBrief u = currentUser(req);
        JSONObject b = WebUtil.readJson(req);
        Long elderlyId = resolveElderly(u, b.optLong("elderlyId", 0));
        if (elderlyId == null || elderlyId <= 0) {
            fail(resp, 400, "未找到可录入的老人档案");
            return;
        }
        String type = b.optString("metricType", "血压");
        if (!"血压".equals(type) && !"血糖".equals(type)) {
            fail(resp, 400, "指标类型只能是血压或血糖");
            return;
        }

        HealthMetric m = new HealthMetric();
        m.elderlyId = elderlyId;
        m.metricType = type;
        if ("血压".equals(type)) {
            int sys = b.optInt("systolic", 0);
            int dia = b.optInt("diastolic", 0);
            if (sys < 50 || sys > 300 || dia < 20 || dia > 200) {
                fail(resp, 400, "血压数值超出合理范围（收缩压 50-300，舒张压 20-200）");
                return;
            }
            if (dia >= sys) {
                fail(resp, 400, "舒张压应小于收缩压，请检查后重新录入");
                return;
            }
            m.systolic = sys;
            m.diastolic = dia;
            int pulse = b.optInt("pulse", 0);
            m.pulse = pulse >= 20 && pulse <= 250 ? pulse : null;
        } else {
            double g = b.optDouble("glucose", -1);
            if (g < 0.5 || g > 40) {
                fail(resp, 400, "血糖数值超出合理范围（0.5-40 mmol/L）");
                return;
            }
            m.glucose = Math.round(g * 10) / 10.0;
        }
        int level = judgeLevel(m);
        m.abnormal = level;
        m.abnormalDesc = judgeDesc(m, level);
        m.measureTime = parseTime(b.optString("measureTime", ""));
        if (m.measureTime == null) {
            m.measureTime = new Date();
        }
        if (m.measureTime.after(new Date(System.currentTimeMillis() + 3600_000L))) {
            fail(resp, 400, "测量时间不能晚于当前时间");
            return;
        }
        m.recorderId = u.id;
        m.recorderName = u.realName == null || u.realName.isEmpty() ? u.username : u.realName;
        m.recorderRole = u.role;
        m.remark = trim(b.optString("remark", ""), 200);
        dao.insert(m);

        JSONObject data = new JSONObject();
        data.put("abnormal", level);
        data.put("abnormalDesc", m.abnormalDesc);
        okData(resp, data);
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        WebUtil.UserBrief u = currentUser(req);
        long id = WebUtil.paramLong(req, "id", 0);
        HealthMetric m = id > 0 ? dao.findById(id) : null;
        if (m == null) {
            fail(resp, 404, "记录不存在");
            return;
        }
        boolean staff = "ADMIN".equals(u.role) || "GRID".equals(u.role);
        if (!staff && !allowedElderlyIds(u).contains(m.elderlyId)) {
            fail(resp, 403, "无权删除该记录");
            return;
        }
        dao.delete(id);
        ok(resp, "已删除该条记录");
    }

    // ---------------- 内部工具 ----------------

    /** 血压 / 血糖异常判定：0 正常，1 偏高，2 异常。 */
    private int judgeLevel(HealthMetric m) {
        if ("血压".equals(m.metricType)) {
            int sys = m.systolic == null ? 0 : m.systolic;
            int dia = m.diastolic == null ? 0 : m.diastolic;
            if (sys >= 180 || dia >= 110 || sys < 90 || dia < 60) {
                return 2;
            }
            return (sys >= 140 || dia >= 90) ? 1 : 0;
        }
        double g = m.glucose == null ? 0 : m.glucose;
        if (g < 3.9 || g > 11.1) {
            return 2;
        }
        return g > 7.8 ? 1 : 0;
    }

    private String judgeDesc(HealthMetric m, int level) {
        if (level == 0) {
            return "";
        }
        if ("血压".equals(m.metricType)) {
            int sys = m.systolic == null ? 0 : m.systolic;
            int dia = m.diastolic == null ? 0 : m.diastolic;
            if (sys < 90 || dia < 60) {
                return "血压偏低，注意起身缓慢，如有头晕请及时联系家属";
            }
            if (sys >= 180 || dia >= 110) {
                return "血压重度偏高，请静坐复测并立即联系家属或就医";
            }
            return "血压偏高，请清淡饮食并按时服药，持续偏高请就医";
        }
        double g = m.glucose == null ? 0 : m.glucose;
        if (g < 3.9) {
            return "血糖偏低，请立即进食含糖食物并复测";
        }
        if (g > 11.1) {
            return "血糖明显偏高，请复测并联系家属或就医";
        }
        return "血糖偏高，请控制主食并保持适量活动";
    }

    private JSONObject summary(List<HealthMetric> list) {
        HealthMetric latestBp = null;
        HealthMetric latestGlucose = null;
        double sysSum = 0;
        double diaSum = 0;
        int bpCount = 0;
        double gSum = 0;
        int gCount = 0;
        int abnormalCount = 0;
        for (HealthMetric m : list) {
            boolean bp = "血压".equals(m.metricType);
            if (bp) {
                if (latestBp == null) {
                    latestBp = m;
                }
                sysSum += m.systolic == null ? 0 : m.systolic;
                diaSum += m.diastolic == null ? 0 : m.diastolic;
                bpCount++;
            } else {
                if (latestGlucose == null) {
                    latestGlucose = m;
                }
                gSum += m.glucose == null ? 0 : m.glucose;
                gCount++;
            }
            if (m.abnormal != null && m.abnormal >= 2) {
                abnormalCount++;
            }
        }
        JSONObject s = new JSONObject();
        s.put("bpCount", bpCount);
        s.put("glucoseCount", gCount);
        s.put("abnormalCount", abnormalCount);
        s.put("avgSystolic", bpCount == 0 ? JSONObject.NULL : round1(sysSum / bpCount));
        s.put("avgDiastolic", bpCount == 0 ? JSONObject.NULL : round1(diaSum / bpCount));
        s.put("avgGlucose", gCount == 0 ? JSONObject.NULL : round1(gSum / gCount));
        s.put("latestBp", latestBp == null ? JSONObject.NULL : JsonUtil.fromBean(latestBp));
        s.put("latestGlucose", latestGlucose == null ? JSONObject.NULL : JsonUtil.fromBean(latestGlucose));
        s.put("lastRecordTime", list.isEmpty() || list.get(0).measureTime == null
                ? JSONObject.NULL
                : new SimpleDateFormat("yyyy-MM-dd HH:mm").format(list.get(0).measureTime));
        return s;
    }

    private double round1(double v) {
        return Math.round(v * 10) / 10.0;
    }

    private Date parseTime(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return null;
        }
        String v = raw.trim().replace('T', ' ');
        String[] patterns = {"yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd HH:mm", "yyyy-MM-dd"};
        for (String p : patterns) {
            try {
                SimpleDateFormat f = new SimpleDateFormat(p);
                f.setLenient(false);
                return f.parse(v);
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    private String trim(String v, int max) {
        if (v == null) {
            return null;
        }
        String t = v.trim();
        return t.length() > max ? t.substring(0, max) : (t.isEmpty() ? null : t);
    }

    /** 老人 / 家属仅可操作本人手机号关联的档案；管理员与网格员不受限。 */
    private List<Long> allowedElderlyIds(WebUtil.UserBrief u) {
        List<Long> ids = new ArrayList<Long>();
        if (u.phone == null || u.phone.trim().isEmpty()) {
            return ids;
        }
        for (Elderly e : elderlyDao.list(u.phone, null, 1, 100)) {
            ids.add(e.getId());
        }
        return ids;
    }

    private Long resolveElderly(WebUtil.UserBrief u, long requested) {
        boolean staff = "ADMIN".equals(u.role) || "GRID".equals(u.role);
        if (staff) {
            if (requested > 0) {
                return requested;
            }
            List<Elderly> all = elderlyDao.list("", null, 1, 1);
            return all.isEmpty() ? 0L : all.get(0).getId();
        }
        List<Long> ids = allowedElderlyIds(u);
        if (requested > 0) {
            return ids.contains(requested) ? requested : 0L;
        }
        return ids.isEmpty() ? 0L : ids.get(0);
    }
}
