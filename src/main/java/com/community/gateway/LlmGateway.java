package com.community.gateway;

import com.community.dao.LogDao;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 大模型 / 智能客服适配器接口。
 * 规则（意图-槽位）优先匹配，未命中再调用大模型兜底；回答做白名单过滤防幻觉。
 * 课程设计默认使用 RuleBasedLlmGateway（零外部依赖），配置 KEY 后可切换真实实现。
 */
public interface LlmGateway {

    class Answer {
        public String text;
        public String hitType; // 规则 / 大模型

        public Answer(String text, String hitType) {
            this.text = text;
            this.hitType = hitType;
        }
    }

    Answer answer(String question);

    /** 规则兜底实现：政策与服务流程问答，回答限定在白名单话术内。 */
    class RuleBased implements LlmGateway {
        private final LogDao logDao = new LogDao();
        private final Map<String, String> rules = new LinkedHashMap<String, String>();

        public RuleBased() {
            rules.put("补贴", "居家养老补贴：凡本市户籍、年满80周岁且独居的老人，可申请每月200元。"
                    + "办理步骤：携带身份证、户口本到社区居委会领取申请表，网格员入户核实，街道民政科初审，"
                    + "区民政局复审，通过后次月发放至社保卡金融账户。本平台仅提供办事指引，不代收材料。");
            rules.put("医保", "门诊报销持医保电子凭证在定点医院直接结算；住院出院时在医保窗口即时结算；"
                    + "异地就医需提前在国家医保服务平台APP备案。本平台不提供材料上传与审批。");
            rules.put("反诈", "公检法不会电话办案，任何要求转账到“安全账户”的都是诈骗；高额保本收益都是骗局；"
                    + "索要验证码、要求屏幕共享的立即挂断。可疑来电请拨96110。");
            rules.put("服务", "生活服务由入驻第三方公司提供，包括食堂配送、上门洗澡、上门做饭、跑腿代取。"
                    + "下单后由服务商接单上门，费用直付服务商，平台不做资金池。");
            rules.put("能人", "居民可登记为社区能人，在能人工作台接单提供邻里维修、陪诊、理发等公益服务；"
                    + "完成服务并经居民确认后累计公益时长，可下载服务记录证明。");
            rules.put("活动", "社区活动包括义诊、老年课堂、免费理发、反诈科普等，可在用户端查看并报名，"
                    + "活动现场扫码签到。");
            rules.put("平安守护", "平台每日定时外呼独居老人，支持语音与按键两种交互：按1表示我没事，"
                    + "按2表示要求助。未接或异常会自动通知社区管理员，由管理员统一核实处理，"
                    + "必要时升级网格员上门。系统不自动拨打120，是否急救由社区管理员统一决策。");
            rules.put("提醒", "健康提醒支持吃药、体检、疫苗复查，可设置每天、每周、每月或自定义周期，"
                    + "到点会通过短信和语音播报推送。");
            rules.put("证明", "能人在能人工作台完成服务并经居民确认后累计公益时长，可查看并下载服务记录证明。");
            rules.put("账号", "社区管理员负责档案导入与台账，网格员负责上门处置与录入，居民可报名活动、点单或登记为社区能人，"
                    + "家属可接收告警回执，服务商在通过资质审核并签署协议后入驻。");
        }

        @Override
        public Answer answer(String question) {
            String q = question == null ? "" : question;
            String hit = "大模型";
            String text = null;
            for (Map.Entry<String, String> e : rules.entrySet()) {
                if (q.contains(e.getKey())) {
                    text = e.getValue();
                    hit = "规则";
                    break;
                }
            }
            if (text == null) {
                // 白名单兜底话术，避免幻觉
                text = "您好，我是社区智慧服务助手。我可以解答居家养老补贴、医保报销流程、反诈知识、"
                        + "生活服务、社区活动与公益服务等方面的问题。您可以这样问我：“怎么申请养老补贴？”";
                hit = "大模型";
            }
            logDao.aiQuestion(null, q, text, hit);
            return new Answer(text, hit);
        }
    }

    static LlmGateway getInstance() {
        return new RuleBased();
    }
}
