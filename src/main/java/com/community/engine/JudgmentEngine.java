package com.community.engine;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * 两级判定引擎（独立领域服务，不写进 Controller / 定时任务）。
 *
 * 第一级：按键(DTMF) 优先于语音；第二级：语音语义。
 * 结果分四档，边界规则如下：
 *   紧急(4)：按键 2，或命中高危词（喘不上气、胸口疼、起不来床、摔倒、晕倒等）-> 路径 B；
 *   关注(1)：命中一般不适词（头晕、乏力、有点累、头疼、不舒服等）或接通后沉默/答非所问 -> 路径 A；
 *   正常(0)：按键 1，或明确肯定回答且未命中不适词；
 *   无回应(2)：仅用于外呼未接/拒接；主动报平安有语音内容，不产生这一档。
 */
public class JudgmentEngine {

    public static final int LEVEL_NORMAL = 0;
    public static final int LEVEL_ATTENTION = 1;
    public static final int LEVEL_NO_RESPONSE = 2;
    public static final int LEVEL_EMERGENCY = 4;

    public static final String ST_NORMAL = "正常";
    public static final String ST_ATTENTION = "关注";
    public static final String ST_NO_RESPONSE = "无回应";
    public static final String ST_EMERGENCY = "紧急";

    /** 高危词：直达路径 B（急救工单） */
    private static final Set<String> HIGH_RISK = new HashSet<String>(Arrays.asList(
            "喘不上气", "喘不过气", "喘不上来", "呼吸困难", "憋气",
            "胸口疼", "胸口痛", "胸痛", "胸闷", "胸口闷", "心口疼", "心梗",
            "起不来床", "起不来", "站不起来", "摔倒", "跌倒", "救命", "叫不应", "叫不醒",
            "晕倒", "昏倒", "出血", "中风", "抽搐", "不能动", "动不了", "快不行", "急救"));

    /** 一般不适词：路径 A 一级（头晕、乏力、有点累等归此档） */
    private static final Set<String> MILD_DISCOMFORT = new HashSet<String>(Arrays.asList(
            "难受", "头晕", "眩晕", "头疼", "头痛", "疼痛", "疼", "没力气", "乏力", "有点累", "累",
            "不舒服", "有点晕", "心慌", "咳嗽", "发烧", "感冒", "睡不着"));

    /** 肯定回答：正常 */
    private static final Set<String> POSITIVE = new HashSet<String>(Arrays.asList(
            "挺好", "很好", "还好", "没事", "吃了", "睡得好", "可以", "正常", "没问题", "好了", "不错", "嗯"));

    public static class Result {
        public int level;
        public String status;
        public String path;   // A / B / null
        public String reason;

        public Result(int level, String status, String path, String reason) {
            this.level = level;
            this.status = status;
            this.path = path;
            this.reason = reason;
        }
    }

    /**
     * @param answered 是否接通（false 直接判无回应）
     * @param dtmfKey  按键值，"1"=我没事，"2"=要求助
     * @param asrText  语音转写文本（可能为空）
     */
    public Result judge(boolean answered, String dtmfKey, String asrText) {
        if (!answered) {
            return new Result(LEVEL_NO_RESPONSE, ST_NO_RESPONSE, "A",
                    "未接/拒接（首次即触发，重拨并行动作）");
        }
        String speech = asrText == null ? "" : asrText.trim();

        // 按键优先级高于语音判定
        if ("2".equals(dtmfKey)) {
            return new Result(LEVEL_EMERGENCY, ST_EMERGENCY, "B", "老人按键 2：要求助");
        }
        if ("1".equals(dtmfKey)) {
            return new Result(LEVEL_NORMAL, ST_NORMAL, null, "老人按键 1：我没事（按键优先于语音）");
        }

        if (speech.length() == 0) {
            return new Result(LEVEL_ATTENTION, ST_ATTENTION, "A", "接通但沉默/无法识别语音");
        }
        if (containsAny(speech, HIGH_RISK)) {
            return new Result(LEVEL_EMERGENCY, ST_EMERGENCY, "B", "语音命中高危词");
        }
        if (containsAny(speech, MILD_DISCOMFORT)) {
            return new Result(LEVEL_ATTENTION, ST_ATTENTION, "A", "语音命中一般不适词");
        }
        if (containsAny(speech, POSITIVE)) {
            return new Result(LEVEL_NORMAL, ST_NORMAL, null, "语音为肯定回答");
        }
        return new Result(LEVEL_ATTENTION, ST_ATTENTION, "A", "答非所问/无法明确识别");
    }

    public static boolean containsAny(String text, Set<String> keywords) {
        for (String k : keywords) {
            if (text.contains(k)) {
                return true;
            }
        }
        return false;
    }

    /** 供配置化扩展：判定输入 -> 结果说明。 */
    public static String describe(int level) {
        switch (level) {
            case LEVEL_NORMAL: return ST_NORMAL;
            case LEVEL_ATTENTION: return ST_ATTENTION;
            case LEVEL_NO_RESPONSE: return ST_NO_RESPONSE;
            case LEVEL_EMERGENCY: return ST_EMERGENCY;
            default: return "未知";
        }
    }
}
