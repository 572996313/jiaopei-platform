package com.cornerstone.core.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cornerstone.core.auth.context.AuthenticatedUser;
import com.cornerstone.core.auth.context.AuthContext;
import com.cornerstone.core.auth.domain.UserRoleRelEntity;
import com.cornerstone.core.auth.mapper.UserRoleRelMapper;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.system.domain.entity.WorkbenchCardEntity;
import com.cornerstone.core.system.domain.entity.WorkbenchEntity;
import com.cornerstone.core.system.domain.entity.WorkbenchRoleRelEntity;
import com.cornerstone.core.system.domain.entity.WorkbenchUserPrefEntity;
import com.cornerstone.core.system.dto.WorkbenchCardRequest;
import com.cornerstone.core.system.dto.WorkbenchCardView;
import com.cornerstone.core.system.dto.WorkbenchCreateRequest;
import com.cornerstone.core.system.dto.WorkbenchLayoutRequest;
import com.cornerstone.core.system.dto.WorkbenchMineView;
import com.cornerstone.core.system.dto.WorkbenchUpdateRequest;
import com.cornerstone.core.system.dto.WorkbenchView;
import com.cornerstone.core.system.mapper.WorkbenchCardMapper;
import com.cornerstone.core.system.mapper.WorkbenchMapper;
import com.cornerstone.core.system.mapper.WorkbenchRoleRelMapper;
import com.cornerstone.core.system.mapper.WorkbenchUserPrefMapper;
import com.cornerstone.core.system.service.WorkbenchService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * 工作台配置服务：
 * <ul>
 *   <li>管理侧维护工作台、卡片与角色绑定（卡片/绑定随工作台整体替换）；</li>
 *   <li>用户侧按当前用户角色请求期解析可用工作台；无绑定时回退默认工作台；</li>
 *   <li>个人布局按 userId + workbenchCode 存在 sys_workbench_user_pref。</li>
 * </ul>
 */
@Service
public class WorkbenchServiceImpl implements WorkbenchService {

    private static final String ACTIVE = "active";
    private static final String STATUS_DISABLED = "disabled";
    private static final String PLATFORM_ADMIN_ROLE = "PLATFORM_ADMIN";
    private static final String DEFAULT_SPAN = "1";

    private static final Set<String> STATUSES = Set.of(ACTIVE, STATUS_DISABLED);
    private static final Set<String> SPANS = Set.of("1", "2", "3", "full");
    private static final Set<String> DATA_MODES = Set.of("none", "request", "adapter");
    private static final Set<String> METHODS = Set.of("GET", "POST");

    private static final Pattern CODE_PATTERN = Pattern.compile("^[a-z0-9][a-z0-9-]{0,62}$");

    private final WorkbenchMapper workbenchMapper;
    private final WorkbenchCardMapper cardMapper;
    private final WorkbenchRoleRelMapper roleRelMapper;
    private final WorkbenchUserPrefMapper userPrefMapper;
    private final UserRoleRelMapper userRoleRelMapper;
    private final ObjectMapper objectMapper;

    public WorkbenchServiceImpl(WorkbenchMapper workbenchMapper,
                                WorkbenchCardMapper cardMapper,
                                WorkbenchRoleRelMapper roleRelMapper,
                                WorkbenchUserPrefMapper userPrefMapper,
                                UserRoleRelMapper userRoleRelMapper,
                                ObjectMapper objectMapper) {
        this.workbenchMapper = workbenchMapper;
        this.cardMapper = cardMapper;
        this.roleRelMapper = roleRelMapper;
        this.userPrefMapper = userPrefMapper;
        this.userRoleRelMapper = userRoleRelMapper;
        this.objectMapper = objectMapper;
    }

    @Override
    public List<WorkbenchView> listWorkbenches() {
        List<WorkbenchEntity> entities = workbenchMapper.selectList(
            new LambdaQueryWrapper<WorkbenchEntity>()
                .orderByAsc(WorkbenchEntity::getSortNo)
                .orderByAsc(WorkbenchEntity::getWorkbenchCode));
        return entities.stream().map(this::toViewWithChildren).toList();
    }

    @Override
    public WorkbenchView getWorkbench(Long id) {
        return toViewWithChildren(requireWorkbench(id));
    }

