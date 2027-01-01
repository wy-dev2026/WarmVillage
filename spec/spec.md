# 老旧小区社区智慧服务平台 — 实施 Spec（待批准）

> 目标目录：`d:\软件工程项目\WarmVillage`
> 技术栈固定：Java 8 + 原生 Servlet/JSP + JDBC/MySQL 8（库 `community`，Navicat 管理）+ Tomcat 9（war `red`）；前端 Vue3 双 SPA（`radmin` 管理端 ECharts、`ruser` 长辈版）。
> 本文基于已完成的迁移成果，只描述**剩余工作**，所有改动精确到文件 / 方法 / 接口 / 验收命令。

---

## 0. 结论先行

后端（93 个 Java 文件 + `red.war` 构建）已完成并可打包；数据库 `community` 与种子数据已存在。
剩余工作 = 补齐 radmin 9 个视图 + 从零实现 ruser + 3 处后端只读权限扩展 + 前端产物嵌入 war + Tomcat 部署 + 端到端验证 + 交付 SQL 脚本。
不做额外功能，不改数据库表结构，不引入 Spring/MyBatis。

---

## 1. 验收标准

| 编号 | 验收项 | 判定方式 |
|---|---|---|
| A1 | `mvn -B clean package "-DskipTests"` 产出 `target/red.war` | 命令退出码 0，war 内含 `radmin/`、`ruser/` 静态目录 |
| A2 | 管理端 `/red/radmin/` 可登录并访问全部 16 个路由（含补齐 9 个） | 浏览器无 404 / 无控制台报错 |
| A3 | 用户端 `/red/ruser/` 可登录，字号 ≥20px，提醒/活动/订单/志愿/政策/客服可用 | 浏览器实测 |
| A4 | 路径 A：外呼→未接→事件→手动/超时升级→回执级联关闭 | 接口链路返回 `code:0` |
| A5 | 路径 B：按键 2 / 高危词→急救工单生成，家属可只读查看并回执 | 接口链路返回 `code:0` |
| A6 | 订单直付、社区活动、志愿时长认证、证书生成跑通 | 接口链路返回 `code:0` |
| A7 | 首页 `/red/` 与 `policy.jsp` 正常，入口指向 `/red/radmin/`、`/red/ruser/` | 浏览器实测 |
| A8 | `sql/schema.sql`、`sql/data.sql` 可在 Navicat 导入并重建库 | 脚本存在且为 DROP+CREATE |

---

## 2. 现状（已验证，不再重复探测）

- 后端目录：`src/main/java/com/community/{servlet,servlet.admin,dao,entity,engine,gateway,filter,task,util}`，`src/main/resources/druid.properties`，`src/main/webapp/{index.jsp,policy.jsp,WEB-INF/web.xml,WEB-INF/jsp/error.jsp}`。
- `pom.xml`：`finalName=red`，Druid 1.2.23，mysql-connector-j 8.0.33，lombok，jstl，servlet-api 3.0.1（provided），编译 target 1.8。
- radmin 已有：`Login/Layout/Dashboard/Elderly/Reminders/Providers/Guardian` 7 个视图；`router/index.js` 已引用 9 个不存在的视图：`Orders/Activities/Volunteers/Certificates/Ledgers/Notices/Logs/Users/SmartQa`。
- ruser 目录不存在；`index.jsp` 已链接 `/radmin/`、`/ruser/`、`/policy.jsp`。
- 环境：`JAVA_HOME=D:\Java web\jdk`（JDK 11 编译 target 1.8）；Maven `D:\Java web\apache-maven-3.9.10`（本地仓库 `D:\Java web\repository`，须联网）；Node 20.16 / npm 10.8；Tomcat `D:\软件工程项目\tomcat`（8080）；MySQL `D:\xampp\mysql\bin\mysql.exe -uroot`。
- 演示账号：`admin/admin123`、`grid01/grid123`、`vol01/vol123`、`fam01/family123`、`prov01/provider123`、`13800000001/elder123`。

