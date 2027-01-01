package com.community.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * 口令哈希工具：PBKDF2WithHmacSHA256 + 随机盐（JDK 自带，无第三方依赖）。
 * 兼容历史无盐 MD5：matches 遇到 32 位十六进制且非 pbkdf2 前缀时按 MD5 校验，
 * 登录成功后可用 upgrade() 平滑迁移为 PBKDF2。
 */
public final class SecurityUtil {

    private static final int ITERATIONS = 120000;
    private static final int KEY_LENGTH = 256;
    private static final int SALT_BYTES = 16;
    private static final String PREFIX = "pbkdf2$";
    private static final SecureRandom RANDOM = new SecureRandom();

    private SecurityUtil() {
    }

    /** 生成带盐 PBKDF2 哈希：pbkdf2$迭代次数$盐$密文（Base64）。 */
    public static String hash(String plain) {
        if (plain == null) {
            return null;
        }
        byte[] salt = new byte[SALT_BYTES];
        RANDOM.nextBytes(salt);
        byte[] dk = pbkdf2(plain.toCharArray(), salt, ITERATIONS, KEY_LENGTH);
        return PREFIX + ITERATIONS + "$" + b64(salt) + "$" + b64(dk);
    }

    /** 校验明文口令：新格式走 PBKDF2，旧格式兼容无盐 MD5。 */
    public static boolean matches(String plain, String stored) {
        if (plain == null || stored == null) {
            return false;
        }
        if (stored.startsWith(PREFIX)) {
            try {
                String[] parts = stored.split("\\$");
                int iter = Integer.parseInt(parts[1]);
                byte[] salt = unb64(parts[2]);
                byte[] expected = unb64(parts[3]);
                byte[] actual = pbkdf2(plain.toCharArray(), salt, iter, expected.length * 8);
                return MessageDigest.isEqual(expected, actual);
            } catch (Exception e) {
                return false;
            }
        }
        return md5(plain).equalsIgnoreCase(stored);
    }

    /** 判断存储格式是否为旧 MD5（用于登录时触发平滑升级）。 */
    public static boolean isLegacy(String stored) {
        return stored != null && !stored.startsWith(PREFIX);
    }

    /** 历史无盐 MD5，仅用于兼容存量数据与升级转换。 */
    public static String md5(String text) {
        if (text == null) {
            return null;
        }
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] digest = md.digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(Integer.toHexString((b & 0xFF) | 0x100).substring(1, 3));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static byte[] pbkdf2(char[] chars, byte[] salt, int iter, int bits) {
        try {
            PBEKeySpec spec = new PBEKeySpec(chars, salt, iter, bits);
            SecretKeyFactory f = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            return f.generateSecret(spec).getEncoded();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static String b64(byte[] b) {
        return Base64.getEncoder().encodeToString(b);
    }

    private static byte[] unb64(String s) {
        return Base64.getDecoder().decode(s);
    }
}
