package com.community.servlet;

import com.community.gateway.AlertHub;
import com.community.util.WebUtil;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/**
 * 管理端全局告警 SSE 通道。
 *
 * GET /api/guardian/alert-stream  订阅实时告警（ADMIN/GRID）
 * GET /api/guardian/alert-summary 查询当前未处理告警数（前端轮询兜底/角标初始化）
 */
@WebServlet(value = {"/api/guardian/alert-stream", "/api/guardian/alert-summary"}, asyncSupported = true)
public class AlertStreamServlet extends BaseServlet {

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        if (!requireRole(req, resp, "ADMIN", "GRID")) {
            return;
        }
        if ("/api/guardian/alert-summary".equals(req.getServletPath())) {
            okData(resp, AlertHub.getInstance().summaryJson());
            return;
        }
        WebUtil.UserBrief u = currentUser(req);
        AlertHub.getInstance().subscribe(req, resp, u);
    }
}