---

## 3. 关键决策

| 编号 | 决策 | 理由 |
|---|---|---|
| D1 | 两个 SPA 生产部署到同一 war 下：`webapps/red/radmin/`、`webapps/red/ruser/` | 与现有 `index.jsp` 入口一致，避免跨域与多 war Session 不共享 |
| D2 | Vue 构建产物直接输出到 `src/main/webapp/{radmin,ruser}`，由 Maven 打进 war | 一次 `mvn package` 完成前后端合一部署 |
| D3 | `publicPath` 分别为 `/red/radmin/`、`/red/ruser/`；axios 生产 `baseURL='/red/api'`，开发 `'/api'` + devServer 代理到 `http://127.0.0.1:8080/red` | 生产同上下文，开发保留热更新 |
| D4 | 用户端形态 = Vue3 SPA（`/ruser/`）+ 保留 JSP 页面（`index.jsp`、`policy.jsp`） | 已确认的双套方案；不新增虚构 JSP |
| D5 | ruser 不引入 UI 组件库，纯 CSS + 大字号（基准 20px，按钮 ≥56px） | 长辈版可读性优先、包体小、避免与 Element Plus 样式冲突 |
| D6 | 后端仅做 3 处“家属只读”权限扩展，不动表结构、不改状态机 | 设计文档要求家属接收告警/回执；改动面最小 |
| D7 | 部署说明以对话交付，不新建 README.md | 遵守“不主动创建文档文件”约束 |

---

## 4. 后端改动（精确）

### 4.1 `src/main/java/com/community/servlet/ResponseEventServlet.java`

**`doGet`**：把 `requireRole(req,resp,"ADMIN","GRID")` 改为：

```java
if (!requireLogin(req, resp)) return;
WebUtil.UserBrief u = currentUser(req);
boolean staff = "ADMIN".equals(u.role) || "GRID".equals(u.role);
boolean family = "FAMILY".equals(u.role) || "ELDER".equals(u.role);
if (!staff && !family) { fail(resp, 403, "无权查看告警事件"); return; }
List<Long> scope = staff ? null : linkedElderlyIds(u);
```

- 新增私有方法：
  ```java
  private List<Long> linkedElderlyIds(WebUtil.UserBrief u) {
      List<Long> ids = new ArrayList<Long>();
      String phone = u.phone == null ? "" : u.phone;
      for (Elderly e : elderlyDao.list(phone, null, 1, 100)) ids.add(e.getId());
      return ids;
  }
  ```
- `chainId` 分支：取 `chainDetail(chainId)` 的 `events`，若 `!staff` 且所有事件 `elderlyId` 都不在 `scope` 内 → `fail(resp,403,"无权查看该链路")`。
- 列表分支：`staff` 走原逻辑；否则遍历 `scope`，逐个 `dao.listEvents(id, status, path, 1, 200)` 合并后 `enrich`，空则返回空数组（不要回退到全量）。
- `doPost`（sweep / 手动升级）保持 `ADMIN/GRID` 限制不变。

### 4.2 `src/main/java/com/community/servlet/EmergencyTicketServlet.java`

**`doGet`** 同样改为 `requireLogin` + `staff/family` 判定：
- `staff`：原逻辑（可按 `elderlyId` 过滤）。
- `family`：遍历 `linkedElderlyIds(u)`（同 4.1 的辅助方法），逐个 `dao.listTickets(id, 1, 100)` 合并并补 `elderlyName/address`；空返回空数组。
- `doPost` 保持 `ADMIN/GRID`（家属只读 + 回执，不做决策）。

### 4.3 `src/main/java/com/community/servlet/ConfirmServlet.java`

在 `engine.confirm` 前增加归属校验：

