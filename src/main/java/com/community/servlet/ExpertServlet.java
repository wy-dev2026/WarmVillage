package com.community.servlet;

import com.community.dao.NeighborDao;
import com.community.util.CertificatePdf;
import com.community.util.WebUtil;
import org.json.JSONArray;
import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * 社区能人工作台（居民点单 · 社区派单 · 能人接单）：
 * 按技能查看可接求助、接单、上门后上传服务记录与小结。
 * GET  /api/expert/workbench
 * GET  /api/expert/proof        服务记录证明信息（?pdf=1 下载 PDF）
 * POST /api/expert/action       accept / submit
 */
@WebServlet({"/api/expert/workbench", "/api/expert/action", "/api/expert/proof"})
public class ExpertServlet extends BaseServlet {

    private final NeighborDao dao = new NeighborDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if ("/api/expert/proof".equals(req.getServletPath())) {
            proof(req, resp);
            return;
        }
        if (!requireRole(req, resp, "EXPERT")) {
            return;
        }
        WebUtil.UserBrief u = currentUser(req);
        Map<String, Object> expert = dao.findExpertByUser(u.id);
        if (expert == null) {
            fail(resp, 403, "当前账号尚未登记为社区能人，请联系社区管理员");
            return;
        }
        if (!"在岗".equals(expert.get("status"))) {
            fail(resp, 403, "能人账号已停用，请联系社区管理员");
            return;
        }
        long expertId = toLong(expert.get("id"));
        List<String> skills = splitSkills(expert.get("skills"));
        List<Map<String, Object>> pool = dao.listPoolForSkills(skills);
        List<Map<String, Object>> mine = dao.listByExpert(expertId);

        JSONObject profile = new JSONObject(expert);
        profile.put("skillList", new JSONArray(skills));

        JSONObject stats = new JSONObject();
        int serving = 0;
        int toConfirm = 0;
        int done = 0;
        double ratingSum = 0;
        int ratingCount = 0;
        for (Map<String, Object> m : mine) {
            String s = String.valueOf(m.get("status"));
            if ("服务中".equals(s)) {
                serving++;
            } else if ("待确认".equals(s)) {
                toConfirm++;
            } else if ("已完成".equals(s)) {
                done++;
            }
            Object rt = m.get("rating");
            if (rt instanceof Number) {
                ratingSum += ((Number) rt).doubleValue();
                ratingCount++;
            }
        }
        stats.put("poolCount", pool.size());
        stats.put("serving", serving);
        stats.put("toConfirm", toConfirm);
        stats.put("done", done);
        stats.put("avgRating", ratingCount > 0 ? Math.round(ratingSum / ratingCount * 10.0) / 10.0 : 0);
        stats.put("publicHours", computePublicHours(mine));