    @Override
    @Transactional
    public WorkbenchView createWorkbench(WorkbenchCreateRequest request) {
        validateStatus(request.status());
        validateCode(request.workbenchCode());
        assertUniqueCode(request.workbenchCode());
        List<WorkbenchCardRequest> cards = request.cards() == null ? List.of() : request.cards();
        validateCards(cards, null);

        WorkbenchEntity entity = new WorkbenchEntity();
        entity.setWorkbenchCode(request.workbenchCode().trim());
        entity.setWorkbenchName(request.workbenchName().trim());
        entity.setDescription(request.description());
        entity.setIsDefault(Boolean.TRUE.equals(request.isDefault()));
        entity.setStatus(request.status());
        entity.setSortNo(request.sortNo() == null ? 0 : request.sortNo());
        entity.setRemark(request.remark());
        try {
            workbenchMapper.insert(entity);
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "工作台编码已存在:" + request.workbenchCode());
        }
        if (Boolean.TRUE.equals(entity.getIsDefault())) {
            clearOtherDefaults(entity.getId());
        }
        replaceCards(entity.getId(), cards);
        replaceRoles(entity.getId(), request.roleIds());
        return getWorkbench(entity.getId());
    }

    @Override
    @Transactional
    public WorkbenchView updateWorkbench(Long id, WorkbenchUpdateRequest request) {
        WorkbenchEntity entity = requireWorkbench(id);
        validateStatus(request.status());
        if (request.cards() != null) {
            validateCards(request.cards(), entity.getId());
        }

        entity.setWorkbenchName(request.workbenchName().trim());
        entity.setDescription(request.description());
        entity.setIsDefault(Boolean.TRUE.equals(request.isDefault()));
        entity.setStatus(request.status());
        entity.setSortNo(request.sortNo() == null ? 0 : request.sortNo());
        entity.setRemark(request.remark());
        workbenchMapper.updateById(entity);
        if (Boolean.TRUE.equals(entity.getIsDefault())) {
            clearOtherDefaults(id);
        }
        if (request.cards() != null) {
            replaceCards(id, request.cards());
        }
        if (request.roleIds() != null) {
            replaceRoles(id, request.roleIds());
        }
        return getWorkbench(id);
    }

    @Override
    @Transactional
    public void deleteWorkbench(Long id) {
        WorkbenchEntity entity = requireWorkbench(id);
        if (Boolean.TRUE.equals(entity.getIsDefault())) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "默认工作台不允许删除，请先把其他工作台设为默认");
        }
        cardMapper.physicalDeleteByWorkbenchId(id);
        roleRelMapper.physicalDeleteByWorkbenchId(id);
        workbenchMapper.physicalDeleteById(id);
    }

    @Override
    public List<WorkbenchMineView> mine() {
        AuthenticatedUser user = AuthContext.requireUser();
        List<WorkbenchEntity> resolved = resolveAccessibleWorkbenches(user);
        if (resolved.isEmpty()) {
            return List.of();
        }
        List<Long> ids = resolved.stream().map(WorkbenchEntity::getId).toList();
        List<WorkbenchCardEntity> allCards = cardMapper.selectList(
            new LambdaQueryWrapper<WorkbenchCardEntity>()
                .in(WorkbenchCardEntity::getWorkbenchId, ids)
                .eq(WorkbenchCardEntity::getStatus, ACTIVE)
                .orderByAsc(WorkbenchCardEntity::getSortNo));
        Map<Long, List<WorkbenchCardEntity>> cardsByWorkbench = new LinkedHashMap<>();
        for (WorkbenchCardEntity card : allCards) {
            List<WorkbenchCardEntity> bucket = cardsByWorkbench.get(card.getWorkbenchId());
            if (bucket == null) {
                bucket = new ArrayList<>();
                cardsByWorkbench.put(card.getWorkbenchId(), bucket);
            }
            bucket.add(card);
        }
        Map<String, String> layoutByCode = loadLayouts(user.userId());
        List<WorkbenchMineView> result = new ArrayList<>();
        for (WorkbenchEntity entity : resolved) {
            List<WorkbenchCardEntity> cards = cardsByWorkbench.get(entity.getId());
            List<WorkbenchCardView> views = new ArrayList<>();
            if (cards != null) {
                for (WorkbenchCardEntity card : cards) {
                    views.add(toCardView(card));
                }
            }
            String layoutJson = layoutByCode.get(entity.getWorkbenchCode());
            result.add(new WorkbenchMineView(
                entity.getId(),
                entity.getWorkbenchCode(),
                entity.getWorkbenchName(),
                entity.getDescription(),
                Boolean.TRUE.equals(entity.getIsDefault()),
                entity.getSortNo(),
                views,
                layoutJson == null ? "" : layoutJson));
        }
        return result;
    }

    @Override
    public WorkbenchView getByCodeForCurrentUser(String workbenchCode) {
        if (!StringUtils.hasText(workbenchCode)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "工作台编码不能为空");
        }
        AuthenticatedUser user = AuthContext.requireUser();
        List<WorkbenchEntity> accessible = resolveAccessibleWorkbenches(user);
        for (WorkbenchEntity entity : accessible) {
            if (workbenchCode.equals(entity.getWorkbenchCode())) {
                return toViewWithChildren(entity);
            }
        }
        Long count = workbenchMapper.selectCount(new LambdaQueryWrapper<WorkbenchEntity>()
            .eq(WorkbenchEntity::getWorkbenchCode, workbenchCode));
        if (count == null || count == 0) {
            throw new BusinessException(ResultCode.NOT_FOUND, "工作台不存在:" + workbenchCode);
        }
        throw new BusinessException(ResultCode.FORBIDDEN, "当前账号无权访问该工作台:" + workbenchCode);
    }

    @Override
    @Transactional
    public String saveMyLayout(String workbenchCode, WorkbenchLayoutRequest request) {
        if (!StringUtils.hasText(workbenchCode)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "工作台编码不能为空");
        }
        AuthenticatedUser user = AuthContext.requireUser();
        List<WorkbenchEntity> accessible = resolveAccessibleWorkbenches(user);
        boolean allowed = false;
        for (WorkbenchEntity entity : accessible) {
            if (workbenchCode.equals(entity.getWorkbenchCode())) {
                allowed = true;
                break;
            }
        }
        if (!allowed) {
            throw new BusinessException(ResultCode.FORBIDDEN, "当前账号无权访问该工作台:" + workbenchCode);
        }
        String layoutJson = normalizeLayoutJson(request == null ? null : request.layoutJson());

        WorkbenchUserPrefEntity existing = userPrefMapper.selectOne(
            new LambdaQueryWrapper<WorkbenchUserPrefEntity>()
                .eq(WorkbenchUserPrefEntity::getUserId, user.userId())
                .eq(WorkbenchUserPrefEntity::getWorkbenchCode, workbenchCode));
        if (existing == null) {
            WorkbenchUserPrefEntity entity = new WorkbenchUserPrefEntity();
            entity.setUserId(user.userId());
            entity.setWorkbenchCode(workbenchCode);
            entity.setLayoutJson(layoutJson);
            userPrefMapper.insert(entity);
        } else {
            WorkbenchUserPrefEntity patch = new WorkbenchUserPrefEntity();
            patch.setId(existing.getId());
            patch.setLayoutJson(layoutJson);
            userPrefMapper.updateById(patch);
        }
        return layoutJson;
    }

    // ------------------------------------------------------------------ 解析

    /**
     * 请求期解析当前用户可用工作台：
     * 平台管理员看全部启用工作台；普通用户按角色绑定取并集去重；
     * 没有绑定任何可用工作台时回退到 is_default=1 的全局默认工作台。
     */
    private List<WorkbenchEntity> resolveAccessibleWorkbenches(AuthenticatedUser user) {
        List<WorkbenchEntity> all = workbenchMapper.selectList(
            new LambdaQueryWrapper<WorkbenchEntity>()
                .eq(WorkbenchEntity::getStatus, ACTIVE)
                .orderByAsc(WorkbenchEntity::getSortNo)
                .orderByAsc(WorkbenchEntity::getWorkbenchCode));
        if (user.roles() != null && user.roles().contains(PLATFORM_ADMIN_ROLE)) {
            return all;
        }
        Map<Long, WorkbenchEntity> byId = new LinkedHashMap<>();
        for (WorkbenchEntity entity : all) {
            byId.put(entity.getId(), entity);
        }
        List<WorkbenchEntity> resolved = new ArrayList<>();
        if (user.userId() != null) {
            List<UserRoleRelEntity> userRoles = userRoleRelMapper.selectList(
                new LambdaQueryWrapper<UserRoleRelEntity>()
                    .eq(UserRoleRelEntity::getUserId, user.userId()));
            List<Long> roleIds = new ArrayList<>();
            for (UserRoleRelEntity rel : userRoles) {
                if (rel.getRoleId() != null && !roleIds.contains(rel.getRoleId())) {
                    roleIds.add(rel.getRoleId());
                }
            }
            if (!roleIds.isEmpty()) {
                List<WorkbenchRoleRelEntity> bindings = roleRelMapper.selectList(
                    new LambdaQueryWrapper<WorkbenchRoleRelEntity>()
                        .in(WorkbenchRoleRelEntity::getRoleId, roleIds));
                // 多个角色并集去重；按绑定的 sort_no 排优先级（稳定排序，同号保留查库顺序）
                List<WorkbenchRoleRelEntity> sortedBindings = bindings.stream()
                    .sorted(Comparator.comparingInt(
                        (WorkbenchRoleRelEntity item) -> item.getSortNo() == null ? 100 : item.getSortNo()))
                    .toList();
                Set<Long> seen = new LinkedHashSet<>();
                for (WorkbenchRoleRelEntity binding : sortedBindings) {
                    if (binding.getWorkbenchId() == null || seen.contains(binding.getWorkbenchId())) {
                        continue;
                    }
                    WorkbenchEntity entity = byId.get(binding.getWorkbenchId());
                    if (entity == null) {
                        continue;
                    }
                    seen.add(entity.getId());
                    resolved.add(entity);
                }
            }
        }
        if (!resolved.isEmpty()) {
            return resolved;
        }
        for (WorkbenchEntity entity : all) {
            if (Boolean.TRUE.equals(entity.getIsDefault())) {
                return List.of(entity);
            }
        }
        return List.of();
    }

    private Map<String, String> loadLayouts(Long userId) {
        Map<String, String> result = new LinkedHashMap<>();
        if (userId == null) {
            return result;
        }
        List<WorkbenchUserPrefEntity> rows = userPrefMapper.selectList(
            new LambdaQueryWrapper<WorkbenchUserPrefEntity>()
                .eq(WorkbenchUserPrefEntity::getUserId, userId));
        for (WorkbenchUserPrefEntity row : rows) {
            if (StringUtils.hasText(row.getWorkbenchCode()) && StringUtils.hasText(row.getLayoutJson())) {
                result.put(row.getWorkbenchCode(), row.getLayoutJson());
            }
        }
        return result;
    }

    // ------------------------------------------------------------------ 写侧辅助

    private WorkbenchEntity requireWorkbench(Long id) {
        WorkbenchEntity entity = workbenchMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "工作台不存在:" + id);
        }
        return entity;
    }

    private void assertUniqueCode(String workbenchCode) {
        Long count = workbenchMapper.selectCount(new LambdaQueryWrapper<WorkbenchEntity>()
            .eq(WorkbenchEntity::getWorkbenchCode, workbenchCode.trim()));
        if (count != null && count > 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "工作台编码已存在:" + workbenchCode);
        }
    }

    /** 默认工作台唯一：设置一个默认时清掉其它工作台的 is_default */
    private void clearOtherDefaults(Long exceptId) {
        List<WorkbenchEntity> defaults = workbenchMapper.selectList(
            new LambdaQueryWrapper<WorkbenchEntity>()
                .eq(WorkbenchEntity::getIsDefault, Boolean.TRUE));
        for (WorkbenchEntity item : defaults) {
            if (item.getId() == null || item.getId().equals(exceptId)) {
                continue;
            }
            WorkbenchEntity patch = new WorkbenchEntity();
            patch.setId(item.getId());
            patch.setIsDefault(false);
            workbenchMapper.updateById(patch);
        }
    }

    private void replaceCards(Long workbenchId, List<WorkbenchCardRequest> cards) {
        cardMapper.physicalDeleteByWorkbenchId(workbenchId);
        int index = 0;
        for (WorkbenchCardRequest request : cards) {
            WorkbenchCardEntity entity = new WorkbenchCardEntity();
            entity.setWorkbenchId(workbenchId);
            entity.setCardKey(request.cardKey().trim());
            entity.setCardName(request.cardName().trim());
            entity.setCardType(request.cardType().trim());
            entity.setSpan(defaultSpan(request.span()));
            entity.setConfigJson(normalizeConfigJson(request.configJson()));
            entity.setSortNo(request.sortNo() == null ? index * 10 : request.sortNo());
            entity.setStatus(StringUtils.hasText(request.status()) ? request.status() : ACTIVE);
            entity.setRemark(request.remark());
            cardMapper.insert(entity);
            index++;
        }
    }

    private void replaceRoles(Long workbenchId, List<Long> roleIds) {
        roleRelMapper.physicalDeleteByWorkbenchId(workbenchId);
        if (roleIds == null) {
            return;
        }
        Set<Long> seen = new LinkedHashSet<>();
        int index = 0;
        for (Long roleId : roleIds) {
            if (roleId == null || seen.contains(roleId)) {
                continue;
            }
            seen.add(roleId);
            WorkbenchRoleRelEntity entity = new WorkbenchRoleRelEntity();
            entity.setWorkbenchId(workbenchId);
            entity.setRoleId(roleId);
            entity.setSortNo(index * 10);
            roleRelMapper.insert(entity);
            index++;
        }
    }

    // ------------------------------------------------------------------ 校验

    private void validateStatus(String status) {
        if (!StringUtils.hasText(status) || !STATUSES.contains(status)) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "工作台状态不支持:" + status + ",可选值 " + STATUSES);
        }
    }

    private void validateCode(String code) {
        if (!StringUtils.hasText(code) || !CODE_PATTERN.matcher(code.trim()).matches()) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "工作台编码不合法:" + code + ",仅支持小写字母、数字和中划线");
        }
    }

    private void validateCards(List<WorkbenchCardRequest> cards, Long workbenchId) {
        if (cards == null) {
            return;
        }
        Set<String> keys = new LinkedHashSet<>();
        int i = 0;
        for (WorkbenchCardRequest card : cards) {
            if (card == null) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "cards[" + i + "] 不能为空");
            }
            String cardKey = card.cardKey() == null ? null : card.cardKey().trim();
            if (!StringUtils.hasText(cardKey) || !CODE_PATTERN.matcher(cardKey).matches()) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "cards[" + i + "] 的卡片键不合法:" + card.cardKey()
                        + ",仅支持小写字母、数字和中划线");
            }
            if (keys.contains(cardKey)) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "卡片键在同一工作台内不能重复:" + cardKey);
            }
            keys.add(cardKey);
            if (!StringUtils.hasText(card.cardName()) || card.cardName().isBlank()) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "cards[" + i + "] 的卡片名称不能为空");
            }
            if (!StringUtils.hasText(card.cardType()) || card.cardType().isBlank()) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "cards[" + i + "] 的卡片类型不能为空");
            }
            String span = defaultSpan(card.span());
            if (!SPANS.contains(span)) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "cards[" + i + "] 的宽度档不支持:" + card.span() + ",可选值 " + SPANS);
            }
            if (StringUtils.hasText(card.status()) && !STATUSES.contains(card.status())) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "cards[" + i + "] 的状态不支持:" + card.status() + ",可选值 " + STATUSES);
            }
            validateCardConfig(i, card.configJson());
            i++;
        }
    }

    /**
     * 校验卡片配置：必须是 JSON 对象；data.mode 只能是 none/request/adapter，
     * request 的接口路径必须是站内相对路径，adapter 必须给名字。
     */
    private void validateCardConfig(int index, String configJson) {
        String label = "cards[" + index + "].configJson ";
        JsonNode root;
        try {
            root = objectMapper.readTree(StringUtils.hasText(configJson) ? configJson : "{}");
        } catch (JsonProcessingException exception) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                label + "不是合法的 JSON:" + exception.getOriginalMessage());
        }
        if (root == null || !root.isObject()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, label + "必须是 JSON 对象");
        }
        JsonNode data = root.get("data");
        if (data == null || data.isNull()) {
            return;
        }
        if (!data.isObject()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, label + "的 data 必须是 JSON 对象");
        }
        String mode = textOf(data, "mode");
        if (mode == null) {
            mode = "none";
        }
        if (!DATA_MODES.contains(mode)) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                label + "的 data.mode 不支持:" + mode + ",可选值 " + DATA_MODES);
        }
        if ("request".equals(mode)) {
            String endpointe = textOf(data, "endpointe");
            if (endpointe == null) {
                endpointe = textOf(data, "endpoint");
            }
            if (endpointe == null || !endpointe.startsWith("/") || endpointe.startsWith("//")) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    label + "的 data.endpoint 必须是以 / 开头的站内相对路径");
            }
            String method = textOf(data, "method");
            if (StringUtils.hasText(method) && !METHODS.contains(method.toUpperCase())) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    label + "的 data.method 不支持:" + method + ",可选值 " + METHODS);
            }
        } else if ("adapter".equals(mode)) {
            String adapter = textOf(data, "adapter");
            if (!StringUtils.hasText(adapter)) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    label + "的 data.adapter 不能为空");
            }
        }
    }

    private String normalizeConfigJson(String configJson) {
        return StringUtils.hasText(configJson) ? configJson.trim() : "{}";
    }

    private String normalizeLayoutJson(String layoutJson) {
        if (!StringUtils.hasText(layoutJson) || layoutJson.isBlank()) {
            return "{}";
        }
        String layoutText = layoutJson.trim();
        if (layoutText.length() > 60000) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "布局配置过大,请缩小卡片数量或恢复默认");
        }
        JsonNode root;
        try {
            root = objectMapper.readTree(layoutText);
        } catch (JsonProcessingException exception) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "布局不是合法的 JSON:" + exception.getOriginalMessage());
        }
        if (root == null || !root.isObject()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "布局必须是 JSON 对象");
        }
        validateKeyArray(root.get("order"), "order");
        validateKeyArray(root.get("hidden"), "hidden");
        return layoutText;
    }

    private void validateKeyArray(JsonNode node, String label) {
        if (node == null || node.isNull()) {
            return;
        }
        if (!node.isArray()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "布局的 " + label + " 必须是字符串数组");
        }
        for (int i = 0; i < node.size(); i++) {
            JsonNode item = node.get(i);
            if (item == null || !item.isTextual() || item.asText().isBlank()) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "布局的 " + label + "[" + i + "] 必须是非空卡片键");
            }
        }
    }

    private String defaultSpan(String span) {
        return StringUtils.hasText(span) ? span.trim() : DEFAULT_SPAN;
    }

    private String textOf(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value != null && value.isTextual() ? value.asText() : null;
    }

    // ------------------------------------------------------------------ 视图组装

    private WorkbenchView toViewWithChildren(WorkbenchEntity entity) {
        List<WorkbenchCardEntity> cards = cardMapper.selectList(
            new LambdaQueryWrapper<WorkbenchCardEntity>()
                .eq(WorkbenchCardEntity::getWorkbenchId, entity.getId())
                .orderByAsc(WorkbenchCardEntity::getSortNo));
        List<WorkbenchCardView> cardViews = new ArrayList<>();
        for (WorkbenchCardEntity card : cards) {
            cardViews.add(toCardView(card));
        }
        List<WorkbenchRoleRelEntity> bindings = roleRelMapper.selectList(
            new LambdaQueryWrapper<WorkbenchRoleRelEntity>()
                .eq(WorkbenchRoleRelEntity::getWorkbenchId, entity.getId())
                .orderByAsc(WorkbenchRoleRelEntity::getSortNo));
        List<Long> roleIds = new ArrayList<>();
        for (WorkbenchRoleRelEntity binding : bindings) {
            if (binding.getRoleId() != null) {
                roleIds.add(binding.getRoleId());
            }
        }
        return new WorkbenchView(
            entity.getId(),
            entity.getWorkbenchCode(),
            entity.getWorkbenchName(),
            entity.getDescription(),
            Boolean.TRUE.equals(entity.getIsDefault()),
            entity.getStatus(),
            entity.getSortNo(),
            entity.getRemark(),
            cardViews,
            roleIds);
    }

    private WorkbenchCardView toCardView(WorkbenchCardEntity card) {
        return new WorkbenchCardView(
            card.getId(),
            card.getWorkbenchId(),
            card.getCardKey(),
            card.getCardName(),
            card.getCardType(),
            card.getSpan(),
            card.getConfigJson(),
            card.getSortNo(),
            card.getStatus(),
            card.getRemark());
    }
}
