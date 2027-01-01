package com.community.servlet;

import com.community.dao.ConvenienceDao;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/** 居民端便民电话查询（仅返回启用中的电话，按排序号排列）。 */
@WebServlet("/api/convenience/contacts")
public class ConvenienceServlet extends BaseServlet {

    private final ConvenienceDao dao = new ConvenienceDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        okData(resp, dao.list(true));
    }
}
