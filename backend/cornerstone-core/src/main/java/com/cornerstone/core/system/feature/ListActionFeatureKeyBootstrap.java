package com.cornerstone.core.system.feature;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cornerstone.core.common.status.CommonStatus;
import com.cornerstone.core.system.domain.SystemFeatureEntity;
import com.cornerstone.core.system.domain.SystemMenuEntity;
import com.cornerstone.core.system.domain.entity.ListConfigEntity;
import com.cornerstone.core.system.mapper.ListConfigMapper;
import com.cornerstone.core.system.mapper.SystemFeatureMapper;
import com.cornerstone.core.system.mapper.SystemMenuMapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 一次性迁移：把列表配置里的按钮显隐从旧权限码（{@code permission}）切到页面功能键（{@code featureKey}）。
 *
 * <p>2026-12 起按钮按功能授权：前端 {@code ConfigurableList} 优先用 {@code auth.hasFeature(featureKey)}
 * 判显隐，按钮的 {@code permission} 只作过渡兜底。存量配置（约 27 条）需要把「动作 → 功能键」对上，
 * 否则每个按钮都要人工回头配一遍。</p>
 *
 * <p>动作键与功能键本来就同源（都来自 {@code ActionCatalogContributor} 的 actionKey），按以下顺序匹配：</p>
 * <ol>
 *   <li>同页存在同名功能键 → 直接用；</li>
 *   <li>{@code xxx-batch-delete} → {@code xxx-delete}；{@code xxx-import} → {@code xxx-create}；
 *       {@code xxx-export/-download} → {@code xxx-export}（批量/导入/导出沿用单条动作的功能）；</li>
 *   <li>同页同旧权限码的功能恰好只有一个 → 用它（页面级功能，如文件管理）；</li>
 *   <li>都对不上就保留 {@code permission} 不动，等后续人工在列表配置里选功能键。</li>
 * </ol>
 *
 * <p>幂等：只处理仍带 {@code permission} 且没有 {@code featureKey} 的按钮行，迁移完成后不再改写。
 * 排在 {@link FeatureBootstrap}（{@code @Order(100)}）之后，保证功能已经播种。</p>
 */
@Slf4j
@Component
@Order(120)
public class ListActionFeatureKeyBootstrap implements ApplicationRunner {

    private static final String KEY_ACTION = "action";
    private static final String KEY_PERMISSION = "permission";
    private static final String KEY_FEATURE = "featureKey";
    private static final String TYPE_MENU = "menu";

    /** 动作名与功能键不同名的存量按钮：显式别名，比拼音/前缀猜测可靠 */
    private static final Map<String, String> ACTION_ALIASES = Map.ofEntries(
        Map.entry("system-config-batch-delete", "config-delete"),
        Map.entry("invitation-create-activation", "activation-create"),
        Map.entry("invitation-create-invite", "invitation-create"),
        Map.entry("teacher-link", "teacher-account-link"),
        Map.entry("fee-item-price", "fee-price-edit"),
        Map.entry("fee-ledger-payment", "fee-payment-create"),
        Map.entry("fee-ledger-monthly", "fee-monthly-override"),
        // 套用模板/数据范围没有独立功能，复用角色编辑与授权功能即可
        Map.entry("role-apply-template", "role-edit"),
        Map.entry("role-data-scope", "role-assign-menus"),
        // 小程序用户列表与用户管理共页，动作前缀不同但语义同名
        Map.entry("miniapp-edit", "user-edit"),
        Map.entry("miniapp-toggle-status", "user-toggle-status"),
        Map.entry("miniapp-deregister", "user-deregister"),
        // 排课管理列表的按钮对应课次（lesson）功能，不是周期计划
        Map.entry("schedule-create", "schedule-lesson-create"),
        Map.entry("schedule-edit", "schedule-lesson-edit"),
        Map.entry("schedule-delete", "schedule-lesson-delete")
    );

    /** 已下线的按钮：角色「高级视图」维护的历史 CSV，随权限码一起退场 */
    private static final java.util.Set<String> REMOVED_ACTIONS = java.util.Set.of("role-advanced-csv");

    private final ListConfigMapper listConfigMapper;
    private final SystemFeatureMapper featureMapper;
    private final SystemMenuMapper menuMapper;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactionTemplate;

    public ListActionFeatureKeyBootstrap(ListConfigMapper listConfigMapper,
                                         SystemFeatureMapper featureMapper,
                                         SystemMenuMapper menuMapper,
                                         ObjectMapper objectMapper,
                                         TransactionTemplate transactionTemplate) {
        this.listConfigMapper = listConfigMapper;
        this.featureMapper = featureMapper;
        this.menuMapper = menuMapper;
        this.objectMapper = objectMapper;
        this.transactionTemplate = transactionTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        List<ListConfigEntity> configs = listConfigMapper.selectList(
            new LambdaQueryWrapper<ListConfigEntity>()
                .isNotNull(ListConfigEntity::getActionsJson)
                .ne(ListConfigEntity::getActionsJson, "")
                .like(ListConfigEntity::getActionsJson, "\"" + KEY_PERMISSION + "\""));
        if (configs.isEmpty()) {
            return;
        }
        Map<String, List<SystemFeatureEntity>> featuresByPageCode = loadFeaturesByPageCode();
        if (featuresByPageCode.isEmpty()) {
            log.warn("列表按钮功能键迁移跳过：页面功能尚未播种");
            return;
        }
        int[] counters = transactionTemplate.execute(status -> migrate(configs, featuresByPageCode));
        if (counters != null && counters[0] > 0) {
            log.info("列表按钮功能键迁移完成：改写 {} 条配置、{} 个按钮；{} 个按钮暂无同名功能，保留旧权限码",
                counters[0], counters[1], counters[2]);
        }
    }

