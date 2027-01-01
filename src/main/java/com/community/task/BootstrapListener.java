package com.community.task;

import com.community.gateway.CallGateway;

import javax.servlet.ServletContext;
import javax.servlet.ServletContextEvent;
import javax.servlet.ServletContextListener;
import javax.servlet.annotation.WebListener;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Map;

/** 应用启动时初始化调度器与数据源。 */
@WebListener
public class BootstrapListener implements ServletContextListener {

    private GuardianScheduler scheduler;

    @Override
    public void contextInitialized(ServletContextEvent sce) {
        ServletContext ctx = sce.getServletContext();
        // 外呼通道配置（call.provider / call.aliyun.* / call.http.*）注入网关
        Map<String, String> gatewayCfg = new HashMap<>();
        Enumeration<String> names = ctx.getInitParameterNames();
        while (names.hasMoreElements()) {
            String name = names.nextElement();
            gatewayCfg.put(name, com.community.util.ConfigUtil.get(ctx, name));
        }
        CallGateway.configure(gatewayCfg);

        scheduler = new GuardianScheduler();
        String callTime = com.community.util.ConfigUtil.get(ctx, "guardian.dailyCallTime");
        String ledgerTime = com.community.util.ConfigUtil.get(ctx, "ledger.dailyTime");
        String weeklyTime = com.community.util.ConfigUtil.get(ctx, "ledger.weeklyTime");
        String enabled = com.community.util.ConfigUtil.get(ctx, "guardian.dailyCallEnabled");
        scheduler.init(callTime, ledgerTime, weeklyTime, !"false".equalsIgnoreCase(enabled));
        scheduler.start();
        System.out.println("[Bootstrap] 老旧小区社区智慧服务平台已启动，数据库与定时任务就绪");
    }

    @Override
    public void contextDestroyed(ServletContextEvent sce) {
        if (scheduler != null) {
            scheduler.stop();
        }
        System.out.println("[Bootstrap] 平台已停止");
    }
}
