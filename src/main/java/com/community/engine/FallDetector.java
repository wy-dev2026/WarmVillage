package com.community.engine;

import org.json.JSONObject;

/**
 * 跌倒视觉判定：只做几何判断，不依赖具体视觉服务商。
 *
 * 两个条件同时满足才认为“躺着”：
 * 1) 脖子→髋部的躯干连线偏离垂直方向超过 60°（人躺下后躯干接近水平）；
 * 2) 髋部（腰部）位于画面下方（y 超过画面高度的 55%）。
 * 其余情况判为“站立/坐姿”；没有关键点时判为“未识别”。
 */
public class FallDetector {

    /** 躯干与垂直方向夹角阈值（度）。 */
    public static final double ANGLE_THRESHOLD = 60.0;
    /** 腰部高度阈值（占画面高度比例）。 */
    public static final double HIP_RATIO_THRESHOLD = 0.55;
    /** 关键点最低置信度：低于该值说明是误检（如把画里的人/物体当成人），不参与判定。 */
    public static final double MIN_SCORE = 0.3;

    public static class Verdict {
        public String posture = "未识别";
        public double angle = 0;
        public double hipRatio = 0;
        public String reason = "画面中未识别到人体关键点";
    }

    /**
     * @param person 百度云 person_info 单项（含 body_parts / location），可为 null
     * @param width  图片宽
     * @param height 图片高
     */
    public static Verdict detect(JSONObject person, int width, int height) {
        Verdict v = new Verdict();
        if (width <= 0) {
            width = 640;
        }
        if (height <= 0) {
            height = 480;
        }
        if (person == null) {
            return v;
        }
        JSONObject parts = person.optJSONObject("body_parts");
        if (parts == null) {
            return v;
        }

        JSONObject neck = parts.optJSONObject("neck");
        JSONObject hip = midHip(parts);
        if (neck == null || hip == null) {
            // 只拍到上半身时缺少脖子/髋部，不能瞎猜，交给“待核实”分支
            v.posture = "未识别";
            v.reason = "未取到脖子或髋部关键点（可能未拍到全身），无法判断姿态";
            return v;
        }

        // 置信度过滤：画中人、海报、摆设常被误检成人体，关键点分数会很低
        double neckScore = neck.optDouble("score", 1.0);
        double hipScore = avgScore(parts, "left_hip", "right_hip");
        if (neckScore < MIN_SCORE || hipScore < MIN_SCORE) {
            v.posture = "未识别";
            v.reason = "人体关键点置信度过低（脖子 " + round2(neckScore) + "，髋部 " + round2(hipScore)
                    + "），疑似误检，无法可靠判断姿态";
            return v;
        }
        double nx = neck.optDouble("x", 0);
        double ny = neck.optDouble("y", 0);
        double hx = hip.optDouble("x", 0);
        double hy = hip.optDouble("y", 0);

        double dx = Math.abs(hx - nx);
        double dy = Math.abs(hy - ny);
        // 与垂直方向的夹角：躯干完全竖直为 0°，完全水平为 90°
        double angle = Math.toDegrees(Math.atan2(dx, dy));
        double hipRatio = hy / height;

        v.angle = round1(angle);
        v.hipRatio = round3(hipRatio);
        boolean horizontal = angle >= ANGLE_THRESHOLD;
        boolean lowHip = hipRatio >= HIP_RATIO_THRESHOLD;
        if (horizontal && lowHip) {
            v.posture = "躺卧";
            v.reason = "躯干倾角 " + v.angle + "°（≥60°）且腰部高度 " + pct(hipRatio) + "（≥55%），判定躺卧";
        } else {
            v.posture = "站立/坐姿";
            if (!horizontal) {
                v.reason = "躯干基本竖直（倾角 " + v.angle + "°），判定站立/坐姿";
            } else {
                v.reason = "躯干虽倾斜但腰部位置偏高（" + pct(hipRatio) + "），判定坐姿";
            }
        }
        return v;
    }

    private static JSONObject midHip(JSONObject parts) {
        JSONObject l = parts.optJSONObject("left_hip");
        JSONObject r = parts.optJSONObject("right_hip");
        if (l != null && r != null) {
            JSONObject m = new JSONObject();
            m.put("x", (l.optDouble("x", 0) + r.optDouble("x", 0)) / 2.0);
            m.put("y", (l.optDouble("y", 0) + r.optDouble("y", 0)) / 2.0);
            return m;
        }
        return l != null ? l : r;
    }

    private static double avgScore(JSONObject parts, String a, String b) {
        double sum = 0;
        int n = 0;
        JSONObject pa = parts.optJSONObject(a);
        JSONObject pb = parts.optJSONObject(b);
        if (pa != null) {
            sum += pa.optDouble("score", 1.0);
            n++;
        }
        if (pb != null) {
            sum += pb.optDouble("score", 1.0);
            n++;
        }
        return n == 0 ? 1.0 : sum / n;
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private static double round1(double v) {
        return Math.round(v * 10.0) / 10.0;
    }

    private static double round3(double v) {
        return Math.round(v * 1000.0) / 1000.0;
    }

    private static String pct(double ratio) {
        return Math.round(ratio * 100) + "%";
    }
}
