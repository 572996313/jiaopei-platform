package com.cornerstone.core.common.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class SensitiveCipherTest {

    private final SensitiveCipher cipher = new SensitiveCipher("test-key");

    @Test
    void encryptDecryptRoundTrip() {
        cipher.init();
        String plain = "13812341234";
        String encrypted = cipher.encrypt(plain);

        assertThat(encrypted).startsWith("enc:v1:");
        assertThat(encrypted).isNotEqualTo(plain);
        assertThat(cipher.isEncrypted(encrypted)).isTrue();
        assertThat(cipher.decrypt(encrypted)).isEqualTo(plain);
    }

    @Test
    void encryptIsIdempotent() {
        cipher.init();
        String encrypted = cipher.encrypt("13812341234");
        assertThat(cipher.encrypt(encrypted)).isEqualTo(encrypted);
    }

    @Test
    void decryptPlainReturnsAsIs() {
        cipher.init();
        assertThat(cipher.decrypt("not-encrypted")).isEqualTo("not-encrypted");
        assertThat(cipher.decrypt(null)).isNull();
    }

    @Test
    void deterministicEncryptionIsStableAndReversible() {
        cipher.init();
        String plain = "13812341234";
        String first = cipher.encryptDeterministic(plain);
        String second = cipher.encryptDeterministic(plain);

        assertThat(first).startsWith("enc:v2:");
        assertThat(first).isEqualTo(second);
        assertThat(first).isNotEqualTo(plain);
        assertThat(cipher.decrypt(first)).isEqualTo(plain);
        // 已在 v2 的密文再次确定性加密保持幂等
        assertThat(cipher.encryptDeterministic(first)).isEqualTo(first);
        // 不同明文不会撞出相同密文
        assertThat(cipher.encryptDeterministic("13812341235")).isNotEqualTo(first);
    }

    @Test
    void deterministicEncryptionUpgradesRandomIvCiphertext() {
        cipher.init();
        String v1 = cipher.encrypt("13812341234");
        String upgraded = cipher.encryptDeterministic(v1);

        assertThat(v1).startsWith("enc:v1:");
        assertThat(upgraded).startsWith("enc:v2:");
        assertThat(cipher.decrypt(upgraded)).isEqualTo("13812341234");
    }

    @Test
    void searchTokensAreDeterministicAndContainEverySubstring() {
        cipher.init();
        String plain = "13800138000";
        String json = cipher.searchTokensJson(plain);
        assertThat(json).startsWith("[").endsWith("]");
        assertThat(json).contains(cipher.searchToken("138"));
        assertThat(json).contains(cipher.searchToken("8000"));
        assertThat(json).contains(cipher.searchToken("800138"));
        // 超过上限长度的整串不是令牌子串，查询方按同一规则做 HMAC 后不命中
        assertThat(json).doesNotContain(cipher.searchToken("8".repeat(40)));
        // 空白与 null 不产生令牌
        assertThat(cipher.searchTokensJson("")).isNull();
        assertThat(cipher.searchTokensJson(null)).isNull();
        assertThat(cipher.searchToken("")).isNull();
        // 同明文令牌一致，可用于索引/JSON_CONTAINS 匹配
        assertThat(cipher.searchTokensJson(plain)).isEqualTo(json);
        assertThat(cipher.searchToken("8000")).isNotEqualTo(cipher.searchToken("8001"));
    }

    @Test
    void missingKeyThrows() {
        SensitiveCipher broken = new SensitiveCipher("");
        org.assertj.core.api.Assertions.assertThatThrownBy(broken::init)
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("data-key");
    }
}