package com.community.servlet;

import com.community.dao.NoticeDao;
import com.community.entity.Notice;
import com.community.util.WebUtil;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;

/** 通知公告与政务宣传展示（公开读，含停水停电/社区通知；仅展示已发布）。 */
@WebServlet("/api/notices")
public class NoticeServlet extends BaseServlet {

    private final NoticeDao dao = new NoticeDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Long id = WebUtil.paramLong(req, "id", 0);
        if (id > 0) {
            Notice n = dao.findById(id);
            if (n == null || !"已发布".equals(n.status)) {
                fail(resp, 404, "公告不存在");
                return;
            }
            okData(resp, com.community.util.JsonUtil.fromBean(n));
            return;
        }
        String type = WebUtil.param(req, "type", "");
        List<Notice> list = dao.listPublic(type.isEmpty() ? null : type, 1, 200);
        okData(resp, list);
    }
}
