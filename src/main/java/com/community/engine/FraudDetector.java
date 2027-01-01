package com.community.engine;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * 反诈风险识别引擎：对 OCR 出来的文字做关键词 + 组合规则评分。
 * 每个命中都对应一类骗术和一条可执行的建议，结果可解释。
 */
public class FraudDetector {

    private static class Rule {
        final String category;
        final int weight;
        final String advice;
        final String[] words;

        Rule(String category, int weight, String advice, String... words) {
            this.category = category;
            this.weight = weight;
            this.advice = advice;
            this.words = words;
        }
    }

    private static final Rule[] RULES = new Rule[]{
        new Rule("冒充公检法", 4, "公检法机关不会电话办案，也不会让你把钱转到“安全账户”。挂断电话，拨 110 或 96110 核实。",
                "公安", "警察", "检察院", "法院", "通缉", "逮捕", "洗钱", "涉案", "安全账户", "资金审查", "配合调查"),
        new Rule("刷单返利", 4, "所有“做任务返佣金、点赞赚钱、刷单提现”都是诈骗，前几单小额返利只为放长线。",
                "刷单", "返利", "做任务", "佣金", "点赞赚钱", "垫付", "连单"),
        new Rule("虚假投资理财", 4, "陌生人推荐“稳赚不赔、内部消息、导师带单”的理财都是骗局，钱转出去就追不回来。",
                "稳赚", "内幕", "原始股", "虚拟币", "导师", "高回报", "炒股群", "带单", "交易所"),
        new Rule("冒充客服退款", 3, "退款、理赔只走原支付渠道。让你下载 APP、共享屏幕、先转账验证的，都是诈骗。",
                "退款", "理赔", "订单异常", "快递丢失", "双倍赔偿", "共享屏幕"),
        new Rule("索要验证码密码", 4, "验证码和银行卡密码绝不能告诉任何人，哪怕对方自称客服、银行或公安。",
                "验证码", "密码", "动态码", "短信码", "U盾"),
        new Rule("要求转账汇款", 4, "凡是要求向陌生账户转账、扫码付款的，先挂断，给子女或社区打个电话核实。",
                "转账", "汇款", "打款", "扫码付", "银行卡号", "对公账户"),
        new Rule("贷款/先交费", 3, "放款前收保证金、解冻费，或领奖前先交钱的，都是诈骗；“注销账户否则上征信”也是吓唬人的。",
                "无抵押", "低息", "贷款", "额度", "解冻费", "保证金", "上征信", "注销账户", "逾期冻结"),
        new Rule("冒充熟人领导", 3, "亲友、领导突然换新号要钱，一定要电话或当面核实，不要只信文字。",
                "我是你", "领导", "老同学", "战友", "借钱", "换号", "帮忙转账"),
        new Rule("养老保健品", 2, "“包治百病、以房养老、高息养老理财、专家讲座送礼品”是涉老诈骗的高发套路。",
                "包治百病", "神药", "免费体检", "以房养老", "养老投资", "保健品", "专家讲座"),
        new Rule("中奖免费领取", 2, "“中奖、免费领、红包待领取”多为钓鱼，领奖前要先交钱的，一定是诈骗。",
                "中奖", "免费领", "红包", "领取奖品", "福利发放"),
        new Rule("可疑链接二维码", 2, "陌生短信、群聊里的链接不要点，陌生二维码不要扫，更不要安装来路不明的 APP。",
                "http", "点击链接", "扫码", "下载app", "安装包"),
        new Rule("恐吓威胁话术", 2, "用“冻结、停用、起诉、上门”制造恐慌的，基本是诈骗。越吓唬你，越要先挂电话。",
                "冻结", "停用", "注销", "起诉", "上门", "通缉令")
    };

    /**
     * @param rawText OCR 文字或用户粘贴的内容
     * @return level / score / matched / advice / charCount
     */
    public static JSONObject analyze(String rawText) {
        String text = rawText == null ? "" : rawText;
        String lower = text.toLowerCase();

        JSONArray matched = new JSONArray();
        List<String> advice = new ArrayList<String>();
        int score = 0;

        for (Rule r : RULES) {
            JSONArray hits = new JSONArray();
            for (String w : r.words) {
                if (lower.contains(w.toLowerCase())) {
                    hits.put(w);
                }
            }
            if (hits.length() > 0) {
                // 同一类骗术命中多个词只做小幅加权，避免误伤
                score += r.weight + Math.min(hits.length() - 1, 2);
                JSONObject m = new JSONObject();
                m.put("category", r.category);
                m.put("words", hits);
                matched.put(m);
                if (!advice.contains(r.advice)) {
                    advice.add(r.advice);
                }
            }
        }

        String level;
        if (score >= 6) {
            level = "高危";
        } else if (score >= 3) {
            level = "可疑";
        } else if (score >= 1) {
            level = "低风险";
        } else {
            level = "未见明显诈骗特征";
        }

        JSONObject o = new JSONObject();
        o.put("score", score);
        o.put("level", level);
        o.put("matched", matched);
        o.put("advice", new JSONArray(advice));
        o.put("charCount", text.length());
        return o;
    }
}
