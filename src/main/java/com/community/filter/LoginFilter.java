package com.community.filter;

import com.community.util.WebUtil;

import javax.servlet.*;
import javax.servlet.annotation.WebFilter;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * 登录过滤器：未登录访问受保护接口返回 401 JSON。
 * 白名单覆盖登录/注册、政务宣传、公告、活动浏览、服务商浏览与智能客服等公开接口；
 * 涉及个人数据与写操作的接口一律要求登录，角色权限在各 Servlet 内校验。
 */
@WebFilter(filterName = "loginFilter", urlPatterns = "/api/*", asyncSupported = true)
public class LoginFilter implements Filter {

    private static final Set<String> PUBLIC_EXACT = new HashSet<String>(Arrays.asList(
            "/api/auth/login", "/api/auth/register", "/api/policies", "/api/smartqa",
            "/api/call/callback", "/api/ping"));

    private static final Set<String> PUBLIC_PREFIX = new HashSet<String>(Arrays.asList(
            "/api/notices"));

    @Override
    public void init(FilterConfig filterConfig) {
    }

    @Override
    public void doFilter(ServletRequest req, ServletResponse resp, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest request = (HttpServletRequest) req;
        HttpServletResponse response = (HttpServletResponse) resp;

        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            chain.doFilter(request, response);
            return;
        }
        String ctx = request.getContextPath();
        String uri = request.getRequestURI();
        String path = uri.startsWith(ctx) ? uri.substring(ctx.length()) : uri;

        if (isPublic(request, path)) {
            chain.doFilter(request, response);
            return;
        }
        if (WebUtil.getUser(request) == null) {
            WebUtil.writeErr(response, 401, "未登录或会话已过期");
            return;
        }
        chain.doFilter(request, response);
    }

    private boolean isPublic(HttpServletRequest request, String path) {
        if (PUBLIC_EXACT.contains(path)) {
            return true;
        }
        for (String pre : PUBLIC_PREFIX) {
            if (path.startsWith(pre)) {
                return true;
            }
        }
        // 只读类接口允许游客浏览（报名、下单等写操作仍需登录）
        if ("GET".equalsIgnoreCase(request.getMethod())
                && ("/api/activities".equals(path) || "/api/providers".equals(path))) {
            return true;
        }
        // 静态资源与门户页面
        return path.startsWith("/static/") || path.endsWith(".jsp") || path.equals("/");
    }

    @Override
    public void destroy() {
    }
}
