package com.community.servlet;

import com.community.engine.FraudDetector;
import com.community.util.WebUtil;
import org.json.JSONArray;
import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * 反诈识别：截图 → 百度 OCR 取文字 → 规则引擎判断是否为诈骗话术。
 * OCR 未开通/失败时，前端可改为直接粘贴文字，检测逻辑完全相同。
 */
@WebServlet("/api/fraud/scan")
public class FraudScanServlet extends BaseServlet {

    private static final int MAX_IMAGE_BYTES = 6 * 1024 * 1024;

    private String apiKey = "";
    private String secretKey = "";

    @Override
    public void init() {
        apiKey = cfg("fraud.apiKey", cfg("vision.apiKey", cfg("baidu.apiKey", "")));
        secretKey = cfg("fraud.secretKey", cfg("vision.secretKey", cfg("baidu.secretKey", "")));
    }

    private String cfg(String key, String def) {
        String v = com.community.util.ConfigUtil.get(getServletContext(), key);
        return v == null || v.trim().isEmpty() ? def : v.trim();
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        JSONObject b = WebUtil.readJson(req);
        String text = b.optString("text", "").trim();
        String image = b.optString("imageBase64", "");

        boolean ocrUsed = false;
        if (text.isEmpty() && !image.isEmpty()) {
            if (apiKey.isEmpty() || secretKey.isEmpty()) {
                fail(resp, 422, "未配置文字识别密钥，请把可疑内容粘贴到输入框再检测");
                return;
            }
            try {
                text = ocr(decodeImage(image));
                ocrUsed = text != null && !text.trim().isEmpty();
            } catch (IllegalArgumentException e) {
                fail(resp, 400, "图片数据无法解析，请重新选择截图");
                return;
            } catch (IOException e) {
                fail(resp, 422, e.getMessage());
                return;
            }
            if (!ocrUsed) {
                fail(resp, 422, "截图里没识别到文字，请换一张更清晰的截图，或直接粘贴内容检测");
                return;
            }
        }

        if (text.trim().isEmpty()) {
            fail(resp, 400, "请上传可疑截图，或粘贴可疑内容");
            return;
        }

        JSONObject data = FraudDetector.analyze(text);
        data.put("text", clip(text.trim(), 800));
        data.put("ocrUsed", ocrUsed);
        data.put("source", ocrUsed ? "百度云文字识别（OCR）" : "粘贴文本");
        okData(resp, data);
    }

    private byte[] decodeImage(String s) {
        String raw = s;
        int idx = raw.indexOf("base64,");
        if (idx >= 0) {
            raw = raw.substring(idx + 7);
        }
        byte[] bytes = Base64.getDecoder().decode(raw.trim());
        if (bytes.length > MAX_IMAGE_BYTES) {
            throw new IllegalArgumentException("图片过大");
        }
        return bytes;
    }

    private String clip(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max) + "…";
    }

    private String ocr(byte[] image) throws IOException {
        String tokenUrl = "https://aip.baidubce.com/oauth/2.0/token?grant_type=client_credentials"
                + "&client_id=" + URLEncoder.encode(apiKey, "UTF-8")
                + "&client_secret=" + URLEncoder.encode(secretKey, "UTF-8");
        JSONObject t = new JSONObject(http(tokenUrl, null));
        String token = t.optString("access_token", "");
        if (token.isEmpty()) {
            throw new IOException("百度云通行证获取失败，请检查密钥是否正确");
        }

        String url = "https://aip.baidubce.com/rest/2.0/ocr/v1/general_basic?access_token="
                + URLEncoder.encode(token, "UTF-8");
        String form = "image=" + URLEncoder.encode(Base64.getEncoder().encodeToString(image), "UTF-8")
                + "&detect_direction=true";
        JSONObject o = new JSONObject(http(url, form));
        if (o.has("error_code")) {
            throw new IOException(ocrError(o.optInt("error_code", 0)));
        }
        JSONArray arr = o.optJSONArray("words_result");
        StringBuilder sb = new StringBuilder();
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                sb.append(arr.getJSONObject(i).optString("words", "")).append('\n');
            }
        }
        return sb.toString().trim();
    }

    private String ocrError(int code) {
        switch (code) {
            case 6:
                return "文字识别服务未开通：请到百度智能云开通「通用文字识别（标准版）」，或直接粘贴可疑内容检测";
            case 17:
                return "今日文字识别免费额度已用完，请明天再试，或直接粘贴内容检测";
            case 18:
                return "识别请求太频繁，请稍等几秒再试";
            case 19:
                return "识别总量已超限，请稍后再试";
            case 216201:
                return "图片格式不支持，请换一张 JPG/PNG 截图";
            case 216202:
                return "图片太大了，请压缩后再上传";
            default:
                return "文字识别失败（错误码 " + code + "），可直接粘贴内容检测";
        }
    }

    private String http(String url, String body) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(8000);
        conn.setReadTimeout(20000);
        if (body != null) {
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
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
            throw new IOException("OCR 服务返回 HTTP " + code);
        }
        return sb.toString();
    }
}
