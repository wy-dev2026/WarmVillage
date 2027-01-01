package com.community.servlet;

import com.community.dao.ElderlyDao;
import com.community.engine.DailyReportService;
import com.community.entity.Elderly;
import com.community.entity.FamilyContact;
import com.community.util.ConfigUtil;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 居民端专属智能日报：每位老人每天一份，仅长辈本人与已绑定家属可看。
 * GET /api/daily-reports?date=yyyy-MM-dd
 * 返回 data = { date, today, llmEnabled, list: [ { elderlyId, elderlyName, relation, reportDate,
 *          riskLevel, summary, tags, consumption, service, advice, todos, basis, generatedBy, model, generatedAt } ] }
 */
@WebServlet("/api/daily-reports")
public class DailyReportServlet extends BaseServlet {

    private final ElderlyDao elderlyDao = new ElderlyDao();
    private DailyReportService service;

    @Override
    public void init() {
        service = new DailyReportService(cfg("llm.baseUrl", ""), cfg("llm.apiKey", ""), cfg("llm.model", ""));
    }

    private String cfg(String key, String def) {
        String v = ConfigUtil.get(getServletContext(), key);
        return v == null || v.trim().isEmpty() ? def : v.trim();
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ELDER", "FAMILY")) {
            return;
        }
        WebUtil.UserBrief u = currentUser(req);
        String today = new SimpleDateFormat("yyyy-MM-dd").format(new Date());
        String date = WebUtil.param(req, "date", today);
        if (!date.matches("\\d{4}-\\d{2}-\\d{2}")) {
            fail(resp, 400, "日期格式应为 yyyy-MM-dd");
            return;
        }
        Date parsed;
        try {
            SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd");
            f.setLenient(false);
            parsed = f.parse(date);
        } catch (Exception e) {
            fail(resp, 400, "日期不合法");
            return;
        }
        if (date.compareTo(today) > 0) {
            fail(resp, 400, "不能查看未来日期的日报");
            return;
        }
        Calendar min = Calendar.getInstance();
        min.add(Calendar.DAY_OF_MONTH, -60);
        if (parsed.before(min.getTime())) {
            fail(resp, 400, "仅支持查看近 60 天的日报");
            return;
        }

        // 按登录身份计算可查看的老人，绝不信任前端传入的 elderlyId
        List<Elderly> elders = new ArrayList<Elderly>();
        Map<Long, String> relations = new LinkedHashMap<Long, String>();
        if ("ELDER".equals(u.role)) {
            Elderly self = elderlyDao.findByPhone(u.phone);
            if (self != null) {
                elders.add(self);
                relations.put(self.id, "本人");
            }
        } else if ("FAMILY".equals(u.role)) {
            for (FamilyContact c : elderlyDao.contactsByUser(u.id)) {
                if (c.elderlyId == null) {
                    continue;
                }
                Elderly e = elderlyDao.findById(c.elderlyId);
                if (e != null && !relations.containsKey(e.id)) {
                    elders.add(e);
                    relations.put(e.id, c.relation == null || c.relation.trim().isEmpty() ? "家属" : c.relation.trim());
                }
            }
            if (u.phone != null && !u.phone.trim().isEmpty()) {
                for (Elderly e : elderlyDao.list(u.phone.trim(), null, 1, 50)) {
                    if (e.getPhone() == null || !u.phone.trim().equals(e.getPhone().trim())) {
                        continue;
                    }
                    if (!relations.containsKey(e.id)) {
                        elders.add(e);
                        relations.put(e.id, "家属");
                    }
                }
            }
        }

        JSONArray list = new JSONArray();
        for (Elderly e : elders) {
            JSONObject report = service.getReport(e.id, e.name, relations.get(e.id), date);
            if (report != null) {
                list.put(report);
            }
        }
        JSONObject data = new JSONObject();
        data.put("date", date);
        data.put("today", today);
        data.put("llmEnabled", service.llmEnabled());
        data.put("list", list);
        okData(resp, data);
    }
}
