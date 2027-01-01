package com.community.servlet;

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
import java.text.Normalizer;
import java.util.Base64;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 检查单照片 OCR：提取血压、脉搏和血糖，返回给前端核对后再由用户保存。 */
@WebServlet("/api/user/health-metrics/recognize")
public class HealthReportRecognizeServlet extends BaseServlet {

    private static final int MAX_IMAGE_BYTES = 6 * 1024 * 1024;
    private static final Pattern BP_PAIR = Pattern.compile("(\\d{2,3})\\s*[/／]\\s*(\\d{2,3})");
    private static final Pattern SYSTOLIC = Pattern.compile("(?:收缩压|高压|SYS)\\D{0,12}(\\d{2,3})", Pattern.CASE_INSENSITIVE);
    private static final Pattern DIASTOLIC = Pattern.compile("(?:舒张压|低压|DIA)\\D{0,12}(\\d{2,3})", Pattern.CASE_INSENSITIVE);
    private static final Pattern PULSE = Pattern.compile("(?:脉搏|心率|PULSE|PUL)\\D{0,12}(\\d{2,3})", Pattern.CASE_INSENSITIVE);
    private static final Pattern GLUCOSE = Pattern.compile("(?:空腹血糖|餐后血糖|随机血糖|血糖|葡萄糖|GLU)\\D{0,12}(\\d{1,2}(?:\\.\\d{1,2})?)", Pattern.CASE_INSENSITIVE);

    private String apiKey = "";
    private String secretKey = "";

    @Override
    public void init() {
        apiKey = cfg("health.apiKey", cfg("baidu.apiKey", cfg("fraud.apiKey", cfg("vision.apiKey", ""))));
        secretKey = cfg("health.secretKey", cfg("baidu.secretKey", cfg("fraud.secretKey", cfg("vision.secretKey", ""))));
    }

    private String cfg(String key, String def) {
        String v = com.community.util.ConfigUtil.get(getServletContext(), key);
        return v == null || v.trim().isEmpty() ? def : v.trim();
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireRole(req, resp, "ELDER", "FAMILY", "ADMIN", "GRID")) {
            return;
        }
        JSONObject body = WebUtil.readJson(req);
        String imageBase64 = body.optString("imageBase64", "").trim();
        if (imageBase64.isEmpty()) {
            fail(resp, 400, "请先拍照或上传检查单图片");
            return;
        }
        if (imageBase64.length() > MAX_IMAGE_BYTES * 2) {
            fail(resp, 400, "图片过大，请重新拍摄或压缩后再试");
            return;
        }
        if (apiKey.isEmpty() || secretKey.isEmpty()) {
            fail(resp, 422, "文字识别服务尚未配置，请先在 web.xml 中配置百度 OCR 密钥");
            return;
        }

        String text;
        try {
            text = ocr(decodeImage(imageBase64));
        } catch (IllegalArgumentException e) {
            fail(resp, 400, "图片数据无法解析或超过 6MB，请重新选择 JPG/PNG 图片");
            return;
        } catch (IOException e) {
            fail(resp, 422, e.getMessage());
            return;
        }
        if (text == null || text.trim().isEmpty()) {
            fail(resp, 422, "照片里没有识别到清晰文字，请光线充足、正对检查单重新拍摄");
            return;
        }

