-- 社区养老 · 便民信息（通知公告/便民电话）与公共空间 360° 全景 升级脚本
-- 用于已有 community 库，可重复执行；全新安装请直接使用 schema.sql + data.sql。
-- 执行方式：mysql -u用户名 -p community < sql/nursing_convenience_public_space_upgrade.sql

SET @db_name = DATABASE();

-- ------------------------------------------------------------
-- 1) notice 增加停水停电/紧急公告字段
-- ------------------------------------------------------------
SET @sql = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE notice ADD COLUMN level VARCHAR(10) NOT NULL DEFAULT ''普通'' COMMENT ''等级：普通/重要/紧急'' AFTER type',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = @db_name AND TABLE_NAME = 'notice' AND COLUMN_NAME = 'level');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE notice ADD COLUMN effective_start DATETIME NULL COMMENT ''生效开始时间（停水停电等）'' AFTER level',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = @db_name AND TABLE_NAME = 'notice' AND COLUMN_NAME = 'effective_start');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE notice ADD COLUMN effective_end DATETIME NULL COMMENT ''生效结束时间'' AFTER effective_start',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = @db_name AND TABLE_NAME = 'notice' AND COLUMN_NAME = 'effective_end');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE notice ADD COLUMN area VARCHAR(120) NULL COMMENT ''影响范围，如 3号楼2单元'' AFTER effective_end',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = @db_name AND TABLE_NAME = 'notice' AND COLUMN_NAME = 'area');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE notice ADD COLUMN pinned TINYINT(1) NOT NULL DEFAULT 0 COMMENT ''是否置顶'' AFTER area',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = @db_name AND TABLE_NAME = 'notice' AND COLUMN_NAME = 'pinned');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @sql = (SELECT IF(COUNT(*) = 0,
    'ALTER TABLE notice ADD COLUMN status VARCHAR(10) NOT NULL DEFAULT ''已发布'' COMMENT ''状态：已发布/草稿/已下架'' AFTER pinned',
    'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = @db_name AND TABLE_NAME = 'notice' AND COLUMN_NAME = 'status');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- ------------------------------------------------------------
-- 2) 便民电话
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
-- 3) 公共空间 360° 全景点位与热点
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

-- ------------------------------------------------------------
-- 4) 演示数据（已存在则跳过）
-- ------------------------------------------------------------
INSERT IGNORE INTO convenience_contact
(id, name, category, phone, org, service_area, remark, sort_no, status) VALUES
(1, '幸福里社区居委会',   '社区服务', '010-6789-1001', '幸福里社区居委会',     '工作日 08:30-17:30', '政策咨询、证明开具、矛盾调解', 1, '启用'),
(2, '社区网格员值班室',   '社区服务', '010-6789-1002', '幸福里社区网格站',     '每日 08:00-20:00',   '楼道堆物、公共设施损坏、独居老人求助', 2, '启用'),
(3, '社区卫生服务站',     '医疗健康', '010-6789-1003', '幸福里社区卫生服务站', '每日 08:00-17:00',   '家庭医生签约、慢病随访、测血压血糖', 3, '启用'),
(4, '物业维修报修',       '维修开锁', '010-6789-1004', '幸福里小区物业服务中心', '24 小时值班',       '水电维修、电梯故障、楼道照明', 4, '启用'),
(5, '养老服务中心前台',   '社区服务', '010-6789-1234', '幸福里社区嵌入式养老服务中心', '每日 08:30-17:30', '日间照料、助浴、助餐、喘息服务预约', 5, '启用'),
(6, '燃气抢修热线',       '生活服务', '010-6789-1006', '市燃气集团',           '24 小时',            '燃气泄漏、管道故障请到室外拨打', 6, '启用');

INSERT IGNORE INTO public_space
(id, name, building, unit, floor, space_type, panorama_url, init_yaw, init_pitch, remark, sort_no, status) VALUES
(1, '社区养老服务中心公共活动大厅', '幸福里社区', '', '1层', '大厅', '/uploads/demo-pano-hall.jpg', 0, 0, '社区养老服务站公共活动大厅实景，设有便民服务台、休息座椅区、公共信息屏与无障碍通道。', 1, '启用'),
(2, '3号楼2单元2层公共连廊', '3号楼', '2单元', '2层', '连廊', '/uploads/demo-pano-walkway.jpg', 0, 0, '老旧小区楼栋公共连廊实景，重点查看护栏、墙皮脱落、照明与通道畅通情况。', 2, '启用');

