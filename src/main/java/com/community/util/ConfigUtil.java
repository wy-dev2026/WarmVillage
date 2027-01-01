package com.community.util;

import javax.servlet.ServletContext;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.util.Properties;

/**
 * 统一配置读取：环境变量 &gt; JVM 系统属性 &gt; 本机配置文件 &gt; web.xml context-param。
 * 环境变量命名规则：key 中的点转下划线、全大写，并加 WV_ 前缀。
 * 例如 vision.apiKey → WV_VISION_APIKEY。
 * 本机配置文件默认读取 ~/.warmvillage/local.properties（也可用 -Dwv.config.file=路径 指定），
 * 用于在不改动源码、不把密钥写入 war 包的前提下覆盖 web.xml 中的配置。
 * 这样敏感密钥无需写入 web.xml，避免随 war 包分发泄露。
 */
public final class ConfigUtil {

    private static final Properties LOCAL = new Properties();
    private static volatile boolean localLoaded = false;

    private ConfigUtil() {
    }

    private static synchronized void loadLocalIfNeeded() {
        if (localLoaded) {
            return;
        }
        localLoaded = true;
        String custom = System.getProperty("wv.config.file");
        if (custom != null && !custom.trim().isEmpty()) {
            loadFile(new File(custom.trim()));
        }
        String home = System.getProperty("user.home");
        if (home != null && !home.trim().isEmpty()) {
            loadFile(new File(new File(home.trim(), ".warmvillage"), "local.properties"));
        }
    }

    private static void loadFile(File file) {
        if (file == null || !file.isFile()) {
            return;
        }
        try (InputStreamReader reader = new InputStreamReader(new FileInputStream(file), "UTF-8")) {
            LOCAL.load(reader);
        } catch (Exception ignored) {
            // 配置文件损坏或不可读时忽略，继续回退到 web.xml
        }
    }

    public static String get(ServletContext ctx, String key) {
        String envName = "WV_" + key.replace('.', '_').toUpperCase();
        String v = System.getenv(envName);
        if (v != null && !v.trim().isEmpty()) {
            return v.trim();
        }
        v = System.getProperty(key);
        if (v != null && !v.trim().isEmpty()) {
            return v.trim();
        }
        loadLocalIfNeeded();
        v = LOCAL.getProperty(key);
        if (v != null && !v.trim().isEmpty()) {
            return v.trim();
        }
        v = ctx == null ? null : ctx.getInitParameter(key);
        return v == null ? "" : v.trim();
    }
}
