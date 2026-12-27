package com.cornerstone.core.common.security;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.LinkedHashSet;
import java.util.Set;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 可逆对称加密工具(AES-GCM)。支持两种密文格式：
 * <ul>
 *   <li>{@code enc:v1:}：随机 IV，同一明文每次密文不同，用于只需可逆解密的密钥类字段；</li>
 *   <li>{@code enc:v2:}：确定性加密，IV 由 HMAC-SHA256(派生 SIV 密钥, 明文) 前 12 字节派生，
 *       同一明文恒得同一密文，用于需要等值查询、唯一守卫列和索引的手机号等业务字段。</li>
 * </ul>
 *
 * <p>密钥来源：配置 {@code cornerstone.security.data-key}（环境变量 {@code DATA_ENCRYPT_KEY}
 * 覆盖，生产必须配置），分别用不同域前缀做 SHA-256 派生 AES 密钥、SIV 派生密钥与模糊搜索
 * HMAC 密钥，互不混用。再次加密时识别密文前缀直接返回原值（幂等），解密时明文原样返回。</p>
 *
 * <p>模糊搜索：{@link #searchTokensJson(String)} 为值生成所有子串（长度上限
 * {@value #MAX_TOKEN_LENGTH}）的 HMAC 令牌 JSON 数组，落库到伴生 {@code *_search} 列；
 * 查询时把关键字也 HMAC 后做 {@code JSON_CONTAINS}，实现不暴露明文的包含搜索。</p>
 */
@Component
public class SensitiveCipher {

    public static final String PREFIX_V1 = "enc:v1:";
    public static final String PREFIX_V2 = "enc:v2:";

    /** 模糊搜索令牌的最大子串长度：与手机号等短字段的实际长度匹配，避免超大 JSON */
    public static final int MAX_TOKEN_LENGTH = 32;

    private static final int IV_LENGTH = 12;
    private static final int TAG_BITS = 128;
    private static final int KEY_BYTES = 32;

    private static volatile SensitiveCipher current;

    private final String dataKey;
    private SecretKeySpec secretKey;
    private SecretKeySpec sivKey;
    private SecretKeySpec macKey;

    public SensitiveCipher(@Value("${cornerstone.security.data-key:}") String dataKey) {
        this.dataKey = dataKey;
    }

    @PostConstruct
    public void init() {
        if (dataKey == null || dataKey.isBlank()) {
            throw new IllegalStateException("cornerstone.security.data-key 未配置,敏感数据加密不可用");
        }
        try {
            this.secretKey = derive(dataKey);
            this.sivKey = derive("cornerstone-siv:" + dataKey);
            this.macKey = derive("cornerstone-search:" + dataKey);
            current = this;
        } catch (Exception e) {
            throw new IllegalStateException("初始化敏感加密密钥失败", e);
        }
    }

    @PreDestroy
    void destroy() {
        if (current == this) {
            current = null;
        }
    }

    /** 当前容器内的加密器；MyBatis TypeHandler / 静态查询翻译在运行期取用。 */
    public static SensitiveCipher current() {
        SensitiveCipher cipher = current;
        if (cipher == null) {
            throw new IllegalStateException("敏感数据加密器尚未初始化");
        }
        return cipher;
    }

    /** 供测试或非 Spring 环境手动登记当前加密器。 */
    public static void install(SensitiveCipher cipher) {
        current = cipher;
    }

    private static SecretKeySpec derive(String seed) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256")
            .digest(seed.getBytes(StandardCharsets.UTF_8));
        return new SecretKeySpec(digest, "AES");
    }

    public boolean isEncrypted(String value) {
        return value != null && (value.startsWith(PREFIX_V1) || value.startsWith(PREFIX_V2));
    }

    /** 随机 IV 加密，幂等：已加密的密文直接返回。 */
    public String encrypt(String plain) {
        if (plain == null) {
            return null;
        }
        if (isEncrypted(plain)) {
            return plain;
        }
        try {
            byte[] iv = new byte[IV_LENGTH];
            new SecureRandom().nextBytes(iv);
            return PREFIX_V1 + encryptWithIv(plain, iv);
        } catch (Exception e) {
            throw new IllegalStateException("敏感数据加密失败", e);
        }
    }

    /**
     * 确定性加密：同一明文恒得到同一密文（{@code enc:v2:}），支持等值查询与唯一索引。
     * 幂等：已是任意加密格式的值原样返回。
     */
    public String encryptDeterministic(String plain) {
        if (plain == null) {
            return null;
        }
        if (plain.startsWith(PREFIX_V2)) {
            return plain;
        }
        if (plain.startsWith(PREFIX_V1)) {
            // 旧随机 IV 密文升级为确定性密文，避免等值查询/唯一键因每次密文不同而失效
            plain = decrypt(plain);
        }
        try {
            byte[] mac = hmac(sivKey, plain);
            byte[] iv = new byte[IV_LENGTH];
            System.arraycopy(mac, 0, iv, 0, IV_LENGTH);
            return PREFIX_V2 + encryptWithIv(plain, iv);
        } catch (Exception e) {
            throw new IllegalStateException("敏感数据加密失败", e);
        }
    }

    private String encryptWithIv(String plain, byte[] iv) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, new GCMParameterSpec(TAG_BITS, iv));
        byte[] cipherText = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
        byte[] out = new byte[iv.length + cipherText.length];
        System.arraycopy(iv, 0, out, 0, iv.length);
        System.arraycopy(cipherText, 0, out, iv.length, cipherText.length);
        return Base64.getEncoder().encodeToString(out);
    }

    /** 解密：明文或未知格式原样返回；支持 enc:v1 与 enc:v2。 */
    public String decrypt(String value) {
        if (value == null || !isEncrypted(value)) {
            return value;
        }
        String prefix = value.startsWith(PREFIX_V1) ? PREFIX_V1 : PREFIX_V2;
        try {
            byte[] all = Base64.getDecoder().decode(value.substring(prefix.length()));
            if (all.length <= IV_LENGTH) {
                return value;
            }
            byte[] iv = new byte[IV_LENGTH];
            byte[] cipherText = new byte[all.length - IV_LENGTH];
            System.arraycopy(all, 0, iv, 0, IV_LENGTH);
            System.arraycopy(all, IV_LENGTH, cipherText, 0, cipherText.length);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, secretKey, new GCMParameterSpec(TAG_BITS, iv));
            return new String(cipher.doFinal(cipherText), StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalStateException("敏感数据解密失败", e);
        }
    }

    /** 单个搜索令牌：对文本做 HMAC 摘要，URL 安全 Base64。 */
    public String searchToken(String text) {
        if (text == null || text.isEmpty()) {
            return null;
        }
        try {
            byte[] mac = hmac(macKey, text);
            return Base64.getUrlEncoder().withoutPadding().encodeToString(mac);
        } catch (Exception e) {
            throw new IllegalStateException("敏感数据搜索令牌生成失败", e);
        }
    }

    /**
     * 生成值的模糊搜索令牌 JSON 数组：所有长度 1..{@link #MAX_TOKEN_LENGTH} 的子串各取 HMAC。
     * 值为空时返回 null（伴生列为 NULL，关键字搜索自然不命中）。
     */
    public String searchTokensJson(String plain) {
        if (plain == null || plain.isEmpty()) {
            return null;
        }
        int length = plain.length();
        int maxLen = Math.min(length, MAX_TOKEN_LENGTH);
        Set<String> tokens = new LinkedHashSet<>();
        for (int start = 0; start < length; start++) {
            int endLimit = Math.min(length, start + maxLen);
            for (int end = start + 1; end <= endLimit; end++) {
                tokens.add(searchToken(plain.substring(start, end)));
            }
        }
        StringBuilder sb = new StringBuilder(tokens.size() * 48 + 2);
        sb.append('[');
        boolean first = true;
        for (String token : tokens) {
            if (!first) {
                sb.append(',');
            }
            sb.append('"').append(token).append('"');
            first = false;
        }
        sb.append(']');
        return sb.toString();
    }

    private static byte[] hmac(SecretKeySpec key, String text) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(key);
        return mac.doFinal(text.getBytes(StandardCharsets.UTF_8));
    }
}
