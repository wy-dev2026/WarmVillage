package com.community.dao;

import java.util.List;
import java.util.Map;

/**
 * 智能客服知识库 DAO。
 * kb_document 同时承载人工整理的办事指南/服务流程，以及从公告、活动、服务商同步的文档。
 */
public class KbDao extends BaseDao {

    /** 首次访问时补齐人工文档，并增量同步公告 / 活动 / 服务商。 */
    public void ensureSeeded() {
        long manual = count("SELECT COUNT(*) FROM kb_document WHERE source_type='MANUAL'");
        if (manual == 0) {
            seedManual();
        }
        seedNewContent();
        update("INSERT INTO kb_document(category,title,content,keywords,source_type,source_id)"
                + " SELECT CASE WHEN n.type='反诈科普' THEN '反诈科普' WHEN n.type='社区通知' THEN '政策法规'"
                + " ELSE '政策法规' END, n.title, n.content, '', 'NOTICE', n.id"
                + " FROM notice n WHERE NOT EXISTS (SELECT 1 FROM kb_document d"
                + " WHERE d.source_type='NOTICE' AND d.source_id=n.id)");
        update("INSERT INTO kb_document(category,title,content,keywords,source_type,source_id)"
                + " SELECT '活动介绍', CONCAT(a.title,'（',a.type,'）'),"
                + " CONCAT(a.content,' 时间：',DATE_FORMAT(a.start_time,'%Y-%m-%d %H:%i'),' 至 ',"
                + " DATE_FORMAT(a.end_time,'%H:%i'),'；地点：',a.place,'；名额：',a.quota,"
                + " ' 人；状态：',a.status), CONCAT(a.type,',活动,报名'), 'ACTIVITY', a.id"
                + " FROM activity a WHERE NOT EXISTS (SELECT 1 FROM kb_document d"
                + " WHERE d.source_type='ACTIVITY' AND d.source_id=a.id)");
        update("INSERT INTO kb_document(category,title,content,keywords,source_type,source_id)"
                + " SELECT '服务流程', CONCAT('服务商：',p.company_name),"
                + " CONCAT('资质：',p.qualification,'；服务范围：',p.service_scope,'；服务区域：',p.service_area,"
                + " '；联系人：',p.contact_name,' ',p.contact_phone,'；协议状态：',p.agreement_status,"
                + " '；评分：',p.rating,'；准入状态：',p.status),"
                + " CONCAT(p.service_scope,',服务商,预约'), 'PROVIDER', p.id"
                + " FROM service_provider p WHERE NOT EXISTS (SELECT 1 FROM kb_document d"
                + " WHERE d.source_type='PROVIDER' AND d.source_id=p.id)");
    }

