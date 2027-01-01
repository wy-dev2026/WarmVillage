-- ============================================================
-- 老旧小区社区智慧服务平台 初始化数据
-- 默认账号：admin/admin123（社区管理员）
--            grid01/grid123（网格员）  vol01/vol123（志愿者）
--            fam01/family123（家属）  prov01/provider123（服务商）
--            13800000001/elder123（老人）
-- ============================================================
USE community;

-- ---------- 用户 ----------
INSERT INTO user (id, username, password, real_name, phone, role, grid_name, status) VALUES
(1, 'admin',   '0192023a7bbd73250516f069df18b500', '系统管理员', '13000000000', 'ADMIN',     NULL, 1),
(2, 'grid01',  '22093eb78d312b5f32dbaa67df3fc580', '王建国',     '13000000001', 'GRID',      '第一网格', 1),
(3, 'grid02',  '22093eb78d312b5f32dbaa67df3fc580', '李秀英',     '13000000002', 'GRID',      '第二网格', 1),
(4, 'vol01',   '4c34eb160b8f62a2c847d925b4d90784', '张敏',       '13000000003', 'VOLUNTEER', NULL, 1),
(5, 'vol02',   '4c34eb160b8f62a2c847d925b4d90784', '刘志强',     '13000000004', 'VOLUNTEER', NULL, 1),
(6, 'fam01',   '0c3358c133309830adb0c0c8bc36da64', '陈志强',     '13800000001', 'FAMILY',    NULL, 1),
(7, 'prov01',  'd7e73fb6980b78278c69b4e9f024f16a', '惠民居家服务有限公司', '13000000006', 'PROVIDER', NULL, 1),
(8, '13800000001', '5bce351dae8c0c8aaa4fbf339a6db486', '王守义', '13800000001', 'ELDER', NULL, 1),
(9, 'vol03',   '4c34eb160b8f62a2c847d925b4d90784', '王芳',       '13000000013', 'VOLUNTEER', NULL, 1);

-- ---------- 老人档案 ----------
INSERT INTO elderly (id, name, gender, birth_date, phone, address, grid_id, health_tags, living_status, source) VALUES
(1,  '王守义', '男', '1945-03-12', '13800000001', '幸福里小区 1 栋 2 单元 301', 2, '高血压,糖尿病', '独居',     '网格员录入'),
(2,  '赵桂芳', '女', '1948-07-25', '13800000002', '幸福里小区 1 栋 2 单元 302', 2, '高血压',       '空巢',     '批量导入'),
(3,  '孙德福', '男', '1942-11-03', '13800000003', '幸福里小区 2 栋 1 单元 101', 2, '冠心病,慢阻肺', '与子女同住', '网格员录入'),
(4,  '周淑珍', '女', '1950-01-19', '13800000004', '幸福里小区 2 栋 1 单元 102', 3, '骨质疏松',     '独居',     '家属代填'),
(5,  '吴长顺', '男', '1939-05-30', '13800000005', '幸福里小区 3 栋 1 单元 201', 3, '高血压,脑梗后遗症', '空巢', '批量导入'),
(6,  '郑玉梅', '女', '1946-09-08', '13800000006', '幸福里小区 3 栋 1 单元 202', 3, '糖尿病',       '独居',     '网格员录入'),
(7,  '冯建军', '男', '1943-12-14', '13800000007', '幸福里小区 4 栋 2 单元 401', 2, '冠心病',       '与子女同住', '批量导入'),
(8,  '蒋丽华', '女', '1951-04-02', '13800000008', '幸福里小区 4 栋 2 单元 402', 2, '高血压,关节炎', '独居',   '网格员录入'),
(9,  '韩志明', '男', '1941-08-21', '13800000009', '幸福里小区 5 栋 1 单元 501', 3, '慢阻肺',       '空巢',     '家属代填'),
(10, '曹秀兰', '女', '1947-02-11', '13800000010', '幸福里小区 5 栋 1 单元 502', 3, '糖尿病,高血压', '独居',   '批量导入'),
(11, '谢广坤', '男', '1944-06-17', '13800000011', '幸福里小区 6 栋 2 单元 601', 2, '前列腺增生',   '与子女同住', '网格员录入'),
(12, '董桂英', '女', '1949-10-05', '13800000012', '幸福里小区 6 栋 2 单元 602', 3, '骨质疏松,高血压', '独居', '批量导入');

-- ---------- 家属联系人 ----------
INSERT INTO family_contact (elderly_id, user_id, name, relation, phone, priority, is_primary) VALUES
(1, 6,    '陈志强', '儿子',   '13000000005', 1, 1),
(1, NULL, '陈丽华', '女儿',   '13900000001', 2, 0),
(2, NULL, '赵磊',   '儿子',   '13900000002', 1, 1),
(3, NULL, '孙倩',   '女儿',   '13900000003', 1, 1),
(4, NULL, '周斌',   '儿子',   '13900000004', 1, 1),
(5, NULL, '吴海涛', '儿子',   '13900000005', 1, 1),
(6, NULL, '郑爽',   '女儿',   '13900000006', 1, 1),
(7, NULL, '冯军',   '儿子',   '13900000007', 1, 1),
(8, NULL, '蒋欣',   '女儿',   '13900000008', 1, 1);

-- ---------- 健康提醒规则 ----------
INSERT INTO health_reminder (id, elderly_id, type, content, repeat_rule, effective_from, effective_to, voice_enabled, enabled, next_trigger_time) VALUES
(1, 1, '吃药',   '降压药（苯磺酸氨氯地平）每日一次，饭后服用', '0 0 8 * * ?', '2026-01-01', '2027-01-01', 1, 1, DATE_ADD(CURDATE(), INTERVAL 8 HOUR)),
(2, 1, '体检',   '社区卫生服务中心季度体检',               '0 0 9 1 * ?', '2026-01-01', '2027-01-01', 1, 1, DATE_ADD(CURDATE(), INTERVAL 9 HOUR)),
(3, 2, '吃药',   '降压药每日一次',                           '0 0 8 * * ?', '2026-01-01', '2027-01-01', 1, 1, DATE_ADD(CURDATE(), INTERVAL 8 HOUR)),
(4, 3, '疫苗复查','流感疫苗复查',                            '0 0 10 ? * MON,WED,FRI', '2026-01-01', '2026-12-31', 1, 1, DATE_ADD(CURDATE(), INTERVAL 10 HOUR)),
(5, 6, '吃药',   '降糖药（二甲双胍）每日三次',               '0 0 7,12,18 * * ?', '2026-01-01', '2027-01-01', 1, 1, DATE_ADD(CURDATE(), INTERVAL 7 HOUR));

