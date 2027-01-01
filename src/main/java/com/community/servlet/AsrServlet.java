package com.community.servlet;

import com.community.util.WebUtil;
import org.json.JSONArray;
import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;

/**
 * 语音识别：浏览器录音（16k 单声道 WAV）→ 后端代理调用百度短语音识别。
 * 配置项位于 web.xml：asr.apiKey / asr.secretKey（百度智能云「短语音识别」应用的 API Key 与 Secret Key）。
 */
@WebServlet("/api/asr")
public class AsrServlet extends BaseServlet {

    private static final String TOKEN_URL = "https://aip.baidubce.com/oauth/2.0/token";
    private static final String ASR_URL = "https://vop.baidu.com/server_api";

    private static volatile String token;
    private static volatile long tokenExpireAt;

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) {
        try {
            if (!requireLogin(req, resp)) {
                return;
            }
            String apiKey = com.community.util.ConfigUtil.get(getServletContext(), "asr.apiKey");
            String secretKey = com.community.util.ConfigUtil.get(getServletContext(), "asr.secretKey");
            if (blank(apiKey) || blank(secretKey)) {
                fail(resp, 501, "语音识别服务未配置，请在 web.xml 填写百度语音的 asr.apiKey 与 asr.secretKey");
                return;
            }
            JSONObject body = WebUtil.readJson(req);
            String audio = body.optString("audio", "").trim();
            if (audio.startsWith("data:")) {
                int c = audio.indexOf(',');
                if (c > 0) {
                    audio = audio.substring(c + 1);
                }
            }
            audio = audio.replaceAll("\\s", "");
            if (blank(audio)) {
                fail(resp, 400, "缺少音频数据");
                return;
            }
            byte[] raw;
            try {
                raw = java.util.Base64.getDecoder().decode(audio);
            } catch (IllegalArgumentException e) {
                raw = java.util.Base64.getMimeDecoder().decode(audio);
            }
            int rate = wavRate(raw);
            System.out.println("[ASR] b64=" + audio.length() + " bytes=" + raw.length + " rate=" + rate);

            // 诊断：把浏览器上传的原始 WAV 落到临时目录，便于排查格式/音量问题
            try {
                java.io.File dump = new java.io.File(System.getProperty("java.io.tmpdir"), "wv_asr_last.wav");
                java.io.FileOutputStream fo = new java.io.FileOutputStream(dump);
                fo.write(raw);
                fo.close();
                int peak = 0;
                for (int i = 44; i + 1 < raw.length; i += 2) {
                    int v = Math.abs((short) ((raw[i] & 0xFF) | (raw[i + 1] << 8)));
                    if (v > peak) {
                        peak = v;
                    }
                }
                System.out.println("[ASR] peak=" + Math.round(peak * 100.0 / 32767) + "% saved=" + dump);
            } catch (Exception ignored) {
            }

            String tk = accessToken(apiKey, secretKey);
            JSONObject data = askBaidu(tk, audio, raw.length, rate);
            int errNo = data.optInt("err_no", -1);
            if (errNo != 0) {
                // 兼容百度对 speech 需 urlencode 的要求：失败时用编码后的字符串重试一次
                data = askBaidu(tk, URLEncoder.encode(audio, "UTF-8"), raw.length, rate);
                errNo = data.optInt("err_no", -1);
            }
            if (errNo != 0) {
                fail(resp, 502, "语音识别失败：" + data.optString("err_msg", "未知错误")
                        + "（音频 " + raw.length + " 字节 / " + rate + "Hz）");
                return;
            }
            JSONArray result = data.optJSONArray("result");
            String text = result != null && result.length() > 0 ? result.optString(0, "") : "";
            text = text.trim();
            if (text.isEmpty()) {
                fail(resp, 422, "没有听清，请再说一遍");
                return;
            }
            JSONObject out = new JSONObject();
            out.put("text", text);
            okData(resp, out);
        } catch (Exception e) {
            try {
                fail(resp, 500, "语音识别异常：" + e.getMessage());
            } catch (Exception ignored) {
            }
        }
    }

    /** 调用百度短语音识别，返回原始 JSON（含 err_no / result）。 */
    private JSONObject askBaidu(String token, String speech, int byteLen, int rate) throws Exception {
        JSONObject payload = new JSONObject();
        payload.put("format", "wav");
        payload.put("rate", rate);
        payload.put("channel", 1);
        payload.put("cuid", "warmvillage");
        payload.put("token", token);
        payload.put("speech", speech);
        payload.put("len", byteLen);
        payload.put("dev_pid", 1537);
        return new JSONObject(httpPost(ASR_URL, payload.toString(), "application/json"));
    }

    /** 从 WAV 头读取采样率，读不到时按 16000 处理。 */
    private int wavRate(byte[] raw) {
        if (raw == null || raw.length < 44) {
            return 16000;
        }
        String riff = new String(raw, 0, 4, java.nio.charset.StandardCharsets.US_ASCII);
        if (!"RIFF".equals(riff)) {
            return 16000;
        }
        long rate = (raw[24] & 0xFFL) | ((raw[25] & 0xFFL) << 8) | ((raw[26] & 0xFFL) << 16) | ((raw[27] & 0xFFL) << 24);
        return (rate >= 8000 && rate <= 48000) ? (int) rate : 16000;
    }

    /** 获取并缓存百度 access_token（有效期 30 天）。 */
    private String accessToken(String apiKey, String secretKey) throws Exception {
        long now = System.currentTimeMillis();
        if (token != null && now < tokenExpireAt) {
            return token;
        }
        synchronized (AsrServlet.class) {
            now = System.currentTimeMillis();
            if (token != null && now < tokenExpireAt) {
                return token;
            }
            String url = TOKEN_URL + "?grant_type=client_credentials"
                    + "&client_id=" + URLEncoder.encode(apiKey, "UTF-8")
                    + "&client_secret=" + URLEncoder.encode(secretKey, "UTF-8");
            JSONObject r = new JSONObject(httpGet(url));
            String tk = r.optString("access_token", "");
            if (tk.isEmpty()) {
                throw new IllegalStateException("获取百度 token 失败：" + r.optString("error_description", "请检查 API Key / Secret Key"));
            }
            int expires = r.optInt("expires_in", 2592000);
            token = tk;
            tokenExpireAt = now + (expires - 120L) * 1000L;
            return tk;
        }
    }

    private String httpGet(String urlStr) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(20000);
        try {
            InputStream in = conn.getResponseCode() >= 400 ? conn.getErrorStream() : conn.getInputStream();
            return read(in);
        } finally {
            conn.disconnect();
        }
    }

    private String httpPost(String urlStr, String body, String contentType) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(30000);
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type", contentType + "; charset=UTF-8");
        byte[] bs = body.getBytes("UTF-8");
        // 固定长度发送，避免 chunked 传输导致百度网关读到不完整的 speech
        conn.setFixedLengthStreamingMode(bs.length);
        try {
            OutputStream out = conn.getOutputStream();
            out.write(bs);
            out.flush();
            out.close();
            InputStream in = conn.getResponseCode() >= 400 ? conn.getErrorStream() : conn.getInputStream();
            return read(in);
        } finally {
            conn.disconnect();
        }
    }

    private String read(InputStream in) throws Exception {
        if (in == null) {
            return "";
        }
        BufferedReader reader = new BufferedReader(new InputStreamReader(in, "UTF-8"));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = reader.readLine()) != null) {
            sb.append(line);
        }
        reader.close();
        return sb.toString();
    }

    private boolean blank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
