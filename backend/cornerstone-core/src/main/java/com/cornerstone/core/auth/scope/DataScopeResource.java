package com.cornerstone.core.auth.scope;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 一个可受数据范围收窄的资源（通常对应一张业务表）。
 *
 * <p>资源键建议直接使用表名（如 {@code jp_campus}），后续 MyBatis 拦截器可以按表名匹配；
 * 声明内容只描述「表 → 维度 → 列 + 收窄方式」，不包含角色策略，策略仍以登录会话快照为准。</p>
 *
 * @param key      资源键，通常是表名
 * @param label    中文名，供权限洞察展示
 * @param bindings 维度绑定；同一资源内一个维度只能声明一次
 */
public record DataScopeResource(String key, String label, List<DataScopeBinding> bindings) {

    private static final Pattern KEY_PATTERN = Pattern.compile("[A-Za-z_][A-Za-z0-9_.-]*");

    public DataScopeResource {
        if (key == null || !KEY_PATTERN.matcher(key).matches()) {
            throw new IllegalArgumentException("数据范围资源键不合法：" + key);
        }
        if (label == null || label.isBlank()) {
            label = key;
        }
        bindings = bindings == null ? List.of() : List.copyOf(bindings);
        if (bindings.isEmpty()) {
            throw new IllegalArgumentException("数据范围资源至少声明一个维度绑定：" + key);
        }
        Set<String> dimensions = new HashSet<>();
        for (DataScopeBinding binding : bindings) {
            if (!dimensions.add(binding.dimensionKey())) {
                throw new IllegalArgumentException(
                    "数据范围资源重复声明维度：" + key + " / " + binding.dimensionKey());
            }
        }
    }
}