-- ---------- 服务商 ----------
INSERT INTO service_provider (id, user_id, company_name, qualification, service_scope, service_area, contact_name, contact_phone, agreement_status, rating, status) VALUES
(1, 7, '惠民居家服务有限公司', '营业执照/家政经营许可证', '上门洗澡,上门做饭,食堂配送', '幸福里社区及周边 3 公里', '刘经理', '13011110001', '已签署', 4.8, '准入'),
(2, NULL, '暖阳助老服务中心',     '营业执照/养老机构备案',   '上门做饭,陪同就医,跑腿代取', '幸福里社区',         '张主管', '13011110002', '已签署', 4.6, '准入'),
(3, NULL, '康宁餐饮管理有限公司', '食品经营许可证',          '食堂配送,营养餐定制',     '全区',                 '王店长', '13011110003', '已签署', 4.5, '准入'),
(4, NULL, '快捷跑腿服务部',       '营业执照',                '跑腿代取,代购代办',       '幸福里社区',         '赵老板', '13011110004', '未签署', 4.2, '待审核');

-- ---------- 服务订单（管理端订单总览演示：覆盖全部 9 种状态）----------
INSERT INTO service_order (id, order_no, elderly_id, user_id, service_type, provider_id, address, appointment_time, amount, status, pay_status, rating, evaluate, created_at) VALUES
(1, 'SO202612190001', 1, 8, '上门洗澡', 1, '幸福里小区 1 栋 2 单元 301', DATE_ADD(CURDATE(), INTERVAL 33 HOUR), 80.00, '待支付', '未支付', NULL, NULL, DATE_SUB(NOW(), INTERVAL 1 HOUR)),
(2, 'SO202612190002', 2, 6, '上门做饭', 2, '幸福里小区 1 栋 2 单元 302', DATE_ADD(CURDATE(), INTERVAL 35 HOUR), 60.00, '待接单', '已支付', NULL, NULL, DATE_SUB(NOW(), INTERVAL 2 HOUR)),
(3, 'SO202612190003', 3, 6, '跑腿代取', 4, '幸福里小区 2 栋 1 单元 101', DATE_ADD(CURDATE(), INTERVAL 15 HOUR), 25.00, '已接单', '已支付', NULL, NULL, DATE_SUB(NOW(), INTERVAL 5 HOUR)),
(4, 'SO202612190004', 4, 6, '食堂配送', 3, '幸福里小区 2 栋 1 单元 102', DATE_ADD(CURDATE(), INTERVAL 12 HOUR), 35.00, '服务中', '已支付', NULL, NULL, DATE_SUB(NOW(), INTERVAL 6 HOUR)),
(5, 'SO202612190005', 5, 6, '上门洗澡', 1, '幸福里小区 3 栋 1 单元 201', DATE_SUB(CURDATE(), INTERVAL 10 HOUR), 80.00, '待确认', '已支付', NULL, NULL, DATE_SUB(NOW(), INTERVAL 1 DAY)),
(6, 'SO202612180006', 6, 6, '上门做饭', 2, '幸福里小区 3 栋 1 单元 202', DATE_SUB(CURDATE(), INTERVAL 37 HOUR), 60.00, '已完成', '已支付', NULL, NULL, DATE_SUB(NOW(), INTERVAL 2 DAY)),
(7, 'SO202612180007', 7, 8, '跑腿代取', 4, '幸福里小区 4 栋 2 单元 401', DATE_SUB(CURDATE(), INTERVAL 62 HOUR), 20.00, '待评价', '已支付', NULL, NULL, DATE_SUB(NOW(), INTERVAL 3 DAY)),
(8, 'SO202612170008', 8, 6, '食堂配送', 3, '幸福里小区 4 栋 2 单元 402', DATE_SUB(CURDATE(), INTERVAL 84 HOUR), 30.00, '已评价', '已支付', 5.0, '送餐准时，饭菜软烂合适，老人很满意。', DATE_SUB(NOW(), INTERVAL 4 DAY)),
(9, 'SO202612170009', 9, 8, '上门洗澡', 1, '幸福里小区 5 栋 1 单元 501', DATE_SUB(CURDATE(), INTERVAL 87 HOUR), 80.00, '已取消', '未支付', NULL, NULL, DATE_SUB(NOW(), INTERVAL 4 DAY));

-- ---------- 活动 ----------
INSERT INTO activity (id, title, type, content, cover, start_time, end_time, place, quota, signup_count, status) VALUES
(1, '社区义诊进幸福里',     '义诊',     '联合区医院开展免费血压、血糖检测与健康咨询。', 'covers/medical.jpg',   '2026-12-12 09:00:00', '2026-12-12 11:30:00', '社区党群服务中心一楼', 80, 0, '报名中'),
(2, '智能手机使用课堂',     '老年课堂', '教老年人使用微信视频、扫码支付与防诈 APP。',   'covers/class.jpg',     '2026-12-13 14:00:00', '2026-12-13 16:00:00', '社区活动室',           40, 0, '报名中'),
(3, '免费理发志愿服务',     '免费理发', '理发师志愿者为行动不便老人提供上门理发。',     'covers/haircut.jpg',   '2026-12-15 09:00:00', '2026-12-15 12:00:00', '社区广场',             30, 0, '报名中'),
(4, '反诈宣传月启动仪式',   '反诈科普', '普及"冒充公检法""养老诈骗"识别技巧。',           'covers/antifraud.jpg', '2026-12-16 10:00:00', '2026-12-16 11:30:00', '社区大会议室',         100, 0, '报名中'),
(5, '支援北疆志愿招募',     '志愿机会', '赴北疆开展为期一个月的支教与社区共建志愿活动。', 'covers/volunteer.jpg', '2027-01-10 08:00:00', '2027-02-10 18:00:00', '北疆对口社区',       20, 0, '报名中'),
(6, '晨练太极队·冬日打卡',  '健身活动', '专业教练带队练习八段锦与简化太极，适合零基础老人，请穿宽松衣物。', 'covers/dance.jpg',   '2026-12-11 07:00:00', '2026-12-11 08:00:00', '社区中心广场', 30, 0, '报名中'),
(7, '邻里饺子宴·一起动手',  '邻里活动', '邻里一起包饺子、聊家常，食材由社区统一准备，可带一位家人同行。',   'covers/dumpling.jpg','2026-12-20 10:00:00', '2026-12-20 12:00:00', '社区活动室',   40, 0, '报名中');

