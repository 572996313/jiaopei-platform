package com.cornerstone.core.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cornerstone.core.auth.domain.RoleEntity;
import com.cornerstone.core.auth.mapper.RoleMapper;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.common.status.CommonStatus;
import com.cornerstone.core.system.action.ActionCatalogContributor;
import com.cornerstone.core.system.action.ActionDefinition;
import com.cornerstone.core.system.domain.SystemMenuEntity;
import com.cornerstone.core.system.dto.ActionCatalogActionView;
import com.cornerstone.core.system.dto.ActionCatalogGapView;
import com.cornerstone.core.system.dto.ActionCatalogPageView;
import com.cornerstone.core.system.dto.ActionCatalogView;
import com.cornerstone.core.system.mapper.SystemMenuMapper;
import com.cornerstone.core.system.service.ActionCatalogService;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/**
 * 页面动作目录实现。
 *
 * <p>2026-12 起菜单不再有 button 节点：本类只把"代码登记的动作 → 所属页面"聚合出来，
 * 不再校验授权节点、不再把动作映射到按钮。角色授权只认页面功能（{@code sys_role_feature}）。</p>
 */
@Service
public class ActionCatalogServiceImpl implements ActionCatalogService {

    private static final String PORTAL_ADMIN = "admin";
    private static final String TYPE_MENU = "menu";

    private final SystemMenuMapper menuMapper;
    private final RoleMapper roleMapper;
    /** 各模块代码登记的动作；模块未装配时对应实现不存在，目录自然少一段 */
    private final List<ActionCatalogContributor> contributors;

    public ActionCatalogServiceImpl(SystemMenuMapper menuMapper,
                                    RoleMapper roleMapper,
                                    List<ActionCatalogContributor> contributors) {
        this.menuMapper = menuMapper;
        this.roleMapper = roleMapper;
        this.contributors = contributors;
    }

    @Override
    public ActionCatalogView catalog(Long roleId) {
        List<SystemMenuEntity> menus = menuMapper.selectList(new LambdaQueryWrapper<SystemMenuEntity>()
            .eq(SystemMenuEntity::getPortal, PORTAL_ADMIN));
        Map<String, SystemMenuEntity> menuByCode = menus.stream()
            .collect(Collectors.toMap(SystemMenuEntity::getMenuCode, Function.identity(),
                (left, right) -> left, LinkedHashMap::new));
        Map<Long, SystemMenuEntity> menuById = menus.stream()
            .collect(Collectors.toMap(SystemMenuEntity::getId, Function.identity(),
                (left, right) -> left, HashMap::new));

        // 分组口径与侧边栏一致：页面挂到它所在链路的顶层节点下（顶层散页自成一组）。
        Map<Long, SystemMenuEntity> groupByPageId = new HashMap<>();
        for (SystemMenuEntity menu : menus) {
            if (TYPE_MENU.equals(menu.getMenuType())) {
                groupByPageId.put(menu.getId(), topLevelMenu(menu, menuById));
            }
        }

        List<SystemMenuEntity> pages = menus.stream()
            .filter(menu -> TYPE_MENU.equals(menu.getMenuType()))
            .filter(menu -> menu.getStatus() == null || CommonStatus.ACTIVE.equalsIgnoreCase(menu.getStatus()))
            .sorted(Comparator
                .comparingInt((SystemMenuEntity menu) -> sortNoOf(groupByPageId.get(menu.getId())))
                .thenComparing(menu -> menuCodeOf(groupByPageId.get(menu.getId())))
                .thenComparingInt(ActionCatalogServiceImpl::sortNoOf)
                .thenComparing(SystemMenuEntity::getMenuCode))
            .toList();

        Set<String> presetCodes = roleId == null ? Set.of() : loadPresetCodes(roleId);

        List<ActionCatalogGapView> gaps = new ArrayList<>();
        Map<String, List<ActionDefinition>> definitionsByPage = new LinkedHashMap<>();
        Set<String> seenActionKeys = new HashSet<>();
        for (ActionCatalogContributor contributor : contributors) {
            List<ActionDefinition> definitions = contributor.actions() == null ? List.of() : contributor.actions();
            for (ActionDefinition definition : definitions) {
                validateDefinition(contributor.moduleKey(), definition, menuByCode, seenActionKeys, gaps);
                definitionsByPage.computeIfAbsent(definition.pageMenuCode(), key -> new ArrayList<>())
                    .add(definition);
            }
        }

        List<ActionCatalogPageView> pageViews = new ArrayList<>();
        for (SystemMenuEntity page : pages) {
            List<ActionDefinition> definitions = definitionsByPage.getOrDefault(page.getMenuCode(), List.of())
                .stream()
                .sorted(Comparator.comparingInt(ActionDefinition::sortNo)
                    .thenComparing(ActionDefinition::actionKey))
                .toList();
            List<ActionCatalogActionView> actions = definitions.stream()
                .map(definition -> toActionView(definition, presetCodes))
                .toList();
            SystemMenuEntity group = groupByPageId.get(page.getId());
            pageViews.add(new ActionCatalogPageView(
                page.getId(),
                page.getMenuCode(),
                page.getMenuName(),
                page.getPath(),
                blankToNull(page.getPermissionCode()),
                group == null ? page.getId() : group.getId(),
                group == null ? page.getMenuName() : group.getMenuName(),
                actions
            ));
        }
        return new ActionCatalogView(pageViews, gaps);
    }

