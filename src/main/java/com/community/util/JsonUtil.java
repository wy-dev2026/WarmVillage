package com.community.util;

import org.json.JSONArray;
import org.json.JSONObject;

import java.lang.reflect.Field;
import java.text.SimpleDateFormat;
import java.util.*;

/** 轻量 JSON 工具：实体 &lt;-&gt; org.json.JSONObject（反射实现，免去大量样板代码）。 */
public final class JsonUtil {

    private static final String DATE_PATTERN = "yyyy-MM-dd HH:mm:ss";

    private JsonUtil() {
    }

    @SuppressWarnings("unchecked")
    public static JSONObject fromBean(Object obj) {
        JSONObject o = new JSONObject();
        if (obj == null) {
            return o;
        }
        if (obj instanceof Map) {
            ((Map<String, Object>) obj).forEach((k, v) -> o.put(k, convert(v)));
            return o;
        }
        Class<?> c = obj.getClass();
        while (c != null && c != Object.class) {
            for (Field f : c.getDeclaredFields()) {
                if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) {
                    continue;
                }
                f.setAccessible(true);
                try {
                    o.put(f.getName(), convert(f.get(obj)));
                } catch (IllegalAccessException ignored) {
                }
            }
            c = c.getSuperclass();
        }
        return o;
    }

    public static JSONArray fromList(List<?> list) {
        JSONArray a = new JSONArray();
        if (list == null) {
            return a;
        }
        for (Object o : list) {
            if (o instanceof Map || !(o instanceof String) && !(o instanceof Number)
                    && !(o instanceof Boolean) && !(o instanceof Date)) {
                a.put(fromBean(o));
            } else {
                a.put(convert(o));
            }
        }
        return a;
    }

    private static Object convert(Object v) {
        if (v == null) {
            return JSONObject.NULL;
        }
        if (v instanceof Date) {
            return new SimpleDateFormat(DATE_PATTERN).format((Date) v);
        }
        if (v instanceof Collection) {
            JSONArray a = new JSONArray();
            for (Object x : (Collection<?>) v) {
                a.put(x instanceof Number || x instanceof Boolean || x instanceof String ? x : fromBean(x));
            }
            return a;
        }
        if (v instanceof Map) {
            return fromBean(v);
        }
        return v;
    }

    public static String toJsonStr(Object o) {
        if (o instanceof List) {
            return fromList((List<?>) o).toString();
        }
        return fromBean(o).toString();
    }
}