-- 兴趣娱乐 · 线上课程联动的线下活动（课程详情底部「相关活动」直达这些活动报名）
INSERT INTO activity (id, title, type, content, cover, start_time, end_time, place, quota, signup_count, status) VALUES
(8,  '社区书画展',       '文化活动', '展出居民书法绘画课堂的优秀习作，现场可交流心得、报名下期课堂。', 'covers/act-calligraphy.jpg', '2026-12-18 09:00:00', '2026-12-18 11:00:00', '社区文化活动室', 30, 12, '报名中'),
(9,  '社区摄影采风',     '文化活动', '老年摄影班实地外拍，老师带队指导构图与光线，请自带相机或手机。', 'covers/act-photo.jpg',       '2026-12-21 08:30:00', '2026-12-21 11:30:00', '城市公园北门',   20, 15, '报名中'),
(10, '社区戏曲汇演',     '文化活动', '社区戏曲舞蹈队年终汇演，经典选段连唱，欢迎居民前来观看捧场。',   'covers/act-opera.jpg',       '2026-12-25 14:00:00', '2026-12-25 16:30:00', '社区大舞台',     80, 0,  '报名中'),
(11, '社区手作园艺市集', '文化活动', '居民手作与园艺作品集市，可现场体验插花、多肉盆栽，作品可义卖。', 'covers/act-craft.jpg',       '2026-12-28 09:00:00', '2026-12-28 12:00:00', '社区广场',       40, 8,  '报名中');

-- ---------- 通知公告 / 政务宣传 ----------
INSERT INTO notice (id, title, type, content, publisher_id) VALUES
(1, '2026 年居家养老补贴政策解读', '政策宣传',
 '凡户籍在本市、年满 80 周岁且独居的老人，可申请每月 200 元居家养老补贴。\n办理步骤：\n1. 携带身份证、户口本到社区居委会领取《居家养老补贴申请表》；\n2. 由网格员入户核实居住情况并签字；\n3. 街道民政科初审，区民政局复审；\n4. 审核通过后次月发放至社保卡金融账户。\n本平台仅提供政策宣传与办事指引，不代收材料、不做审批。', 1),
(2, '医保报销流程指引', '政策宣传',
 '门诊报销：持医保电子凭证在定点医院直接结算。\n住院报销：出院时在医院医保窗口即时结算；异地就医需提前在国家医保服务平台 APP 备案。\n所需材料：医保电子凭证或社保卡、诊断证明、费用清单。\n本平台不提供材料上传与审批功能。', 1),
(3, '警惕"养老诈骗"三件套', '反诈科普',
 '1. 冒充公检法：声称你涉嫌洗钱，要求转账到"安全账户"——公检法不会电话办案；\n2. 虚假投资理财：高额保本收益——都是骗局；\n3. 冒充客服退款：要求屏幕共享、索取验证码——立即挂断。\n遇到可疑来电请拨打 96110 反诈专线。本平台仅做反诈宣传，不提供来电识别与拦截。', 1),
(4, '幸福里小区冬季供暖检修通知', '社区通知',
 '定于 11 月 22 日 9:00-17:00 对小区供暖管道进行检修，请居民家中留人。', 1);

-- ---------- 台账初始（空跑一天示例，便于演示）----------
INSERT INTO ledger_daily (stat_date, call_count, answer_count, abnormal_count, max_response_level, handled_count, unclosed_count, content_snapshot, generated_at) VALUES
(DATE_SUB(CURDATE(), INTERVAL 1 DAY), 12, 9, 2, 2, 2, 0, '昨日外呼应呼 12 人，接通 9 人，异常 2 例，均已闭环。', NOW());

-- ---------- 停车充电地图（模拟底图，x/y 为百分比坐标）----------
INSERT INTO map_point (type, name, location, x, y, status, charger_type, charger_kind, parking_no, share_time, note) VALUES
('CHARGER', '东门快充 A 桩',   '东门充电区',      78.00, 62.00, '空闲',   '快充', '汽车',       NULL,  NULL,                '扫码即充，1.2 元/度'),
('CHARGER', '东门快充 B 桩',   '东门充电区',      72.00, 66.00, '使用中', '快充', '汽车',       NULL,  NULL,                '扫码即充，1.2 元/度'),
('CHARGER', '地下车库慢充桩',  '地下车库入口',    70.00, 80.00, '使用中', '慢充', '汽车',       NULL,  NULL,                '需刷卡进入车库'),
('CHARGER', '3 号楼车棚充电位','3 号楼西侧车棚',  30.00, 40.00, '空闲',   '慢充', '电动自行车', NULL,  NULL,                '8 个充电口，扫码 1 元/2 小时'),
('CHARGER', '1 号楼车棚充电位','1 号楼车棚',      14.00, 44.00, '空闲',   '慢充', '电动自行车', NULL,  NULL,                '8 个充电口，扫码 1 元/2 小时'),
('CHARGER', '2 号楼车棚充电位','2 号楼车棚',      76.00, 44.00, '使用中', '慢充', '电动自行车', NULL,  NULL,                '8 个充电口，扫码 1 元/2 小时'),
('PARKING', 'A-01',           '1 号楼东侧车位',  20.00, 60.00, '空闲',   NULL,  NULL,        'A-01', NULL,               NULL),
('PARKING', 'A-02',           '1 号楼东侧车位',  24.50, 63.00, '占用',   NULL,  NULL,        'A-02', NULL,               NULL),
('PARKING', 'A-03',           '1 号楼东侧车位',  29.00, 66.00, '错时共享', NULL, NULL,       'A-03', '18:00-次日 08:00', '业主上班时段对外共享，5 元/晚'),
('PARKING', 'B-07',           '2 号楼南侧车位',  60.00, 30.00, '空闲',   NULL,  NULL,        'B-07', NULL,               NULL),
('PARKING', 'B-08',           '2 号楼南侧车位',  64.00, 33.00, '占用',   NULL,  NULL,        'B-08', NULL,               NULL),
('PARKING', 'C-12',           '中心广场西侧车位', 44.00, 52.00, '错时共享', NULL, NULL,       'C-12', '工作日 09:00-17:00', '临停 3 元/小时'),
('VIOLATION', '消防通道违停',  '2 号楼北侧消防通道', 46.00, 22.00, '待处置', NULL, NULL,      NULL,   NULL,               '居民上报：夜间有车辆占用消防通道');

-- 充电孔：汽车桩 1 孔，自行车棚每棚 6 孔
UPDATE map_point SET ports_total=1, ports_free=1 WHERE type='CHARGER' AND name='东门快充 A 桩';
UPDATE map_point SET ports_total=1, ports_free=0 WHERE type='CHARGER' AND name IN ('东门快充 B 桩','地下车库慢充桩');
UPDATE map_point SET ports_total=6, ports_free=6 WHERE type='CHARGER' AND name='1 号楼车棚充电位';
UPDATE map_point SET ports_total=6, ports_free=3 WHERE type='CHARGER' AND name='2 号楼车棚充电位';
UPDATE map_point SET ports_total=6, ports_free=5 WHERE type='CHARGER' AND name='3 号楼车棚充电位';

-- ==================== 社区服务三块：社区食堂 / 邻里互助 / 社区养老院 ====================

