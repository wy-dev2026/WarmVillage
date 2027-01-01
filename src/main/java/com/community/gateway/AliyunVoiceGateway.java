package com.community.gateway;

import com.community.dao.ElderlyDao;
import com.community.dao.LogDao;
import com.community.entity.Elderly;
import org.json.JSONObject;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Base64;
import java.util.Date;
import java.util.Map;
import java.util.TimeZone;
import java.util.TreeMap;
import java.util.UUID;

/**
 * 阿里云语音服务 · 语音单呼（SingleCallByTts）实现。
 *
 * 前置条件：账号已开通语音服务、TTS 模板审核通过、显号号码已报备，
 * 并且在 web.xml 配置 call.provider=aliyun 及对应的 AccessKey / 显号 / 模板 Code。
 */
public class AliyunVoiceGateway implements CallGateway {

    private static final String ENDPOINT = "https://dyvmsapi.aliyuncs.com/";

    private final String accessKeyId;
    private final String accessKeySecret;
    private final String calledShowNumber;
    private final String ttsCode;
    private final ElderlyDao elderlyDao = new ElderlyDao();
    private final LogDao logDao = new LogDao();

    public AliyunVoiceGateway(String accessKeyId, String accessKeySecret, String calledShowNumber, String ttsCode) {
        this.accessKeyId = accessKeyId;
        this.accessKeySecret = accessKeySecret;
        this.calledShowNumber = calledShowNumber;
        this.ttsCode = ttsCode;
    }

    @Override
    public Outcome placeCall(Long elderlyId, String callNo, int attempt) {
        Elderly e = elderlyDao.findById(elderlyId);
        if (e == null || e.getPhone() == null || e.getPhone().trim().isEmpty()) {
            return new Outcome(false, "老人档案缺少手机号，无法外呼", callNo);
        }
        try {
            Map<String, String> params = new TreeMap<>();
            params.put("AccessKeyId", accessKeyId);
            params.put("Action", "SingleCallByTts");
            params.put("Format", "JSON");
            params.put("RegionId", "cn-hangzhou");
            params.put("SignatureMethod", "HMAC-SHA1");
            params.put("SignatureNonce", UUID.randomUUID().toString());
            params.put("SignatureVersion", "1.0");
            params.put("Timestamp", utcNow());
            params.put("Version", "2017-05-25");
            params.put("CalledNumber", e.getPhone().trim());
            params.put("CalledShowNumber", calledShowNumber);
            params.put("OutId", callNo);
            params.put("TtsCode", ttsCode);
            params.put("TtsParam", "{\"name\":\"" + (e.getName() == null ? "" : e.getName()) + "\"}");
            params.put("PlayTimes", "2");
            params.put("Volume", "100");

            StringBuilder query = new StringBuilder();
            for (Map.Entry<String, String> en : params.entrySet()) {
                if (query.length() > 0) {
                    query.append('&');
                }
                query.append(percentEncode(en.getKey())).append('=').append(percentEncode(en.getValue()));
            }
            String signature = sign("GET&%2F&" + percentEncode(query.toString()), accessKeySecret);
            String url = ENDPOINT + "?Signature=" + percentEncode(signature) + "&" + query;

            String body = get(url);
            JSONObject j = new JSONObject(body);
            boolean ok = "OK".equalsIgnoreCase(j.optString("Code"));
            String msg = ok
                    ? "阿里云语音外呼已提交，CallId=" + j.optString("CallId") + "，callNo=" + callNo
                    : "阿里云语音外呼失败：" + body;
            System.out.println("[CallGateway.Aliyun] " + msg);
            logDao.audit(null, ok ? "ALIYUN_CALL" : "ALIYUN_CALL_FAIL", msg, "127.0.0.1");
            return new Outcome(ok, msg, callNo);
        } catch (Exception ex) {
            String msg = "阿里云语音外呼异常：" + ex.getMessage();
            System.err.println("[CallGateway.Aliyun] " + msg);
            logDao.audit(null, "ALIYUN_CALL_FAIL", msg + "，callNo=" + callNo, "127.0.0.1");
            return new Outcome(false, msg, callNo);
        }
    }

    private String get(String url) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(8000);
        conn.setReadTimeout(10000);
        int code = conn.getResponseCode();
        BufferedReader br = new BufferedReader(new InputStreamReader(
                code >= 400 ? conn.getErrorStream() : conn.getInputStream(), StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = br.readLine()) != null) {
            sb.append(line);
        }
        br.close();
        conn.disconnect();
        return sb.toString();
    }

    private static String utcNow() {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'");
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        return f.format(new Date());
    }

    private static String sign(String stringToSign, String secret) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA1");
        mac.init(new SecretKeySpec((secret + "&").getBytes(StandardCharsets.UTF_8), "HmacSHA1"));
        return Base64.getEncoder().encodeToString(mac.doFinal(stringToSign.getBytes(StandardCharsets.UTF_8)));
    }

    /** 阿里云 RPC 签名要求的百分号编码：空格→%20、*→%2A、~→~。 */
    private static String percentEncode(String value) {
        try {
            return URLEncoder.encode(value, "UTF-8")
                    .replace("+", "%20")
                    .replace("*", "%2A")
                    .replace("%7E", "~");
        } catch (Exception ex) {
            return value;
        }
    }
}