        JSONArray items = extractItems(text);
        JSONObject data = new JSONObject();
        data.put("text", clip(text.trim(), 5000));
        data.put("items", items);
        data.put("recognized", items.length() > 0);
        data.put("message", items.length() > 0
                ? "识别到 " + items.length() + " 项可回填指标，请核对后填入表单"
                : "已识别检查单文字，但未找到可靠的血压或血糖数值，请手动填写");
        okData(resp, data);
    }

    /** 仅提取当前健康档案支持的指标；不能确定的结果不返回，避免误填。 */
    private JSONArray extractItems(String rawText) {
        String text = Normalizer.normalize(rawText, Normalizer.Form.NFKC);
        JSONArray items = new JSONArray();

        Integer systolic = firstInt(SYSTOLIC, text);
        Integer diastolic = firstInt(DIASTOLIC, text);
        if (!validBp(systolic, diastolic)) {
            Matcher m = BP_PAIR.matcher(text);
            while (m.find()) {
                Integer pairSys = parseInt(m.group(1));
                Integer pairDia = parseInt(m.group(2));
                if (validBp(pairSys, pairDia)) {
                    systolic = pairSys;
                    diastolic = pairDia;
                    break;
                }
            }
        }
        if (validBp(systolic, diastolic)) {
            Integer pulse = firstInt(PULSE, text);
            JSONObject item = new JSONObject();
            item.put("metricType", "血压");
            item.put("systolic", systolic);
            item.put("diastolic", diastolic);
            if (pulse != null && pulse >= 20 && pulse <= 250) {
                item.put("pulse", pulse);
            }
            String value = systolic + "/" + diastolic + " mmHg";
            if (pulse != null && pulse >= 20 && pulse <= 250) {
                value += " · 脉搏 " + pulse + " 次/分";
            }
            item.put("valueText", value);
            items.put(item);
        }

        Double glucose = firstDouble(GLUCOSE, text);
        if (glucose != null && glucose >= 0.5 && glucose <= 40) {
            double value = Math.round(glucose * 10) / 10.0;
            JSONObject item = new JSONObject();
            item.put("metricType", "血糖");
            item.put("glucose", value);
            item.put("valueText", value + " mmol/L");
            items.put(item);
        }
        return items;
    }

    private boolean validBp(Integer systolic, Integer diastolic) {
        return systolic != null && diastolic != null
                && systolic >= 50 && systolic <= 300
                && diastolic >= 20 && diastolic <= 200
                && diastolic < systolic;
    }

    private Integer firstInt(Pattern pattern, String text) {
        Matcher m = pattern.matcher(text);
        return m.find() ? parseInt(m.group(1)) : null;
    }

    private Integer parseInt(String value) {
        try {
            return Integer.valueOf(value);
        } catch (Exception e) {
            return null;
        }
    }

    private Double firstDouble(Pattern pattern, String text) {
        Matcher m = pattern.matcher(text);
        if (!m.find()) {
            return null;
        }
        try {
            return Double.valueOf(m.group(1));
        } catch (Exception e) {
            return null;
        }
    }

    private byte[] decodeImage(String value) {
        String raw = value;
        int index = raw.indexOf("base64,");
        if (index >= 0) {
            raw = raw.substring(index + 7);
        }
        byte[] bytes = Base64.getMimeDecoder().decode(raw.trim());
        if (bytes.length == 0 || bytes.length > MAX_IMAGE_BYTES) {
            throw new IllegalArgumentException("图片为空或过大");
        }
        return bytes;
    }

    private String ocr(byte[] image) throws IOException {
        String tokenUrl = "https://aip.baidubce.com/oauth/2.0/token?grant_type=client_credentials"
                + "&client_id=" + URLEncoder.encode(apiKey, "UTF-8")
                + "&client_secret=" + URLEncoder.encode(secretKey, "UTF-8");
        JSONObject tokenJson = new JSONObject(http(tokenUrl, null));
        String token = tokenJson.optString("access_token", "");
        if (token.isEmpty()) {
            throw new IOException("文字识别服务认证失败，请检查百度 OCR 密钥");
        }

        String url = "https://aip.baidubce.com/rest/2.0/ocr/v1/general_basic?access_token="
                + URLEncoder.encode(token, "UTF-8");
        String form = "image=" + URLEncoder.encode(Base64.getEncoder().encodeToString(image), "UTF-8")
                + "&detect_direction=true";
        JSONObject result = new JSONObject(http(url, form));
        if (result.has("error_code")) {
            throw new IOException(ocrError(result.optInt("error_code", 0)));
        }
        JSONArray words = result.optJSONArray("words_result");
        StringBuilder text = new StringBuilder();
        if (words != null) {
            for (int i = 0; i < words.length(); i++) {
                text.append(words.getJSONObject(i).optString("words", "")).append('\n');
            }
        }
        return text.toString().trim();
    }

    private String ocrError(int code) {
        switch (code) {
            case 6:
                return "文字识别服务未开通，请在百度智能云开通「通用文字识别（标准版）」";
            case 17:
                return "今日文字识别额度已用完，请明天再试或手动填写";
            case 18:
                return "识别请求太频繁，请稍等几秒再试";
            case 19:
                return "识别总量已超限，请稍后再试或手动填写";
            case 216201:
                return "图片格式不支持，请换一张 JPG/PNG 检查单照片";
            case 216202:
                return "图片太大，请重新拍摄或压缩后再上传";
            default:
                return "文字识别失败（错误码 " + code + "），请重新拍摄或手动填写";
        }
    }

    private String http(String url, String form) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(8000);
        conn.setReadTimeout(30000);
        if (form != null) {
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
            OutputStream os = conn.getOutputStream();
            os.write(form.getBytes(StandardCharsets.UTF_8));
            os.close();
        }
        int code = conn.getResponseCode();
        InputStream in = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
        if (in == null) {
            throw new IOException("文字识别服务无响应，请稍后再试");
        }
        BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        StringBuilder response = new StringBuilder();
        String line;
        while ((line = reader.readLine()) != null) {
            response.append(line);
        }
        reader.close();
        if (code >= 400) {
            throw new IOException("文字识别服务返回 HTTP " + code + "，请稍后再试");
        }
        return response.toString();
    }

    private String clip(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max) + "…";
    }
}