-- ---------- 食堂分类 / 菜品 / 今日菜单 ----------
INSERT INTO canteen_category (id, name, sort_no) VALUES
(1, '营养套餐', 1),
(2, '荤菜',     2),
(3, '素菜',     3),
(4, '主食',     4),
(5, '汤品',     5);

INSERT INTO canteen_dish (id, category_id, name, description, price, unit, icon, image, tags, status) VALUES
(1,  1, '清蒸鲈鱼套餐', '鲈鱼清蒸少盐，配时蔬与杂粮饭，软烂易咀嚼', 18.00, '份', '鱼', 'img/canteen/dish-01.jpg', '少盐,软烂,高蛋白', '上架'),
(2,  1, '香菇滑鸡套餐', '去骨鸡腿肉配香菇，米饭软糯，适合老人食用', 16.00, '份', '鸡', 'img/canteen/dish-02.jpg', '软烂,高蛋白', '上架'),
(3,  2, '番茄炖牛腩',   '牛腩慢炖 2 小时，番茄开胃，汤汁浓郁',     15.00, '份', '牛', 'img/canteen/dish-03.jpg', '软烂,高蛋白', '上架'),
(4,  2, '清蒸鲈鱼',     '鲜活鲈鱼清蒸，少油少盐，原汁原味',       14.00, '份', '鱼', 'img/canteen/dish-04.jpg', '少盐,低脂', '上架'),
(5,  3, '蒜蓉西兰花',   '西兰花清炒，少油少盐，保留脆嫩口感',     8.00,  '份', '菜', 'img/canteen/dish-05.jpg', '低糖,高纤维', '上架'),
(6,  3, '清炒时蔬',     '当日新鲜时令蔬菜，清淡爽口',             7.00,  '份', '蔬', 'img/canteen/dish-06.jpg', '少油,低盐', '上架'),
(7,  4, '杂粮饭',       '糙米小米混合蒸制，控糖友好',             3.00,  '份', '饭', 'img/canteen/dish-07.jpg', '低糖,粗粮', '上架'),
(8,  4, '小米粥',       '小米慢熬，养胃暖身',                     2.50,  '份', '粥', 'img/canteen/dish-08.jpg', '养胃,软烂', '上架'),
(9,  5, '冬瓜排骨汤',   '冬瓜清热、排骨补钙，汤清味鲜',           6.00,  '份', '汤', 'img/canteen/dish-09.jpg', '清淡,补钙', '上架'),
(10, 5, '番茄蛋花汤',   '番茄鸡蛋汤，酸甜开胃',                   5.00,  '份', '羹', 'img/canteen/dish-10.jpg', '开胃,低脂', '上架');

INSERT INTO canteen_menu (dish_id, menu_date, meal_type, total_stock, remaining_stock) VALUES
(1,  CURDATE(), '午餐', 20, 18),
(2,  CURDATE(), '午餐', 20, 20),
(3,  CURDATE(), '午餐', 15, 15),
(5,  CURDATE(), '午餐', 30, 28),
(7,  CURDATE(), '午餐', 50, 50),
(8,  CURDATE(), '午餐', 40, 40),
(9,  CURDATE(), '午餐', 25, 25),
(4,  CURDATE(), '晚餐', 15, 15),
(6,  CURDATE(), '晚餐', 25, 25),
(7,  CURDATE(), '晚餐', 50, 50),
(8,  CURDATE(), '晚餐', 40, 40),
(10, CURDATE(), '晚餐', 25, 25);

-- 演示预约：今日午餐的「清蒸鲈鱼套餐」「番茄炖牛腩」开放限量预约（先到先得，11:00-12:30 取餐）
UPDATE canteen_menu
   SET reserve_enabled = 1, reserve_limit = 10, reserve_taken = 0,
       reserve_cutoff = CONCAT(CURDATE(), ' 10:30:00'),
       pickup_start = '11:00', pickup_end = '12:30'
 WHERE menu_date = CURDATE() AND meal_type = '午餐' AND dish_id IN (1, 3);

-- 演示订单：1 条已送达待评价（老人 王守义）、1 条已下单待支付（家属 陈志强代订）
INSERT INTO canteen_order (id, order_no, user_id, elderly_id, eater_name, order_type, meal_time, slot_time, delivery_address, contact_name, contact_phone, remark, total_amount, pay_status, status, created_at) VALUES
(1, 'CO202612180001', 8, 1, '王守义', 'DINE_IN', '午餐', '11:30-12:00', NULL, '王守义', '13800000001', '少盐', 21.00, '已支付', '已送达', DATE_SUB(NOW(), INTERVAL 1 DAY)),
(2, 'CO202612190001', 6, 1, '王守义', 'DELIVERY', '午餐', '11:00-11:30', '幸福里小区 1 栋 2 单元 301', '陈志强', '13000000005', '请送到门口', 24.00, '未支付', '已下单', NOW());

INSERT INTO canteen_order_item (order_id, dish_id, dish_name, price, quantity, amount) VALUES
(1, 1, '清蒸鲈鱼套餐', 18.00, 1, 18.00),
(1, 7, '杂粮饭', 3.00, 1, 3.00),
(2, 2, '香菇滑鸡套餐', 16.00, 1, 16.00),
(2, 5, '蒜蓉西兰花', 8.00, 1, 8.00);

-- ---------- 邻里互助：社区能人账号与能人库 ----------
INSERT INTO user (id, username, password, real_name, phone, role, grid_name, status) VALUES
(10, 'nr01', MD5('expert123'), '赵建国', '13100000001', 'EXPERT', NULL, 1),
(11, 'nr02', MD5('expert123'), '刘桂芳', '13100000002', 'EXPERT', NULL, 1),
(12, 'nr03', MD5('expert123'), '李秀兰', '13100000003', 'EXPERT', NULL, 1),
(13, 'nr04', MD5('expert123'), '孙德明', '13100000004', 'EXPERT', NULL, 1);

INSERT INTO community_expert (id, user_id, name, phone, skills, intro, service_area, status) VALUES
(1, 10, '赵建国', '13100000001', '维修,物品借用', '水电维修 20 年经验，熟悉老旧小区管线，随叫随到。', '幸福里小区', '在岗'),
(2, 11, '刘桂芳', '13100000002', '理发,陪伴', '退休理发师，擅长老人简单理发，也愿意上门陪聊。', '幸福里小区', '在岗'),
(3, 12, '李秀兰', '13100000003', '陪诊,代买', '退休护士，熟悉医院就诊流程，可陪同挂号检查、代买药品。', '幸福里小区', '在岗'),
(4, 13, '孙德明', '13100000004', '维修,代买,物品借用', '家电维修工，乐意帮邻居修小家电、跑腿代买。', '幸福里小区', '在岗');

