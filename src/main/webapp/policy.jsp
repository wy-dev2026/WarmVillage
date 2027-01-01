<%@ page language="java" contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>
<%@ page import="com.community.dao.NoticeDao" %>
<%@ page import="com.community.entity.Notice" %>
<%@ page import="java.util.List" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <title>政策宣传与办事指南 - 幸福里社区</title>
    <style>
        body { margin:0; font-family:"Microsoft YaHei",sans-serif; background:#f2f5f9; color:#2c3e50; }
        header { background:#1f6feb; color:#fff; padding:22px 40px; }
        header h1 { margin:0; font-size:26px; }
        .wrap { max-width:900px; margin:24px auto; padding:0 16px; }
        .item { background:#fff; border-radius:10px; padding:20px 24px; margin-bottom:16px;
                box-shadow:0 3px 12px rgba(0,0,0,.05); }
        .item h3 { margin:0 0 8px; color:#1f6feb; }
        .item p { white-space:pre-line; line-height:1.7; margin:6px 0; }
        .note { background:#fff8e1; border-left:4px solid #ffb300; padding:14px 18px; border-radius:6px; }
        a { color:#1f6feb; }
    </style>
</head>
<body>
<header><h1>政策宣传与办事指南（JSP + JSTL 渲染）</h1></header>
<div class="wrap">
    <div class="note">
        本平台仅提供政策解读与办事步骤指引，<strong>不收集身份证、病历等敏感材料，不做在线审批</strong>。
        请按指引前往社区居委会或政务大厅办理。
    </div>

    <%
        NoticeDao dao = new NoticeDao();
        List<Notice> policies = dao.listByType("政策宣传");
        List<Notice> antiFraud = dao.listByType("反诈科普");
        request.setAttribute("policies", policies);
        request.setAttribute("antiFraud", antiFraud);
    %>

    <h2>养老补贴 · 医保报销</h2>
    <c:forEach items="${policies}" var="n">
        <div class="item">
            <h3>${n.title}</h3>
            <p>${n.content}</p>
        </div>
    </c:forEach>

    <h2>反诈科普</h2>
    <c:forEach items="${antiFraud}" var="n">
        <div class="item">
            <h3>${n.title}</h3>
            <p>${n.content}</p>
        </div>
    </c:forEach>

    <p><a href="${pageContext.request.contextPath}/">返回门户</a></p>
</div>
</body>
</html>
