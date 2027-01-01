package com.community.engine;

/**
 * 老人语音报平安 AI 分诊规则表（三档，按关键词优先级从高到低匹配）：
 *
 * <pre>
 * 档位   触发条件（关键词示例）                                  处置
 * 紧急   喘不上气、呼吸困难、胸口疼、起不来床、摔倒、晕倒、      路径 B：急救工单 + 通知家属/网格员
 *        救命、出血、中风、抽搐、叫不醒等高危词
 * 关注   头晕、乏力、有点累、头疼、不舒服、咳嗽、发烧等一般不适，  路径 A：异常核实 + 通知家属
 *        或出现“唉/受不了”等迟疑、痛苦语气
 * 正常   未命中以上任何高危/不适词，语气平稳                    仅入问安台账，当天免外呼
 * </pre>
 *
 * 边界说明：
 * 1. 优先匹配“紧急”，命中高危词即直接进 B 链，不再降级；
 * 2. “头晕”等一般不适归“关注”，只有晕倒、昏迷等丧失行动能力表述才归“紧急”；
 * 3. “无回应”只属于外呼没人接听的那一档，主动报平安一定会有语音内容，永不产生“无回应”。
 * 该分诊只做风险分级，不自动拨打 120，也不自动关闭任何已有事件或工单。
 */
public final class ReportSafeTriage {

    public static final int LEVEL_NORMAL = 0;
    public static final int LEVEL_ATTENTION = 1;
    public static final int LEVEL_EMERGENCY = 4;

    public static final String ST_NORMAL = "正常";
    public static final String ST_ATTENTION = "关注";
    public static final String ST_EMERGENCY = "紧急";

    /** 高危词：直接判定“紧急”，进入路径 B。 */
    private static final String[] EMERGENCY_WORDS = {
            "喘不上气", "喘不过气", "喘不上来", "呼吸困难", "憋气", "窒息",
            "胸口疼", "胸口痛", "胸痛", "胸闷", "胸口闷", "心口疼", "心慌得厉害", "心梗",
            "起不来床", "起不来", "站不起来", "动不了", "不能动",
            "摔倒", "跌倒", "摔了", "摔跤", "昏倒", "晕倒", "叫不醒",
            "救命", "快不行", "不行了", "呼救", "急救", "出血", "中风", "抽搐",
            "疼得厉害", "剧痛", "手脚麻", "说话不清", "口齿不清"
    };

    /** 一般不适词：判定“关注”，进入路径 A。头晕、乏力、有点累等均属此档。 */
    private static final String[] ATTENTION_WORDS = {
            "头晕", "眩晕", "头很晕", "晕得厉害", "有点晕", "乏力", "没力气", "有点累", "累",
            "没精神", "疲倦", "犯困", "有点不舒服", "不太舒服", "不舒服", "难受",
            "头疼", "头痛", "轻微", "咳嗽", "感冒", "发烧", "低烧", "睡不好", "没睡好",
            "睡不着", "食欲不好", "不想吃", "没胃口", "气短", "有点喘", "心慌", "酸痛",
            "腰疼", "腿疼", "关节疼", "有点难受", "勉强", "凑合", "一般般", "还行吧"
    };

    /** 迟疑/痛苦语气词：无明确症状时也会提升到关注。 */
    private static final String[] WEAK_TONE = {"唉", "哎哟", "唉哟", "难受", "受不了"};

    public static class Result {
        public int level;
        public String status;
        public String path;
        public String reason;
        public String text;
    }

    private ReportSafeTriage() {
    }

    public static Result judge(String speech) {
        Result r = new Result();
        r.text = speech == null ? "" : speech.trim();
        String text = r.text;

        String emergencyHit = firstHit(text, EMERGENCY_WORDS);
        if (emergencyHit != null) {
            r.level = LEVEL_EMERGENCY;
            r.status = ST_EMERGENCY;
            r.path = "B";
            r.reason = "关键词命中“" + emergencyHit + "”，判定为紧急";
            return r;
        }

        String attentionHit = firstHit(text, ATTENTION_WORDS);
        if (attentionHit != null) {
            r.level = LEVEL_ATTENTION;
            r.status = ST_ATTENTION;
            r.path = "A";
            r.reason = "关键词命中“" + attentionHit + "”，判定为关注";
            return r;
        }

        String toneHit = firstHit(text, WEAK_TONE);
        if (toneHit != null) {
            r.level = LEVEL_ATTENTION;
            r.status = ST_ATTENTION;
            r.path = "A";
            r.reason = "语气词“" + toneHit + "”显示状态欠佳，判定为关注";
            return r;
        }

        r.level = LEVEL_NORMAL;
        r.status = ST_NORMAL;
        r.path = null;
        r.reason = text.isEmpty() ? "未描述不适，默认正常" : "未命中异常关键词，语气平稳，判定为正常";
        return r;
    }

    private static String firstHit(String text, String[] words) {
        if (text == null || text.isEmpty()) {
            return null;
        }
        for (String w : words) {
            if (text.contains(w)) {
                return w;
            }
        }
        return null;
    }
}
