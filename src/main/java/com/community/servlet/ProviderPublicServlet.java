package com.community.servlet;

import com.community.dao.ProviderDao;
import com.community.util.WebUtil;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/**
 * 服务目录（居民端只读）：仅展示已准入服务商，供居民撮合下单。
 * 平台不自营、不派师傅，订单直付服务商。
 */
@WebServlet("/api/providers")
public class ProviderPublicServlet extends BaseServlet {

    private final ProviderDao dao = new ProviderDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        okData(resp, dao.listProviders(WebUtil.param(req, "keyword", ""), "准入"));
    }
}