    private void seedManual() {
        insert("INSERT INTO kb_document(category,title,content,keywords,source_type,source_id) VALUES(?,?,?,?, 'MANUAL', NULL)",
                "办事指南", "居家养老补贴申请指南",
                "适用对象：户籍在本市、年满 80 周岁且独居的老人，可申请每月 200 元居家养老补贴。\n"
                        + "办理步骤：1. 携带身份证、户口本、社保卡到社区居委会领取《居家养老补贴申请表》；"
                        + "2. 网格员入户核实居住情况并签字；3. 街道民政科初审，区民政局复审；"
                        + "4. 审核通过后次月发放至社保卡金融账户。\n"
                        + "办理地点：社区居委会民政窗口。所需材料：身份证、户口本、社保卡。\n"
                        + "温馨提示：本平台只提供政策解读与步骤指引，不代收材料、不做审批。",
                "补贴,养老,高龄,独居,申请,材料,居委会,社保卡");
        insert("INSERT INTO kb_document(category,title,content,keywords,source_type,source_id) VALUES(?,?,?,?, 'MANUAL', NULL)",
                "办事指南", "医保门诊与住院报销指南",
                "门诊报销：持医保电子凭证在定点医院直接结算。\n"
                        + "住院报销：出院时在医院医保窗口即时结算；异地就医需提前在国家医保服务平台 APP 备案。\n"
                        + "所需材料：医保电子凭证或社保卡、诊断证明、费用清单。\n"
                        + "办理地点：定点医院医保窗口。本平台不提供材料上传与审批功能。",
                "医保,报销,门诊,住院,异地就医,备案,社保卡");
        insert("INSERT INTO kb_document(category,title,content,keywords,source_type,source_id) VALUES(?,?,?,?, 'MANUAL', NULL)",
                "办事指南", "能人公益服务时长与服务记录证明",
                "办理流程：1. 居民登记为社区能人；2. 在居民端「能人工作台」按技能接单；"
                        + "3. 上门服务后上传服务记录与小结；4. 居民确认完成后累计公益时长，可查看并下载服务记录证明。\n"
                        + "所需材料：无需纸质材料，以平台服务记录为准。\n"
                        + "办理地点：社区智慧服务平台 / 能人工作台。",
                "能人,公益时长,服务记录,证明,接单,邻里互助");
        insert("INSERT INTO kb_document(category,title,content,keywords,source_type,source_id) VALUES(?,?,?,?, 'MANUAL', NULL)",
                "服务流程", "生活服务（社区直办工单）办理流程",
                "居民可以在居民端「生活服务」页用一句话描述需求，或直接填写表单提交。\n"
                        + "可办理类型：助餐（食堂送餐）、维修（水管、龙头、电路、空调等）、隐患上报（楼道堆物、漏水、线缆、破损）、代办（代买、代取快递、买药）。\n"
                        + "处理流程：提交后工单进入待处理，社区或网格员接单，安排上门或配送，完成后闭环。\n"
                        + "响应时限：助餐约 1 小时；维修约 24 小时；代办约 48 小时；隐患按等级 24 至 72 小时。\n"
                        + "进度查询：在「我的工单」中查看状态与处理记录。",
                "生活服务,工单,助餐,维修,隐患,代办,上门,接单,闭环");
        insert("INSERT INTO kb_document(category,title,content,keywords,source_type,source_id) VALUES(?,?,?,?, 'MANUAL', NULL)",
                "服务流程", "第三方服务商预约下单流程",
                "平台不自营、不派师傅。入驻并签署协议的第三方服务商提供食堂配送、上门洗澡、上门做饭、跑腿代取等服务。\n"
                        + "下单流程：在居民端「生活服务」选择服务商与服务类型，填写地址和预约时间，提交订单；服务商接单后上门，费用直付服务商。\n"
                        + "平台不做资金池，不代收费用；服务完成后可在订单中评价。\n"
                        + "如对服务有异议，可联系服务商或向社区网格员反映。",
                "服务商,预约,下单,配送,上门,费用,直付,评价");
        insert("INSERT INTO kb_document(category,title,content,keywords,source_type,source_id) VALUES(?,?,?,?, 'MANUAL', NULL)",
                "服务流程", "AI 平安守护每日问安流程",
                "平台每日定时对独居老人发起外呼问安，支持语音与按键两种方式：按 1 表示我没事，按 2 表示需要帮助。\n"
                        + "未接听或异常时，系统会自动通知社区管理员，由管理员统一核实处理，必要时升级网格员上门，形成未闭环事件跟踪。\n"
                        + "连续多次未接通的老人会进入重点关爱名单，由网格员重点走访。\n"
                        + "系统不会自动拨打 120，是否需要急救由社区管理员统一决策。",
                "平安守护,外呼,问安,未接听,管理员,网格员,重点关爱,120");
        insert("INSERT INTO kb_document(category,title,content,keywords,source_type,source_id) VALUES(?,?,?,?, 'MANUAL', NULL)",
                "服务流程", "社区活动与签到流程",
                "居民可在居民端「社区活动」查看义诊、老年课堂、免费理发、反诈科普等活动，点击报名即可。\n"
                        + "报名成功后按活动时间到达活动地点，现场扫码签到。\n"
                        + "名额有限，先到先得；如无法参加请提前取消报名，把机会留给其他居民。\n"
                        + "活动信息以社区最新公告为准。",
                "活动,报名,签到,义诊,老年课堂,理发,反诈,名额");
        insert("INSERT INTO kb_document(category,title,content,keywords,source_type,source_id) VALUES(?,?,?,?, 'MANUAL', NULL)",
                "服务流程", "能人登记与邻里互助接单",
                "居民可在居民端「邻里互助」发起求助，由社区能人在「能人工作台」按技能接单。\n"
                        + "上门服务完成后上传服务记录与小结，居民确认后累计公益时长。\n"
                        + "能人可在工作台「成长档案」查看累计公益时长并下载服务记录证明。\n"
                        + "邻里互助为无偿帮扶，适合小修小补、顺路搭手。",
                "能人,邻里互助,接单,服务记录,公益时长,服务证明");
    }