-- ---------- 邻里互助求助单（覆盖各状态：待审核/待接单/超时未接/服务中/待确认/已完成/已驳回） ----------
INSERT INTO neighbor_request (id, request_no, user_id, elderly_id, requester_name, contact_phone, proxy_type, proxy_by, category, title, content, address, preferred_time, status, created_at) VALUES
(1, 'NH202612190001', 6, 1, '王守义', '13800000001', '家属代发', '陈志强', '维修', '厨房水龙头滴水', '厨房水龙头关不紧，一直滴水，希望有人帮忙看一下。', '幸福里小区 1 栋 2 单元 301', '今天下午', '待审核', DATE_SUB(NOW(), INTERVAL 40 MINUTE)),
(2, 'NH202612190002', 8, 1, '王守义', '13800000001', '本人', NULL, '代买', '帮忙代买一盒降压药', '降压药快吃完了，腿脚不方便，想请人帮忙到社区药房代买一盒，费用当面结清。', '幸福里小区 1 栋 2 单元 301', '今天傍晚', '待审核', DATE_SUB(NOW(), INTERVAL 20 MINUTE));

INSERT INTO neighbor_request (id, request_no, user_id, elderly_id, requester_name, contact_phone, proxy_type, proxy_by, category, title, content, address, preferred_time, status, approved_at, created_at) VALUES
(3, 'NH202612190003', 8, 1, '王守义', '13800000001', '本人', NULL, '陪诊', '周三上午去医院复查需要人陪着', '想找一位熟悉医院的邻居陪同去社区医院复查、取报告，大概需要一上午。', '幸福里小区 1 栋 2 单元 301', '本周三上午', '待接单', DATE_SUB(NOW(), INTERVAL 3 MINUTE), DATE_SUB(NOW(), INTERVAL 15 MINUTE)),
(4, 'NH202612190004', 6, 1, '王守义', '13800000001', '家属代发', '陈志强', '维修', '家里灯泡坏了够不着换', '客厅吸顶灯不亮了，老人自己换不了，需要帮忙检查或更换灯泡。', '幸福里小区 1 栋 2 单元 301', '今天下午', '待接单', DATE_SUB(NOW(), INTERVAL 22 MINUTE), DATE_SUB(NOW(), INTERVAL 35 MINUTE));

INSERT INTO neighbor_request (id, request_no, user_id, elderly_id, requester_name, contact_phone, proxy_type, proxy_by, category, title, content, address, preferred_time, status, expert_id, expert_name, expert_phone, dispatch_type, approved_at, accepted_at, created_at) VALUES
(5, 'NH202612190005', 8, 1, '王守义', '13800000001', '本人', NULL, '维修', '卧室门合页松动', '卧室门开关时合页松动有响声，希望帮忙加固一下。', '幸福里小区 1 栋 2 单元 301', '今天上午', '服务中', 1, '赵建国', '13100000001', '能人接单', DATE_SUB(NOW(), INTERVAL 2 HOUR), DATE_SUB(NOW(), INTERVAL 1 HOUR), DATE_SUB(NOW(), INTERVAL 3 HOUR));

INSERT INTO neighbor_request (id, request_no, user_id, elderly_id, requester_name, contact_phone, proxy_type, proxy_by, category, title, content, address, preferred_time, status, expert_id, expert_name, expert_phone, dispatch_type, approved_at, accepted_at, service_record, service_summary, completed_at, created_at) VALUES
(6, 'NH202612190006', 6, 1, '王守义', '13800000001', '家属代发', '陈志强', '理发', '父亲想理个发', '父亲行动不便，想请理发能人上门简单修剪一下头发。', '幸福里小区 1 栋 2 单元 301', '昨天下午', '待确认', 2, '刘桂芳', '13100000002', '能人接单', DATE_SUB(NOW(), INTERVAL 5 HOUR), DATE_SUB(NOW(), INTERVAL 4 HOUR), '已上门为老人理发，清理碎发并整理衣物，过程顺利。', '老人精神很好，沟通顺畅，已约好下个月再上门理发。', DATE_SUB(NOW(), INTERVAL 3 HOUR), DATE_SUB(NOW(), INTERVAL 6 HOUR));

INSERT INTO neighbor_request (id, request_no, user_id, elderly_id, requester_name, contact_phone, proxy_type, proxy_by, category, title, content, address, preferred_time, status, expert_id, expert_name, expert_phone, dispatch_type, approved_at, accepted_at, service_record, service_summary, completed_at, rating, evaluate, confirmed_at, created_at) VALUES
(7, 'NH202612180007', 8, 1, '王守义', '13800000001', '本人', NULL, '代买', '帮忙到社区药房代买感冒药', '有点着凉流鼻涕，想请人帮忙到社区药房买一盒感冒药，费用当面付。', '幸福里小区 1 栋 2 单元 301', '前天上午', '已完成', 3, '李秀兰', '13100000003', '管理员兜底派单', DATE_SUB(NOW(), INTERVAL 50 HOUR), DATE_SUB(NOW(), INTERVAL 49 HOUR), '已到社区药房代买感冒药并送到老人家中，叮嘱用药剂量。', '老人已服药，嘱咐多喝热水，有不适及时联系家属。', DATE_SUB(NOW(), INTERVAL 48 HOUR), 5, '李阿姨很细心，药买得对，还叮嘱了用法。', DATE_SUB(NOW(), INTERVAL 47 HOUR), DATE_SUB(NOW(), INTERVAL 52 HOUR));

INSERT INTO neighbor_request (id, request_no, user_id, elderly_id, requester_name, contact_phone, proxy_type, proxy_by, category, title, content, address, preferred_time, status, reject_reason, created_at) VALUES
(8, 'NH202612180008', 6, 1, '王守义', '13800000001', '家属代发', '陈志强', '维修', '想找人帮忙把钢琴搬到六楼', '家里有一架立式钢琴，想请人帮忙从一楼搬到六楼。', '幸福里小区 1 栋 2 单元 301', '周末', '已驳回', '搬运钢琴超出社区能人服务范围，建议联系专业搬家公司。', DATE_SUB(NOW(), INTERVAL 1 DAY));

-- ---------- 邻里互助 · 随手拍公共报修（居民拍照上报 → 管理员受理派网格员 → 网格员处理回传照片 → 居民确认评价） ----------
INSERT INTO neighbor_request (id, request_no, user_id, elderly_id, requester_name, contact_phone, proxy_type, category, title, content, address, preferred_time, before_photo, status, created_at) VALUES
(9, 'PB202612190009', 6, 1, '陈志强', '13800000001', '本人', '公共报修', '小区南门路灯夜间不亮', '南门入口路灯连续几晚不亮，夜间老人散步看不清路，存在安全隐患。', '幸福里小区南门入口', '尽快处理', 'img/neighbor/repair-street-before.jpg', '待审核', DATE_SUB(NOW(), INTERVAL 25 MINUTE));