INSERT IGNORE INTO space_hotspot
(id, space_id, target_space_id, hotspot_type, title, description, yaw, pitch, severity, status) VALUES
(1, 1, 2,    '导览', '前往3号楼2层公共连廊', '从右侧楼梯上到 2 层，查看 3 号楼 2 层公共连廊实景，重点检查护栏与墙皮情况。', 132.00, -6.00, '一般', '启用'),
(2, 1, NULL, '隐患', '楼梯踏步缺少防滑警示', '大厅右侧通往二层的楼梯踏步边缘有磨损，未贴防滑条与警示线，老人上下楼容易踏空，建议加装防滑条或上报网格员处理。', 118.00, -16.00, '较重', '启用'),
(3, 1, NULL, '设施', '公共信息屏与公告栏', '大厅中央墙面安装公共信息屏，滚动播放社区通知、活动安排与便民电话；墙面同时公示开放时间与值班电话。', 38.00, 0.00, '一般', '启用'),
(4, 1, NULL, '设施', '便民服务台', '大厅后方设便民服务台，可咨询养老政策、活动报名与志愿服务；行动不便的老人可请工作人员协助。', -62.00, -8.00, '一般', '启用'),
(5, 1, NULL, '提示', '安全出口与应急照明', '大厅出入口设有绿色安全出口指示灯与应急照明，如遇突发情况请沿指示方向有序撤离。', -35.00, 6.00, '一般', '启用'),
(6, 2, 1,    '导览', '前往社区养老服务中心大厅', '沿连廊右转下到 1 层，进入社区养老服务中心公共活动大厅，可参加日间照料与便民活动。', 32.00, -2.00, '一般', '启用'),
(7, 2, NULL, '隐患', '顶棚与外墙墙皮脱落', '连廊顶棚和外墙多处墙皮起皮、脱落并露出基层，雨天可能渗水掉渣，建议上报社区安排维修。', 8.00, 28.00, '较重', '启用'),
(8, 2, NULL, '设施', '连廊护栏与扶手', '连廊外侧为金属护栏，日常通行请靠内侧行走；护栏、扶手如出现松动或锈蚀，请及时上报网格员。', -18.00, -16.00, '一般', '启用'),
(9, 2, NULL, '提示', '开敞连廊采光与通道畅通', '连廊外侧开敞，采光通风良好；请勿在走廊堆放杂物或在栏杆上晾晒重物，保持疏散通道畅通。', 2.00, 0.00, '一般', '启用');

-- 演示紧急停水公告（按标题判断，避免重复插入）
INSERT INTO notice (title, type, level, content, effective_start, effective_end, area, pinned, status, issuer, publisher_id)
SELECT '3 号楼 2 单元临时停水通知', '停水停电', '紧急',
       '因单元供水管道抢修，3 号楼 2 单元需临时停水约 6 小时，请居民提前储备生活用水，关好水龙头。抢修完成后将及时恢复供水，给您带来不便敬请谅解。',
       DATE_SUB(NOW(), INTERVAL 30 MINUTE), DATE_ADD(NOW(), INTERVAL 6 HOUR),
       '3 号楼 2 单元', 1, '已发布', '幸福里社区居委会', 1
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM notice WHERE title = '3 号楼 2 单元临时停水通知');

-- ------------------------------------------------------------
-- 5) 已执行旧版脚本的库：演示全景由示意图升级为真实实景全景图
--    素材：Poly Haven CC0（st_fagans_interior / old_apartments_walkway）
--    仅在记录仍为旧版演示数据时更新，避免覆盖管理员自定义内容
-- ------------------------------------------------------------
UPDATE public_space SET name='社区养老服务中心公共活动大厅', building='幸福里社区', unit='', floor='1层',
    space_type='大厅', panorama_url='/uploads/demo-pano-hall.jpg', init_yaw=0, init_pitch=0,
    remark='社区养老服务站公共活动大厅实景，设有便民服务台、休息座椅区、公共信息屏与无障碍通道。'
