<%@ page language="java" contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>幸福里社区智慧服务平台</title>
    <style>
        * { box-sizing: border-box; }
        body { margin:0; font-family: "Microsoft YaHei", sans-serif; background:#f2f5f9; color:#2c3e50; }
        .hero { background: linear-gradient(135deg,#1f6feb,#2f9e44); color:#fff; padding:48px 24px; text-align:center; }
        .hero h1 { margin:0 0 12px; font-size:34px; letter-spacing:2px; }
        .hero p { margin:0; opacity:.92; font-size:17px; }
        .wrap { max-width:1080px; margin:-34px auto 40px; padding:0 16px; }
        .card { background:#fff; border-radius:12px; padding:24px; margin-bottom:18px;
                box-shadow:0 4px 18px rgba(0,0,0,.06); }
        .grid { display:grid; grid-template-columns:repeat(auto-fit,minmax(240px,1fr)); gap:16px; }
        a.btn { display:block; text-align:center; padding:20px; border-radius:10px; text-decoration:none;
                font-size:19px; font-weight:bold; transition:.2s; }
        a.admin { background:#1f6feb; color:#fff; }
        a.user  { background:#2f9e44; color:#fff; }
        a.jsp   { background:#845ef7; color:#fff; }
        a.btn:hover { transform:translateY(-3px); box-shadow:0 6px 14px rgba(0,0,0,.15); }
        table { width:100%; border-collapse:collapse; margin-top:10px; }
        th,td { padding:10px; border-bottom:1px solid #eee; text-align:left; font-size:15px; }
        th { background:#f7f9fc; }
        code { background:#eef2f7; padding:2px 6px; border-radius:4px; }
    </style>
</head>
<body>
<div class="hero">
    <h1>老旧小区社区智慧服务平台</h1>
    <p>AI 平安守护 · 健康提醒 · 生活服务撮合 · 社区活动 · 志愿联动</p>
</div>
<div class="wrap">
    <div class="card">
        <h2>系统入口</h2>
        <div class="grid">
            <a class="btn admin" href="${pageContext.request.contextPath}/radmin/">管理后台 radmin</a>
            <a class="btn user"  href="${pageContext.request.contextPath}/ruser/">居民用户端 ruser</a>
            <a class="btn jsp"   href="${pageContext.request.contextPath}/policy.jsp">政策宣传（JSP）</a>
        </div>
        <p style="margin-top:14px;color:#667">
            开发环境前端通过 Vue CLI devServer 代理 <code>/api</code>；生产部署时两个 SPA 构建产物分别放入
            Tomcat 的 <code>webapps/radmin</code> 与 <code>webapps/ruser</code>。
        </p>
    </div>

    <div class="card">
        <h2>演示账号</h2>
        <table>
            <tr><th>角色</th><th>账号</th><th>密码</th></tr>
            <tr><td>社区管理员</td><td><code>admin</code></td><td><code>admin123</code></td></tr>
            <tr><td>网格员</td><td><code>grid01</code></td><td><code>grid123</code></td></tr>
            <tr><td>志愿者</td><td><code>vol01</code></td><td><code>vol123</code></td></tr>
            <tr><td>家属</td><td><code>fam01</code></td><td><code>family123</code></td></tr>
            <tr><td>服务商</td><td><code>prov01</code></td><td><code>provider123</code></td></tr>
            <tr><td>老人</td><td><code>13800000001</code></td><td><code>elder123</code></td></tr>
        </table>
    </div>

    <div class="card">
        <h2>核心链路</h2>
        <p>定时外呼（Mock CallGateway）→ 双通道判定（语音 ASR + 按键 DTMF）→ 两条响应路径：
           路径 A 一般异常逐级核实（一级家属→二级家属→三级网格员上门，止于三级）；
           路径 B 按键 2 / 高危词直达急救工单并转播家属与网格员，系统不自动拨打 120。</p>
        <p>所有响应事件以 <code>chain_id + parent_event_id</code> 串联，支持超时升级、乐观锁幂等回执与级联关闭，
           并每日 23:30 物化日台账、每周日生成周台账。</p>
    </div>
</div>
</body>
</html>