    /** 新增功能模块讲解：按标题增量补齐，已存在的文档不会重复插入。 */
    private void seedNewContent() {
        insertManualIfMissing("服务流程", "健康中心（吃药提醒与健康档案）",
                "居民端「健康中心」包含「吃药提醒」和「健康档案」两个页签，默认打开吃药提醒。\n"
                        + "吃药提醒：可查看今日吃药任务并点“我已确认”，也可修改当天药品名称、时间或确认状态（仅影响当天）；"
                        + "支持设置吃药定点闹钟（如 08:00、12:30），可开启、关闭或删除；长期提醒规则按天、周、月周期执行。\n"
                        + "健康档案：可录入血压（收缩压、舒张压、可选脉搏）和血糖，系统自动判断正常、偏高或异常并给出处置建议，异常会标红提醒；"
                        + "支持查看近 7/30/90 天概览、异常提醒、趋势与最近记录，也可删除记录。\n"
                        + "温馨提示：健康数据仅供日常记录和参考，不能替代医生诊断；如有不适请及时就医。",
                "健康中心,吃药提醒,健康档案,血压,血糖,脉搏,闹钟,长期提醒,异常,趋势");
        insertManualIfMissing("服务流程", "健康档案测量单拍照 AI 识别",
                "在「健康中心 → 健康档案」点击“上传测量单照片，AI 识别”，可选择血压、血糖检查单或测量仪照片（JPG/PNG）。\n"
                        + "系统会调用文字识别提取照片中的数值，目前只支持识别血压（含脉搏）和血糖三类指标；"
                        + "识别结果会先显示出来，需要点“填入表单”并核对无误后，再点“保存测量记录”。\n"
                        + "识别结果不会自动写入档案，照片仅用于本次识别，不会保存到健康档案。\n"
                        + "如果照片模糊、光线不足或未识别到数值，可重新拍摄或直接手动填写。AI 识别仅供参考，请以实际测量和医生意见为准。",
                "AI识别,拍照,照片,测量单,检查单,化验单,血压,血糖,脉搏,健康档案,OCR");
        insertManualIfMissing("服务流程", "社区养老院（嵌入式养老服务中心）",
                "「社区养老院」是家门口的嵌入式养老服务中心，不做外部机构黄页。\n"
                        + "可预约的服务项目只有以下 6 类：日间照料、助浴、康复护理、助餐、陪伴读报、喘息服务。每个项目会说明服务内容、时长、适合人群和注意事项，收费仅作展示，不涉及线上支付和资金流转。\n"
                        + "居民可在页面查看服务项目和自己的预约记录；老人的各项服务记录会统一归入其服务档案，便于家属和社区了解。",
                "社区养老院,养老,日间照料,助浴,康复护理,助餐,陪伴读报,喘息服务,服务项目,预约服务,嵌入式");
        insertManualIfMissing("服务流程", "社区养老院预约服务与喘息服务流程",
                "预约服务流程：居民或家属选择服务项目并提交预约后，状态依次为“待确认 → 已安排 → 服务中 → 已完成 → 已评价”，"
                        + "由社区管理员统一审核并确认服务时间，服务完成后可评价并留存服务记录。\n"
                        + "喘息服务面向长期照护老人的家属，分四步：1. 家属填写申请（老人情况、托养日期、联系人）；"
                        + "2. 社区管理员审核并安排服务机构；3. 到期完成托养；4. 家属回访打分。申请记录会存入老人的服务档案。\n"
                        + "如需取消或调整预约，请联系社区管理员或网格员协助处理。",
                "养老院预约,预约服务,待确认,已安排,服务中,已完成,已评价,喘息服务,托养,家属,申请,回访");
        insertManualIfMissing("服务流程", "照护需求评估（ADL 巴氏量表）与政策速查",
                "照护需求评估采用国际通用的 ADL 巴氏量表，通过吃饭、穿衣、上下床、如厕、行走、洗澡 6 项日常能力问答，自动计算老人的照护等级，"
                        + "避免仅凭主观判断失能或半失能；评估结果会用于推荐合适的养老服务项目。\n"
                        + "政策速查是纯查询工具：填写老人年龄和身体状态后，系统会按包头市现行养老政策匹配高龄津贴、经济困难老年人养老服务补贴、"
                        + "失能老年人护理补贴、居家适老化改造补贴、老年助餐优惠等，并展示申请条件、所需材料和办理渠道。\n"
                        + "政策速查不提供在线申请、审批或缴费功能，具体以包头市民政局、旗县区民政局和社区居委会最新通知为准。",
                "照护评估,ADL,巴氏量表,失能,半失能,照护等级,政策速查,高龄津贴,护理补贴,助餐补贴,申请条件");
        insertManualIfMissing("服务流程", "邻里互助（便民求助与公共报修）",
                "「邻里互助」分为便民求助和公共报修两类。便民求助适合小修小补、顺路搭手等日常难事；公共报修适合楼道灯不亮、路面破损、公共设施损坏等问题。\n"
                        + "便民求助流程：居民提交求助（可按住说话转文字，录音最长 15 秒）→ 管理员审核 → 社区能人接单 → 能人上门服务并上传服务记录 → 居民确认评价；"
                        + "15 分钟内无人接单时，由管理员兜底派单。状态为“待审核 → 待接单 → 服务中 → 待确认 → 已完成”，驳回会说明原因并标记“已驳回”。\n"
                        + "公共报修流程：居民填写报修信息 → 管理员受理并指派网格员 → 网格员处理并回传现场照片 → 居民确认评价后闭环。\n"
                        + "社区能人是具备维修、陪诊、理发等技能的居民，由管理员维护能人库并拥有独立工作台；邻里互助为无偿帮扶，不设置志愿时长、勋章或证书。如需专业付费服务，请另找服务商。",
                "邻里互助,便民求助,公共报修,社区能人,能人,接单,派单,兜底,服务记录,评价,报修,维修,陪诊,理发,语音");
        insertManualIfMissing("服务流程", "平安守护：报平安与紧急求助",
                "「平安守护」把每日问安外呼、一键求助、摔倒检测和语音报平安四个入口汇总到同一套问安台账。\n"
                        + "报平安只能由老人本人操作，不能由家属或他人代报；支持按住说话，系统会把语音转成文字并按内容判断："
                        + "出现喘不上气、起不来床、胸口疼等高危词直接按紧急处理并生成急救工单；出现头晕、乏力等一般不适按“关注”通知管理员核实；其余按正常记录。"
                        + "报平安判定为正常时不会自动关闭已有的异常事件或急救工单，需管理员人工确认。\n"
                        + "一键求助会通知社区管理员和网格员，系统不会自动拨打 120；是否需要送医由管理员核实后二选一“已送医 / 无需送医”并全程留痕，误报可由管理员复核撤销。\n"
                        + "平安守护的所有核实和决策由社区管理员负责，家属只读查看进度并接收知悉通知。",
                "平安守护,报平安,语音报平安,一键求助,紧急求助,急救工单,管理员,网格员,120,高危,关注,撤销,台账");
        insertManualIfMissing("服务流程", "摔倒检测与 AI 双校验",
                "安卓老人端提供后台摔倒守护：开启后前台常驻通知栏显示“守护中”，锁屏或切到其他应用仍持续读取加速度传感器。\n"
                        + "判定分三步：先检测失重（合加速度明显变小）→ 再检测撞击（加速度突然增大）→ 撞击后持续静止约 1.2 秒；"
                        + "触发后会弹出 10 秒防误报倒计时，老人可手动取消，超时未取消才自动上报。\n"
                        + "手机在失重瞬间会静默抓拍照片，后端结合加速度和照片做四格判定：加速度摔倒且视觉躺卧进入急救工单链路；"
                        + "加速度摔倒但视觉非躺卧或未识别，直派网格员 15 分钟内上门核实；加速度未摔倒且视觉躺卧按正常躺卧处理不告警。\n"
                        + "跌倒检测优先级高于主动报平安，10 秒倒计时期间的报平安操作不会生效，避免误消警。",
                "摔倒检测,跌倒检测,加速度,失重,抓拍,AI双校验,躺卧,防误报,倒计时,守护中,网格员");
        insertManualIfMissing("反诈科普", "反诈防骗识别与反诈大闯关",
                "「反诈防骗」支持上传可疑短信、聊天记录、网页截图（PNG/JPG，小于 6MB），或直接粘贴可疑文字。\n"
                        + "系统先用文字识别提取截图中的文字，再用反诈规则引擎匹配冒充公检法、刷单返利、虚假投资理财、冒充客服退款、索要验证码密码、"
                        + "要求转账汇款、贷款先交费、冒充熟人领导、养老保健品、中奖免费领取、可疑链接二维码、恐吓威胁话术等常见骗术，"
                        + "给出风险分和“高危 / 可疑 / 低风险 / 未见明显诈骗特征”等级、命中的骗术类别和处置建议，并支持语音播报。\n"
                        + "识别结果仅供参考，涉及转账请先联系家人、社区网格员或拨打 96110 核实；紧急情况拨打 110。\n"
                        + "「反诈大闯关」是答题 PK 小游戏，答对前进、答错有讲解，可在反诈防骗页面进入。",
                "反诈,防骗,诈骗,截图识别,OCR,风险,高危,可疑,低风险,96110,110,验证码,转账,安全账户,反诈大闯关");
        insertManualIfMissing("服务流程", "社区食堂订餐流程",
                "居民端「社区食堂」提供今日菜单、选菜下单、模拟支付、评价和我的订餐记录。\n"
                        + "进入食堂页面后可查看当日菜品和图片，选择菜品加入餐盘并提交订单；下单后可在“我的订餐”查看订单状态和记录，用餐后可对菜品和服务进行评价。\n"
                        + "社区食堂收费展示和支付为演示流程，不涉及真实资金扣款；如对订餐有疑问，可联系社区管理员或网格员。",
                "社区食堂,食堂,菜单,菜品,订餐,下单,支付,评价,我的订餐,送餐");
        insertManualIfMissing("办事指南", "智能客服使用方法",
                "居民端「智能客服」支持文字输入或按住说话提问（语音会自动转成文字），例如“居家养老补贴怎么申请”“健康中心怎么用”“邻里互助怎么求助”。\n"
                        + "系统会优先在社区知识库中查找办事指南、服务流程、政策通知和活动介绍，并结合大模型生成通俗回答，同时展示引用来源。\n"
                        + "知识库未收录的生活常识类问题，大模型会用通用常识回答并注明“以下内容来自通用常识，仅供参考”；"
                        + "涉及社区政策、补贴金额、电话等本地信息不会编造，会建议联系社区居委会或网格员确认。",
                "智能客服,语音提问,按住说话,知识库,引用来源,通用常识,社区政策,办事指南");
    }