INSERT INTO neighbor_request (id, request_no, user_id, requester_name, contact_phone, proxy_type, category, title, content, address, preferred_time, before_photo, grid_id, grid_name, grid_phone, dispatch_type, status, approved_at, accepted_at, created_at) VALUES
(10, 'PB202612190010', 4, '张敏', '13000000003', '本人', '公共报修', '健身广场地砖松动翘起', '健身广场入口有两块地砖松动翘起，老人经过容易绊倒，请尽快处理。', '幸福里社区健身小广场', '尽快处理', 'img/neighbor/repair-pavement-before.jpg', 2, '王建国', '13000000001', '管理员派网格员', '服务中', DATE_SUB(NOW(), INTERVAL 2 HOUR), DATE_SUB(NOW(), INTERVAL 2 HOUR), DATE_SUB(NOW(), INTERVAL 3 HOUR));

-- ---------- 社区嵌入式养老服务中心：统一服务清单 / 预约服务闭环（含喘息服务） ----------
INSERT INTO nursing_home (id, name, tagline, intro, address, phone, star, area, beds_total, beds_free, ref_fee, photos, rooms, fee_note, status) VALUES
(1, '幸福里社区嵌入式养老服务中心',
 '日间照料 · 助浴 · 康复护理 · 助餐 · 陪伴读报 · 喘息服务',
 '由社区直接运营的家门口养老服务中心，把日间照料、助浴、康复护理、助餐、陪伴读报和短期喘息托养放在社区内，居民线上一键预约，中心确认后到点或上门服务，服务记录与评价全程纳入老人档案。',
 '幸福里小区东门内 50 米（社区党群服务中心旁）',
 '010-6789-1234', 4.9, 0, 0, 0, 0, '[]', '[]', NULL, '展示');

INSERT INTO nursing_service (home_id, category, name, content, duration, suitable, notice, icon, sort_no) VALUES
(1, '日间照料', '日间照料', '白天在中心集中照护：生活照料、午休看护、健康监测、文娱活动与康复训练，家属下班后接回。', '8:00-17:00（约 8 小时）', '白天家中无人照看、行动基本自理的老人；轻中度失能需照护者', '需提前预约；入住前如实告知慢性病与用药情况；自带常用药与换洗衣物；突发疾病中心联系家属并启动应急流程（不自动拨 120）。', '日', 1),
(1, '助浴', '助浴', '由持证护理员协助完成洗浴、擦身、更衣、皮肤清洁与安全检查，可到点或上门服务。', '约 60 分钟', '行动不便、独居、术后恢复期及失能半失能老人', '餐后 1 小时内、空腹、发热或皮肤破损时不宜助浴；全程防滑防跌倒；上门服务需家属确认居家安全。', '浴', 2),
(1, '康复护理', '康复护理', '康复师按评估制定训练与护理计划，提供肢体功能训练、基础护理与用药提醒，跟踪恢复情况。', '约 45 分钟', '脑卒中后遗症、术后康复、慢病导致活动能力下降的老人', '需携带病历或出院小结与康复评估；训练强度以老人耐受为准；出现胸闷气促立即停止并联系家属。', '康', 3),
(1, '助餐', '助餐', '提供适合老年人的低盐低脂营养餐，支持到点用餐或送餐上门，与社区食堂联动。', '约 30 分钟', '独居、空巢、行动不便及需要慢病饮食管理的老人', '需提前一天预约；有吞咽困难或糖尿病等特殊饮食请备注；送餐上门请保持联系电话畅通。', '餐', 4),
(1, '陪伴读报', '陪伴读报', '志愿者或中心人员上门或到点陪伴聊天、读报、协助使用智能手机，关注情绪与精神状态。', '约 60 分钟', '独居、空巢、情绪低落或较少外出的老人', '服务为生活陪伴，不替代心理咨询或医疗；上门需老人或家属确认；注意保护老人隐私。', '伴', 5),
(1, '喘息服务', '喘息服务', '为长期照护家属提供短期托养缓冲：在中心接受生活照料、助餐、健康监测与康复活动，可预约多天。', '半天（4 小时）/ 全天（8 小时）/ 可按天预约（单次≤30 天）', '长期照护压力大的家属；术后或短期内需要集中照护的老人', '需选择起止日期；入住前签订托养协议并说明病史；自带常用药与生活用品；不适合急性病发作或需住院治疗的老人。', '喘', 6);

-- 覆盖 待确认 / 已安排 / 已完成 / 已评价 状态，均挂在老人王守义档案下
INSERT INTO nursing_home_visit
(home_id, service_id, service_name, serve_mode, user_id, elderly_id, elderly_name, contact_name, contact_phone,
 visit_date, end_date, time_slot, visitors, note, status, created_at)
VALUES
(1, 1, '日间照料', '到点服务', 6, 1, '王守义', '陈志强', '13800000001',
 DATE_ADD(CURDATE(), INTERVAL 1 DAY), NULL, '上午 09:00-11:00', 1, '白天家中无人照看，希望预约日间照料', '待确认', DATE_SUB(NOW(), INTERVAL 2 HOUR));

INSERT INTO nursing_home_visit
(home_id, service_id, service_name, serve_mode, user_id, elderly_id, elderly_name, contact_name, contact_phone,
 visit_date, end_date, time_slot, visitors, note, status, review_note, reviewed_by, confirmed_at, created_at)
VALUES
(1, 2, '助浴', '上门服务', 6, 1, '王守义', '陈志强', '13800000001',
 DATE_ADD(CURDATE(), INTERVAL 1 DAY), NULL, '下午 14:30-16:30', 1, '老人行动不便，申请上门助浴', '已安排',
 '已确认上门助浴，护理员将按时到达', '社区管理员', DATE_SUB(NOW(), INTERVAL 1 HOUR), DATE_SUB(NOW(), INTERVAL 4 HOUR));

INSERT INTO nursing_home_visit
(home_id, service_id, service_name, serve_mode, user_id, elderly_id, elderly_name, contact_name, contact_phone,
 visit_date, end_date, time_slot, visitors, note, status, review_note, reviewed_by, confirmed_at, visited_at,
 service_record, service_summary, completed_by, completed_at, created_at)
VALUES
(1, 3, '康复护理', '到点服务', 6, 1, '王守义', '陈志强', '13800000001',
 DATE_SUB(CURDATE(), INTERVAL 1 DAY), NULL, '上午 09:00-11:00', 1, '术后恢复期，需要康复训练', '已完成',
 '已确认到点康复护理', '社区管理员', DATE_SUB(NOW(), INTERVAL 2 DAY), DATE_SUB(NOW(), INTERVAL 1 DAY),
 '中心已签到，老人状态良好，开始康复训练', '已完成 45 分钟肢体功能训练，老人配合良好，无不适', '社区管理员', DATE_SUB(NOW(), INTERVAL 1 DAY), DATE_SUB(NOW(), INTERVAL 3 DAY));

