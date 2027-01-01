-- 社区食堂菜单预约 + 老人专属智能日报 升级脚本（用于已有 community 库，可重复执行）
-- 全新安装请使用 schema.sql + data.sql，无需执行本文件。
-- 执行方式：mysql -u用户名 -p community < sql/canteen_reservation_daily_report_upgrade.sql

SET @db_name = DATABASE();

-- 1) canteen_menu 增加预约配置字段（存在则跳过）
SET @sql = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE canteen_menu ADD COLUMN reserve_enabled TINYINT(1) NOT NULL DEFAULT 0 COMMENT ''是否开放预约 0否 1是'' AFTER remaining_stock',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = @db_name AND TABLE_NAME = 'canteen_menu' AND COLUMN_NAME = 'reserve_enabled');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE canteen_menu ADD COLUMN reserve_limit INT NOT NULL DEFAULT 0 COMMENT ''预约总份数（限量）'' AFTER reserve_enabled',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = @db_name AND TABLE_NAME = 'canteen_menu' AND COLUMN_NAME = 'reserve_limit');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE canteen_menu ADD COLUMN reserve_taken INT NOT NULL DEFAULT 0 COMMENT ''已预约份数'' AFTER reserve_limit',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = @db_name AND TABLE_NAME = 'canteen_menu' AND COLUMN_NAME = 'reserve_taken');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE canteen_menu ADD COLUMN reserve_cutoff DATETIME NULL COMMENT ''预约截止时间'' AFTER reserve_taken',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = @db_name AND TABLE_NAME = 'canteen_menu' AND COLUMN_NAME = 'reserve_cutoff');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE canteen_menu ADD COLUMN pickup_start VARCHAR(5) NULL COMMENT ''取餐时段开始 HH:mm'' AFTER reserve_cutoff',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = @db_name AND TABLE_NAME = 'canteen_menu' AND COLUMN_NAME = 'pickup_start');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE canteen_menu ADD COLUMN pickup_end VARCHAR(5) NULL COMMENT ''取餐时段结束 HH:mm'' AFTER pickup_start',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = @db_name AND TABLE_NAME = 'canteen_menu' AND COLUMN_NAME = 'pickup_end');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 2) 食堂菜品预约表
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

-- 3) 老人专属智能日报表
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

-- 可选：把当天午餐的两道菜设为可预约（管理员也可在前端「社区食堂 → 每日菜单与库存 → 预约设置」里配置）
-- UPDATE canteen_menu
--    SET reserve_enabled = 1, reserve_limit = 10,
--        reserve_cutoff = CONCAT(CURDATE(), ' 10:30:00'),
--        pickup_start = '11:00', pickup_end = '12:30'
--  WHERE menu_date = CURDATE() AND meal_type = '午餐' AND reserve_taken = 0 AND reserve_enabled = 0;
