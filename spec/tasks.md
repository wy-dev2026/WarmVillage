# 实施任务清单（tasks.md）

> 对应 `spec/spec.md`。按顺序执行；每项完成即用 TodoWrite 标记。禁止越界实现。

## [x] T1 后端家属只读权限扩展
- 改 `src/main/java/com/community/servlet/ResponseEventServlet.java`：`doGet` 支持 `FAMILY/ELDER`（按手机号关联老人过滤）；`chainId` 分支做归属校验；新增 `linkedElderlyIds`。
- 改 `src/main/java/com/community/servlet/EmergencyTicketServlet.java`：`doGet` 同样支持家属只读；`doPost` 仍限 `ADMIN/GRID`。
- 改 `src/main/java/com/community/servlet/ConfirmServlet.java`：回执前校验事件归属（非 `ADMIN/GRID` 必须手机号匹配）。
- 验证：`mvn -B compile "-DskipTests"` 通过。
- 完成标准：三文件改动最小、原 `ADMIN/GRID` 行为不变。

## [x] T2 radmin 基础配置
- 改 `radmin/src/api.js`：`baseURL` 生产 `/red/api`、开发 `/api`；新增 `download`（PUT + `responseType:'blob'`）。
- 改 `radmin/vue.config.js`：`publicPath:'/red/radmin/'`、`outputDir:'../src/main/webapp/radmin'`，保留 8081 代理。
- 完成标准：`npm run build` 产物落在 `src/main/webapp/radmin`。

## [x] T3 radmin：Orders.vue
- `GET /admin/orders?keyword=`；状态统计卡 + 表格（订单号/老人/电话/服务/服务商/金额/状态/支付/预约时间）+ 前端筛选。
- 完成标准：与 `OrderAdminServlet` 返回 `{list,counts}` 对齐，无未定义字段。

## [x] T4 radmin：Activities.vue + Volunteers.vue
- Activities：`GET/POST/PUT/DELETE /admin/activities`；报名名单 `GET /admin/signups?activityId=`；签到 `POST /admin/signups {signupId}`；`ADMIN` 才显示增删改。
- Volunteers：`GET /admin/volunteers` 与 `?type=records`；`POST /admin/volunteers {recordId,status}` 认证/驳回；双 Tab。
- 完成标准：时间字段传 `yyyy-MM-dd HH:mm:ss`；表格字段与接口一致。

## [x] T5 radmin：Certificates.vue + Ledgers.vue
- Certificates：`GET /certificates?volunteerId=`、`POST /certificates {volunteerId,title}`；志愿者下拉来自 `/admin/volunteers`；`window.open('/red'+filePath)`。
- Ledgers：日/周台账查询、`POST /admin/ledgers {type,date}` 生成、`api.download('/admin/ledgers',{export})` 导出 CSV。
- 完成标准：CSV 能下载且含中文表头。

## [x] T6 radmin：Notices.vue + Logs.vue + Users.vue + SmartQa.vue
- Notices：`GET/POST/PUT/DELETE /admin/notices`，类型含 `社区通知/政策宣传/反诈科普`。
- Logs：4 Tab `audit/sms/tts/ai`，字段严格按 `LogDao` 映射。
- Users：`GET/POST/PUT /admin/users`，角色六种，`status` 0/1，编辑不含账号。
- SmartQa：`GET/POST /smartqa` 聊天式界面 + `hitType` 标签。
- 完成标准：`radmin/src/views` 下 9 个缺失视图全部存在，`router/index.js` 不再有缺失导入。

## [x] T7 ruser 脚手架
- 新建 `ruser/package.json`、`vue.config.js`、`public/index.html`、`src/{main.js,App.vue,api.js,store.js,styles.css}`、`src/components/TtsButton.vue`、`src/router/index.js`。
- 完成标准：`npm install` 后 `npm run serve` 可启动；`publicPath:'/red/ruser/'`、`outputDir:'../src/main/webapp/ruser'`。

## [x] T8 ruser：Login/Register/Layout/Home
- Login `POST /auth/login`；Register `POST /auth/register`；Layout 大按钮导航 + 退出；Home 聚合 `/notices`、`/activities?status=报名中`、`/user/profile`。
- 完成标准：登录态 `sessionStorage` 保持；未登录跳 `/login`；字号 ≥20px。

## [x] T9 ruser：Reminders/Guardian
- Reminders：`GET/POST /user/reminders`，未确认吃药软提示，任务一键朗读。
- Guardian：家属/老人只读事件与急救工单，`待回执` 可 `POST /guardian/response/confirm`；展示“系统不自动拨打 120”。
- 完成标准：家属账号 `fam01` 能看到关联老人链路；回执成功提示级联关闭。

## [x] T10 ruser：Orders/Activities/Volunteer
- Orders：服务商列表、下单、支付、取消、评价。
- Activities：浏览、报名、取消，显示名额与已报名状态。
- Volunteer：注册、提交服务记录、查看认证与证书、打印证书。
- 完成标准：三条业务链路在接口层均返回 `code:0`。

