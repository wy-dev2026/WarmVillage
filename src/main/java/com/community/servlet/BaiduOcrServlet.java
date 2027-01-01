package com.community.servlet;

import com.community.util.FileUploadHelper;
import org.json.JSONArray;
import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * 百度 OCR 集成。
 * 未配置密钥时返回模拟识别结果，保证课程演示零成本跑通；
 * 在 web.xml 配置 baidu.appId / baidu.apiKey / baidu.secretKey 后自动切换真实识别。
 */
@WebServlet("/api/ocr")
public class BaiduOcrServlet extends BaseServlet {

    private String appId = "";
    private String apiKey = "";
    private String secretKey = "";

    @Override
    public void init() {
        appId = cfg("baidu.appId", "");
        apiKey = cfg("baidu.apiKey", "");
        secretKey = cfg("baidu.secretKey", "");
    }

    private String cfg(String key, String def) {
        String v = com.community.util.ConfigUtil.get(getServletContext(), key);
        return v == null || v.trim().isEmpty() ? def : v.trim();
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        try {
            FileUploadHelper.Content c = FileUploadHelper.readContent(req);
            if (c == null || c.bytes == null) {
                fail(resp, 400, "请上传图片");
                return;
            }
            JSONObject data = new JSONObject();
            List<String> words = new ArrayList<String>();
            if (apiKey.isEmpty() || secretKey.isEmpty()) {
                words.add("【模拟 OCR】未配置百度 OCR 密钥，此为演示文本。");
                words.add("配置 web.xml 中 baidu.appId / baidu.apiKey / baidu.secretKey 后即可真实识别。");
                data.put("mock", true);
            } else {
                String token = requestToken();
                if (token == null) {
                    fail(resp, 502, "获取百度 access_token 失败");
                    return;
                }
                words = requestOcr(c.bytes, token);
                data.put("mock", false);
            }
            StringBuilder sb = new StringBuilder();
            for (String w : words) {
                sb.append(w).append('\n');
            }
            data.put("words", words);
            data.put("text", sb.toString().trim());
            okData(resp, data);
        } catch (Exception e) {
            fail(resp, 500, "OCR 处理失败：" + e.getMessage());
        }
    }

    private String requestToken() throws IOException {
        String url = "https://aip.baidubce.com/oauth/2.0/token?grant_type=client_credentials"
                + "&client_id=" + URLEncoder.encode(apiKey, "UTF-8")
                + "&client_secret=" + URLEncoder.encode(secretKey, "UTF-8");
        String body = http(url, "POST", null, null, null);
        JSONObject o = new JSONObject(body);
        return o.optString("access_token", null);
    }

    private List<String> requestOcr(byte[] image, String token) throws IOException {
        String url = "https://aip.baidubce.com/rest/2.0/ocr/v1/general_basic?access_token="
                + URLEncoder.encode(token, "UTF-8");
        String form = "image=" + URLEncoder.encode(java.util.Base64.getEncoder().encodeToString(image), "UTF-8")
                + "&detect_language=true";
        String body = http(url, "POST", "application/x-www-form-urlencoded", form, null);
        JSONObject o = new JSONObject(body);
        JSONArray arr = o.optJSONArray("words_result");
        List<String> words = new ArrayList<String>();
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                words.add(arr.getJSONObject(i).optString("words", ""));
            }
        }
        return words;
    }

    private String http(String url, String method, String contentType, String body, String bearer)
            throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setRequestMethod(method);
        conn.setConnectTimeout(8000);
        conn.setReadTimeout(20000);
        if (contentType != null) {
            conn.setRequestProperty("Content-Type", contentType);
        }
        if (bearer != null) {
            conn.setRequestProperty("Authorization", "Bearer " + bearer);
        }
        if (body != null) {
            conn.setDoOutput(true);
            OutputStream os = conn.getOutputStream();
            os.write(body.getBytes(StandardCharsets.UTF_8));
            os.close();
        }
        int code = conn.getResponseCode();
        InputStream in = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
        BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = br.readLine()) != null) {
            sb.append(line);
        }
        br.close();
        if (code >= 400) {
            throw new IOException("HTTP " + code + "：" + sb);
        }
        return sb.toString();
    }
}