WHERE id=1 AND panorama_url='/uploads/demo-pano-corridor.jpg';

UPDATE public_space SET name='3号楼2单元2层公共连廊', building='3号楼', unit='2单元', floor='2层',
    space_type='连廊', panorama_url='/uploads/demo-pano-walkway.jpg', init_yaw=0, init_pitch=0,
    remark='老旧小区楼栋公共连廊实景，重点查看护栏、墙皮脱落、照明与通道畅通情况。'
WHERE id=2 AND panorama_url='/uploads/demo-pano-corridor2.jpg';

UPDATE space_hotspot SET target_space_id=2, hotspot_type='导览', title='前往3号楼2层公共连廊',
    description='从右侧楼梯上到 2 层，查看 3 号楼 2 层公共连廊实景，重点检查护栏与墙皮情况。',
    yaw=132.00, pitch=-6.00, severity='一般'
WHERE id=1 AND space_id=1 AND title='前往2层走廊（楼梯口）';

UPDATE space_hotspot SET hotspot_type='隐患', title='楼梯踏步缺少防滑警示',
    description='大厅右侧通往二层的楼梯踏步边缘有磨损，未贴防滑条与警示线，老人上下楼容易踏空，建议加装防滑条或上报网格员处理。',
    yaw=118.00, pitch=-16.00, severity='较重'
WHERE id=2 AND space_id=1 AND title='楼道杂物堆放占用消防通道';

UPDATE space_hotspot SET hotspot_type='设施', title='公共信息屏与公告栏',
    description='大厅中央墙面安装公共信息屏，滚动播放社区通知、活动安排与便民电话；墙面同时公示开放时间与值班电话。',
    yaw=38.00, pitch=0.00, severity='一般'
WHERE id=3 AND space_id=1 AND title='消火栓与灭火器';

UPDATE space_hotspot SET hotspot_type='设施', title='便民服务台',
    description='大厅后方设便民服务台，可咨询养老政策、活动报名与志愿服务；行动不便的老人可请工作人员协助。',
    yaw=-62.00, pitch=-8.00, severity='一般'
WHERE id=4 AND space_id=1 AND title='地面湿滑易滑倒';

UPDATE space_hotspot SET hotspot_type='提示', title='安全出口与应急照明',
    description='大厅出入口设有绿色安全出口指示灯与应急照明，如遇突发情况请沿指示方向有序撤离。',
    yaw=-35.00, pitch=6.00, severity='一般'
WHERE id=5 AND space_id=1 AND title='安全出口与应急照明';

UPDATE space_hotspot SET target_space_id=1, hotspot_type='导览', title='前往社区养老服务中心大厅',
    description='沿连廊右转下到 1 层，进入社区养老服务中心公共活动大厅，可参加日间照料与便民活动。',
    yaw=32.00, pitch=-2.00, severity='一般'
WHERE id=6 AND space_id=2 AND title='下楼返回1层走廊';

UPDATE space_hotspot SET hotspot_type='隐患', title='顶棚与外墙墙皮脱落',
    description='连廊顶棚和外墙多处墙皮起皮、脱落并露出基层，雨天可能渗水掉渣，建议上报社区安排维修。',
    yaw=8.00, pitch=28.00, severity='较重'
WHERE id=7 AND space_id=2 AND title='楼梯口照明偏暗';

UPDATE space_hotspot SET hotspot_type='设施', title='连廊护栏与扶手',
    description='连廊外侧为金属护栏，日常通行请靠内侧行走；护栏、扶手如出现松动或锈蚀，请及时上报网格员。',
    yaw=-18.00, pitch=-16.00, severity='一般'
WHERE id=8 AND space_id=2 AND title='楼梯扶手';

UPDATE space_hotspot SET hotspot_type='提示', title='开敞连廊采光与通道畅通',
    description='连廊外侧开敞，采光通风良好；请勿在走廊堆放杂物或在栏杆上晾晒重物，保持疏散通道畅通。',
    yaw=2.00, pitch=0.00, severity='一般'
WHERE id=9 AND space_id=2 AND title='走廊采光窗';
