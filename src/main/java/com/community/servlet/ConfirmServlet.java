package com.community.servlet;

import com.community.dao.ElderlyDao;
import com.community.dao.GuardianDao;
import com.community.engine.ResponsePathEngine;
import com.community.entity.Elderly;
import com.community.entity.ResponseEvent;
import com.community.util.WebUtil;
import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/**
 * 回执确认：乐观锁幂等；确认后同 chain_id 下所有未关闭事件级联关闭。
 * 平安守护由社区管理员/网格员统一回执，老人本人也可确认自己的事件；家属仅只读查看。
 */
@WebServlet("/api/guardian/response/confirm")
public class ConfirmServlet extends BaseServlet {

    private final ResponsePathEngine engine = new ResponsePathEngine();
    private final GuardianDao guardianDao = new GuardianDao();
    private final ElderlyDao elderlyDao = new ElderlyDao();

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        JSONObject b = WebUtil.readJson(req);
        Long eventId = b.optLong("eventId", 0);
        if (eventId <= 0) {
            fail(resp, 400, "缺少事件 ID");
            return;
        }
        ResponseEvent e = guardianDao.findEvent(eventId);
        if (e == null) {
            fail(resp, 404, "事件不存在");
            return;
        }
        WebUtil.UserBrief u = currentUser(req);
        if (!"ADMIN".equals(u.role) && !"GRID".equals(u.role)) {
            boolean mine = false;
            if ("ELDER".equals(u.role) && e.elderlyId != null && u.phone != null) {
                Elderly el = elderlyDao.findById(e.elderlyId);
                mine = el != null && u.phone.equals(el.getPhone());
            }
            if (!mine) {
                fail(resp, 403, "仅社区管理员/网格员或老人本人可确认事件");
                return;
            }
        }
        String result = b.optString("result", "确认安全");
        boolean ok = engine.confirm(eventId, u.id, result);
        if (ok) {
            ok(resp, "回执已确认，同链路未关闭事件已级联关闭");
        } else {
            fail(resp, 409, "事件已被处理或不存在，无需重复回执");
        }
    }
}
