package com.community.servlet.admin;

import com.community.dao.ElderlyDao;
import com.community.entity.Elderly;
import com.community.servlet.BaseServlet;
import com.community.util.WebUtil;
import org.json.JSONArray;
import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.List;

/**
 * 社区批量导入老人档案：支持 JSON 数组与 CSV（姓名,性别,出生日期,电话,地址,慢病标签,居住状况）。
 * 导入记录 source=批量导入，重复电话自动跳过。
 */
@WebServlet("/api/admin/elderly/import")
public class ElderlyImportServlet extends BaseServlet {

    private final ElderlyDao dao = new ElderlyDao();

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ADMIN")) {
            return;
        }
        String contentType = req.getContentType() == null ? "" : req.getContentType();
        List<Elderly> list = new ArrayList<Elderly>();
        int skipped = 0;

        if (contentType.contains("multipart/form-data")) {
            // 使用 commons-fileupload 读取上传的 CSV/JSON 文件
            String text = com.community.util.FileUploadHelper.readTextQuietly(req);
            if (text != null) {
                if (text.trim().startsWith("{") || text.trim().startsWith("[")) {
                    JSONObject body = new JSONObject(text);
                    JSONArray arr = body.optJSONArray("list");
                    if (arr == null && text.trim().startsWith("[")) {
                        arr = new JSONArray(text);
                    }
                    if (arr != null) {
                        parseJsonArray(arr, list);
                    }
                } else {
                    parseCsv(text, list);
                }
            }
        } else {
            JSONObject body = WebUtil.readJson(req);
            JSONArray arr = body.optJSONArray("list");
            if (arr == null) {
                fail(resp, 400, "导入数据格式不正确");
                return;
            }
            parseJsonArray(arr, list);
        }

        for (Elderly e : new ArrayList<Elderly>(list)) {
            if (e.phone != null && dao.findByPhone(e.phone) != null) {
                list.remove(e);
                skipped++;
            }
        }
        int inserted = 0;
        if (!list.isEmpty()) {
            int[] r = dao.batchInsert(list);
            for (int x : r) {
                if (x > 0) {
                    inserted++;
                }
            }
        }
        ok(resp, "导入完成：新增 " + inserted + " 条，跳过重复 " + skipped + " 条");
    }

    private void parseJsonArray(JSONArray arr, List<Elderly> list) {
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) {
                continue;
            }
            Elderly e = new Elderly();
            e.name = o.optString("name", "");
            e.gender = o.optString("gender", "");
            e.birthDate = parseDate(o.optString("birthDate", ""));
            e.phone = o.optString("phone", "");
            e.address = o.optString("address", "");
            e.gridId = o.has("gridId") && !o.isNull("gridId") ? o.getLong("gridId") : null;
            e.healthTags = o.optString("healthTags", "");
            e.livingStatus = o.optString("livingStatus", "");
            e.source = "批量导入";
            if (!e.name.isEmpty()) {
                list.add(e);
            }
        }
    }

    private void parseCsv(String text, List<Elderly> list) {
        String[] lines = text.split("\\r?\\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty() || (i == 0 && line.startsWith("姓名"))) {
                continue;
            }
            String[] c = line.split(",", -1);
            if (c.length < 5) {
                continue;
            }
            Elderly e = new Elderly();
            e.name = c[0].trim();
            e.gender = c[1].trim();
            e.birthDate = parseDate(c[2].trim());
            e.phone = c[3].trim();
            e.address = c[4].trim();
            if (c.length > 5) e.healthTags = c[5].trim();
            if (c.length > 6) e.livingStatus = c[6].trim();
            e.source = "批量导入";
            if (!e.name.isEmpty()) {
                list.add(e);
            }
        }
    }

    private static java.util.Date parseDate(String s) {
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