```java
ResponseEvent e = new GuardianDao().findEvent(eventId);
if (e == null) { fail(resp, 404, "事件不存在"); return; }
WebUtil.UserBrief u = currentUser(req);
if (!"ADMIN".equals(u.role) && !"GRID".equals(u.role)) {
    boolean mine = false;
    if (e.elderlyId != null && u.phone != null) {
        Elderly el = new ElderlyDao().findById(e.elderlyId);
        mine = el != null && u.phone.equals(el.getPhone());
    }
    if (!mine) { fail(resp, 403, "无权回执该事件"); return; }
}
```

`engine.confirm` 调用与返回文案不变（乐观锁/级联关闭逻辑不动）。

> 除以上 3 个文件外，后端不改。`BaseServlet.requireLogin/requireRole/currentUser/fail/ok/okData` 已存在，直接复用。

---

## 5. radmin 管理端补齐（9 个视图）

统一风格：`<div class="page"><h2 class="page-title">…</h2><div class="card">…`，`el-table size="small" stripe`，`this.$message` 反馈，`api` 来自 `../api`。所有接口返回体在拦截器已解包为 `{code,msg,data}`，故 `res.data` 即业务数据。

| 文件 | 接口 | 实现要点 |
|---|---|---|
| `radmin/src/views/Orders.vue` | `GET /admin/orders?keyword=` → `{list,counts}` | 状态统计卡片（读 `counts`，9 个状态）；表格列 `orderNo/elderlyName/elderlyPhone/serviceType/providerName/amount/status/payStatus/appointmentTime`；状态/关键字筛选（前端过滤 `list`）；只读总览 |
| `radmin/src/views/Activities.vue` | `GET /admin/activities?type=&status=`；`POST/PUT/DELETE /admin/activities`；`GET /admin/signups?activityId=`；`POST /admin/signups {signupId}` | 活动表格 + 新建/编辑弹窗（`title,type,content,startTime,endTime,place,quota,status`，时间格式 `yyyy-MM-dd HH:mm:ss`）；行内“报名名单”抽屉，名单行“签到”按钮调用签到接口；`ADMIN` 才显示增删改 |
| `radmin/src/views/Volunteers.vue` | `GET /admin/volunteers`；`GET /admin/volunteers?type=records&volunteerId=&status=`；`POST /admin/volunteers {recordId,status}` | 两个 Tab：志愿者列表（姓名/电话/技能/累计时长）、服务记录（内容/日期/时长/状态）；记录行“认证/驳回”调用 POST |
| `radmin/src/views/Certificates.vue` | `GET /certificates?volunteerId=`；`POST /certificates {volunteerId,title}`；志愿者下拉复用 `GET /admin/volunteers` | 选择志愿者→生成证书；列表显示 `certNo/title/hours/issueDate`；“查看/打印”用 `window.open('/red' + filePath)` |
| `radmin/src/views/Ledgers.vue` | `GET /admin/ledgers?type=daily|weekly&from=&to=`；`POST /admin/ledgers {type,date}`；`PUT /admin/ledgers?export=daily|weekly`（CSV） | 日/周 Tab；日期区间查询；“生成台账”按钮；“导出 CSV”必须用 `api.download`（PUT + `responseType:'blob'`）后 `URL.createObjectURL` 下载 |
| `radmin/src/views/Notices.vue` | `GET/POST/PUT/DELETE /admin/notices`（`type` 可选 `社区通知/政策宣传/反诈科普`） | 表格 + 弹窗（`title,type,content,cover`）；政策宣传与反诈科普在此维护，用户端政策页只读展示 |
| `radmin/src/views/Logs.vue` | `GET /admin/logs?type=audit|sms|tts|ai&limit=` | 4 个 Tab 对应字段：审计 `userId/action/detail/ip/createdAt`；短信 `phone/scene/content/status/createdAt`；语音 `elderlyId/text/channel/status/createdAt`；AI `userId/question/answer/hitType/createdAt` |
| `radmin/src/views/Users.vue` | `GET /admin/users?keyword=&role=`；`POST /admin/users`；`PUT /admin/users` | 表格（账号/姓名/电话/角色/网格/状态/创建时间）；新建弹窗（`username,password,realName,phone,role,gridName,status`）；编辑弹窗（不含 username）；角色下拉 `ADMIN/GRID/VOLUNTEER/FAMILY/PROVIDER/ELDER`；停用用 `status` 0/1 |
| `radmin/src/views/SmartQa.vue` | `GET /smartqa`（热门问题数组）；`POST /smartqa {question}` → `{question,answer,hitType}` | 聊天式界面：热门问题快捷按钮、输入框、消息气泡、`hitType` 标签（规则命中/大模型兜底） |

