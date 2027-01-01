<%@ page language="java" contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <title>出错了</title>
    <style>
        body { font-family:"Microsoft YaHei",sans-serif; background:#f2f5f9; text-align:center; padding-top:80px; }
        .box { display:inline-block; background:#fff; padding:40px 60px; border-radius:12px;
               box-shadow:0 4px 18px rgba(0,0,0,.08); }
        code { background:#eef2f7; padding:2px 8px; border-radius:4px; }
    </style>
</head>
<body>
<div class="box">
    <h1>抱歉，页面出错了</h1>
    <p>错误码：<code>${param.code}</code></p>
    <p><a href="${pageContext.request.contextPath}/">返回门户</a></p>
</div>
</body>
</html>