    /** @return [改写配置数, 改写按钮数, 未匹配按钮数] */
    private int[] migrate(List<ListConfigEntity> configs,
                          Map<String, List<SystemFeatureEntity>> featuresByPageCode) {
        int configCount = 0;
        int converted = 0;
        int unmatched = 0;
        for (ListConfigEntity config : configs) {
            List<SystemFeatureEntity> pageFeatures = featuresByPageCode.getOrDefault(
                config.getMenuCode(), List.of());
            if (pageFeatures.isEmpty()) {
                continue;
            }
            List<Map<String, Object>> actions = parseActions(config.getActionsJson());
            if (actions.isEmpty()) {
                continue;
            }
            boolean changed = false;
            int beforeSize = actions.size();
            actions.removeIf(action -> REMOVED_ACTIONS.contains(text(action.get(KEY_ACTION))));
            if (actions.size() != beforeSize) {
                changed = true;
            }
            for (Map<String, Object> action : actions) {
                String existing = text(action.get(KEY_FEATURE));
                if (existing != null) {
                    continue;
                }
                String permission = text(action.get(KEY_PERMISSION));
                if (permission == null) {
                    continue;
                }
                SystemFeatureEntity matched = match(action, permission, pageFeatures);
                if (matched == null) {
                    unmatched++;
                    continue;
                }
                action.put(KEY_FEATURE, matched.getFeatureKey());
                action.remove(KEY_PERMISSION);
                changed = true;
                converted++;
            }
            if (!changed) {
                continue;
            }
            try {
                config.setActionsJson(objectMapper.writeValueAsString(actions));
            } catch (Exception exception) {
                log.warn("列表配置 {} 的按钮配置写回失败，已跳过：{}", config.getResourceCode(),
                    exception.getMessage());
                continue;
            }
            listConfigMapper.updateById(config);
            configCount++;
        }
        return new int[] {configCount, converted, unmatched};
    }

    /**
     * 按「同名 → 批量/导入/导出沿用单条 → 同页同码唯一功能」的顺序找功能。
     * 同页同码有多个功能时不猜：猜错会让按钮对某个不相干的岗位显隐。
     */
    private SystemFeatureEntity match(Map<String, Object> action, String permission,
                                      List<SystemFeatureEntity> pageFeatures) {
        String actionKey = text(action.get(KEY_ACTION));
        String candidateKey = actionKey;
        if (candidateKey != null) {
            String alias = ACTION_ALIASES.get(candidateKey);
            if (alias != null) {
                for (SystemFeatureEntity feature : pageFeatures) {
                    if (alias.equals(feature.getFeatureKey())) {
                        return feature;
                    }
                }
            }
            for (SystemFeatureEntity feature : pageFeatures) {
                if (candidateKey.equals(feature.getFeatureKey())) {
                    return feature;
                }
            }
            String derived = deriveFeatureKey(candidateKey);
            if (!derived.equals(candidateKey)) {
                for (SystemFeatureEntity feature : pageFeatures) {
                    if (derived.equals(feature.getFeatureKey())) {
                        return feature;
                    }
                }
            }
        }
        List<SystemFeatureEntity> sameCode = pageFeatures.stream()
            .filter(feature -> permission.equals(feature.getLegacyPermissionCode()))
            .toList();
        return sameCode.size() == 1 ? sameCode.getFirst() : null;
    }

    private String deriveFeatureKey(String actionKey) {
        if (actionKey.endsWith("-batch-delete")) {
            return actionKey.substring(0, actionKey.length() - "-batch-delete".length()) + "-delete";
        }
        if (actionKey.endsWith("-import")) {
            return actionKey.substring(0, actionKey.length() - "-import".length()) + "-create";
        }
        if (actionKey.endsWith("-download")) {
            return actionKey.substring(0, actionKey.length() - "-download".length()) + "-export";
        }
        return actionKey;
    }

    private Map<String, List<SystemFeatureEntity>> loadFeaturesByPageCode() {
        Map<Long, String> pageCodeById = menuMapper.selectList(new LambdaQueryWrapper<SystemMenuEntity>()
                .eq(SystemMenuEntity::getMenuType, TYPE_MENU))
            .stream()
            .collect(Collectors.toMap(SystemMenuEntity::getId, SystemMenuEntity::getMenuCode,
                (left, right) -> left));
        return featureMapper.selectList(new LambdaQueryWrapper<SystemFeatureEntity>()
                .eq(SystemFeatureEntity::getStatus, CommonStatus.ACTIVE))
            .stream()
            .filter(feature -> feature.getFeatureKey() != null && !feature.getFeatureKey().isBlank())
            .filter(feature -> pageCodeById.containsKey(feature.getPageMenuId()))
            .collect(Collectors.groupingBy(
                feature -> pageCodeById.get(feature.getPageMenuId()),
                LinkedHashMap::new,
                Collectors.toList()));
    }

    private List<Map<String, Object>> parseActions(String json) {
        if (json == null || json.isBlank()) {
            return new ArrayList<>();
        }
        try {
            List<Map<String, Object>> parsed = objectMapper.readValue(json,
                new TypeReference<List<Map<String, Object>>>() {
                });
            return parsed == null ? new ArrayList<>() : parsed;
        } catch (Exception exception) {
            log.warn("列表配置的按钮 JSON 无法解析，已跳过：{}", exception.getMessage());
            return new ArrayList<>();
        }
    }

    private String text(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }
}
