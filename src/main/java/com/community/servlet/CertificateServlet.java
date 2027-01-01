package com.community.servlet;

import com.community.dao.VolunteerDao;
import com.community.util.CertificatePdf;
import com.community.util.JsonUtil;
import com.community.util.WebUtil;
import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.File;
import java.io.IOException;
import java.sql.Date;
import java.text.SimpleDateFormat;
import java.util.Map;

/** 志愿服务证书：查询与生成（生成时按已认证累计时长出证）。 */
@WebServlet("/api/certificates")
public class CertificateServlet extends BaseServlet {

    private final VolunteerDao dao = new VolunteerDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        WebUtil.UserBrief u = currentUser(req);
        long volunteerId = WebUtil.paramLong(req, "volunteerId", 0);
        // 管理员未指定志愿者时展示全部证书；普通用户只能看自己的
        if (volunteerId <= 0 && "ADMIN".equals(u.role)) {
            JSONObject all = new JSONObject();
            all.put("list", JsonUtil.fromList(dao.listCertificates(null)));
            okData(resp, all);
            return;
        }
        Map<String, Object> v = resolveTarget(req, resp, u, volunteerId);
        if (v == null) {
            return;
        }
        JSONObject data = new JSONObject();
        data.put("list", JsonUtil.fromList(dao.listCertificates(((Number) v.get("id")).longValue())));
        okData(resp, data);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        WebUtil.UserBrief u = currentUser(req);
        JSONObject b = WebUtil.readJson(req);
        long volunteerId = b.optLong("volunteerId", 0);
        Map<String, Object> v = resolveTarget(req, resp, u, volunteerId);
        if (v == null) {
            return;
        }
        long vid = ((Number) v.get("id")).longValue();
        double hours = v.get("total_hours") == null ? 0 : ((Number) v.get("total_hours")).doubleValue();
        if (hours <= 0) {
            fail(resp, 400, "暂无已认证的服务时长，请先提交服务记录并由管理员认证");
            return;
        }

        String title = b.optString("title", "").trim();
        if (title.isEmpty()) {
            title = "志愿服务证明";
        }
        if (title.length() > 120) {
            title = title.substring(0, 120);
        }
        String name = String.valueOf(v.get("name"));
        java.util.Date now = new java.util.Date();
        String certNo = "V" + new SimpleDateFormat("yyyyMMddHHmmss").format(now)
                + String.format("%03d", (int) (Math.random() * 1000));

        File dir = new File(getServletContext().getRealPath("/cert"));
        if (!dir.exists() && !dir.mkdirs()) {
            fail(resp, 500, "证书目录创建失败，请稍后重试");
            return;
        }
        File f = new File(dir, "volunteer-" + vid + "-" + certNo + ".pdf");
        try {
            CertificatePdf.writeServiceProof(f, certNo, title, name, hours, now);
        } catch (Exception e) {
            System.err.println("[CertificateServlet] 证书生成失败：" + e.getMessage());
            fail(resp, 500, "证书生成失败，请稍后重试");
            return;
        }
        String filePath = "/cert/" + f.getName();
        dao.insertCertificate(certNo, vid, title, hours, new Date(now.getTime()), filePath);

        JSONObject data = new JSONObject();
        data.put("certNo", certNo);
        data.put("volunteerId", vid);
        data.put("title", title);
        data.put("hours", hours);
        data.put("issueDate", new SimpleDateFormat("yyyy-MM-dd").format(now));
        data.put("filePath", filePath);
        okData(resp, data);
    }

    /** 普通用户只能操作自己的志愿者档案；管理员可指定任意志愿者。 */
    private Map<String, Object> resolveTarget(HttpServletRequest req, HttpServletResponse resp,
                                              WebUtil.UserBrief u, long requestedId) throws IOException {
        Map<String, Object> own = dao.findByUserId(u.id);
        if (own == null && u.phone != null && !u.phone.trim().isEmpty()) {
            own = dao.findByPhone(u.phone.trim());
        }
        if (requestedId <= 0) {
            if (own == null) {
                fail(resp, 400, "请先注册成为志愿者");
                return null;
            }
            return own;
        }
        if (own != null && ((Number) own.get("id")).longValue() == requestedId) {
            return own;
        }
        if ("ADMIN".equals(u.role)) {
            Map<String, Object> target = dao.find(requestedId);
            if (target == null) {
                fail(resp, 404, "志愿者档案不存在");
            }
            return target;
        }
        fail(resp, 403, "只能查看或生成本人的证书");
        return null;
    }
}