INSERT INTO nursing_home_visit
(home_id, service_id, service_name, serve_mode, user_id, elderly_id, elderly_name, contact_name, contact_phone,
 visit_date, end_date, time_slot, visitors, note, status, review_note, reviewed_by, confirmed_at, visited_at,
 service_record, service_summary, completed_by, completed_at, rating, evaluate, evaluated_at, created_at)
VALUES
(1, 6, '喘息服务', '到点服务', 6, 1, '王守义', '陈志强', '13800000001',
 DATE_SUB(CURDATE(), INTERVAL 12 DAY), DATE_SUB(CURDATE(), INTERVAL 8 DAY), '全天 08:30-17:00', 1,
 '子女出差 4 天，申请短期托养，需要协助洗浴、用餐和日常起居', '已评价',
 '已审核通过，安排到社区养老服务中心托养', '社区管理员', DATE_SUB(NOW(), INTERVAL 13 DAY), DATE_SUB(NOW(), INTERVAL 12 DAY),
 '托养签到：按约定时间到中心', '托养结束，老人已由家属接回', '社区管理员', DATE_SUB(NOW(), INTERVAL 8 DAY),
 5, '中心护理员很细心，每天反馈老人饮食和睡眠情况，让我们出差也放心', DATE_SUB(NOW(), INTERVAL 7 DAY), DATE_SUB(NOW(), INTERVAL 14 DAY));

-- ---------- 政策速查种子（包头市养老政策：高龄津贴/经济困难养老服务补贴/失能护理补贴/适老化改造/老年助餐） ----------
DELETE FROM elderly_policy;
INSERT INTO elderly_policy (id, title, category, icon, age_min, age_max, suitable_statuses, summary, benefit, materials, channel, notice, sort_no, status) VALUES
(1, '包头市高龄津贴', '高龄福利', '龄', 80, 120, '不限',
 '具有包头市户籍、年满80周岁的老年人可按月领取高龄津贴，80—99周岁每人每月100元，100周岁及以上每人每月600元。',
 '80—99周岁每人每月100元；100周岁及以上每人每月600元，按月发放至财政补贴资金“一卡通”或社保卡。',
 '老人身份证、户口簿、社会保障卡；委托亲属或社区代办的，需代办人有效身份证件。',
 '向户籍所在地嘎查村（社区）居委会提交申请，经街道（苏木乡镇）和旗县区民政部门逐级审核；也可通过内蒙古高龄津贴自助采集系统（掌上12349）、“民政通”小程序申请，或由社区工作人员上门采集。',
 '高龄津贴以自愿申请为原则，审核通过后自申请当月发放；具体以包头市民政局及旗县区最新通知为准。', 1, '启用'),
(2, '经认定生活不能自理经济困难老年人护理补贴', '失能照护', '护', 60, 120, '半失能,失能',
 '包头市最低生活保障对象中年满60周岁及以上，经评估认定为失能或半失能的老年人，可申请护理补贴。',
 '失能老年人每人每月100元，半失能老年人每人每月50元。',
 '老人身份证、户口簿、低保证或低保金领取证明、社会保障卡、失能评估结论；代办人身份证及关系证明。',
 '向户籍所在地社区（嘎查村）居委会提出申请，街道（苏木乡镇）审核并按规定组织能力评估、公示，报旗县区民政部门审批发放。',
 '需先经医保部门长期护理失能等级评估或民政部门老年人能力评估认定；已享受残疾人“两项补贴”等同类补贴的，按就高不就低原则不重复享受。', 2, '启用'),
(3, '包头市经济困难老年人养老服务补贴', '养老服务', '养', 70, 79, '不限',
 '具有包头市户籍且正在享受城乡最低生活保障的70—79周岁经济困难老年人，可享受养老服务补贴。',
 '每人每月50元，与低保金同步、同卡发放。',
 '无需本人另行提交材料，由旗县区民政部门从低保金发放清册中调取符合条件人员信息。',
 '无需本人申领，随低保金同步发放至本人账户；如有疑问可向户籍所在地社区（嘎查村）或旗县区民政局咨询。',
 '年龄超出70—79周岁范围后，按高龄津贴、护理补贴等相应政策衔接；具体以包头市民政部门最新规定为准。', 3, '启用'),
(4, '居家适老化改造“焕新”补贴', '适老化改造', '改', 60, 120, '不限',
 '在包头市常住且购买居家适老化改造产品的60周岁及以上老年人，可按规定享受“焕新”补贴。',
 '对符合条件的适老化改造产品按实际成交价格的30%给予补贴；每位消费者每件（套）补贴不超过2000元，每人累计最高不超过18000元。',
 '老人身份证、购买发票或订单凭证、支付凭证、收货地址等，按要求在活动平台提交。',
 '通过包头市居家适老化改造“焕新”活动指定平台或参与商家购买并申领，具体入口和参与门店以当年活动公告为准。',
 '该补贴为阶段性促消费活动，补贴品类、比例、上限和截止时间以包头市民政局、商务局当年公告为准；本平台不代办、不收费。', 4, '启用'),
(5, '特殊困难老年人家庭居家适老化改造', '适老化改造', '改', 60, 120, '半失能,失能',
 '包头市面向特殊困难老年人家庭开展居家适老化改造，优先保障特困、低保、低保边缘、计划生育特殊家庭以及高龄、失能、独居空巢老年人。',
 '按户给予改造补助，部分旗县区按每户3000—4000元标准补助，资金专项用于改造施工、设备购置和安装调试等。',
 '老人身份证、户口簿、房屋权属或居住证明、低保证或特困证明等困难证明、适老化改造申请表；代办人身份证。',
 '向户籍所在地社区（嘎查村）提出申请，街道（苏木乡镇）审核，旗县区民政部门组织入户评估并纳入年度改造计划。',
 '各旗县区改造对象、补助标准和项目目录不完全相同（如稀土高新区面向80周岁及以上户籍老人），以当地民政部门年度方案为准。', 5, '启用'),
(6, '包头市老年助餐优惠', '助餐服务', '餐', 60, 120, '不限',
 '包头市依托社区老年餐厅和“颐养包头”平台为60周岁及以上老年人提供助餐服务，部分餐厅推出专属惠民套餐。',
 '符合条件的老年人可在“颐养包头”等平台领取助餐优惠券，部分社区餐厅营养套餐原价12元、个人自付2元；具体优惠以平台和餐厅公示为准。',
 '老人身份证；使用线上优惠券需完成实名认证，可由餐厅或社区工作人员协助操作。',
 '前往社区老年餐厅现场咨询登记，或通过“颐养包头”小程序实名认证后领券就餐；助餐点名单以民政部门公布为准。',
 '助餐优惠标准和适用餐厅会动态调整；面向助餐点的设施设备和示范点奖补不直接发放给个人，具体以包头市民政局及餐厅公示为准。', 6, '启用');

