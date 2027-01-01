package com.community.servlet;

import com.community.util.WebUtil;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/** 退出登录。 */
@WebServlet("/api/auth/logout")
public class LogoutServlet extends BaseServlet {

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        WebUtil.removeUser(req);
        ok(resp, "已退出登录");
    }
}
