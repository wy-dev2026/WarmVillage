-- 志愿服务与证书模块升级脚本（用于已有 community 库，可重复执行）
-- 全新安装请使用 schema.sql + data.sql，无需执行本文件。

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

-- 兼容已有库的历史索引（MySQL 不支持 CREATE INDEX IF NOT EXISTS，用过程化判断）
DROP PROCEDURE IF EXISTS wv_add_index;
DELIMITER $$
CREATE PROCEDURE wv_add_index(IN tbl VARCHAR(64), IN idx VARCHAR(64), IN cols VARCHAR(255))
BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS
                   WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = tbl AND INDEX_NAME = idx) THEN
        SET @s = CONCAT('CREATE INDEX `', idx, '` ON `', tbl, '` (', cols, ')');
        PREPARE st FROM @s;
        EXECUTE st;
        DEALLOCATE PREPARE st;
    END IF;
END$$
DELIMITER ;
CALL wv_add_index('call_record', 'idx_call_created', 'created_at');
CALL wv_add_index('response_event', 'idx_re_created', 'created_at');
CALL wv_add_index('response_event', 'idx_re_closed', 'closed_at');
CALL wv_add_index('emergency_ticket', 'idx_et_status_deadline', 'status, deadline');
CALL wv_add_index('emergency_ticket', 'idx_et_created', 'created_at');
DROP PROCEDURE IF EXISTS wv_add_index;

-- 演示种子数据（仅当对应记录不存在时插入，可重复执行）
INSERT INTO volunteer (id, user_id, name, phone, skill, total_hours, status)
SELECT 1, 4, '张敏', '13000000003', '陪伴读报,理发', 6.0, '在册' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM volunteer WHERE id = 1);
INSERT INTO volunteer (id, user_id, name, phone, skill, total_hours, status)
SELECT 2, 5, '刘志强', '13000000004', '助洁,陪诊', 3.5, '在册' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM volunteer WHERE id = 2);
INSERT INTO volunteer (id, user_id, name, phone, skill, total_hours, status)
SELECT 3, 9, '王芳', '13000000013', '活动组织,反诈宣传', 0, '在册' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM volunteer WHERE id = 3);

INSERT INTO volunteer_record (id, volunteer_id, title, service_date, hours, content, status, verifier, verify_note, verified_at)
SELECT 1, 1, '上门陪伴读报', CURDATE() - INTERVAL 6 DAY, 2.0, '为独居老人读报并协助使用智能手机', '已认证', '社区管理员', '服务属实', NOW() - INTERVAL 5 DAY FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM volunteer_record WHERE id = 1);
INSERT INTO volunteer_record (id, volunteer_id, title, service_date, hours, content, status, verifier, verify_note, verified_at)
SELECT 2, 1, '社区义务理发', CURDATE() - INTERVAL 2 DAY, 4.0, '为行动不便老人上门理发', '已认证', '社区管理员', '已完成', NOW() - INTERVAL 1 DAY FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM volunteer_record WHERE id = 2);
INSERT INTO volunteer_record (id, volunteer_id, title, service_date, hours, content, status, verifier, verify_note, verified_at)
SELECT 3, 2, '陪同就医', CURDATE() - INTERVAL 3 DAY, 3.5, '陪同老人到社区卫生服务中心复诊', '已认证', '社区管理员', '已完成', NOW() - INTERVAL 2 DAY FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM volunteer_record WHERE id = 3);
INSERT INTO volunteer_record (id, volunteer_id, title, service_date, hours, content, status)
SELECT 4, 3, '反诈宣传志愿服务', CURDATE(), 2.0, '在社区广场开展反诈宣传', '待认证' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM volunteer_record WHERE id = 4);
