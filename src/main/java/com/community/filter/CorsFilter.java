package com.community.filter;

import javax.servlet.*;
import javax.servlet.annotation.WebFilter;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * CORS 过滤器：仅允许配置的白名单 Origin 携带凭证访问。
 * 生产环境前后端同源部署时不需要 CORS；白名单主要用于 Vue devServer 联调。
 * 通过 web.xml 的 cors.allowedOrigins 配置（逗号分隔），未配置时默认仅放行本机开发端口。
 */
@WebFilter(filterName = "corsFilter", urlPatterns = "/api/*", asyncSupported = true)
public class CorsFilter implements Filter {

    private static final Set<String> DEFAULT_ORIGINS = new HashSet<String>(Arrays.asList(
            "http://localhost:8081", "http://127.0.0.1:8081",
            "http://localhost:8082", "http://127.0.0.1:8082"));

    private Set<String> allowed;

    @Override
    public void init(FilterConfig filterConfig) {
        String configured = com.community.util.ConfigUtil.get(filterConfig.getServletContext(), "cors.allowedOrigins");
        if (configured != null && !configured.trim().isEmpty()) {
            Set<String> set = new HashSet<String>();
            for (String s : configured.split(",")) {
                if (!s.trim().isEmpty()) {
                    set.add(s.trim());
                }
            }
            this.allowed = set;
        } else {
            this.allowed = DEFAULT_ORIGINS;
        }
    }

    @Override
    public void doFilter(ServletRequest req, ServletResponse resp, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest request = (HttpServletRequest) req;
        HttpServletResponse response = (HttpServletResponse) resp;
        String origin = request.getHeader("Origin");
        if (origin != null && allowed.contains(origin)) {
            response.setHeader("Access-Control-Allow-Origin", origin);
            response.setHeader("Access-Control-Allow-Credentials", "true");
            response.setHeader("Vary", "Origin");
            response.setHeader("Access-Control-Allow-Methods", "GET,POST,PUT,PATCH,DELETE,OPTIONS");
            response.setHeader("Access-Control-Allow-Headers",
                    "Content-Type,Authorization,X-Requested-With,Accept,Origin,X-Call-Token");
            response.setHeader("Access-Control-Max-Age", "3600");
        }
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            response.setStatus(HttpServletResponse.SC_OK);
            return;
        }
        chain.doFilter(request, response);
    }

    @Override
    public void destroy() {
    }
}