### 5.1 `radmin/src/api.js`

```js
const base = process.env.NODE_ENV === 'production' ? '/red/api' : '/api';
// http.create({ baseURL: base, ... })
// 新增：
download: (url, params) => http.put(url, null, { params, responseType: 'blob' }),
```

### 5.2 `radmin/vue.config.js`

```js
module.exports = {
  publicPath: '/red/radmin/',
  outputDir: '../src/main/webapp/radmin',
  assetsDir: 'static',
  devServer: { host: '0.0.0.0', port: 8081,
    proxy: { '/api': { target: 'http://127.0.0.1:8080/red', changeOrigin: true } } }
};
```

---

## 6. ruser 用户端（从零实现）

### 6.1 目录

```
ruser/
  package.json            vue ^3.4 / vue-router ^4.3 / axios ^1.6；scripts: serve/build
  vue.config.js           publicPath '/red/ruser/'，outputDir '../src/main/webapp/ruser'，port 8082，代理 /api
  public/index.html       <html style="font-size:20px">，viewport，标题“幸福里社区 · 居民服务”
  src/main.js             createApp(App).use(router).mount('#app')
  src/App.vue             <router-view/>
  src/api.js              baseURL 生产 '/red/api' 开发 '/api'；401 → '#/login'
  src/store.js            reactive user + sessionStorage('ruser_user')
  src/styles.css          基准 20px、按钮 ≥56px、高对比、卡片圆角
  src/components/TtsButton.vue   一键语音：Web Speech API + POST /tts 记账
  src/router/index.js     路由 + 登录守卫（白名单 login/register/policies）
  src/views/{Login,Register,Layout,Home,Reminders,Guardian,Orders,Activities,Volunteer,Policies,SmartQa,Profile}.vue
```

### 6.2 页面与接口

| 路由 | 页面 | 接口与行为 |
|---|---|---|
| `/login` | 登录 | `POST /auth/login {username,password}` → `store.save(data)`；演示账号提示 |
| `/register` | 注册 | `POST /auth/register {username,password,realName,phone,role,skill}`，`role` 限 `VOLUNTEER/FAMILY/ELDER` |
| `/home` | 首页 | `GET /notices?type=社区通知`、`GET /activities?status=报名中`、`GET /user/profile`；大卡片入口 + 每条公告 `TtsButton` |
| `/reminders` | 健康提醒 | `GET /user/reminders` → `{reminders,tasks,unconfirmedMedicineToday}`；任务“我已确认”`POST /user/reminders {taskId}`；任务文本 `TtsButton`；未确认吃药用黄色软提示（不生成告警） |
| `/guardian` | 平安守护 | `GET /user/profile` 取 `elderly` 或 `linkedElderly`；对每个老人 `GET /guardian/events?elderlyId=`、`GET /guardian/emergency-tickets?elderlyId=`；事件卡显示 `level/path/triggerCondition/status/deadline`，`待回执` 时“确认安全”`POST /guardian/response/confirm {eventId,result}`；急救工单只读展示“系统不自动拨打 120” |
| `/orders` | 生活服务 | `GET /providers` 选服务商；`GET /orders`；`POST /orders {providerId,serviceType,address,appointmentTime,amount}`；`PUT /orders {action:'pay',orderId}` 直付；完成后 `PUT /orders {action:'evaluate',orderId,rating,evaluate}`；取消 `PATCH /orders?orderId=&to=已取消` |
| `/activities` | 社区活动 | `GET /activities`；报名 `POST /activities {action:'signup',activityId}`；取消 `POST /activities {action:'cancel',activityId}`；显示剩余名额与 `signed` |
| `/volunteer` | 志愿联动 | `GET /volunteer?type=profile|records|certs`；未注册时 `POST /volunteer {action:'register',name,phone,skill}`；提交服务 `POST /volunteer {action:'record',title,serviceDate,hours}`；生成证书 `POST /certificates {title}`；证书“查看/打印” `window.open('/red'+filePath)` |
| `/policies` | 政策宣传 | `GET /policies` → `{subsidyPolicies,antiFraud,guides,statement}`；展示办事指南（地点/步骤/材料）与免责声明；全文 `TtsButton` |
| `/smartqa` | 智能客服 | `GET /smartqa` 热门问题；`POST /smartqa {question}` 回答 + `hitType`；回答可语音播报 |
| `/profile` | 我的 | `GET /user/profile`；改资料 `PUT /user/profile {realName,phone}`；改密码 `PUT /user/profile?action=password {oldPassword,newPassword}`；退出 `POST /auth/logout` |

