package com.community.servlet.admin;

import com.community.dao.ElderlyDao;
import com.community.dao.ProviderDao;
import com.community.entity.Elderly;
import com.community.entity.ServiceOrder;
import com.community.entity.ServiceProvider;
import com.community.servlet.BaseServlet;
import com.community.util.JsonUtil;
import com.community.util.WebUtil;
import org.json.JSONArray;
import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;

/** 管理端订单总览与状态统计。 */
@WebServlet("/api/admin/orders")
public class OrderAdminServlet extends BaseServlet {

    private final ProviderDao providerDao = new ProviderDao();
    private final ElderlyDao elderlyDao = new ElderlyDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN", "GRID")) {
            return;
        }
        List<ServiceOrder> list = providerDao.listOrders(null, null, null, WebUtil.param(req, "keyword", ""));
        JSONArray arr = JsonUtil.fromList(list);
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            ServiceProvider p = providerDao.findProvider(o.optLong("providerId", 0));
            Elderly e = elderlyDao.findById(o.optLong("elderlyId", 0));
            o.put("providerName", p == null ? "" : p.getCompanyName());
            o.put("elderlyName", e == null ? "" : e.getName());
            o.put("elderlyPhone", e == null ? "" : e.getPhone());
        }
        JSONObject data = new JSONObject();
        data.put("list", arr);
        data.put("counts", counts());
        okData(resp, data);
    }

    private JSONObject counts() {
        JSONObject o = new JSONObject();
        String[] statuses = {"待支付", "待接单", "已接单", "服务中", "待确认", "已完成", "待评价", "已评价", "已取消"};
        for (String s : statuses) {
            o.put(s, providerDao.countByStatus(s));
        }
        return o;
    }
}
