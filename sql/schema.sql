-- ============================================================
-- 老旧小区社区智慧服务平台 数据库脚本
-- 目标库：MySQL 8 / MariaDB 10.x（utf8mb4）
-- 说明：主状态以 MySQL 为准；Redis 仅用于定时任务去重与分布式锁，
--       本课程体系中以“数据库乐观锁 + 调度去重标记”等价实现。
-- ============================================================
DROP DATABASE IF EXISTS community;
CREATE DATABASE community DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE community;

-- ------------------------------------------------------------
-- 1. 用户与权限（RBAC）
-- ------------------------------------------------------------
CREATE TABLE user (
    id          BIGINT       PRIMARY KEY AUTO_INCREMENT,
    username    VARCHAR(50)  NOT NULL UNIQUE COMMENT '登录账号',
    password    VARCHAR(128) NOT NULL COMMENT '密码哈希(MD5)',
    real_name   VARCHAR(50)  COMMENT '姓名',
    phone       VARCHAR(20)  COMMENT '手机号',
    role        VARCHAR(20)  NOT NULL COMMENT 'ADMIN/GRID/VOLUNTEER/FAMILY/PROVIDER/ELDER',
    grid_name   VARCHAR(50)  COMMENT '网格名称（网格员）',
    status      TINYINT      DEFAULT 1 COMMENT '1启用 0禁用',
    created_at  DATETIME     DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB COMMENT='用户表';

-- ------------------------------------------------------------
-- 2. 老人档案与家属联系人
-- ------------------------------------------------------------
CREATE TABLE elderly (
    id            BIGINT      PRIMARY KEY AUTO_INCREMENT,
    name          VARCHAR(50) NOT NULL,
    gender        VARCHAR(6),
    birth_date    DATE,
    phone         VARCHAR(20),
    address       VARCHAR(200),
    grid_id       BIGINT      COMMENT '所属网格员 user.id',
    health_tags   VARCHAR(300) COMMENT '慢病标签，逗号分隔',
    living_status VARCHAR(20) COMMENT '独居/空巢/与子女同住',
    source        VARCHAR(20) COMMENT '录入来源：网格员录入/批量导入/家属代填',
    status        TINYINT     DEFAULT 1,
    created_at    DATETIME    DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_elderly_grid (grid_id),
    INDEX idx_elderly_phone (phone)
) ENGINE=InnoDB COMMENT='老人档案';

CREATE TABLE family_contact (
    id          BIGINT      PRIMARY KEY AUTO_INCREMENT,
    elderly_id  BIGINT      NOT NULL,
    user_id     BIGINT      COMMENT '关联登录账号（可为空）',
    name        VARCHAR(50),
    relation    VARCHAR(20) COMMENT '儿子/女儿/配偶...',
    phone       VARCHAR(20),
    priority    INT         DEFAULT 1 COMMENT '通知顺序 1/2/3',
    is_primary  TINYINT     DEFAULT 0,
    created_at  DATETIME    DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_fc_elderly (elderly_id)
) ENGINE=InnoDB COMMENT='家属联系人';

-- ------------------------------------------------------------
-- 3. 健康守护：提醒规则 / 提醒实例
-- ------------------------------------------------------------
CREATE TABLE health_reminder (
    id               BIGINT      PRIMARY KEY AUTO_INCREMENT,
    elderly_id       BIGINT      NOT NULL,
    type             VARCHAR(20) COMMENT '吃药/体检/疫苗复查',
    content          VARCHAR(255),
    repeat_rule      VARCHAR(64) COMMENT 'Cron 表达式（Spring 6 段式）',
    effective_from   DATE,
    effective_to     DATE,
    voice_enabled    TINYINT     DEFAULT 1,
    enabled          TINYINT     DEFAULT 1,
    next_trigger_time DATETIME   COMMENT '下次触发时间',
    created_at       DATETIME    DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_hr_elderly (elderly_id),
    INDEX idx_hr_next (enabled, next_trigger_time)
) ENGINE=InnoDB COMMENT='健康提醒规则';

CREATE TABLE reminder_task (
    id             BIGINT      PRIMARY KEY AUTO_INCREMENT,
    reminder_id    BIGINT      NOT NULL,
    elderly_id     BIGINT      NOT NULL,
    plan_time      DATETIME    COMMENT '计划推送时间',
    push_time      DATETIME    COMMENT '实际推送时间',
    channel        VARCHAR(20) COMMENT '短信/语音/站内信',
    play_status    VARCHAR(20) DEFAULT '待播放' COMMENT '待播放/已播报/未接通',
    confirm_status VARCHAR(20) DEFAULT '未确认' COMMENT '未确认/已确认',
    remark         VARCHAR(255),
    created_at     DATETIME    DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_rt_reminder (reminder_id),
    INDEX idx_rt_elderly (elderly_id)
) ENGINE=InnoDB COMMENT='提醒实例';

-- 吃药定点闹钟：按 HH:mm 定点响铃（可设多个时间点），与 Cron 周期规则互补
CREATE TABLE medicine_alarm (
    id              BIGINT      PRIMARY KEY AUTO_INCREMENT,
    elderly_id      BIGINT      NOT NULL,
    alarm_time      VARCHAR(5)  NOT NULL COMMENT '定点时间 HH:mm',
    medicine_name   VARCHAR(60) COMMENT '药品名称',
    enabled         TINYINT(1)  DEFAULT 1,
    last_fired_date DATE        COMMENT '最近一次响铃日期',
    confirmed_at    DATETIME    COMMENT '最近一次确认吃药时间',
    created_at      DATETIME    DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_ma_elderly (elderly_id, alarm_time)
) ENGINE=InnoDB COMMENT='吃药定点闹钟';

-- ------------------------------------------------------------
-- 3.1 健康指标趋势档案：血压 / 血糖（真实录入数据）
-- ------------------------------------------------------------
CREATE TABLE health_metric (
    id            BIGINT       PRIMARY KEY AUTO_INCREMENT,
    elderly_id    BIGINT       NOT NULL,
    metric_type   VARCHAR(10)  NOT NULL COMMENT '血压/血糖',
    systolic      INT          COMMENT '收缩压 mmHg',
    diastolic     INT          COMMENT '舒张压 mmHg',
    pulse         INT          COMMENT '脉搏 次/分',
    glucose       DECIMAL(5,1) COMMENT '血糖 mmol/L',
    measure_time  DATETIME     NOT NULL COMMENT '测量时间',
    abnormal      TINYINT      DEFAULT 0 COMMENT '0正常 1偏高 2异常',
    abnormal_desc VARCHAR(120) COMMENT '异常说明',
    recorder_id   BIGINT       COMMENT '录入人 user.id',
    recorder_name VARCHAR(50)  COMMENT '录入人姓名',
    recorder_role VARCHAR(20)  COMMENT 'ELDER/FAMILY/GRID',
    remark        VARCHAR(255),
    created_at    DATETIME     DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_hm_elderly_time (elderly_id, measure_time)
) ENGINE=InnoDB COMMENT='健康指标档案（血压/血糖）';

-- ------------------------------------------------------------
-- 4. AI 平安守护：外呼记录 / 响应事件（核心）/ 急救工单
-- ------------------------------------------------------------
CREATE TABLE call_record (
    id             BIGINT      PRIMARY KEY AUTO_INCREMENT,
    elderly_id     BIGINT      NOT NULL,
    call_no        VARCHAR(32) COMMENT '呼叫流水号',
    start_time     DATETIME,
    end_time       DATETIME,
    attempt        INT         DEFAULT 1 COMMENT '第几次拨打',
    answer_type    VARCHAR(20) COMMENT '语音/按键/未接',
    asr_text       VARCHAR(500) COMMENT '语音转写文本',
    dtmf_key       VARCHAR(4)  COMMENT '按键值 1=没事 2=求助',
    judged_status  VARCHAR(20) DEFAULT '待判定' COMMENT '正常/关注/无回应/紧急/待判定',
    response_level INT         COMMENT '判定级别 0正常 1关注 2无回应 4紧急',
    recording_url  VARCHAR(255),
    created_at     DATETIME    DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_call_elderly (elderly_id),
    INDEX idx_call_judged (judged_status),
    INDEX idx_call_created (created_at)
) ENGINE=InnoDB COMMENT='外呼记录';

CREATE TABLE response_event (
    id               BIGINT      PRIMARY KEY AUTO_INCREMENT,
    chain_id         VARCHAR(40) NOT NULL COMMENT '同一条告警链路 ID',
    parent_event_id  BIGINT      COMMENT '由哪个事件升级而来，顶级为 NULL',
    call_record_id   BIGINT,
    elderly_id       BIGINT      NOT NULL,
    level            INT         NOT NULL COMMENT '级别 1-4',
    path             VARCHAR(2)  COMMENT 'A 异常核实链 / B 紧急直触链',
    trigger_condition VARCHAR(255),
    target_type      VARCHAR(20) COMMENT '家属/网格员/急救工单',
    target_id        BIGINT,
    status           VARCHAR(20) DEFAULT '待通知'
        COMMENT '待通知/已通知/待回执/已关闭/已升级/已过期',
    notify_time      DATETIME,
    deadline         DATETIME    COMMENT '回执超时时间',
    handler_id       BIGINT,
    handle_result    VARCHAR(500),
    closed_at        DATETIME,
    version          INT         DEFAULT 0 COMMENT '乐观锁版本',
    created_at       DATETIME    DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_re_chain (chain_id),
    INDEX idx_re_parent (parent_event_id),
    INDEX idx_re_elderly (elderly_id),
    INDEX idx_re_status_deadline (status, deadline),
    INDEX idx_re_created (created_at),
    INDEX idx_re_closed (closed_at)
) ENGINE=InnoDB COMMENT='响应事件（核心表）';

CREATE TABLE emergency_ticket (
    id                 BIGINT      PRIMARY KEY AUTO_INCREMENT,
    elderly_id         BIGINT      NOT NULL,
    call_record_id     BIGINT,
    trigger_desc       VARCHAR(100) COMMENT '按键2/高危词',
    notify_family_time DATETIME,
    notify_grid_time   DATETIME,
    family_decision    VARCHAR(50) DEFAULT '未决策' COMMENT '旧字段，新流程用 decision',
    status             VARCHAR(20) DEFAULT '未闭环' COMMENT '未闭环/已闭环/已撤销',
    closed_at          DATETIME,
    deadline           DATETIME    COMMENT '核实超时时刻，转播时启动计时',
    escalate_level     TINYINT     DEFAULT 0 COMMENT '0未升级/1核实超时/2决策超时',
    escalate_note      VARCHAR(200) COMMENT '升级说明',
    family_verify      VARCHAR(200) COMMENT '家属核实结果：电话核实后回填',
    family_verify_time DATETIME,
    grid_verify        VARCHAR(200) COMMENT '网格员现场核实结果',
    grid_verify_time   DATETIME,
    decision           VARCHAR(20) COMMENT '已送医/无需送医，二选一',
    decision_by        VARCHAR(60) COMMENT '决策人（角色·姓名）',
    decision_time      DATETIME,
    decision_method    VARCHAR(20) COMMENT '现场/电话',
    revoked            TINYINT     DEFAULT 0 COMMENT '1=误报已撤销',
    revoke_reason      VARCHAR(200) COMMENT '管理员复核后的撤销原因，必填留痕',
    revoke_by          VARCHAR(60) COMMENT '管理员复核撤销人',
    revoke_time        DATETIME,
    revoke_request_by  VARCHAR(60) COMMENT '第一层：家属/网格员现场核实申请撤销人',
    revoke_request_reason VARCHAR(200) COMMENT '第一层：家属/网格员现场核实结果与撤销原因',
    revoke_request_time DATETIME COMMENT '第一层：现场核实申请时间',
    created_at         DATETIME    DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_et_elderly (elderly_id),
    INDEX idx_et_status_deadline (status, deadline),
    INDEX idx_et_created (created_at)
) ENGINE=InnoDB COMMENT='急救工单（路径 B）';

-- AI 跌倒检测事件：加速度异常 + 百度云视觉核验（双校验）
CREATE TABLE fall_event (
    id             BIGINT      PRIMARY KEY AUTO_INCREMENT,
    elderly_id     BIGINT      NOT NULL,
    motion_fall    TINYINT(1)  DEFAULT 0 COMMENT '加速度判定是否疑似跌倒',
    vision_posture VARCHAR(20) COMMENT '躺卧/站立、坐姿/未识别',
    vision_mock    TINYINT(1)  DEFAULT 0 COMMENT '1=未配置百度云密钥时的模拟识别',
    torso_angle    DECIMAL(6,2) COMMENT '躯干与垂直方向夹角（度）',
    hip_ratio      DECIMAL(6,3) COMMENT '腰部高度占画面比例',
    verify_result  VARCHAR(20) COMMENT '真摔倒/误报/待核实/正常',
    status         VARCHAR(20) DEFAULT '待核实' COMMENT '已报警/已排除/待核实',
    photo_url      VARCHAR(255) COMMENT '抓拍照片地址',
    ticket_id      BIGINT      COMMENT '关联急救工单',
    event_id       BIGINT      COMMENT '关联响应事件（网格员上门）',
    handled        TINYINT(1)  DEFAULT 0 COMMENT '管理端是否已查看处理',
    handle_result  VARCHAR(255),
    created_at     DATETIME    DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_fall_elderly (elderly_id),
    INDEX idx_fall_created (created_at)
) ENGINE=InnoDB COMMENT='AI 跌倒检测事件';

-- ------------------------------------------------------------
-- 5. 生活服务：服务商 / 订单（撮合 + 直付）
-- ------------------------------------------------------------
CREATE TABLE service_provider (
    id               BIGINT      PRIMARY KEY AUTO_INCREMENT,
    user_id          BIGINT      COMMENT '关联登录账号 user.id',
    company_name     VARCHAR(100) NOT NULL,
    qualification    VARCHAR(500) COMMENT '资质材料',
    service_scope    VARCHAR(200) COMMENT '可提供服务',
    service_area     VARCHAR(100),
    contact_name     VARCHAR(50),
    contact_phone    VARCHAR(20),
    agreement_status VARCHAR(20) DEFAULT '未签署' COMMENT '未签署/已签署',
    rating           DECIMAL(3,1) DEFAULT 5.0,
    status           VARCHAR(20) DEFAULT '待审核' COMMENT '待审核/准入/停用/退出',
    created_at       DATETIME    DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB COMMENT='服务商';

CREATE TABLE service_order (
    id              BIGINT      PRIMARY KEY AUTO_INCREMENT,
    order_no        VARCHAR(32) NOT NULL,
    elderly_id      BIGINT      NOT NULL,
    user_id         BIGINT      COMMENT '下单人',
    service_type    VARCHAR(20) COMMENT '食堂配送/上门洗澡/上门做饭/跑腿代取',
    provider_id     BIGINT      NOT NULL,
    address         VARCHAR(200),
    appointment_time DATETIME,
    amount          DECIMAL(10,2),
    status          VARCHAR(20) DEFAULT '待支付'
        COMMENT '待支付/待接单/已接单/服务中/待确认/已完成/待评价/已评价/已取消',
    pay_status      VARCHAR(20) DEFAULT '未支付' COMMENT '未支付/已支付（直付服务商）',
    rating          DECIMAL(3,1),
    evaluate        VARCHAR(255),
    created_at      DATETIME    DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_so_elderly (elderly_id),
    INDEX idx_so_provider (provider_id),
    INDEX idx_so_status (status)
) ENGINE=InnoDB COMMENT='服务订单';

-- ------------------------------------------------------------
-- 6. 社区活动 / 报名签到
-- ------------------------------------------------------------
CREATE TABLE activity (
    id           BIGINT      PRIMARY KEY AUTO_INCREMENT,
    title        VARCHAR(120) NOT NULL,
    type         VARCHAR(20) COMMENT '义诊/老年课堂/免费理发/反诈科普',
    content      TEXT,
    cover        VARCHAR(255),
    start_time   DATETIME,
    end_time     DATETIME,
    place        VARCHAR(100),
    quota        INT         DEFAULT 50,
    signup_count INT         DEFAULT 0,
    status       VARCHAR(20) DEFAULT '报名中' COMMENT '报名中/进行中/已结束/已取消',
    created_at   DATETIME    DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB COMMENT='社区活动';

CREATE TABLE activity_signup (
    id            BIGINT      PRIMARY KEY AUTO_INCREMENT,
    activity_id   BIGINT      NOT NULL,
    user_id       BIGINT      NOT NULL,
    elderly_id    BIGINT      COMMENT '代为报名的老人',
    sign_time     DATETIME    DEFAULT CURRENT_TIMESTAMP,
    signin_status VARCHAR(20) DEFAULT '未签到',
    UNIQUE KEY uk_activity_user (activity_id, user_id)
) ENGINE=InnoDB COMMENT='活动报名';

-- ------------------------------------------------------------
-- 8. 消息 / 政策宣传 / 台账 / 日志
-- ------------------------------------------------------------
CREATE TABLE notice (
    id              BIGINT       PRIMARY KEY AUTO_INCREMENT,
    title           VARCHAR(120) NOT NULL,
    type            VARCHAR(20)  COMMENT '停水停电/社区通知/政策宣传/反诈科普/政策文件',
    level           VARCHAR(10)  NOT NULL DEFAULT '普通' COMMENT '等级：普通/重要/紧急',
    content         TEXT,
    cover           VARCHAR(255),
    issuer          VARCHAR(100) COMMENT '发文机关（政府公文）',
    doc_no          VARCHAR(60)  COMMENT '发文字号，如 幸街办发〔2026〕18号',
    pub_date        DATE         COMMENT '成文日期',
    effective_start DATETIME     NULL COMMENT '生效开始时间（停水停电等）',
    effective_end   DATETIME     NULL COMMENT '生效结束时间',
    area            VARCHAR(120) NULL COMMENT '影响范围，如 3号楼2单元',
    pinned          TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '是否置顶',
    status          VARCHAR(10)  NOT NULL DEFAULT '已发布' COMMENT '状态：已发布/草稿/已下架',
    publisher_id    BIGINT,
    created_at      DATETIME     DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB COMMENT='通知公告 / 政务宣传 / 停水停电';

CREATE TABLE ledger_daily (
    id              BIGINT      PRIMARY KEY AUTO_INCREMENT,
    stat_date       DATE        NOT NULL UNIQUE,
    call_count      INT DEFAULT 0 COMMENT '应呼人数',
    answer_count    INT DEFAULT 0 COMMENT '接通数',
    abnormal_count  INT DEFAULT 0 COMMENT '异常数',
    max_response_level INT DEFAULT 0,
    handled_count   INT DEFAULT 0 COMMENT '处置完成数',
    unclosed_count  INT DEFAULT 0 COMMENT '未闭环数',
    content_snapshot TEXT COMMENT '生成时刻的统计快照（明细可追溯）',
    generated_at    DATETIME    DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB COMMENT='日台账';

CREATE TABLE ledger_weekly (
    id              BIGINT      PRIMARY KEY AUTO_INCREMENT,
    week_start      DATE NOT NULL,
    week_end        DATE NOT NULL,
    call_count      INT DEFAULT 0,
    answer_count    INT DEFAULT 0,
    abnormal_count  INT DEFAULT 0,
    max_response_level INT DEFAULT 0,
    handled_count   INT DEFAULT 0,
    unclosed_count  INT DEFAULT 0,
    generated_at    DATETIME    DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_week (week_start)
) ENGINE=InnoDB COMMENT='周台账';

CREATE TABLE audit_log (
    id         BIGINT      PRIMARY KEY AUTO_INCREMENT,
    user_id    BIGINT,
    action     VARCHAR(50),
    detail     VARCHAR(500),
    ip         VARCHAR(50),
    created_at DATETIME    DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_audit_user (user_id)
) ENGINE=InnoDB COMMENT='审计日志';

CREATE TABLE sms_log (
    id         BIGINT      PRIMARY KEY AUTO_INCREMENT,
    phone      VARCHAR(20),
    scene      VARCHAR(30) COMMENT '提醒/告警/回执',
    content    VARCHAR(500),
    status     VARCHAR(20) DEFAULT '已发送（模拟）',
    created_at DATETIME    DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB COMMENT='短信发送日志（模拟适配器）';

CREATE TABLE tts_log (
    id         BIGINT      PRIMARY KEY AUTO_INCREMENT,
    elderly_id BIGINT,
    text       VARCHAR(500),
    channel    VARCHAR(20) DEFAULT 'MockTTS',
    status     VARCHAR(20) DEFAULT '已播报（模拟）',
    created_at DATETIME    DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB COMMENT='全局语音播报日志';

CREATE TABLE ai_question_log (
    id         BIGINT      PRIMARY KEY AUTO_INCREMENT,
    user_id    BIGINT,
    question   VARCHAR(500),
    answer     VARCHAR(1000),
    hit_type   VARCHAR(20) COMMENT '规则/大模型',
    created_at DATETIME    DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB COMMENT='智能客服问答日志';

-- ------------------------------------------------------------
-- 9. 社区直办工单（一句话识别 + 直接提交 + 治理问题清单）
-- ------------------------------------------------------------
CREATE TABLE life_request (
    id           BIGINT       PRIMARY KEY AUTO_INCREMENT,
    type         VARCHAR(20)  NOT NULL COMMENT 'MEAL/REPAIR/HAZARD/ERRAND/CARE',
    title        VARCHAR(200) NOT NULL COMMENT '一句话内容',
    content      VARCHAR(2000) COMMENT '补充描述',
    reporter_id  BIGINT       NOT NULL COMMENT '提交人 user.id',
    elderly_id   BIGINT       COMMENT '关联老人 elderly.id',
    address      VARCHAR(200) COMMENT '住址（楼栋单元门牌）',
    point        VARCHAR(200) COMMENT '公共点位（隐患）',
    status       VARCHAR(30)  NOT NULL DEFAULT 'PENDING',
    status_group VARCHAR(10)  NOT NULL DEFAULT 'OPEN' COMMENT 'OPEN/DOING/WAIT/DONE',
    priority     VARCHAR(10)  DEFAULT 'NORMAL' COMMENT 'NORMAL/URGENT',
    source       VARCHAR(20)  DEFAULT 'APP' COMMENT 'APP/AI/GRID',
    assignee_type VARCHAR(20),
    assignee_id  BIGINT,
    created_at   DATETIME     DEFAULT CURRENT_TIMESTAMP,
    closed_at    DATETIME,
    INDEX idx_lr_type_status (type, status),
    INDEX idx_lr_created (created_at),
    INDEX idx_lr_reporter (reporter_id)
) ENGINE=InnoDB COMMENT='社区直办工单';

CREATE TABLE life_detail_meal (
    id         BIGINT      PRIMARY KEY AUTO_INCREMENT,
    request_id BIGINT      NOT NULL,
    meal_date  VARCHAR(20),
    meal_type  VARCHAR(20) DEFAULT '午餐',
    portions   INT         DEFAULT 1,
    taboo      VARCHAR(100),
    address    VARCHAR(200),
    INDEX idx_ldm_req (request_id)
) ENGINE=InnoDB COMMENT='助餐明细';

CREATE TABLE life_detail_repair (
    id          BIGINT      PRIMARY KEY AUTO_INCREMENT,
    request_id  BIGINT      NOT NULL,
    category    VARCHAR(50) COMMENT '故障类型',
    expect_time VARCHAR(50) COMMENT '期望上门时间',
    INDEX idx_ldr_req (request_id)
) ENGINE=InnoDB COMMENT='维修/代办明细';

CREATE TABLE life_detail_hazard (
    id          BIGINT      PRIMARY KEY AUTO_INCREMENT,
    request_id  BIGINT      NOT NULL,
    category    VARCHAR(50) COMMENT '隐患类别',
    level_      VARCHAR(20) DEFAULT '一般',
    deadline    DATETIME    COMMENT '整改期限',
    recheck     VARCHAR(200) COMMENT '复查结论',
    INDEX idx_ldh_req (request_id)
) ENGINE=InnoDB COMMENT='隐患明细';

CREATE TABLE life_care_call (
    id           BIGINT      PRIMARY KEY AUTO_INCREMENT,
    request_id   BIGINT      NOT NULL,
    call_date    VARCHAR(20),
    answer       VARCHAR(20) COMMENT 'NORMAL/DANGER/NEED_HELP/NONE',
    attempt_no   INT         DEFAULT 1,
    need_120     INT         DEFAULT 0,
    confirmed_by VARCHAR(50),
    INDEX idx_lcc_req (request_id)
) ENGINE=InnoDB COMMENT='平安守护外呼明细';

CREATE TABLE life_log (
    id          BIGINT      PRIMARY KEY AUTO_INCREMENT,
    request_id  BIGINT      NOT NULL,
    from_status VARCHAR(30),
    to_status   VARCHAR(30) NOT NULL,
    operator    VARCHAR(50),
    note        VARCHAR(500),
    created_at  DATETIME    DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_ll_req (request_id)
) ENGINE=InnoDB COMMENT='工单流程日志';

CREATE TABLE life_ai (
    id            BIGINT      PRIMARY KEY AUTO_INCREMENT,
    request_id    BIGINT,
    task          VARCHAR(30) DEFAULT 'CLASSIFY',
    model_version VARCHAR(50) DEFAULT 'rule-v1',
    confidence    DOUBLE,
    suggestion    VARCHAR(100),
    human_fix     VARCHAR(200),
    created_at    DATETIME    DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB COMMENT='一句话识别记录';

-- ------------------------------------------------------------
-- 10. 智能客服知识库（RAG：检索 + 生成）
-- ------------------------------------------------------------
CREATE TABLE kb_document (
    id          BIGINT       PRIMARY KEY AUTO_INCREMENT,
    category    VARCHAR(20)  NOT NULL COMMENT '政策法规/办事指南/服务流程/活动介绍/反诈科普',
    title       VARCHAR(200) NOT NULL,
    content     TEXT         NOT NULL,
    keywords    VARCHAR(300) COMMENT '人工关键词，提升召回',
    source_type VARCHAR(20)  DEFAULT 'MANUAL' COMMENT 'MANUAL/NOTICE/ACTIVITY/PROVIDER',
    source_id   BIGINT,
    updated_at  DATETIME     DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_kb_source (source_type, source_id),
    INDEX idx_kb_cat (category)
) ENGINE=InnoDB COMMENT='智能客服知识库文档';

-- ------------------------------------------------------------
-- 11. 邻里互助留言板
-- ------------------------------------------------------------
CREATE TABLE community_post (
    id          BIGINT       PRIMARY KEY AUTO_INCREMENT,
    user_id     BIGINT       NOT NULL COMMENT '发布人 user.id',
    category    VARCHAR(20)  DEFAULT 'HELP' COMMENT 'HELP求助 SHARE互助 ACTIVITY活动 TALK留言',
    content     VARCHAR(500) NOT NULL COMMENT '留言内容',
    contact     VARCHAR(100) COMMENT '联系方式，留空则用注册手机号',
    community   VARCHAR(100) COMMENT '所属小区/网格',
    status      VARCHAR(20)  DEFAULT 'OPEN' COMMENT 'OPEN进行中 DONE已完成',
    created_at  DATETIME     DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_cp_user (user_id),
    INDEX idx_cp_time (created_at)
) ENGINE=InnoDB COMMENT='邻里互助留言板';

-- ------------------------------------------------------------
-- 12. 停车充电地图点位（模拟底图，坐标用百分比）
-- ------------------------------------------------------------
CREATE TABLE map_point (
    id           BIGINT       PRIMARY KEY AUTO_INCREMENT,
    type         VARCHAR(20)  NOT NULL COMMENT 'CHARGER充电桩 PARKING车位 VIOLATION违停',
    name         VARCHAR(100) NOT NULL COMMENT '点位名称',
    location     VARCHAR(100) COMMENT '位置描述',
    x            DECIMAL(5,2) NOT NULL COMMENT '底图横坐标百分比 0-100',
    y            DECIMAL(5,2) NOT NULL COMMENT '底图纵坐标百分比 0-100',
    status       VARCHAR(20)  DEFAULT '空闲' COMMENT '空闲/使用中/占用/错时共享/待处置/已处置',
    charger_type VARCHAR(20)  COMMENT '快充/慢充',
    charger_kind VARCHAR(20)  COMMENT '汽车/电动自行车',
    parking_no   VARCHAR(20)  COMMENT '车位编号',
    share_time   VARCHAR(50)  COMMENT '错时共享时段',
    reporter_id  BIGINT       COMMENT '违停上报人 user.id',
    note         VARCHAR(300) COMMENT '备注',
    power        DECIMAL(6,2) DEFAULT 0 COMMENT '当前功率 kW',
    ports_total  INT DEFAULT 0 COMMENT '充电孔总数（自行车棚为多孔）',
    ports_free   INT DEFAULT 0 COMMENT '空闲充电孔数',
    created_at   DATETIME     DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_mp_type (type)
) ENGINE=InnoDB COMMENT='停车充电地图点位';

-- ---------- 反诈大闯关成绩 ----------
CREATE TABLE IF NOT EXISTS fraud_race (
    id             BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id        BIGINT NOT NULL,
    username       VARCHAR(50) NOT NULL COMMENT '展示姓名',
    score          INT NOT NULL COMMENT '答对题数',
    opponent_score INT NOT NULL DEFAULT 0 COMMENT '对手答对题数',
    steps          INT NOT NULL DEFAULT 0 COMMENT '前进步数（终点 8 格）',
    result         VARCHAR(8) NOT NULL COMMENT '胜/负/平',
    created_at     DATETIME DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_fr_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='反诈大闯关成绩';

-- ==================== 社区服务三块：社区食堂 / 邻里互助 / 社区养老院 ====================

-- ---------- 13. 社区食堂 ----------
CREATE TABLE IF NOT EXISTS canteen_category (
    id         BIGINT      PRIMARY KEY AUTO_INCREMENT,
    name       VARCHAR(50) NOT NULL,
    sort_no    INT         DEFAULT 0,
    created_at DATETIME    DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB COMMENT='食堂菜品分类';

CREATE TABLE IF NOT EXISTS canteen_dish (
    id          BIGINT       PRIMARY KEY AUTO_INCREMENT,
    category_id BIGINT       NOT NULL,
    name        VARCHAR(100) NOT NULL,
    description VARCHAR(300),
    price       DECIMAL(10,2) NOT NULL DEFAULT 0,
    unit        VARCHAR(20)  DEFAULT '份',
    icon        VARCHAR(10)  DEFAULT '餐',
    image       VARCHAR(255) COMMENT '菜品图片路径或外链',
    tags        VARCHAR(100) COMMENT '少盐/软烂/低糖等标签，逗号分隔',
    status      VARCHAR(10)  DEFAULT '上架' COMMENT '上架/下架',
    created_at  DATETIME     DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_cd_cat (category_id)
) ENGINE=InnoDB COMMENT='食堂菜品';

CREATE TABLE IF NOT EXISTS canteen_menu (
    id              BIGINT   PRIMARY KEY AUTO_INCREMENT,
    dish_id         BIGINT   NOT NULL,
    menu_date       DATE     NOT NULL,
    meal_type       VARCHAR(10) NOT NULL DEFAULT '午餐' COMMENT '午餐/晚餐',
    total_stock     INT      NOT NULL DEFAULT 20,
    remaining_stock INT      NOT NULL DEFAULT 20,
    reserve_enabled TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否开放预约 0否 1是',
    reserve_limit   INT      NOT NULL DEFAULT 0 COMMENT '预约总份数（限量）',
    reserve_taken   INT      NOT NULL DEFAULT 0 COMMENT '已预约份数',
    reserve_cutoff  DATETIME NULL COMMENT '预约截止时间',
    pickup_start    VARCHAR(5) NULL COMMENT '取餐时段开始 HH:mm',
    pickup_end      VARCHAR(5) NULL COMMENT '取餐时段结束 HH:mm',
    created_at      DATETIME DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_menu_dish_date (dish_id, menu_date, meal_type),
    INDEX idx_cm_date (menu_date)
) ENGINE=InnoDB COMMENT='食堂每日菜单与库存';

CREATE TABLE IF NOT EXISTS canteen_order (
    id               BIGINT       PRIMARY KEY AUTO_INCREMENT,
    order_no         VARCHAR(32)  NOT NULL,
    user_id          BIGINT       NOT NULL COMMENT '下单账号',
    elderly_id       BIGINT       COMMENT '为哪位老人订餐，可空=本人',
    eater_name       VARCHAR(50)  COMMENT '就餐人姓名',
    order_type       VARCHAR(10)  NOT NULL DEFAULT 'DINE_IN' COMMENT 'DINE_IN到店就餐/DELIVERY送餐上门',
    meal_time        VARCHAR(10)  DEFAULT '午餐',
    slot_time        VARCHAR(30)  COMMENT '就餐/配送时段',
    delivery_address VARCHAR(200),
    contact_name     VARCHAR(50),
    contact_phone    VARCHAR(20),
    remark           VARCHAR(300),
    total_amount     DECIMAL(10,2) DEFAULT 0,
    pay_status       VARCHAR(10)  DEFAULT '未支付' COMMENT '未支付/已支付（模拟）',
    status           VARCHAR(10)  DEFAULT '已下单' COMMENT '已下单/备餐中/配送中/已送达/已评价',
    rating           INT,
    evaluate         VARCHAR(300),
    created_at       DATETIME     DEFAULT CURRENT_TIMESTAMP,
    updated_at       DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_co_user (user_id),
    INDEX idx_co_status (status)
) ENGINE=InnoDB COMMENT='食堂订餐订单';

CREATE TABLE IF NOT EXISTS canteen_order_item (
    id        BIGINT       PRIMARY KEY AUTO_INCREMENT,
    order_id  BIGINT       NOT NULL,
    dish_id   BIGINT,
    dish_name VARCHAR(100) NOT NULL,
    price     DECIMAL(10,2) NOT NULL,
    quantity  INT          NOT NULL,
    amount    DECIMAL(10,2) NOT NULL,
    INDEX idx_coi_order (order_id)
) ENGINE=InnoDB COMMENT='食堂订单明细';

-- ---------- 14. 邻里互助（居民点单 · 管理员审核派单 · 社区能人接单） ----------
CREATE TABLE IF NOT EXISTS community_expert (
    id           BIGINT       PRIMARY KEY AUTO_INCREMENT,
    user_id      BIGINT       COMMENT '关联登录账号（role=EXPERT）',
    name         VARCHAR(50)  NOT NULL,
    phone        VARCHAR(20),
    skills       VARCHAR(200) NOT NULL DEFAULT '' COMMENT '技能，逗号分隔：维修,陪诊,理发,代买,陪伴,物品借用,其他',
    intro        VARCHAR(300),
    service_area VARCHAR(100),
    status       VARCHAR(10)  DEFAULT '在岗' COMMENT '在岗/停用',
    created_at   DATETIME     DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_expert_user (user_id),
    INDEX idx_expert_status (status)
) ENGINE=InnoDB COMMENT='社区能人（会维修、陪诊、理发等的社区居民）';

CREATE TABLE IF NOT EXISTS neighbor_request (
    id              BIGINT       PRIMARY KEY AUTO_INCREMENT,
    request_no      VARCHAR(32),
    user_id         BIGINT       NOT NULL COMMENT '提交账号',
    elderly_id      BIGINT       COMMENT '求助/被代发老人档案id，可空',
    requester_name  VARCHAR(50)  COMMENT '求助居民姓名',
    contact_phone   VARCHAR(20),
    proxy_type      VARCHAR(10)  DEFAULT '本人' COMMENT '本人/家属代发/网格员代发/管理员代发',
    proxy_by        VARCHAR(50)  COMMENT '代发人姓名',
    category        VARCHAR(20)  NOT NULL COMMENT '维修/陪诊/理发/代买/陪伴/物品借用/其他/公共报修',
    title           VARCHAR(120) NOT NULL,
    content         VARCHAR(500),
    address         VARCHAR(200),
    preferred_time  VARCHAR(60),
    before_photo    VARCHAR(255) COMMENT '公共报修现场照片（随手拍）',
    after_photo     VARCHAR(255) COMMENT '公共报修处理完成回传照片',
    grid_id         BIGINT       COMMENT '公共报修受理网格员账号id',
    grid_name       VARCHAR(50),
    grid_phone      VARCHAR(20),
    handle_note     VARCHAR(500) COMMENT '网格员处理说明',
    handled_at      DATETIME     COMMENT '网格员处理完成时间',
    status          VARCHAR(10)  DEFAULT '待审核' COMMENT '待审核/待接单/服务中/待确认/已完成/已驳回',
    reject_reason   VARCHAR(300),
    expert_id       BIGINT,
    expert_name     VARCHAR(50),
    expert_phone    VARCHAR(20),
    dispatch_type   VARCHAR(20)  COMMENT '能人接单/管理员兜底派单/管理员派网格员',
    approved_at     DATETIME     COMMENT '审核通过时间，用于 15 分钟接单超时判定',
    accepted_at     DATETIME     COMMENT '接单/派单时间',
    service_record  VARCHAR(500) COMMENT '能人上门服务记录',
    service_summary VARCHAR(500) COMMENT '能人服务小结',
    completed_at    DATETIME     COMMENT '能人提交服务时间',
    rating          INT,
    evaluate        VARCHAR(300),
    confirmed_at    DATETIME     COMMENT '居民确认评价时间',
    revisit_result  VARCHAR(20)  COMMENT '回访结果：满意/一般/不满意',
    revisit_note    VARCHAR(300),
    revisited_by    VARCHAR(50),
    revisited_at    DATETIME,
    created_at      DATETIME     DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_nr_user (user_id),
    INDEX idx_nr_status (status),
    INDEX idx_nr_expert (expert_id),
    INDEX idx_nr_grid (grid_id),
    INDEX idx_nr_elderly (elderly_id)
) ENGINE=InnoDB COMMENT='邻里互助求助单';

-- ---------- 15. 社区嵌入式养老服务中心（统一服务清单 + 预约服务闭环） ----------
CREATE TABLE IF NOT EXISTS nursing_home (
    id         BIGINT       PRIMARY KEY AUTO_INCREMENT,
    name       VARCHAR(100) NOT NULL,
    tagline    VARCHAR(200),
    intro      TEXT,
    address    VARCHAR(200),
    phone      VARCHAR(30),
    star       DECIMAL(2,1) DEFAULT 4.5 COMMENT '历史字段（新版本不展示）',
    area       DECIMAL(8,2) DEFAULT 0 COMMENT '历史字段（新版本不展示）',
    beds_total INT          DEFAULT 0 COMMENT '历史字段（新版本不展示）',
    beds_free  INT          DEFAULT 0 COMMENT '历史字段（新版本不展示）',
    ref_fee    DECIMAL(10,2) DEFAULT 0 COMMENT '历史字段（新版本不展示）',
    photos     TEXT         COMMENT '历史字段（外部机构黄页已移除，不再展示）',
    rooms      TEXT         COMMENT '历史字段（房型展示已移除，不再展示）',
    fee_note   VARCHAR(500) COMMENT '历史字段（收费展示已移除）',
    status     VARCHAR(10)  DEFAULT '展示' COMMENT '展示/停用',
    created_at DATETIME     DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB COMMENT='社区嵌入式养老服务中心（仅保留唯一社区中心 id=1）';

CREATE TABLE IF NOT EXISTS nursing_service (
    id        BIGINT       PRIMARY KEY AUTO_INCREMENT,
    home_id   BIGINT       NOT NULL DEFAULT 1,
    category  VARCHAR(20)  DEFAULT '其他' COMMENT '日间照料/助浴/康复护理/助餐/陪伴读报/喘息服务/其他',
    name      VARCHAR(100) NOT NULL,
    content   VARCHAR(500) COMMENT '服务内容',
    duration  VARCHAR(50)  COMMENT '时长',
    suitable  VARCHAR(200) COMMENT '适合人群',
    notice    VARCHAR(500) COMMENT '注意事项',
    icon      VARCHAR(10)  DEFAULT '服',
    sort_no   INT          DEFAULT 0,
    created_at DATETIME    DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_ns_home (home_id),
    INDEX idx_ns_cat (category)
) ENGINE=InnoDB COMMENT='社区养老服务中心统一服务清单（含喘息服务，标准化：内容/时长/适合人群/注意事项）';

CREATE TABLE IF NOT EXISTS nursing_home_visit (
    id              BIGINT      PRIMARY KEY AUTO_INCREMENT,
    home_id         BIGINT      NOT NULL DEFAULT 1,
    service_id      BIGINT      COMMENT '服务项目id',
    service_name    VARCHAR(100) COMMENT '服务项目名称',
    serve_mode      VARCHAR(20) DEFAULT '到点服务' COMMENT '到点服务/上门服务',
    user_id         BIGINT      NOT NULL COMMENT '预约账号（家属/老人）',
    elderly_id      BIGINT      COMMENT '共用老人档案id',
    elderly_name    VARCHAR(50),
    contact_name    VARCHAR(50) COMMENT '家属/联系人',
    contact_phone   VARCHAR(20),
    visit_date      DATE        NOT NULL COMMENT '服务日期（喘息服务为开始日期）',
    end_date        DATE        COMMENT '喘息服务结束日期',
    time_slot       VARCHAR(30) NOT NULL COMMENT '服务时段',
    visitors        INT         DEFAULT 1 COMMENT '历史字段（统一预约后固定为1）',
    note            VARCHAR(300) COMMENT '居民备注',
    status          VARCHAR(10) DEFAULT '待确认' COMMENT '待确认/已安排/服务中/已完成/已评价/已取消',
    review_note     VARCHAR(300) COMMENT '管理员确认/取消说明',
    reviewed_by     VARCHAR(50),
    confirmed_at    DATETIME    COMMENT '管理员确认时间',
    visited_at      DATETIME    COMMENT '中心开始服务/签到时间',
    service_record  VARCHAR(500) COMMENT '签到记录/服务记录',
    service_summary VARCHAR(500) COMMENT '服务小结',
    completed_by    VARCHAR(50),
    completed_at    DATETIME,
    rating          INT,
    evaluate        VARCHAR(300),
    evaluated_at    DATETIME,
    created_at      DATETIME    DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_nhv_user (user_id),
    INDEX idx_nhv_home (home_id),
    INDEX idx_nhv_elderly (elderly_id),
    INDEX idx_nhv_status (status)
) ENGINE=InnoDB COMMENT='社区养老服务预约（待确认→已安排→服务中→已完成→已评价，另有已取消）';

-- ---------- 16. 喘息服务申请（历史表：已并入 nursing_home_visit 的统一服务闭环，保留仅作归档） ----------
CREATE TABLE IF NOT EXISTS respite_request (
    id            BIGINT       PRIMARY KEY AUTO_INCREMENT,
    request_no    VARCHAR(32),
    user_id       BIGINT       NOT NULL COMMENT '申请账号（家属/老人）',
    elderly_id    BIGINT       NOT NULL COMMENT '共用老人档案id',
    elderly_name  VARCHAR(50),
    care_situation VARCHAR(500) NOT NULL COMMENT '照护情况/老人情况说明',
    start_date    DATE         NOT NULL COMMENT '希望托养开始日期',
    end_date      DATE         NOT NULL COMMENT '希望托养结束日期',
    contact_name  VARCHAR(50),
    contact_phone VARCHAR(20),
    status        VARCHAR(10)  DEFAULT '待审核' COMMENT '待审核/已安排/已完成/已回访',
    home_id       BIGINT       COMMENT '管理员安排接收的养老机构id',
    home_name     VARCHAR(100),
    review_note   VARCHAR(300) COMMENT '审核/安排说明',
    arranged_by   VARCHAR(50),
    arranged_at   DATETIME,
    complete_note VARCHAR(300) COMMENT '完成说明',
    completed_by  VARCHAR(50),
    completed_at  DATETIME,
    rating        INT,
    evaluate      VARCHAR(300),
    evaluated_at  DATETIME,
    created_at    DATETIME     DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_rr_user (user_id),
    INDEX idx_rr_elderly (elderly_id),
    INDEX idx_rr_status (status)
) ENGINE=InnoDB COMMENT='喘息服务申请（待审核→已安排→已完成→已回访）';

-- ---------- 17. 政策速查（按年龄与身体状态自动筛选，纯查询不申请不交钱） ----------
CREATE TABLE IF NOT EXISTS elderly_policy (
    id                 BIGINT       PRIMARY KEY AUTO_INCREMENT,
    title              VARCHAR(100) NOT NULL,
    category           VARCHAR(30)  DEFAULT '养老补贴',
    icon               VARCHAR(10)  DEFAULT '政',
    age_min            INT          DEFAULT 60 COMMENT '最小年龄（周岁）',
    age_max            INT          DEFAULT 120 COMMENT '最大年龄（周岁）',
    suitable_statuses  VARCHAR(100) DEFAULT '不限' COMMENT '不限 或 自理,半失能,失能,术后康复 逗号分隔',
    summary            VARCHAR(300) COMMENT '政策简介',
    benefit            VARCHAR(300) COMMENT '待遇标准',
    materials          VARCHAR(500) COMMENT '所需材料',
    channel            VARCHAR(300) COMMENT '办理渠道/地点',
    notice             VARCHAR(300) COMMENT '温馨提示',
    sort_no            INT          DEFAULT 0,
    status             VARCHAR(10)  DEFAULT '启用' COMMENT '启用/停用',
    created_at         DATETIME     DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_ep_status (status)
) ENGINE=InnoDB COMMENT='养老政策速查（社区管理员后台维护）';

-- ------------------------------------------------------------
-- 18. 志愿服务与证书：志愿者档案 / 服务记录 / 证书
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS volunteer (
    id           BIGINT       PRIMARY KEY AUTO_INCREMENT,
    user_id      BIGINT       COMMENT '关联登录账号',
    name         VARCHAR(50)  NOT NULL COMMENT '志愿者姓名',
    phone        VARCHAR(20)  NOT NULL COMMENT '联系电话',
    skill        VARCHAR(200) COMMENT '服务技能',
    total_hours  DECIMAL(10,1) DEFAULT 0 COMMENT '已认证累计时长',
    status       VARCHAR(20)  DEFAULT '在册' COMMENT '在册/停用',
    created_at   DATETIME     DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_volunteer_user (user_id),
    INDEX idx_volunteer_phone (phone)
) ENGINE=InnoDB COMMENT='志愿者档案';

CREATE TABLE IF NOT EXISTS volunteer_record (
    id           BIGINT       PRIMARY KEY AUTO_INCREMENT,
    volunteer_id BIGINT       NOT NULL COMMENT '所属志愿者',
    title        VARCHAR(120) NOT NULL COMMENT '服务内容',
    service_date DATE         COMMENT '服务日期',
    hours        DECIMAL(6,1) NOT NULL COMMENT '服务时长',
    content      VARCHAR(500) COMMENT '服务小结',
    status       VARCHAR(20)  DEFAULT '待认证' COMMENT '待认证/已认证/已驳回',
    verifier     VARCHAR(60)  COMMENT '认证人',
    verify_note  VARCHAR(200) COMMENT '认证说明',
    verified_at  DATETIME,
    created_at   DATETIME     DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_vr_volunteer (volunteer_id),
    INDEX idx_vr_status (status)
) ENGINE=InnoDB COMMENT='志愿服务记录（提交→管理员认证/驳回）';

CREATE TABLE IF NOT EXISTS certificate (
    id           BIGINT       PRIMARY KEY AUTO_INCREMENT,
    cert_no      VARCHAR(40)  NOT NULL COMMENT '证书编号',
    volunteer_id BIGINT       NOT NULL,
    title        VARCHAR(120) NOT NULL COMMENT '证书名称',
    hours        DECIMAL(10,1) NOT NULL COMMENT '出证时已认证时长',
    issue_date   DATE         NOT NULL COMMENT '发证日期',
    file_path    VARCHAR(255) COMMENT '证书文件相对路径（/cert/...）',
    created_at   DATETIME     DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_cert_no (cert_no),
    INDEX idx_cert_volunteer (volunteer_id)
) ENGINE=InnoDB COMMENT='志愿服务证书';

-- ------------------------------------------------------------
-- 19. 社区食堂 · 菜单预约（限量先到先得 / 取餐码核销 / 爽约记录）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS canteen_reservation (
    id             BIGINT       PRIMARY KEY AUTO_INCREMENT,
    reservation_no VARCHAR(32)  NOT NULL,
    user_id        BIGINT       NOT NULL COMMENT '预约账号',
    elderly_id     BIGINT       NULL COMMENT '为哪位老人预约，可空=本人',
    eater_name     VARCHAR(50)  COMMENT '取餐人姓名',
    menu_id        BIGINT       NOT NULL COMMENT 'canteen_menu.id',
    dish_id        BIGINT       NOT NULL,
    dish_name      VARCHAR(100) NOT NULL,
    menu_date      DATE         NOT NULL COMMENT '取餐日期',
    meal_type      VARCHAR(10)  COMMENT '午餐/晚餐',
    qty            INT          NOT NULL DEFAULT 1 COMMENT '预约份数',
    unit_price     DECIMAL(10,2) NOT NULL DEFAULT 0,
    amount         DECIMAL(10,2) NOT NULL DEFAULT 0,
    status         VARCHAR(10)  NOT NULL DEFAULT '已预约' COMMENT '已预约/已核销/已取消/已爽约',
    verify_code    VARCHAR(6)   NOT NULL COMMENT '6位取餐码',
    pay_status     VARCHAR(10)  DEFAULT '到店支付' COMMENT '保留字段：到店支付/已支付/已退款',
    deposit        DECIMAL(10,2) DEFAULT 0 COMMENT '保留字段：定金',
    created_at     DATETIME     DEFAULT CURRENT_TIMESTAMP,
    cancelled_at   DATETIME     NULL,
    picked_at      DATETIME     NULL,
    no_show_at     DATETIME     NULL,
    UNIQUE KEY uk_reservation_no (reservation_no),
    INDEX idx_res_user (user_id),
    INDEX idx_res_elderly (elderly_id),
    INDEX idx_res_menu (menu_id),
    INDEX idx_res_date (menu_date),
    INDEX idx_res_status (status),
    INDEX idx_res_code (verify_code)
) ENGINE=InnoDB COMMENT='食堂菜品预约（限量先到先得，取餐码核销，过期记爽约）';

-- ------------------------------------------------------------
-- 20. 居民端专属智能日报（每位老人每天一份）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS elderly_daily_report (
    id               BIGINT       PRIMARY KEY AUTO_INCREMENT,
    elderly_id       BIGINT       NOT NULL COMMENT '老人档案 id',
    report_date      DATE         NOT NULL COMMENT '日报日期',
    risk_level       VARCHAR(10)  NOT NULL DEFAULT '平稳' COMMENT '平稳/需关注/有异常',
    summary          VARCHAR(500) NOT NULL COMMENT '一句话摘要',
    status_json      TEXT         COMMENT '今日状态标签 JSON',
    consumption_json TEXT         COMMENT '今日食堂消费（订单/预约/金额）JSON',
    service_json     TEXT         COMMENT '今日养老服务与活动预约 JSON',
    advice_json      TEXT         COMMENT '智能建议 JSON 数组',
    todos_json       TEXT         COMMENT '明日提醒 JSON 数组',
    snapshot_json    TEXT         COMMENT '数据依据/事实快照 JSON',
    source           VARCHAR(10)  DEFAULT '模板' COMMENT 'AI/模板',
    model            VARCHAR(60)  NULL,
    generated_at     DATETIME     DEFAULT CURRENT_TIMESTAMP,
    created_at       DATETIME     DEFAULT CURRENT_TIMESTAMP,
    updated_at       DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_edr_elderly_date (elderly_id, report_date),
    INDEX idx_edr_date (report_date)
) ENGINE=InnoDB COMMENT='老人专属智能日报（规则聚合 + 大模型润色/模板兜底）';

-- ------------------------------------------------------------
-- 21. 便民电话（社区养老 → 便民信息 → 便民电话）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS convenience_contact (
    id           BIGINT       PRIMARY KEY AUTO_INCREMENT,
    name         VARCHAR(60)  NOT NULL COMMENT '电话名称',
    category     VARCHAR(20)  NOT NULL DEFAULT '社区服务' COMMENT '紧急电话/社区服务/医疗健康/生活服务/维修开锁/其他',
    phone        VARCHAR(30)  NOT NULL COMMENT '电话号码',
    org          VARCHAR(100) NULL COMMENT '所属单位',
    service_area VARCHAR(100) NULL COMMENT '服务范围/时段',
    remark       VARCHAR(255) NULL,
    sort_no      INT          NOT NULL DEFAULT 10,
    status       VARCHAR(10)  NOT NULL DEFAULT '启用' COMMENT '启用/停用',
    created_at   DATETIME     DEFAULT CURRENT_TIMESTAMP,
    updated_at   DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_cc_status (status),
    INDEX idx_cc_sort (sort_no)
) ENGINE=InnoDB COMMENT='便民电话簿（居民端 社区养老→便民信息→便民电话）';

-- ------------------------------------------------------------
-- 22. 公共空间 360° 全景点位与热点
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public_space (
    id           BIGINT       PRIMARY KEY AUTO_INCREMENT,
    name         VARCHAR(100) NOT NULL COMMENT '点位名称，如 3号楼2单元1层走廊',
    building     VARCHAR(50)  NULL,
    unit         VARCHAR(50)  NULL,
    floor        VARCHAR(20)  NULL,
    space_type   VARCHAR(20)  NOT NULL DEFAULT '楼道' COMMENT '楼道/走廊/电梯厅/楼梯口/广场/其他',
    panorama_url VARCHAR(255) NOT NULL COMMENT '全景图地址（/uploads/xxx.jpg）',
    init_yaw     DECIMAL(6,2) NOT NULL DEFAULT 0 COMMENT '初始水平视角（度）',
    init_pitch   DECIMAL(6,2) NOT NULL DEFAULT 0 COMMENT '初始俯仰视角（度）',
    remark       VARCHAR(255) NULL,
    sort_no      INT          NOT NULL DEFAULT 10,
    status       VARCHAR(10)  NOT NULL DEFAULT '启用' COMMENT '启用/停用',
    created_at   DATETIME     DEFAULT CURRENT_TIMESTAMP,
    updated_at   DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_ps_status (status),
    INDEX idx_ps_sort (sort_no)
) ENGINE=InnoDB COMMENT='公共空间全景点位（楼道/走廊/电梯厅等）';

CREATE TABLE IF NOT EXISTS space_hotspot (
    id                 BIGINT       PRIMARY KEY AUTO_INCREMENT,
    space_id           BIGINT       NOT NULL COMMENT 'public_space.id',
    target_space_id    BIGINT       NULL COMMENT '点击后切换到的下一个全景点位',
    hotspot_type       VARCHAR(20)  NOT NULL DEFAULT '导览' COMMENT '导览/隐患/设施/提示',
    title              VARCHAR(120) NOT NULL,
    description        VARCHAR(500) NULL,
    yaw                DECIMAL(6,2) NOT NULL DEFAULT 0 COMMENT '水平角度（-180~180，0 为画面正中）',
    pitch              DECIMAL(6,2) NOT NULL DEFAULT 0 COMMENT '俯仰角度（-90~90，正数向上）',
    severity           VARCHAR(10)  NULL DEFAULT '一般' COMMENT '隐患等级：一般/较重/严重',
    status             VARCHAR(10)  NOT NULL DEFAULT '启用' COMMENT '启用/停用',
    related_request_id BIGINT       NULL COMMENT '关联 neighbor_request.id（隐患上报生成的公共报修单）',
    created_at         DATETIME     DEFAULT CURRENT_TIMESTAMP,
    updated_at         DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_sh_space (space_id),
    INDEX idx_sh_target (target_space_id)
) ENGINE=InnoDB COMMENT='公共空间全景热点（导览/隐患/设施/提示）';
