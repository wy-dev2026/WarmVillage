package com.community.servlet;

import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/** 连通性探测：供安卓端“测试连接”校验服务器地址，无需登录。 */
@WebServlet("/api/ping")
public class PingServlet extends BaseServlet {

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        JSONObject data = new JSONObject();
        data.put("service", "WarmVillage");
        data.put("time", System.currentTimeMillis());
        okData(resp, data);
    }
}
