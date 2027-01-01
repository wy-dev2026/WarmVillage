package com.community.servlet;

import com.community.dao.ElderlyDao;
import com.community.dao.ProviderDao;
import com.community.entity.ServiceOrder;
import com.community.entity.ServiceProvider;
import com.community.gateway.PaymentGateway;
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
import java.util.Date;
import java.util.List;

/**
 * 统一订单中心（服务商撮合模式）：预约下单、直付服务商（平台不做资金池）、状态机流转、评价。
 */
@WebServlet("/api/orders")
public class OrderServlet extends BaseServlet {

    private final ProviderDao providerDao = new ProviderDao();
    private final ElderlyDao elderlyDao = new ElderlyDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        WebUtil.UserBrief u = currentUser(req);
        Long elderlyId = WebUtil.paramLong(req, "elderlyId", 0);
        String status = WebUtil.param(req, "status", "");
        List<ServiceOrder> list;
        if ("ADMIN".equals(u.role) || "GRID".equals(u.role)) {
            list = providerDao.listOrders(elderlyId > 0 ? elderlyId : null, null,
                    status.isEmpty() ? null : status, WebUtil.param(req, "keyword", ""));
        } else if ("PROVIDER".equals(u.role)) {
            Long pid = providerIdOf(u.id);
            list = providerDao.listOrders(null, pid, status.isEmpty() ? null : status, "");
        } else {
            List<Long> eids = myElderlyIds(u);
            list = new ArrayList<ServiceOrder>();
            for (Long eid : eids) {
                list.addAll(providerDao.listOrders(eid, null, status.isEmpty() ? null : status, ""));
            }
        }
        JSONArray arr = JsonUtil.fromList(list);
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            ServiceProvider p = providerDao.findProvider(o.optLong("providerId", 0));
            o.put("providerName", p == null ? "" : p.getCompanyName());
            o.put("serviceScope", p == null ? "" : p.getServiceScope());
        }
        okData(resp, arr);
    }

    /** 创建订单：平台不自营，订单转交入驻服务商上门。 */
    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        WebUtil.UserBrief u = currentUser(req);
        JSONObject b = WebUtil.readJson(req);
        Long elderlyId = b.optLong("elderlyId", 0);
        if (elderlyId <= 0) {
            elderlyId = firstMyElderlyId(u);
        }
        if (elderlyId <= 0) {
            fail(resp, 400, "缺少老人信息");
            return;
        }
        Long providerId = b.optLong("providerId", 0);
        ServiceProvider p = providerDao.findProvider(providerId);
        if (p == null) {
            fail(resp, 404, "服务商不存在");
            return;
        }
        if (!"准入".equals(p.status)) {
            fail(resp, 400, "该服务商尚未准入（需资质审核并签署服务协议）");
            return;
        }
        ServiceOrder o = new ServiceOrder();
        o.orderNo = "SO" + new SimpleDateFormat("yyyyMMddHHmmss").format(new Date())
                + String.format("%03d", (int) (Math.random() * 1000));
        o.elderlyId = elderlyId;
        o.userId = u.id;
        o.serviceType = b.optString("serviceType", "跑腿代取");
        o.providerId = providerId;
        o.address = b.optString("address", "");
        o.appointmentTime = dt(b.optString("appointmentTime", ""));
        o.amount = b.has("amount") ? b.getDouble("amount") : 0.0;
        o.status = "待支付";
        o.payStatus = "未支付";
        long id = providerDao.addOrder(o);
        ok(resp, "订单已创建（" + o.orderNo + "），请完成直付后服务商接单");
    }

    /** 支付：金额直付服务商，平台仅记录支付状态。 */
    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        WebUtil.UserBrief u = currentUser(req);
        JSONObject b = WebUtil.readJson(req);
        String action = b.optString("action", "pay");
        long id = b.optLong("orderId", WebUtil.paramLong(req, "orderId", 0));
        ServiceOrder o = providerDao.findOrder(id);
        if (o == null) {
            fail(resp, 404, "订单不存在");
            return;
        }
        if ("pay".equals(action)) {
            ServiceProvider p = providerDao.findProvider(o.providerId);
            PaymentGateway.PayResult pr = PaymentGateway.getInstance().pay(o.orderNo,
                    o.amount == null ? 0.0 : o.amount, p == null ? "" : p.getCompanyName());
            if (!pr.success) {
                fail(resp, 502, "支付失败：" + pr.message);
                return;
            }
            providerDao.markPaid(id, "已支付（直付服务商）");
            ok(resp, "已直付服务商 " + (p == null ? "" : p.getCompanyName()) + "，流水号 " + pr.tradeNo);
            return;
        }
        if ("evaluate".equals(action)) {
            double rating = b.optDouble("rating", 5.0);
            providerDao.evaluate(id, rating, b.optString("evaluate", ""));
            ok(resp, "评价已提交");
            return;
        }
        // 取消等其他动作走状态流转
        String to = b.optString("to", "");
        if (!ServiceOrder.canTransit(o.status, to)) {
            fail(resp, 400, "非法状态流转：" + o.status + " -> " + to);
            return;
        }
        int rows = providerDao.transit(id, o.status, to);
        if (rows == 0) {
            fail(resp, 409, "状态已被其他操作变更，请刷新重试");
        } else {
            ok(resp, "订单状态已更新为「" + to + "」");
        }
    }

    /**
     * Servlet 3.0 的 HttpServlet 未提供 doPatch（3.1 才加入），
     * 因此在此显式承接 PATCH，保证 PATCH /api/orders?orderId=&to=... 可用。
     */
    @Override
    protected void service(HttpServletRequest req, HttpServletResponse resp)
            throws javax.servlet.ServletException, IOException {
        if ("PATCH".equalsIgnoreCase(req.getMethod())) {
            handleTransit(req, resp);
        } else {
            super.service(req, resp);
        }
    }

    /** 状态流转（PATCH）：PATCH /api/orders?orderId=&to=已接单。 */
    protected void handleTransit(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        long id = WebUtil.paramLong(req, "orderId", 0);
        String to = WebUtil.param(req, "to", "");
        ServiceOrder o = providerDao.findOrder(id);
        if (o == null) {
            fail(resp, 404, "订单不存在");
            return;
        }
        if (!ServiceOrder.canTransit(o.status, to)) {
            fail(resp, 400, "非法状态流转：" + o.status + " -> " + to);
            return;
        }
        int rows = providerDao.transit(id, o.status, to);
        if (rows == 0) {
            fail(resp, 409, "状态已被其他操作变更，请刷新重试");
        } else {
            ok(resp, "订单状态已更新为「" + to + "」");
        }
    }

    private Long providerIdOf(Long userId) {
        ServiceProvider p = providerDao.findByUserId(userId);
        return p == null ? null : p.getId();
    }

    private List<Long> myElderlyIds(WebUtil.UserBrief u) {
        List<Long> ids = new ArrayList<Long>();
        if (u.phone == null) {
            return ids;
        }
        for (com.community.entity.Elderly e : elderlyDao.list(u.phone, null, 1, 100)) {
            ids.add(e.getId());
        }
        return ids;
    }

    private Long firstMyElderlyId(WebUtil.UserBrief u) {
        List<Long> ids = myElderlyIds(u);
        return ids.isEmpty() ? 0L : ids.get(0);
    }

    private static Date dt(String s) {
        if (s == null || s.trim().isEmpty()) {
            return null;
        }
        try {
            return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").parse(s.trim().replace("T", " "));
        } catch (Exception e) {
            return null;
        }
    }
}