    @Override
    public List<ActionDefinition> allDefinitions() {
        return contributors.stream()
            .filter(contributor -> contributor.actions() != null)
            .flatMap(contributor -> contributor.actions().stream())
            .toList();
    }

    /**
     * 只校验"动作能不能落到一个存在的页面上、动作键是否重复"。
     * 授权节点已随 button 节点一起退役，不再参与目录校验。
     */
    private void validateDefinition(String moduleKey, ActionDefinition definition,
                                    Map<String, SystemMenuEntity> menuByCode,
                                    Set<String> seenActionKeys,
                                    List<ActionCatalogGapView> gaps) {
        if (definition.actionKey() == null || definition.actionKey().isBlank()) {
            gaps.add(new ActionCatalogGapView(null, definition.pageMenuCode(),
                moduleKey + " 登记了空的动作键"));
            return;
        }
        if (!seenActionKeys.add(definition.actionKey())) {
            gaps.add(new ActionCatalogGapView(definition.actionKey(), definition.pageMenuCode(),
                "动作键重复，后登记的一条不会生效"));
        }
        if (definition.label() == null || definition.label().isBlank()) {
            gaps.add(new ActionCatalogGapView(definition.actionKey(), definition.pageMenuCode(),
                "缺少中文按钮名"));
        }
        SystemMenuEntity page = menuByCode.get(definition.pageMenuCode());
        if (page == null || !TYPE_MENU.equals(page.getMenuType())) {
            gaps.add(new ActionCatalogGapView(definition.actionKey(), definition.pageMenuCode(),
                "所属页面节点不存在或不是 menu 类型"));
            return;
        }
        boolean hasCode = definition.permissionCode() != null && !definition.permissionCode().isBlank();
        if (definition.uiOnly() && hasCode) {
            gaps.add(new ActionCatalogGapView(definition.actionKey(), definition.pageMenuCode(),
                "纯前端动作不应绑定权限码"));
        }
        if (!definition.uiOnly() && !hasCode) {
            gaps.add(new ActionCatalogGapView(definition.actionKey(), definition.pageMenuCode(),
                "缺少权限码（过渡期仍需旧码兜底未纳管接口）"));
        }
    }

    private ActionCatalogActionView toActionView(ActionDefinition definition, Set<String> presetCodes) {
        String code = definition.permissionCode();
        return new ActionCatalogActionView(
            definition.actionKey(),
            definition.label(),
            definition.description(),
            code,
            definition.sensitive(),
            definition.sortNo(),
            presetCodes.isEmpty() ? null : (code != null && presetCodes.contains(code)),
            null
        );
    }

    private Set<String> loadPresetCodes(Long roleId) {
        RoleEntity role = roleMapper.selectById(roleId);
        if (role == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "角色不存在：" + roleId);
        }
        return new LinkedHashSet<>(splitCodes(role.getPermissionCodes()));
    }

    private List<String> splitCodes(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        return java.util.Arrays.stream(raw.split(","))
            .map(String::trim)
            .filter(value -> !value.isBlank())
            .distinct()
            .toList();
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    /**
     * 沿 parent_id 一路走到顶层节点。导航约定是「一个顶层节点 = 侧边栏一组」，所以顶层节点
     * 就是目录里的分组；parent 不存在（数据缺口）时按当前节点兜底，至少不会漏掉该页面。
     * 用 visited 防脏数据成环时死循环。
     */
    private SystemMenuEntity topLevelMenu(SystemMenuEntity menu, Map<Long, SystemMenuEntity> menuById) {
        SystemMenuEntity current = menu;
        Set<Long> visited = new HashSet<>();
        while (current.getParentId() != null && visited.add(current.getId())) {
            SystemMenuEntity parent = menuById.get(current.getParentId());
            if (parent == null) {
                break;
            }
            current = parent;
        }
        return current;
    }

    private static int sortNoOf(SystemMenuEntity menu) {
        return menu == null || menu.getSortNo() == null ? 0 : menu.getSortNo();
    }

    private static String menuCodeOf(SystemMenuEntity menu) {
        return menu == null || menu.getMenuCode() == null ? "" : menu.getMenuCode();
    }
}
