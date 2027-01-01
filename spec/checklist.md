# 验收检查清单（checklist.md）

> 对应 `spec/spec.md` 第 1 节验收标准。全部通过。

## [x] A1 后端打包
- `mvn -B clean package "-DskipTests"` 成功，`target/red.war` 生成（约 12.9 MB），内含 `radmin/index.html`、`ruser/index.html`、`WEB-INF/web.xml`、`ProviderPublicServlet`。

## [x] A2 管理端路由
- `http://127.0.0.1:8080/red/radmin/` 返回 200；浏览器登录 `admin/admin123` 后跳转 `#/dashboard`，左侧菜单 14 项、KPI 与图表正常；9 个补齐视图均被 webpack 成功编译。

## [x] A3 用户端
- `http://127.0.0.1:8080/red/ruser/` 返回 200；浏览器登录 `13800000001/elder123` 后跳转 `#/home`，大字号卡片（吃药提醒/平安守护/生活服务/社区活动）与社区公告正常渲染；接口 `notices/activities/reminders` 均成功。

## [x] A4 路径 A
- 触发外呼 → 老人 1 回写“未接” → 自动生成二级无回应事件（id=12，通知陈志强，30 分钟超时）→ 家属只读可见 → 家属回执 → 同链路级联关闭。另对既有链路执行手动升级成功。

## [x] A5 路径 B
- 按键 2 回写 → `emergency_ticket` 生成（老人 12，未闭环）；用户端只读展示“系统不自动拨打 120”；家属越权访问他人链路返回 403。

## [x] A6 业务闭环
- 家属下单（跑腿代取）→ 直付服务商（流水号 PAY…）→ 状态流转“已接单” → 评价成功；活动报名成功；志愿记录提交 → 管理员认证 → 证书生成并可查询；日台账生成成功。

## [x] A7 入口页面
- `/red/`、`/red/policy.jsp`、`/red/radmin/`、`/red/ruser/` 均 200；`/red/api/notices` 返回 `code:0`。

## [x] A8 数据库脚本
- `sql/schema.sql`（DROP+CREATE community，22 表）与 `sql/data.sql`（种子数据）已复制到项目；`fam01` 手机号调整为 `13800000001`，与老人 1（王守义）关联，便于家属演示。

## [x] 其他
- 台账 CSV 导出：`PUT /red/api/admin/ledgers?export=daily` 返回 200，`text/csv;charset=UTF-8`，含中文表头。
- 管理端只读接口覆盖：orders/activities/signups/volunteers/ledgers/notices/users/logs/smartqa 均 `code:0`。

## [x] 2026-11-27 缺陷修复复验
- 中文乱码：`EncodingFilter` 不再对静态资源设置响应字符集，`web.xml` 为 HTML/JS/CSS 显式声明 UTF-8；静态响应字节与 war 内容一致，管理端和居民端浏览器实测中文正常。
- IDE 构建：Lombok 升级至 1.18.38，解决 JDK 24 下 `ExceptionInInitializerError` / `TypeTag :: UNKNOWN`。
- 数据库：MySQL 启动后发现 `community` 的 22 张表为空，已导入 `data.sql`（用户 9 条、老人 12 条）；六种角色登录及 17 项核心接口均通过，管理端驾驶舱和居民端首页无错误弹窗。

## [x] A9 三类居民首页与视觉优化（2026-11-27）
- 老人：长辈关怀模式，正文不低于 22px；首页仅保留吃药提醒、平安守护、生活服务、一键求助 4 个整块可点大卡片，点击时调用浏览器中文朗读；吃药提醒卡片跳转已实测。
- 已绑定家属：首屏老人状态卡展示今日接通人数、未关闭异常数、待回执数及每位老人状态，下方提供 5 类公共功能。
- 普通青年（含未绑定老人的家属账号）：仅显示志愿机会、生活服务、社区活动、政策科普、反诈防骗，不显示老人专属功能。
- 一键求助：老人只能为本人手机号关联档案发起，实测成功生成急救工单并转播家属与网格员；普通青年访问外呼记录返回 403。
- 视觉：居民端统一温暖绿色/青年紫色首页、卡片与响应式导航；管理端更新深色工作台、统计卡片、图表和登录页。三种居民账号及管理端均通过浏览器复验。

## [x] A10 社区直办工单（2026-12-09）
- 后端 `mvn compile` 通过；`radmin`、`ruser` `npm run build` 通过。
- 接口已复验：`/api/life/options`、`/api/life/ai?text=`、`/api/life/requests`、`POST /api/life/request`、`/api/life/detail`、`PUT /api/life/move`（接单/闭环）、`/api/life/dashboard` 均 `code:0`（自测工单已清理）。
- 待复验：居民端「生活服务」三块新功能区；管理端「工单列表」「社区治理」两页渲染。

## [ ] A11 智能客服 RAG 知识库（2026-12-09）
- 新增 `kb_document` 表；人工文档 8 篇 + 自动同步公告/活动/服务商，共 21 篇。
- 独立检索测试通过：6 个问题均命中正确文档，答案为检索片段生成，引用 1-4 条。
- 后端 `mvn compile`、`ruser npm run build` 通过。
- 待复验（重启 Tomcat 后）：`GET /api/rag/hot`、`GET /api/rag/kb`、`POST /api/rag/ask` 均 `code:0`；「智能客服」页语音/文字提问、引用来源、TTS 播报正常。
