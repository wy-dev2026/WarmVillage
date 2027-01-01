-- ============================================================
-- AI 平安守护 · 演示数据一键重置脚本
-- 用途：答辩/演示前清理测试累积的守护运行数据，恢复为一套固定的精简演示集。
-- 范围：仅重置 call_record、response_event、emergency_ticket、fall_event 四张表；
--       不修改 elderly、family_contact、notice、sms_log、tts_log、audit_log 等其它表。
-- 用法：在 Navicat / IDEA Database 中打开本文件整体执行，
--       或命令行：mysql -uroot -p community < sql/guardian_demo_reset.sql
-- 特性：可重复执行；所有时间均相对当前时间生成，保证演示数据“新鲜”。
-- 说明：fall_event #29 引用抓拍图 /uploads/fall/b7dee3dcff1a4b43ad9ef2087f1d4c00.jpg，
--       本脚本不改动文件，请确认运行目录 uploads/fall/ 下保留该图片。
-- 演示集：
--   #22 跌倒检测（紧急，真摔倒）→ 响应事件 #51 → 急救工单 #38（超时升级，现场代决策：已送医）
--   #90 一键求助（紧急）        → 响应事件 #86 → 急救工单 #61（管理端决策：无需送医）
--   #39 语音外呼（关注：头晕）  → 响应事件 #63（管理员确认安全）
--   #89 语音外呼（正常：没事）
--   #20 跌倒事件（已报警，关联工单 #38）
--   #29 跌倒事件（正常躺卧，已排除，不与告警链路关联）
-- ============================================================
SET NAMES utf8mb4;

START TRANSACTION;

DELETE FROM fall_event;
DELETE FROM emergency_ticket;
DELETE FROM response_event;
DELETE FROM call_record;

SET @now := NOW();
SET @t_fall := DATE_SUB(@now, INTERVAL 6 DAY);
SET @t_focus := DATE_SUB(@now, INTERVAL 4 DAY);
SET @t_excluded := DATE_SUB(@now, INTERVAL 3 DAY);
SET @t_normal := DATE_SUB(@now, INTERVAL 2 DAY);
SET @t_help := DATE_SUB(@now, INTERVAL 1 DAY);
SET @t_fall_ev := DATE_ADD(@t_fall, INTERVAL 1 SECOND);
SET @t_fall_closed := DATE_ADD(@t_fall_ev, INTERVAL 12 MINUTE);
SET @t_help_closed := DATE_ADD(@t_help, INTERVAL 62 SECOND);

-- ---------- 1. 外呼记录 ----------
INSERT INTO call_record (id, elderly_id, call_no, start_time, end_time, attempt, answer_type, asr_text, dtmf_key, judged_status, response_level, recording_url, created_at) VALUES
(22, 1, 'DEMO1797341376290', @t_fall, @t_fall, 1, '跌倒检测', 'AI 跌倒检测：加速度异常 + 视觉确认躺卧', NULL, '紧急', 4, NULL, @t_fall),
(39, 12, 'CALL1797662365146011', @t_focus, @t_focus, 1, '语音', '我有点头晕难受', NULL, '关注', 1, NULL, @t_focus),
(89, 1, 'SAFE-1797758746784', @t_normal, @t_normal, 1, '语音', '我没有问题，我没事儿。', NULL, '正常', 0, NULL, @t_normal),
(90, 1, 'HELP-1797844615380', @t_help, @t_help, 1, '一键求助', '居民端一键求助，请社区管理员立即核实处理', '2', '紧急', 4, NULL, @t_help);

-- ---------- 2. 急救工单 ----------
INSERT INTO emergency_ticket (id, elderly_id, call_record_id, trigger_desc, notify_family_time, notify_grid_time, family_decision, status, closed_at, created_at, deadline, escalate_level, escalate_note, family_verify, family_verify_time, grid_verify, grid_verify_time, decision, decision_by, decision_time, decision_method, revoked, revoke_reason, revoke_by, revoke_time, revoke_request_by, revoke_request_reason, revoke_request_time) VALUES
(38, 1, 22, 'AI 跌倒检测：真摔倒（代决策流程演示）', @t_fall_ev, @t_fall_ev, '未决策', '已闭环', @t_fall_closed, @t_fall_ev, DATE_ADD(@t_fall_ev, INTERVAL 10 MINUTE), 1, '核实超时：家属与网格员均未在 10 分钟内回填核实结果', NULL, NULL, '网格员到场核实：老人倒地不能起身，家属电话多次无人接听', DATE_ADD(@t_fall_ev, INTERVAL 11 MINUTE), '已送医', '管理员·系统管理员（代决策）', @t_fall_closed, '现场代决策', 0, NULL, NULL, NULL, NULL, NULL, NULL),
(61, 1, 90, '居民端一键求助，请社区管理员立即核实处理', NULL, @t_help, '未决策', '已闭环', @t_help_closed, @t_help, DATE_ADD(@t_help, INTERVAL 10 MINUTE), 0, NULL, NULL, NULL, '无事', DATE_ADD(@t_help, INTERVAL 60 SECOND), '无需送医', '管理员·系统管理员（管理端决策）', @t_help_closed, '管理端决策', 0, NULL, NULL, NULL, NULL, NULL, NULL);

-- ---------- 3. 响应事件 ----------
INSERT INTO response_event (id, chain_id, parent_event_id, call_record_id, elderly_id, level, path, trigger_condition, target_type, target_id, status, notify_time, deadline, handler_id, handle_result, closed_at, version, created_at) VALUES
(51, 'C17973413770594050c6', NULL, 22, 1, 4, 'B', '紧急：AI 跌倒检测：真摔倒（代决策流程演示）', '急救工单', 38, '已关闭', @t_fall_ev, NULL, NULL, '随工单闭环：已送医', @t_fall_closed, 1, @t_fall_ev),
(63, 'C1797662365808c08ecd', NULL, 39, 12, 1, 'A', '关注：语音命中一般不适词', '管理员', 1, '已关闭', @t_focus, DATE_ADD(@t_focus, INTERVAL 30 MINUTE), 1, '管理员确认安全', DATE_ADD(@t_focus, INTERVAL 1 SECOND), 1, @t_focus),
(86, 'C17978446154093307aa', NULL, 90, 1, 4, 'B', '紧急：居民端一键求助，请社区管理员立即核实处理', '急救工单', 61, '已关闭', @t_help, NULL, NULL, '随工单闭环：无需送医', @t_help_closed, 1, @t_help);

-- ---------- 4. 跌倒检测事件 ----------
INSERT INTO fall_event (id, elderly_id, motion_fall, vision_posture, vision_mock, torso_angle, hip_ratio, verify_result, status, photo_url, ticket_id, event_id, handled, handle_result, created_at) VALUES
(20, 1, 1, '躺卧', 0, 83.60, 0.270, '真摔倒', '已报警', NULL, 38, 51, 1, '系统：随工单闭环：已送医', DATE_ADD(@t_fall, INTERVAL 2 SECOND)),
(29, 1, 0, '躺卧', 1, 85.80, 0.640, '正常躺卧', '已排除', '/uploads/fall/b7dee3dcff1a4b43ad9ef2087f1d4c00.jpg', NULL, NULL, 0, NULL, @t_excluded);

COMMIT;
