package com.community.gateway;

import com.community.dao.ElderlyDao;
import com.community.dao.LogDao;
import com.community.entity.Elderly;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * 自建 CTI / SIP 网关实现：把外呼请求以 JSON POST 给网关，2xx 视为已受理。
 *
 * 请求体：{"elderlyId":1,"callNo":"CALL...","attempt":1,"phone":"138...","name":"张三"}
 * 可选的 call.http.token 会以 Authorization: Bearer &lt;token&gt; 发送。
 */
public class HttpVoiceGateway implements CallGateway {

    private final String url;
    private final String token;
    private final ElderlyDao elderlyDao = new ElderlyDao();
    private final LogDao logDao = new LogDao();

    public HttpVoiceGateway(String url, String token) {
        this.url = url;
        this.token = token;
    }

    @Override
    public Outcome placeCall(Long elderlyId, String callNo, int attempt) {
        Elderly e = elderlyDao.findById(elderlyId);
        if (e == null || e.getPhone() == null || e.getPhone().trim().isEmpty()) {
            return new Outcome(false, "老人档案缺少手机号，无法外呼", callNo);
        }
        try {
            JSONObject body = new JSONObject();
            body.put("elderlyId", elderlyId);
            body.put("callNo", callNo);
            body.put("attempt", attempt);
            body.put("phone", e.getPhone().trim());
            body.put("name", e.getName() == null ? "" : e.getName());

            HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(10000);
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            if (token != null && !token.isEmpty()) {
                conn.setRequestProperty("Authorization", "Bearer " + token);
            }
            OutputStream os = conn.getOutputStream();
            os.write(body.toString().getBytes(StandardCharsets.UTF_8));
            os.flush();
            os.close();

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

            boolean ok = code >= 200 && code < 300;
            String msg = ok
                    ? "网关已受理外呼，HTTP " + code + "，callNo=" + callNo
                    : "网关外呼失败，HTTP " + code + "：" + sb;
            System.out.println("[CallGateway.Http] " + msg);
            logDao.audit(null, ok ? "HTTP_CALL" : "HTTP_CALL_FAIL", msg, "127.0.0.1");
            return new Outcome(ok, msg, callNo);
        } catch (Exception ex) {
            String msg = "网关外呼异常：" + ex.getMessage();
            System.err.println("[CallGateway.Http] " + msg);
            logDao.audit(null, "HTTP_CALL_FAIL", msg + "，callNo=" + callNo, "127.0.0.1");
            return new Outcome(false, msg, callNo);
        }
    }
}
