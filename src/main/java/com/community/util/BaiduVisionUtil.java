package com.community.util;

import org.json.JSONArray;
import org.json.JSONObject;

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
 * 百度智能云 · 人体关键点识别（body_analysis）封装。
 *
 * 流程：先用 apiKey/secretKey 换 access_token（静态缓存，提前 5 分钟过期），
 * 再把图片 POST 给人体关键点接口，取第一个人体的 14 个关键点与位置框。
 *
 * 未配置密钥时返回与图片宽高一致的“模拟关键点”，保证课堂演示零成本跑通：
 * 横构图视为躺卧（躯干接近水平、腰部靠下），竖构图视为站立/坐姿。
 */
public final class BaiduVisionUtil {

    private static final String TOKEN_URL = "https://aip.baidubce.com/oauth/2.0/token";
    private static final String BODY_URL = "https://aip.baidubce.com/rest/2.0/image-classify/v1/body_analysis";

    /** access_token 静态缓存（所有请求复用，避免每次换票）。 */
    private static volatile String accessToken = null;
    private static volatile long tokenExpireAt = 0L;

    private BaiduVisionUtil() {
    }

    /** 识别结果：person 为 null 表示画面中没有识别到人体。 */
    public static class Vision {
        public boolean mock;
        public JSONObject person;
        public int width;
        public int height;
        public String source;
    }

    public static boolean isConfigured(String apiKey, String secretKey) {
        return apiKey != null && apiKey.trim().length() > 0
                && secretKey != null && secretKey.trim().length() > 0;
    }

    /**
     * 识别图片中的人体关键点。
     *
     * @param image 原始图片字节
     * @param w     图片宽（像素）
     * @param h     图片高（像素）
     */
    public static Vision analyze(byte[] image, int w, int h, String apiKey, String secretKey) throws IOException {
        Vision v = new Vision();
        v.width = w;
        v.height = h;
        if (!isConfigured(apiKey, secretKey)) {
            v.mock = true;
            v.source = "模拟识别（未配置百度云密钥）";
            v.person = mockPerson(w, h);
            return v;
        }
        v.mock = false;
        v.source = "百度云人体关键点识别";
        String token = getAccessToken(apiKey, secretKey);
        String form = "image=" + URLEncoder.encode(Base64.getEncoder().encodeToString(image), "UTF-8");
        String body = http(BODY_URL + "?access_token=" + URLEncoder.encode(token, "UTF-8"),
                "POST", "application/x-www-form-urlencoded", form);
        JSONObject o = new JSONObject(body);
        if (o.has("error_code")) {
            throw new IOException("百度云返回错误 " + o.optInt("error_code") + "：" + o.optString("error_msg"));
        }
        JSONArray infos = o.optJSONArray("person_info");
        if (infos != null && infos.length() > 0) {
            v.person = infos.getJSONObject(0);
        }
        return v;
    }

    /** 换票并缓存：token 有效期一般 30 天，这里按 expires_in 提前 5 分钟失效。 */
    private static synchronized String getAccessToken(String apiKey, String secretKey) throws IOException {
        long now = System.currentTimeMillis();
        if (accessToken != null && now < tokenExpireAt) {
            return accessToken;
        }
        String url = TOKEN_URL + "?grant_type=client_credentials"
                + "&client_id=" + URLEncoder.encode(apiKey.trim(), "UTF-8")
                + "&client_secret=" + URLEncoder.encode(secretKey.trim(), "UTF-8");
        String body = http(url, "POST", null, null);
        JSONObject o = new JSONObject(body);
        String token = o.optString("access_token", "");
        if (token.isEmpty()) {
            throw new IOException("获取百度 access_token 失败：" + o.optString("error_description", body));
        }
        long expires = o.optLong("expires_in", 2592000L);
        accessToken = token;
        tokenExpireAt = now + Math.max(300L, expires - 300L) * 1000L;
        return token;
    }

    /** 模拟关键点：横构图=躺卧，竖构图=站立；与真实接口返回结构保持一致。 */
    private static JSONObject mockPerson(int w, int h) {
        JSONObject parts = new JSONObject();
        if (w >= h) {
            // 躺卧：脖子与髋部几乎同高、水平拉开距离，腰部位于画面下方
            parts.put("neck", point(w * 0.18, h * 0.60));
            parts.put("left_hip", point(w * 0.56, h * 0.65));
            parts.put("right_hip", point(w * 0.60, h * 0.63));
            parts.put("left_knee", point(w * 0.78, h * 0.68));
            parts.put("right_knee", point(w * 0.80, h * 0.66));
            parts.put("left_ankle", point(w * 0.92, h * 0.70));
            parts.put("right_ankle", point(w * 0.94, h * 0.69));
        } else {
            // 站立：脖子在上、髋部居中偏下，躯干近乎垂直
            parts.put("neck", point(w * 0.50, h * 0.22));
            parts.put("left_hip", point(w * 0.48, h * 0.58));
            parts.put("right_hip", point(w * 0.52, h * 0.58));
            parts.put("left_knee", point(w * 0.47, h * 0.76));
            parts.put("right_knee", point(w * 0.53, h * 0.76));
            parts.put("left_ankle", point(w * 0.47, h * 0.94));
            parts.put("right_ankle", point(w * 0.53, h * 0.94));
        }
        parts.put("top_head", point(w * 0.5, h * 0.08));
        parts.put("left_shoulder", point(w * 0.42, h * 0.33));
        parts.put("right_shoulder", point(w * 0.58, h * 0.33));
        parts.put("left_elbow", point(w * 0.35, h * 0.45));
        parts.put("right_elbow", point(w * 0.65, h * 0.45));
        parts.put("left_wrist", point(w * 0.32, h * 0.55));
        parts.put("right_wrist", point(w * 0.68, h * 0.55));

        JSONObject location = new JSONObject();
        location.put("left", 0);
        location.put("top", (int) (h * 0.05));
        location.put("width", w);
        location.put("height", (int) (h * 0.9));

        JSONObject person = new JSONObject();
        person.put("body_parts", parts);
        person.put("location", location);
        return person;
    }

    private static JSONObject point(double x, double y) {
        JSONObject p = new JSONObject();
        p.put("x", Math.round(x));
        p.put("y", Math.round(y));
        return p;
    }

    private static String http(String url, String method, String contentType, String body) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setRequestMethod(method);
        conn.setConnectTimeout(8000);
        conn.setReadTimeout(20000);
        if (contentType != null) {
            conn.setRequestProperty("Content-Type", contentType);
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
