package com.community.filter;

import javax.servlet.*;
import javax.servlet.annotation.WebFilter;
import java.io.IOException;

/** 统一 UTF-8 编码过滤器。 */
@WebFilter(filterName = "encodingFilter", urlPatterns = "/*", asyncSupported = true)
public class EncodingFilter implements Filter {

    @Override
    public void init(FilterConfig filterConfig) {
    }

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        // 只统一请求编码。响应编码必须由各资源自行声明：
        // JSON/CSV 等在写响应时已显式设置 charset=UTF-8；
        // 若此处对静态资源（HTML/JS/CSS）设置响应字符集，Tomcat 会按平台默认编码（中文 Windows 为 GBK）
        // 将已是 UTF-8 的静态文件重新转码后输出，导致整页中文乱码。
        request.setCharacterEncoding("UTF-8");
        chain.doFilter(request, response);
    }

    @Override
    public void destroy() {
    }
}
