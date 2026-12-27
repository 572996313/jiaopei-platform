package com.cornerstone.support;

import com.cornerstone.core.common.security.SensitiveCipher;

/**
 * 单测用敏感加密器：不启动 Spring 时给静态 holder 装一个固定测试密钥的实例，
 * 让经过手机号加密查询翻译的服务方法可正常执行。
 */
public final class SensitiveCipherTestSupport {

    private static final SensitiveCipher CIPHER = create();

    private SensitiveCipherTestSupport() {
    }

    public static SensitiveCipher install() {
        SensitiveCipher.install(CIPHER);
        return CIPHER;
    }

    private static SensitiveCipher create() {
        SensitiveCipher cipher = new SensitiveCipher("unit-test-sensitive-data-key");
        cipher.init();
        return cipher;
    }
}