        JSONObject data = new JSONObject();
        data.put("expert", profile);
        data.put("pool", toArray(pool));
        data.put("mine", toArray(mine));
        data.put("stats", stats);
        okData(resp, data);
    }

    /** 服务记录证明（成长档案）：返回证明信息或直接下载 PDF。 */
    private void proof(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "EXPERT")) {
            return;
        }
        WebUtil.UserBrief u = currentUser(req);
        Map<String, Object> expert = dao.findExpertByUser(u.id);
        if (expert == null) {
            fail(resp, 403, "当前账号尚未登记为社区能人，请联系社区管理员");
            return;
        }
        long expertId = toLong(expert.get("id"));
        String name = expert.get("name") == null ? "" : String.valueOf(expert.get("name"));
        List<Map<String, Object>> mine = dao.listByExpert(expertId);
        double hours = computePublicHours(mine);
        int done = 0;
        for (Map<String, Object> m : mine) {
            if ("已完成".equals(String.valueOf(m.get("status")))) {
                done++;
            }
        }
        Date now = new Date();
        String certNo = "EX" + new SimpleDateFormat("yyyyMMdd").format(now)
                + String.format("%04d", expertId);
        String issueDate = new SimpleDateFormat("yyyy-MM-dd").format(now);

        boolean pdf = "1".equals(req.getParameter("pdf")) || "true".equalsIgnoreCase(req.getParameter("download"));
        if (!pdf) {
            JSONObject data = new JSONObject();
            data.put("title", "服务记录证明");
            data.put("name", name);
            data.put("hours", hours);
            data.put("completedCount", done);
            data.put("certNo", certNo);
            data.put("issueDate", issueDate);
            okData(resp, data);
            return;
        }
        if (hours <= 0) {
            fail(resp, 400, "暂无已完成并经居民确认的服务，暂不能下载服务证明");
            return;
        }
        File dir = new File(req.getServletContext().getRealPath("/cert"));
        if (!dir.exists()) {
            dir.mkdirs();
        }
        File f = new File(dir, "expert-proof-" + expertId + ".pdf");
        try {
            CertificatePdf.writeServiceProof(f, certNo, "服务记录证明", name, hours, now);
        } catch (Exception e) {
            e.printStackTrace();
            fail(resp, 500, "服务证明生成失败，请稍后重试");
            return;
        }
        resp.setContentType("application/pdf");
        resp.setHeader("Content-Disposition", "attachment; filename=\"service-proof-" + certNo + ".pdf\"");
        resp.setContentLength((int) f.length());
        try (InputStream in = new FileInputStream(f)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                resp.getOutputStream().write(buf, 0, n);
            }
        }
        resp.getOutputStream().flush();
    }

    /** 累计公益时长：仅统计已完成的能人服务，按接单至完成时长累计（不足 1 小时按 1 小时计，按半小时向上取整）。 */
    private static double computePublicHours(List<Map<String, Object>> mine) {
        double total = 0;
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        for (Map<String, Object> m : mine) {
            if (!"已完成".equals(String.valueOf(m.get("status")))) {
                continue;
            }
            double h = 1.0;
            Object a = m.get("accepted_at");
            Object c = m.get("completed_at");
            if (a != null && c != null) {
                try {
                    long ms = fmt.parse(String.valueOf(c)).getTime() - fmt.parse(String.valueOf(a)).getTime();
                    if (ms > 0) {
                        double raw = ms / 3600000.0;
                        h = Math.max(1.0, Math.ceil(raw * 2 - 1e-6) / 2.0);
                    }
                } catch (Exception ignored) {
                }
            }
            total += h;
        }
        return Math.round(total * 10.0) / 10.0;
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "EXPERT")) {
            return;
        }
        if (!"/api/expert/action".equals(req.getServletPath())) {
            fail(resp, 404, "接口不存在");
            return;
        }
        WebUtil.UserBrief u = currentUser(req);
        Map<String, Object> expert = dao.findExpertByUser(u.id);
        if (expert == null) {
            fail(resp, 403, "当前账号尚未登记为社区能人，请联系社区管理员");
            return;
        }
        if (!"在岗".equals(expert.get("status"))) {
            fail(resp, 403, "能人账号已停用，请联系社区管理员");
            return;
        }
        long expertId = toLong(expert.get("id"));
        String expertName = String.valueOf(expert.get("name"));
        String expertPhone = expert.get("phone") == null ? "" : String.valueOf(expert.get("phone"));
        List<String> skills = splitSkills(expert.get("skills"));

        JSONObject b = WebUtil.readJson(req);
        String action = b.optString("action", "");
        long id = b.optLong("id", 0);
        Map<String, Object> request = dao.find(id);
        if (request == null) {
            fail(resp, 404, "求助单不存在");
            return;
        }
        if ("accept".equals(action)) {
            if (!"待接单".equals(request.get("status"))) {
                fail(resp, 409, "该求助当前状态为「" + request.get("status") + "」，无法接单");
                return;
            }
            String category = String.valueOf(request.get("category"));
            if (!skills.contains(category)) {
                fail(resp, 403, "该求助类型「" + category + "」不在您的技能范围内");
                return;
            }
            int rows = dao.accept(id, expertId, expertName, expertPhone);
            if (rows == 0) {
                fail(resp, 409, "手慢了，该求助已被其他能人接单或已被管理员派单");
                return;
            }
            ok(resp, "接单成功，请尽快联系居民并上门服务");
        } else if ("submit".equals(action)) {
            if (!"服务中".equals(request.get("status"))) {
                fail(resp, 409, "只有服务中的求助才能提交服务记录");
                return;
            }
            if (request.get("expert_id") == null || toLong(request.get("expert_id")) != expertId) {
                fail(resp, 403, "只能为自己接手的求助提交服务记录");
                return;
            }
            String record = b.optString("record", "").trim();
            String summary = b.optString("summary", "").trim();
            if (record.isEmpty()) {
                fail(resp, 400, "请填写上门服务记录");
                return;
            }
            if (summary.isEmpty()) {
                fail(resp, 400, "请填写服务小结");
                return;
            }
            if (record.length() > 500) {
                record = record.substring(0, 500);
            }
            if (summary.length() > 500) {
                summary = summary.substring(0, 500);
            }
            int rows = dao.submitService(id, expertId, record, summary);
            if (rows == 0) {
                fail(resp, 409, "求助状态已变化，请刷新后重试");
                return;
            }
            ok(resp, "服务记录与小结已提交，等待居民确认评价");
        } else {
            fail(resp, 400, "不支持的操作");
        }
    }

    private static List<String> splitSkills(Object raw) {
        List<String> list = new ArrayList<String>();
        if (raw == null) {
            return list;
        }
        for (String s : String.valueOf(raw).split("[,，]")) {
            String v = s.trim();
            if (!v.isEmpty() && !list.contains(v)) {
                list.add(v);
            }
        }
        return list;
    }

    private static JSONArray toArray(List<Map<String, Object>> list) {
        JSONArray arr = new JSONArray();
        for (Map<String, Object> m : list) {
            arr.put(new JSONObject(m));
        }
        return arr;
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

    private static String join(List<String> list) {
        return String.join(",", list);
    }
}