### 6.3 TtsButton 行为

点击 → 若 `window.speechSynthesis` 存在，`new SpeechSynthesisUtterance(text)` 设 `lang='zh-CN'`、`rate=0.9` 播报；同时 `api.post('/tts',{text,elderlyId})` 失败静默（仅记账，不阻塞）。按钮文案“朗读”，尺寸 ≥56px。

### 6.4 ruser/api.js 与 vue.config.js

`api.js` 与 radmin 同构（base 按 `NODE_ENV` 切换，`withCredentials:true`，401 跳 `#/login`）。
`vue.config.js`：`publicPath:'/red/ruser/'`、`outputDir:'../src/main/webapp/ruser'`、`devServer.port=8082`、`proxy '/api' -> http://127.0.0.1:8080/red`。

---

## 7. 构建与部署（命令级）

```powershell
# 1) 依赖（无 node_modules 时）
cd d:\软件工程项目\WarmVillage\radmin
npm install --registry=https://registry.npmmirror.com
cd ..\ruser
npm install --registry=https://registry.npmmirror.com

# 2) 前端构建（产物直接进 webapp）
cd ..\radmin; npm run build
cd ..\ruser;  npm run build

# 3) 后端打包
cd ..
$env:JAVA_HOME='D:\Java web\jdk'
& 'D:\Java web\apache-maven-3.9.10\bin\mvn.cmd' -B clean package "-DskipTests"

# 4) 部署（先停 Tomcat）
& 'D:\软件工程项目\tomcat\bin\shutdown.bat'
# 备份旧应用
Move-Item 'D:\软件工程项目\tomcat\webapps\red' 'D:\软件工程项目\tomcat\webapps\red.bak-20261127' -Force
Copy-Item 'target\red.war' 'D:\软件工程项目\tomcat\webapps\' -Force
& 'D:\软件工程项目\tomcat\bin\startup.bat'
```

> PowerShell 下 Maven 的 `-DskipTests` 必须加引号，否则会被拆参数。
> 若 `npm install` 失败：切换 `npmmirror` 重试；仍失败则改用已有 `D:\软件工程项目\radmin\dist` 作为回退并把情况写入交付说明（不静默降级）。

---

## 8. 数据库与交付物