## [x] T11 ruser：Policies/SmartQa/Profile
- Policies：`GET /policies` 渲染政策、反诈、办事指南与声明，全文朗读。
- SmartQa：热门问题 + 提问 + 语音播报回答。
- Profile：查看/改资料/改密码/退出。
- 完成标准：页面无 404，`TtsButton` 可发声（浏览器支持时）。

## [x] T12 前端构建与 war 打包
- `radmin`、`ruser` 分别 `npm run build`；确认 `src/main/webapp/{radmin,ruser}/index.html` 存在。
- `mvn -B clean package "-DskipTests"`；确认 `target/red.war` 内包含两个前端目录。
- 完成标准：构建命令退出码 0。

## [x] T13 Tomcat 部署
- `shutdown.bat` → 备份旧 `webapps/red` → 复制 `red.war` → `startup.bat`。
- 完成标准：`/red/`、`/red/radmin/`、`/red/ruser/`、`/red/policy.jsp` 均 200；`/red/api/notices` 返回 `code:0`。
- 备注：`web.xml` 的 `welcome-file-list` 增加 `index.html`（置于 `index.jsp` 前），否则目录访问不会命中 SPA 入口。

## [x] T14 端到端验证
- 按 `spec.md` 第 9 节逐条执行：登录、路径 A、路径 B（含家属只读）、订单、活动、志愿、证书、台账导出。
- 浏览器实测 radmin 与 ruser 关键页面。
- 2026-11-27 复验：修复静态资源 UTF-8 乱码与 JDK 24/Lombok 构建兼容性；MySQL 启动后补导入种子数据，六角色登录、17 项核心接口及两端首页均通过。
- 完成标准：A1–A8 全部满足；记录失败项并修复后复验。

## [x] T15 SQL 交付与收尾
- 复制 `D:\软件工程项目\sql\{schema.sql,data.sql}` 到 `WarmVillage\sql\`（已同步 `fam01` 关联手机号）。
- 清理 `target/` 中间物（保留 `red.war` 可选）；确认未修改 attachments 只读目录。
- 完成标准：`sql/` 两脚本可被 Navicat 直接导入；最终对话给出部署与账号说明。

## T16 [x] 三类居民首页与整体视觉优化（2026-11-27 追加）
- 完成老人 4 项大卡片与朗读、已绑定家属老人状态卡、普通青年 5 项公共功能分流。
- 补充家属外呼记录只读权限与老人/家属一键求助接口；普通青年越权访问返回 403。
- 美化居民端、登录注册页、管理端工作台和驾驶舱；构建打包并重新部署。
- 复验：`13800000001/elder123`、`fam01/family123`、`vol01/vol123` 三类首页及 `admin/admin123` 管理端均通过。

## [x] T17 社区直办工单（2026-12-09 追加）
- 新增 `life_request` 主表与 `life_detail_meal/repair/hazard`、`life_care_call`、`life_log`、`life_ai` 共 7 张表（`sql/schema.sql` 第 9 节）。
- 后端新增 `dao/LifeDao` 与 `servlet/LifeServiceServlet`（`/api/life/ai|options|requests|request|detail|move|dashboard`）：一句话规则识别、直接提交需求、我的工单、接单/闭环流转、治理问题清单统计。
- 居民端「生活服务」页新增「说一句话就能办事（AI）」「直接提交需求」「我的工单」，保留原服务商预约下单与我的订单。
- 管理端新增「工单列表」（类型筛选 + 只看未闭环）与「社区治理 · 问题清单」（4 统计卡 + 超时 Top10 + 重点关爱 + 未闭环构成 + 复制点位），并接入路由与侧边菜单。
- 完成标准：后端编译通过；两端生产构建通过；重启 Tomcat 后 7 个接口均返回 `code:0`，三个页面渲染正常。

## [x] T18 智能客服 RAG 知识库（2026-12-09 追加）
- 新增 `kb_document` 知识库表（`sql/schema.sql` 第 10 节）：人工沉淀「办事指南 / 服务流程」8 篇，启动时自动同步公告（政策法规/反诈科普）、活动介绍、服务商信息，当前 21 篇。
- 新增 `dao/KbDao`、`engine/RagService`、`servlet/RagServlet`：中文二元分词 + BM25 检索 Top 片段；配置 `llm.apiKey` 时调用 OpenAI 兼容大模型基于片段生成，未配置时抽取式生成兜底，回答只依据知识库并附引用来源。
- 接口：`GET /api/rag/hot`、`GET /api/rag/kb`、`POST /api/rag/ask {question,voice}`；问答写入 `ai_question_log`。
- 居民端「智能客服」页重做为 RAG 问答：语音提问（Web Speech API ASR）→ 检索生成 → TTS 播报，展示命中类型、耗时与引用来源；首页卡片与三种角色侧栏加入入口。