-- ------------------------------------------------------------
-- 志愿服务与证书
-- ------------------------------------------------------------
INSERT INTO volunteer (user_id, name, phone, skill, total_hours, status) VALUES
(4, '张敏',   '13000000003', '陪伴读报,理发',     6.0, '在册'),
(5, '刘志强', '13000000004', '助洁,陪诊',        3.5, '在册'),
(9, '王芳',   '13000000013', '活动组织,反诈宣传', 0,   '在册');

INSERT INTO volunteer_record (volunteer_id, title, service_date, hours, content, status, verifier, verify_note, verified_at) VALUES
(1, '上门陪伴读报',   CURDATE() - INTERVAL 6 DAY, 2.0, '为独居老人读报并协助使用智能手机', '已认证', '社区管理员', '服务属实', NOW() - INTERVAL 5 DAY),
(1, '社区义务理发',   CURDATE() - INTERVAL 2 DAY, 4.0, '为行动不便老人上门理发',         '已认证', '社区管理员', '已完成',   NOW() - INTERVAL 1 DAY),
(2, '陪同就医',       CURDATE() - INTERVAL 3 DAY, 3.5, '陪同老人到社区卫生服务中心复诊',   '已认证', '社区管理员', '已完成',   NOW() - INTERVAL 2 DAY),
(3, '反诈宣传志愿服务', CURDATE(),                2.0, '在社区广场开展反诈宣传',           '待认证', NULL,        NULL,       NULL);

-- ------------------------------------------------------------
-- 社区养老 · 便民信息（停水停电公告 / 便民电话）与公共空间 360° 全景
-- ------------------------------------------------------------
INSERT INTO notice (id, title, type, level, content, effective_start, effective_end, area, pinned, status, publisher_id) VALUES
(5, '3 号楼 2 单元临时停水通知', '停水停电', '紧急',
 '因单元供水管道抢修，3 号楼 2 单元需临时停水约 6 小时，请居民提前储备生活用水，关好水龙头。抢修完成后将及时恢复供水，给您带来不便敬请谅解。',
 DATE_SUB(NOW(), INTERVAL 30 MINUTE), DATE_ADD(NOW(), INTERVAL 6 HOUR), '3 号楼 2 单元', 1, '已发布', 1);

INSERT INTO convenience_contact (id, name, category, phone, org, service_area, remark, sort_no, status) VALUES
(1, '幸福里社区居委会',   '社区服务', '010-6789-1001', '幸福里社区居委会',     '工作日 08:30-17:30', '政策咨询、证明开具、矛盾调解', 1, '启用'),
(2, '社区网格员值班室',   '社区服务', '010-6789-1002', '幸福里社区网格站',     '每日 08:00-20:00',   '楼道堆物、公共设施损坏、独居老人求助', 2, '启用'),
(3, '社区卫生服务站',     '医疗健康', '010-6789-1003', '幸福里社区卫生服务站', '每日 08:00-17:00',   '家庭医生签约、慢病随访、测血压血糖', 3, '启用'),
(4, '物业维修报修',       '维修开锁', '010-6789-1004', '幸福里小区物业服务中心', '24 小时值班',     '水电维修、电梯故障、楼道照明', 4, '启用'),
(5, '养老服务中心前台',   '社区服务', '010-6789-1234', '幸福里社区嵌入式养老服务中心', '每日 08:30-17:30', '日间照料、助浴、助餐、喘息服务预约', 5, '启用'),
(6, '燃气抢修热线',       '生活服务', '010-6789-1006', '市燃气集团',           '24 小时',            '燃气泄漏、管道故障请到室外拨打', 6, '启用');

INSERT INTO public_space (id, name, building, unit, floor, space_type, panorama_url, init_yaw, init_pitch, remark, sort_no, status) VALUES
(1, '社区养老服务中心公共活动大厅', '幸福里社区', '', '1层', '大厅', '/uploads/demo-pano-hall.jpg', 0, 0, '社区养老服务站公共活动大厅实景，设有便民服务台、休息座椅区、公共信息屏与无障碍通道。', 1, '启用'),
(2, '3号楼2单元2层公共连廊', '3号楼', '2单元', '2层', '连廊', '/uploads/demo-pano-walkway.jpg', 0, 0, '老旧小区楼栋公共连廊实景，重点查看护栏、墙皮脱落、照明与通道畅通情况。', 2, '启用');

INSERT INTO space_hotspot (id, space_id, target_space_id, hotspot_type, title, description, yaw, pitch, severity, status) VALUES
(1, 1, 2,    '导览', '前往3号楼2层公共连廊', '从右侧楼梯上到 2 层，查看 3 号楼 2 层公共连廊实景，重点检查护栏与墙皮情况。', 132.00, -6.00, '一般', '启用'),
(2, 1, NULL, '隐患', '楼梯踏步缺少防滑警示', '大厅右侧通往二层的楼梯踏步边缘有磨损，未贴防滑条与警示线，老人上下楼容易踏空，建议加装防滑条或上报网格员处理。', 118.00, -16.00, '较重', '启用'),
(3, 1, NULL, '设施', '公共信息屏与公告栏', '大厅中央墙面安装公共信息屏，滚动播放社区通知、活动安排与便民电话；墙面同时公示开放时间与值班电话。', 38.00, 0.00, '一般', '启用'),
(4, 1, NULL, '设施', '便民服务台', '大厅后方设便民服务台，可咨询养老政策、活动报名与志愿服务；行动不便的老人可请工作人员协助。', -62.00, -8.00, '一般', '启用'),
(5, 1, NULL, '提示', '安全出口与应急照明', '大厅出入口设有绿色安全出口指示灯与应急照明，如遇突发情况请沿指示方向有序撤离。', -35.00, 6.00, '一般', '启用'),
(6, 2, 1,    '导览', '前往社区养老服务中心大厅', '沿连廊右转下到 1 层，进入社区养老服务中心公共活动大厅，可参加日间照料与便民活动。', 32.00, -2.00, '一般', '启用'),
(7, 2, NULL, '隐患', '顶棚与外墙墙皮脱落', '连廊顶棚和外墙多处墙皮起皮、脱落并露出基层，雨天可能渗水掉渣，建议上报社区安排维修。', 8.00, 28.00, '较重', '启用'),
(8, 2, NULL, '设施', '连廊护栏与扶手', '连廊外侧为金属护栏，日常通行请靠内侧行走；护栏、扶手如出现松动或锈蚀，请及时上报网格员。', -18.00, -16.00, '一般', '启用'),
(9, 2, NULL, '提示', '开敞连廊采光与通道畅通', '连廊外侧开敞，采光通风良好；请勿在走廊堆放杂物或在栏杆上晾晒重物，保持疏散通道畅通。', 2.00, 0.00, '一般', '启用');

