package com.community.servlet.admin;

import com.community.dao.LedgerDao;
import com.community.engine.LedgerEngine;
import com.community.servlet.BaseServlet;
import com.community.util.WebUtil;
import org.json.JSONArray;
import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;

/** 台账查询与日/周物化生成。 */
@WebServlet("/api/admin/ledgers")
public class LedgerServlet extends BaseServlet {

    private final LedgerDao ledgerDao = new LedgerDao();
    private final LedgerEngine ledgerEngine = new LedgerEngine();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN", "GRID")) {
            return;
        }
        String type = WebUtil.param(req, "type", "daily");
        if ("weekly".equals(type)) {
            okData(resp, ledgerDao.listWeekly());
            return;
        }
        Date from = date(WebUtil.param(req, "from", ""));
        Date to = date(WebUtil.param(req, "to", ""));
        List<com.community.entity.LedgerDaily> list = ledgerDao.listDaily(from, to);
        okData(resp, list);
    }

    /** 手动触发物化（演示用）：type=daily|date=yyyy-MM-dd 或 type=weekly|date=任意一天。 */
    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN")) {
            return;
        }
        JSONObject b = WebUtil.readJson(req);
        String type = b.optString("type", "daily");
        Date date = b.has("date") && !b.optString("date", "").isEmpty()
                ? date(b.optString("date", "")) : new Date();
        if ("weekly".equals(type)) {
            ledgerEngine.generateWeekly(date);
            ok(resp, "周台账已生成");
        } else {
            ledgerEngine.generateDaily(date);
            ok(resp, "日台账已生成");
        }
    }

    /** CSV 导出（答辩演示导出 Excel 的等价实现）。 */
    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN", "GRID")) {
            return;
        }
        String type = WebUtil.param(req, "export", "daily");
        StringBuilder sb = new StringBuilder();
        if ("weekly".equals(type)) {
            sb.append("周起始,周结束,应呼,接通,异常,最高级别,处置完成,未闭环\n");
            for (com.community.entity.LedgerWeekly w : ledgerDao.listWeekly()) {
                sb.append(w.weekStart).append(',').append(w.weekEnd).append(',').append(w.callCount)
                        .append(',').append(w.answerCount).append(',').append(w.abnormalCount)
                        .append(',').append(w.maxResponseLevel).append(',').append(w.handledCount)
                        .append(',').append(w.unclosedCount).append('\n');
            }
        } else {
            sb.append("日期,应呼,接通,异常,最高级别,处置完成,未闭环\n");
            for (com.community.entity.LedgerDaily d : ledgerDao.listDaily(null, null)) {
                sb.append(d.statDate).append(',').append(d.callCount).append(',').append(d.answerCount)
                        .append(',').append(d.abnormalCount).append(',').append(d.maxResponseLevel)
                        .append(',').append(d.handledCount).append(',').append(d.unclosedCount).append('\n');
            }
        }
        resp.setContentType("text/csv;charset=UTF-8");
        resp.setHeader("Content-Disposition", "attachment;filename=ledger_" + type + ".csv");
        resp.getWriter().write("﻿" + sb.toString());
    }

    private static Date date(String s) {
        if (s == null || s.trim().isEmpty()) {
            return null;
        }
        try {
            return new SimpleDateFormat("yyyy-MM-dd").parse(s.trim());
        } catch (Exception e) {
            return null;
        }
    }
}
