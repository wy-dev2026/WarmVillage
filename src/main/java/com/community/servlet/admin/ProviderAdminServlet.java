package com.community.servlet.admin;

import com.community.dao.ProviderDao;
import com.community.entity.ServiceProvider;
import com.community.servlet.BaseServlet;
import com.community.util.WebUtil;
import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;

/** 服务商管理：入驻、资质审核、协议签署、准入退出（平台不自营、不派师傅）。 */
@WebServlet("/api/admin/providers")
public class ProviderAdminServlet extends BaseServlet {

    private final ProviderDao dao = new ProviderDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN", "GRID", "PROVIDER")) {
            return;
        }
        String keyword = WebUtil.param(req, "keyword", "");
        String status = WebUtil.param(req, "status", "");
        okData(resp, dao.listProviders(keyword, status));
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN", "PROVIDER")) {
            return;
        }
        JSONObject b = WebUtil.readJson(req);
        // 兼容两种传参：管理端通过 JSON body 传 action，旧调用方通过 URL 参数传 action
        String action = b.optString("action", WebUtil.param(req, "action", ""));
        long id = b.optLong("id", 0);
        if (!action.isEmpty()) {
            ServiceProvider p = dao.findProvider(id);
            if (p == null) {
                fail(resp, 404, "服务商不存在");
                return;
            }
            switch (action) {
                case "approve":
                    if (!"已签署".equals(p.agreementStatus)) {
                        fail(resp, 400, "需先签署服务协议方可准入");
                        return;
                    }
                    dao.changeProviderStatus(id, "准入");
                    break;
                case "reject":
                    dao.changeProviderStatus(id, "退出");
                    break;
                case "sign":
                    dao.updateAgreement(id, "已签署");
                    break;
                case "disable":
                    dao.changeProviderStatus(id, "停用");
                    break;
                default:
                    fail(resp, 400, "未知操作");
                    return;
            }
            ok(resp, "操作成功");
            return;
        }
        ServiceProvider p = new ServiceProvider();
        p.companyName = b.optString("companyName", "");
        p.qualification = b.optString("qualification", "");
        p.serviceScope = b.optString("serviceScope", "");
        p.serviceArea = b.optString("serviceArea", "");
        p.contactName = b.optString("contactName", "");
        p.contactPhone = b.optString("contactPhone", "");
        p.rating = b.optDouble("rating", 5.0);
        p.status = "待审核";
        if (p.companyName.isEmpty()) {
            fail(resp, 400, "公司名称不能为空");
            return;
        }
        WebUtil.UserBrief u = currentUser(req);
        if ("PROVIDER".equals(u.role)) {
            p.userId = u.id; // 服务商自助入驻，关联登录账号
            p.contactPhone = u.phone;
        }
        dao.addProvider(p);
        ok(resp, "服务商已登记，等待资质审核");
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN")) {
            return;
        }
        JSONObject b = WebUtil.readJson(req);
        ServiceProvider p = dao.findProvider(b.optLong("id", 0));
        if (p == null) {
            fail(resp, 404, "服务商不存在");
            return;
        }
        if (b.has("companyName")) p.companyName = b.optString("companyName", p.companyName);
        if (b.has("qualification")) p.qualification = b.optString("qualification", p.qualification);
        if (b.has("serviceScope")) p.serviceScope = b.optString("serviceScope", p.serviceScope);
        if (b.has("serviceArea")) p.serviceArea = b.optString("serviceArea", p.serviceArea);
        if (b.has("contactName")) p.contactName = b.optString("contactName", p.contactName);
        if (b.has("contactPhone")) p.contactPhone = b.optString("contactPhone", p.contactPhone);
        if (b.has("rating")) p.rating = b.optDouble("rating", p.rating);
        dao.updateProvider(p);
        ok(resp, "服务商资料已更新");
    }
}