- 复制 `D:\软件工程项目\sql\schema.sql`、`D:\软件工程项目\sql\data.sql` → `d:\软件工程项目\WarmVillage\sql\`（新建目录）。
- `schema.sql` 为 `DROP DATABASE IF EXISTS community; CREATE DATABASE community ...` + 28 张表；`data.sql` 为种子数据（用户、老人、提醒、外呼、事件、服务商、订单、活动、志愿、公告等）。
- Navicat 导入顺序：先 `schema.sql` 再 `data.sql`；字符集 `utf8mb4`；连接 `127.0.0.1:3306`，用户 `root`，空密码（与 `druid.properties` 一致）。
- 不新建 README.md；部署与账号说明在最终对话中给出。

---

## 9. 端到端验证（部署后执行）

1. **健康检查**：`Invoke-RestMethod http://127.0.0.1:8080/red/api/notices` → `code=0` 且返回公告数组。
2. **静态资源**：`http://127.0.0.1:8080/red/radmin/`、`/red/ruser/`、`/red/`、`/red/policy.jsp` 均 200。
3. **登录**：`POST /red/api/auth/login {admin,admin123}`，保存 `JSESSIONID`；带 Cookie `GET /red/api/admin/stats` → `cards.elderly>0`。
4. **路径 A**：`POST /api/guardian/calls {}` → `submitted>0`；`GET /api/guardian/calls` 取 `id`；`POST /api/guardian/calls/{id}/result {answerType:"未接"}` → 生成二级事件；`POST /api/guardian/events {eventId}` 手动升级；`POST /api/guardian/response/confirm {eventId,result:"确认安全"}` → 同链路级联关闭。
5. **路径 B**：另一条外呼 `POST result {answerType:"按键",dtmfKey:"2"}` → `GET /api/guardian/emergency-tickets` 有工单；用 `fam01/family123` 登录后 `GET /api/guardian/events?elderlyId=` 返回本人家属链路（验证 4.1），并可回执。
6. **订单**：`GET /api/providers` 取 `id`；`POST /api/orders {providerId,serviceType:"跑腿代取",address,amount:15}`；`PUT /api/orders {action:"pay",orderId}`；`PATCH /api/orders?orderId=&to=已接单`。
7. **活动/志愿**：`POST /api/activities {activityId}` 报名；`POST /api/volunteer {action:"record",title,hours:2}`；管理员 `POST /api/admin/volunteers {recordId,status:"已认证"}`；`POST /api/certificates {volunteerId}`。
8. **台账**：`POST /api/admin/ledgers {type:"daily"}` → `GET /api/admin/ledgers?type=daily` 有记录；`PUT /api/admin/ledgers?export=daily` 返回 CSV。
9. **浏览器**：用 browser 工具实际点击 radmin 登录、平安守护两条链路，ruser 登录与朗读按钮。

---

## 10. 非目标与约束

- 不接入真实外呼/短信/支付/TTS 云服务（保持 Mock 适配器）。
- 不新增数据库表或字段；不改 `ResponsePathEngine` 判定与升级规则。
- 不实现真实 OCR/大模型外网调用（沿用已有 Mock/规则兜底）。
- 不改 `Elderly/Reminders/Providers/Guardian/Dashboard/Login/Layout` 已有实现，除非构建报错。
- 不修改 `C:\Users\yangyue\.trae-cn\attachments` 下只读文件。
- 不新增 README/其他 Markdown 交付文档。

---

## 11. 风险与回退

| 风险 | 处置 |
|---|---|
| npm 依赖下载失败 | 使用 `registry.npmmirror.com`；失败则回退 `D:\软件工程项目\radmin\dist` 并明确告知 |
| Tomcat 端口占用 / 热部署失败 | `shutdown.bat` 后确认 8080 释放；删除 exploded 目录再复制 war |
| 家属只读扩展影响既有 ADMIN/GRID | 已按 `staff` 分支保留原逻辑，改动仅新增分支 |
| `api.download` 走 PUT 与后端 `doPut` 匹配 | 已核对 `LedgerServlet.doPut` 用 `export` 参数 |
| 生产 `baseURL` 写死 `/red/api` 与 war 名绑定 | war 名固定 `red`（`finalName`），符合本课程部署约定 |