    private void insertManualIfMissing(String category, String title, String content, String keywords) {
        long c = count("SELECT COUNT(*) FROM kb_document WHERE source_type='MANUAL' AND title=?", title);
        if (c > 0) {
            return;
        }
        insert("INSERT INTO kb_document(category,title,content,keywords,source_type,source_id) VALUES(?,?,?,?, 'MANUAL', NULL)",
                category, title, content, keywords);
    }

    /** 全部知识库文档（含正文），供检索服务建索引。 */
    public List<Map<String, Object>> listAll() {
        return queryList("SELECT id,category,title,content,keywords,source_type"
                + " FROM kb_document ORDER BY id", LifeDao::row);
    }

    /** 分类统计。 */
    public List<Map<String, Object>> categoryStats() {
        return queryList("SELECT category, COUNT(*) AS c FROM kb_document GROUP BY category ORDER BY COUNT(*) DESC",
                LifeDao::row);
    }

    /** 文档清单（不含正文），用于知识库概览。 */
    public List<Map<String, Object>> listBrief(int limit) {
        int n = limit < 1 ? 20 : Math.min(limit, 200);
        return queryList("SELECT id,category,title,source_type FROM kb_document ORDER BY id LIMIT " + n,
                LifeDao::row);
    }

    public long total() {
        return count("SELECT COUNT(*) FROM kb_document");
    }
}
