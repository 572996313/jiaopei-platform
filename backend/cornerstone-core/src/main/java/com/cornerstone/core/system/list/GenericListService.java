package com.cornerstone.core.system.list;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cornerstone.core.auth.context.AuthContext;
import com.cornerstone.core.auth.context.AuthenticatedUser;
import com.cornerstone.core.auth.scope.DataScopeApplier;
import com.cornerstone.core.auth.scope.OrgScopeSupport;
import com.cornerstone.core.common.api.PageResult;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.common.model.ListQuery;
import com.cornerstone.core.common.model.QueryConditionSupport;
import com.cornerstone.core.common.model.QueryDefinition;
import com.cornerstone.core.common.security.SensitiveCipher;
import com.cornerstone.core.common.security.SensitiveDisplayContext;
import com.cornerstone.core.common.security.SensitiveField;
import com.cornerstone.core.common.security.SensitiveRevealSupport;
import com.cornerstone.core.common.web.ExternalIdParser;
import com.cornerstone.core.system.dto.GenericListConditionQuery;
import com.cornerstone.core.system.dto.GenericListPageQuery;
import com.cornerstone.core.system.dto.GenericListRevealRequest;
import com.cornerstone.core.system.dto.GenericListRevealResult;
import com.cornerstone.core.system.dto.ListConfigView;
import com.cornerstone.core.system.feature.FeatureEndpointCatalog;
import com.cornerstone.core.system.feature.FeaturePermissionCache;
import com.cornerstone.core.system.feature.GenericListHandlers;
import com.cornerstone.core.system.service.ListConfigService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.lang.reflect.Field;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * 通用单表列表查询：分页走 /page，全量数组走 /list，查询语义全部来自
 * {@code sys_list_config}（query_table / data_scope_resource_key / query_meta_json）。
 *
 * <p>能力边界由查询定义决定，两条取数通道同构：已注册实体走 {@code QueryDefinition.open}
 * + Mapper；sys_dynamic_table 登记的只读视图走 {@code QueryDefinition.fromSchema}
 * + {@link SchemaListGateway}（零代码，无需实体）。客户端字段名只当白名单键，
 * 列名永远由实体元数据或 INFORMATION_SCHEMA 登记事实推导；固定过滤、数据范围与
 * 前置校验 hook 先于客户端 conditions 生效，conditions 只能收窄。关键字匹配字段由
 * 列表配置显式声明（配置即事实源，代码只做明确禁止），复杂联表/聚合语义不强行
 * 配置化——连表语义由视图承载，继续留在业务接口里。</p>
 */
@Service
public class GenericListService {

    private final ListConfigService listConfigService;
    private final ListQueryEntityRegistry entityRegistry;
    private final DataScopeApplier dataScopeApplier;
    private final Map<String, ListQueryGuard> guards;
    private final ObjectMapper objectMapper;
    private final FeaturePermissionCache permissionCache;
    private final List<LegacyListRevealProvider> legacyRevealProviders;
    private final FeatureEndpointCatalog endpointCatalog;

    public GenericListService(ListConfigService listConfigService,
                              ListQueryEntityRegistry entityRegistry,
                              DataScopeApplier dataScopeApplier,
                              List<ListQueryGuard> guardList,
                              ObjectMapper objectMapper,
                              FeaturePermissionCache permissionCache,
                              List<LegacyListRevealProvider> legacyRevealProviders,
                              FeatureEndpointCatalog endpointCatalog) {
        this.listConfigService = listConfigService;
        this.entityRegistry = entityRegistry;
        this.dataScopeApplier = dataScopeApplier;
        this.objectMapper = objectMapper;
        this.permissionCache = permissionCache;
        this.legacyRevealProviders = legacyRevealProviders == null ? List.of() : List.copyOf(legacyRevealProviders);
        this.endpointCatalog = endpointCatalog;
        Map<String, ListQueryGuard> merged = new LinkedHashMap<>();
        if (guardList != null) {
            for (ListQueryGuard guard : guardList) {
                if (guard == null) {
                    continue;
                }
                String key = guard.key();
                if (key == null || key.isBlank()) {
                    throw new IllegalStateException("通用列表前置校验 hook 缺少 key："
                        + guard.getClass().getName());
                }
                ListQueryGuard previous = merged.putIfAbsent(key, guard);
                if (previous != null) {
                    throw new IllegalStateException("通用列表前置校验 hook 重复：" + key);
                }
            }
        }
        this.guards = Map.copyOf(merged);
    }

    public PageResult<Object> page(String resourceCode, GenericListPageQuery query) {
        return page(resourceCode, query, Map.of());
    }

    public PageResult<Object> page(String resourceCode, GenericListPageQuery query,
                                   Map<String, String> requestParams) {
        GenericListPageQuery effective = query == null ? new GenericListPageQuery() : query;
        Resource resource = resolve(resourceCode);
        if (!resource.paged()) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "列表资源 " + resourceCode + " 配置为全量模式，请调用 /list 接口");
        }
        QueryParams params = new QueryParams(effective,
            mergeParams(requestParams, effective.getInstitutionId(), effective.getStatus()),
            effective.getKeyword(), effective.getAggregates());
        QueryWrapper<Object> wrapper = buildBase(resource, params);
        if (wrapper == null) {
            return new PageResult<>(List.of(), 0, effective.getPage(), effective.getPageSize(), null);
        }
        // conditions + 排序（客户端白名单 / 配置默认序 / 主键稳定列）一次应用
        resource.definition().apply(wrapper, effective);
        Page<Object> page = effective.toPage();
        if (resource.hasGateway()) {
            // schema 通道：网关执行带别名清单的裸 SELECT；分页拦截器对同一 Page 实例
            // 填充 records（行是驼峰键的 Map）与 total，PageResult 口径与实体通道一致
            resource.gateway().selectPage(castPage(page), wrapper);
        } else {
            resource.mapper().selectPage(page, wrapper);
        }
        Map<String, Object> aggregates = aggregates(resource, params);
        return PageResult.of(page, page.getRecords(), aggregates);
    }

    @SuppressWarnings("unchecked")
    private static Page<Map<String, Object>> castPage(Page<Object> page) {
        return (Page<Map<String, Object>>) (Page<?>) page;
    }

    public List<Object> list(String resourceCode, GenericListConditionQuery query) {
        return list(resourceCode, query, Map.of());
    }

    public List<Object> list(String resourceCode, GenericListConditionQuery query,
                             Map<String, String> requestParams) {
        GenericListConditionQuery effective = query == null ? new GenericListConditionQuery() : query;
        Resource resource = resolve(resourceCode);
        if (resource.paged()) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "列表资源 " + resourceCode + " 配置为分页模式，请调用 /page 接口");
        }
        QueryParams params = new QueryParams(effective,
            mergeParams(requestParams, effective.getInstitutionId(), effective.getStatus()),
            effective.getKeyword(), null);
        QueryWrapper<Object> wrapper = buildBase(resource, params);
        if (wrapper == null) {
            return List.of();
        }
        resource.definition().apply(wrapper, effective);
        if (resource.hasGateway()) {
            return new java.util.ArrayList<>(resource.gateway().selectList(wrapper));
        }
        return resource.mapper().selectList(wrapper);
    }

    /**
     * 查看某行某敏感字段的明文（小眼睛）。访问控制三层：
     * <ol>
     *   <li>必须具备 sensitive-reveal 系统能力（平台管理员直通）；</li>
     *   <li>必须仍有该列表资源的页面功能访问权，不能借查看接口越权读别的列表；</li>
     *   <li>取行时复用与列表相同的固定过滤、前置校验与数据范围，且只返回声明了加密存储的字段。</li>
     * </ol>
     */
    public GenericListRevealResult reveal(String resourceCode, GenericListRevealRequest request,
                                          Map<String, String> requestParams) {
        if (!SensitiveRevealSupport.canRevealCurrentUser()) {
            throw new BusinessException(ResultCode.FORBIDDEN, "未授权查看敏感字段明文");
        }
        // 明文查看接口不是列表取数，不能沿用同请求里（若有）的展示覆盖
        SensitiveDisplayContext.setOverrides(Map.of());
        if (request == null || !StringUtils.hasText(request.field())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "要查看的字段名不能为空");
        }
        if (!StringUtils.hasText(resourceCode)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "列表资源编码不能为空");
        }
        ListConfigView config = listConfigService.getByResourceCode(resourceCode.trim());
        if (config == null) {
            throw new BusinessException(ResultCode.NOT_FOUND,
                "列表资源不存在或已停用：" + resourceCode);
        }
        SensitiveDisplayContext.markResourceResolved(config.resourceCode());
        String fieldName = request.field().trim();
        if (!StringUtils.hasText(config.queryTable())) {
            return revealLegacy(config, fieldName, request, requestParams);
        }
        Resource resource = resolve(resourceCode);
        // 查看明文不是列表取数，不让 resolve 挂上的展示覆盖残留
        SensitiveDisplayContext.setOverrides(Map.of());
        assertListAccess(resource.config().resourceCode().trim(), resource.paged());
        Field field = findField(resource.definition().entityType(), fieldName);
        SensitiveField sensitive = field == null ? null : field.getAnnotation(SensitiveField.class);
        if (sensitive == null || sensitive.storage() != SensitiveField.Storage.ENCRYPT) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "字段不支持查看明文：" + fieldName);
        }
        Long id = ExternalIdParser.parseRequired(request.id(), "id");
        Map<String, String> params = mergeRevealParams(request, requestParams);
        QueryParams queryParams = new QueryParams(new GenericListPageQuery(),
            params, null, null);
        QueryWrapper<Object> wrapper = buildBase(resource, queryParams);
        if (wrapper == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "记录不存在或不在当前列表可见范围内");
        }
        wrapper.eq(resource.definition().column("id"), id);
        Object row = resource.mapper().selectOne(wrapper);
        if (row == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "记录不存在或不在当前列表可见范围内");
        }
        return readRevealValue(field, fieldName, row);
    }

    /** 旧版列表资源（未配置通用查询表）的查看明文：由模块提供者按相同范围约束取行。 */
    private GenericListRevealResult revealLegacy(ListConfigView config, String fieldName,
                                                 GenericListRevealRequest request,
                                                 Map<String, String> requestParams) {
        String resourceCode = config.resourceCode().trim();
        LegacyListRevealProvider provider = legacyRevealProviders.stream()
            .filter(item -> item.supports(resourceCode))
            .findFirst()
            .orElseThrow(() -> new BusinessException(ResultCode.BAD_REQUEST,
                "列表资源暂不支持查看明文：" + resourceCode));
        assertLegacyListAccess(config);
        Field field = findField(provider.entityType(resourceCode), fieldName);
        SensitiveField sensitive = field == null ? null : field.getAnnotation(SensitiveField.class);
        if (sensitive == null || sensitive.storage() != SensitiveField.Storage.ENCRYPT) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "字段不支持查看明文：" + fieldName);
        }
        Long id = ExternalIdParser.parseRequired(request.id(), "id");
        Map<String, String> params = mergeRevealParams(request, requestParams);
        Object row = provider.loadVisibleRow(resourceCode, id, params);
        if (row == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "记录不存在或不在当前列表可见范围内");
        }
        return readRevealValue(field, fieldName, row);
    }

    private GenericListRevealResult readRevealValue(Field field, String fieldName, Object row) {
        try {
            field.setAccessible(true);
            Object raw = field.get(row);
            String value = raw == null ? null : SensitiveCipher.current().decrypt(raw.toString());
            return new GenericListRevealResult(fieldName, value);
        } catch (IllegalAccessException exception) {
            throw new IllegalStateException("读取敏感字段失败：" + fieldName, exception);
        }
    }

    /** 旧版列表资源的访问权：按配置 endpoint 找到对应 GET 接口绑定的页面功能，与列表接口同口径。 */
    private void assertLegacyListAccess(ListConfigView config) {
        AuthenticatedUser user = AuthContext.currentUser()
            .orElseThrow(() -> new BusinessException(ResultCode.FORBIDDEN, "未获取到登录认证信息"));
        if (SensitiveRevealSupport.isPlatformAdmin(user.roles())) {
            return;
        }
        if (user.featureIds() == null) {
            throw new BusinessException(ResultCode.FORBIDDEN, "登录会话早于页面功能上线，请重新登录后再操作");
        }
        String endpoint = config.endpoint();
        String path = endpoint == null ? null
            : (endpoint.startsWith("/api/") ? endpoint : "/api/" + endpoint);
        Set<String> handlerKeys = endpointCatalog == null || path == null
            ? Set.of() : endpointCatalog.handlerKeysForPath("GET", path);
        Set<Long> bound = new LinkedHashSet<>();
        if (permissionCache != null) {
            for (String handlerKey : handlerKeys) {
                bound.addAll(permissionCache.boundFeatureIds(handlerKey));
            }
        }
        if (bound.isEmpty()) {
            throw new BusinessException(ResultCode.FORBIDDEN,
                "该列表资源尚未绑定页面功能，请联系管理员在「页面功能」中配置接口绑定");
        }
        if (user.featureIds().stream().noneMatch(bound::contains)) {
            throw new BusinessException(ResultCode.FORBIDDEN, "未授权访问该列表资源");
        }
    }

    private Map<String, String> mergeRevealParams(GenericListRevealRequest reveal,
                                                  Map<String, String> requestParams) {
        Map<String, String> merged = new LinkedHashMap<>();
        if (reveal.params() != null) {
            reveal.params().forEach((name, value) -> {
                if (StringUtils.hasText(name) && value != null) {
                    merged.put(name.trim(), value);
                }
            });
        }
        if (requestParams != null) {
            requestParams.forEach((name, value) -> {
                if (StringUtils.hasText(name) && value != null) {
                    merged.put(name, value);
                }
            });
        }
        if (StringUtils.hasText(reveal.institutionId())) {
            merged.put("institutionId", reveal.institutionId());
        }
        if (StringUtils.hasText(reveal.status())) {
            merged.put("status", reveal.status());
        }
        return merged;
    }

    private void assertListAccess(String resourceCode, boolean paged) {
        AuthenticatedUser user = AuthContext.currentUser()
            .orElseThrow(() -> new BusinessException(ResultCode.FORBIDDEN, "未获取到登录认证信息"));
        if (SensitiveRevealSupport.isPlatformAdmin(user.roles())) {
            return;
        }
        if (user.featureIds() == null) {
            throw new BusinessException(ResultCode.FORBIDDEN, "登录会话早于页面功能上线，请重新登录后再操作");
        }
        String handlerKey = paged ? GenericListHandlers.PAGE_HANDLER_KEY : GenericListHandlers.LIST_HANDLER_KEY;
        Set<Long> bound = permissionCache == null
            ? Set.of() : permissionCache.boundFeatureIds(handlerKey, resourceCode);
        if (bound.isEmpty()) {
            throw new BusinessException(ResultCode.FORBIDDEN,
                "该列表资源尚未绑定页面功能，请联系管理员在「页面功能」中配置列表资源绑定");
        }
        if (user.featureIds().stream().noneMatch(bound::contains)) {
            throw new BusinessException(ResultCode.FORBIDDEN, "未授权访问该列表资源");
        }
    }

    private static Field findField(Class<?> type, String name) {
        for (Class<?> current = type; current != null && current != Object.class;
             current = current.getSuperclass()) {
            try {
                return current.getDeclaredField(name);
            } catch (NoSuchFieldException ignored) {
                // 继续向父类查找
            }
        }
        return null;
    }

    /** 解析列表配置里的敏感展示覆盖；供旧版列表接口按同一口径复用。 */
    public static Map<String, SensitiveField.Display> parseSensitiveDisplayOverrides(
            String columnsJson, ObjectMapper objectMapper) {
        Map<String, SensitiveField.Display> overrides = new LinkedHashMap<>();
        if (StringUtils.hasText(columnsJson)) {
            try {
                JsonNode columns = objectMapper.readTree(columnsJson);
                if (columns != null && columns.isArray()) {
                    for (JsonNode column : columns) {
                        if (column == null || !column.isObject()) {
                            continue;
                        }
                        String prop = column.path("prop").asText("");
                        String display = column.path("sensitiveDisplay").asText("");
                        if (prop.isBlank() || display.isBlank()) {
                            continue;
                        }
                        try {
                            overrides.put(prop.trim(),
                                SensitiveField.Display.valueOf(display.trim().toUpperCase(java.util.Locale.ROOT)));
                        } catch (IllegalArgumentException ignored) {
                            // 非法值由保存校验拦截；历史脏数据按未配置处理
                        }
                    }
                }
            } catch (Exception exception) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "列表配置 columns_json 不是合法的 JSON：" + exception.getMessage());
            }
        }
        return overrides;
    }

    private Resource resolve(String resourceCode) {
        if (!StringUtils.hasText(resourceCode)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "列表资源编码不能为空");
        }
        ListConfigView config = listConfigService.getByResourceCode(resourceCode.trim());
        if (config == null) {
            throw new BusinessException(ResultCode.NOT_FOUND,
                "列表资源不存在或已停用：" + resourceCode);
        }
        if (!StringUtils.hasText(config.queryTable())) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "列表资源未配置通用查询表：" + resourceCode);
        }
        SensitiveDisplayContext.markResourceResolved(config.resourceCode());
        SensitiveDisplayContext.setOverrides(
            parseSensitiveDisplayOverrides(config.columnsJson(), objectMapper));
        ListQueryEntityRegistry.Entry entry = entityRegistry.require(config.queryTable().trim());
        // 双通道：实体走 QueryDefinition.open；只读视图（零代码）走 fromSchema，
        // 查询能力（白名单/条件/排序/关键字）两条通道同构，下游无感知
        QueryDefinition<Object> definition = entry.gateway() != null
            ? QueryDefinition.fromSchema(entry.table(), entry.schemaColumns())
            : QueryDefinition.open(entry.entityType());
        ListQueryMeta meta = ListQueryMeta.parse(config.queryMetaJson(), objectMapper);
        if (!meta.defaultSorts().isEmpty()) {
            QueryDefinition.SortKey[] keys = meta.defaultSorts().stream()
                .map(sort -> new QueryDefinition.SortKey(sort.field(), sort.ascending()))
                .toArray(QueryDefinition.SortKey[]::new);
            definition = definition.defaultSorts(keys);
        }
        return new Resource(config, meta, definition, entry.mapper(), entry.gateway(),
            parsePaged(config.pageJson()),
            parseConfiguredKeywordFields(config.queryJson(), objectMapper));
    }

    /**
     * 从列表配置 {@code query_json} 里解析 {@code field=keyword} 控件声明的关键字匹配字段
     * （{@code keywordFields} 数组）。配置即事实源：没配就是空列表，关键字不生效；
     * 字段合法性由 {@link QueryDefinition#applyConfiguredKeyword} 按禁止清单在查询期校验。
     */
    private static List<String> parseConfiguredKeywordFields(String queryJson, ObjectMapper mapper) {
        if (!StringUtils.hasText(queryJson)) {
            return List.of();
        }
        JsonNode root;
        try {
            root = mapper.readTree(queryJson);
        } catch (Exception exception) {
            // 与历史口径一致：query_json 结构问题在保存时已拦，运行期按空配置处理不拖垮列表
            return List.of();
        }
        if (root == null || !root.isArray()) {
            return List.of();
        }
        for (JsonNode item : root) {
            if (item == null || !item.isObject()
                || !"keyword".equals(item.path("field").asText(""))) {
                continue;
            }
            JsonNode fields = item.get("keywordFields");
            if (fields == null || !fields.isArray() || fields.isEmpty()) {
                return List.of();
            }
            List<String> result = new java.util.ArrayList<>(fields.size());
            for (JsonNode field : fields) {
                if (field != null && field.isTextual() && !field.asText().isBlank()) {
                    result.add(field.asText().trim());
                }
            }
            return result;
        }
        return List.of();
    }

    /**
     * 固定过滤 → 前置校验 hook → 数据范围 → 关键字；不包含客户端 conditions 与排序。
     * 返回 null 表示 hook 判定结果必为空，调用方直接返回空结果。
     */
    private QueryWrapper<Object> buildBase(Resource resource, QueryParams params) {
        QueryDefinition<Object> definition = resource.definition();
        QueryWrapper<Object> wrapper = definition.newWrapper();
        ListQueryContext context = new ListQueryContext(resource.config().resourceCode(),
            resource.config(), definition, wrapper, params.params(), params.keyword());
        for (ListQueryMeta.FixedFilter filter : resource.meta().fixedFilters()) {
            applyFixedFilter(wrapper, definition, filter, context);
        }
        String preGuard = resource.meta().preGuard();
        if (StringUtils.hasText(preGuard)) {
            ListQueryGuard guard = guards.get(preGuard);
            if (guard == null) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "列表资源 " + resource.config().resourceCode()
                        + " 引用了未注册的前置校验 hook：" + preGuard);
            }
            if (!guard.apply(context)) {
                return null;
            }
        }
        if (StringUtils.hasText(resource.config().dataScopeResourceKey())) {
            dataScopeApplier.apply(wrapper, resource.config().dataScopeResourceKey().trim());
        }
        // 关键字是配置驱动的：query_json 里 field=keyword 控件的 keywordFields 声明匹配字段，
        // 配置了什么就匹配什么，代码只做明确禁止（见 QueryDefinition.applyConfiguredKeyword）；
        // 配置未声明 keywordFields 时关键字不生效，请求参数不再参与匹配字段的选择
        definition.applyConfiguredKeyword(wrapper, params.keyword(),
            resource.configuredKeywordFields());
        return wrapper;
    }

    private void applyFixedFilter(QueryWrapper<Object> wrapper,
                                  QueryDefinition<Object> definition,
                                  ListQueryMeta.FixedFilter filter,
                                  ListQueryContext context) {
        if (filter.orgScope()) {
            Long requested = ExternalIdParser.parseOptional(context.param("institutionId"), "institutionId");
            Long resolved = OrgScopeSupport.resolveForQuery(requested, filter.subject());
            if (resolved != null) {
                wrapper.eq(definition.column("institutionId"), resolved);
            }
            return;
        }
        if (filter.paramEq()) {
            String raw = context.param(filter.param());
            if (!StringUtils.hasText(raw)) {
                return;
            }
            String column = definition.column(filter.field());
            if ("LONG".equals(filter.valueType())) {
                Long value = ExternalIdParser.parseOptional(raw, filter.param());
                if (value != null) {
                    wrapper.eq(column, value);
                }
            } else {
                wrapper.eq(column, raw.trim());
            }
            return;
        }
        throw new IllegalStateException("不支持的固定过滤类型：" + filter.type());
    }

    private Map<String, Object> aggregates(Resource resource, QueryParams params) {
        List<QueryDefinition.AggregateSpec> specs =
            resource.definition().parseAggregates(params.aggregates());
        if (specs.isEmpty()) {
            return null;
        }
        QueryWrapper<Object> wrapper = buildBase(resource, params);
        if (wrapper == null) {
            Map<String, Object> empty = new LinkedHashMap<>();
            for (QueryDefinition.AggregateSpec spec : specs) {
                empty.put(spec.field(), null);
            }
            return empty;
        }
        QueryConditionSupport.apply(wrapper, params.query().getConditions(),
            resource.definition().conditionSpecs());
        List<Map<String, Object>> rows;
        if (resource.hasGateway()) {
            // schema 通道：SELECT 片段由服务端按白名单聚合规格生成，走网关裸 SELECT
            rows = resource.gateway().selectAggregates(wrapper, aggregateFragment(specs));
        } else {
            resource.definition().applyAggregates(wrapper, specs);
            rows = resource.mapper().selectMaps(wrapper);
        }
        Map<String, Object> row = rows.isEmpty() || rows.get(0) == null ? Map.of() : rows.get(0);
        Map<String, Object> result = new LinkedHashMap<>();
        for (QueryDefinition.AggregateSpec spec : specs) {
            result.put(spec.field(), row.get(spec.alias()));
        }
        return result;
    }

    /**
     * 把已校验的聚合规格拼成 SELECT 片段（{@code SUM(col) AS agg_0, …}），
     * 与 {@link QueryDefinition#applyAggregates} 同一拼装口径——op 与别名已在
     * parseAggregates 收敛为白名单词表与服务端别名，列名来自查询定义元数据。
     */
    private static String aggregateFragment(List<QueryDefinition.AggregateSpec> specs) {
        return specs.stream()
            .map(spec -> spec.op().toUpperCase(java.util.Locale.ROOT)
                + "(" + spec.column() + ") AS " + spec.alias())
            .collect(java.util.stream.Collectors.joining(", "));
    }

    /**
     * 合并控制器透传的原始请求参数与底座 DTO 字段（institutionId / status），
     * 供 ORG_SCOPE / PARAM_EQ 固定过滤与业务 hook 读取。
     */
    private Map<String, String> mergeParams(Map<String, String> requestParams,
                                            String institutionId, String status) {
        Map<String, String> merged = new LinkedHashMap<>();
        if (requestParams != null) {
            requestParams.forEach((name, value) -> {
                if (StringUtils.hasText(name) && value != null) {
                    merged.put(name, value);
                }
            });
        }
        if (institutionId != null) {
            merged.put("institutionId", institutionId);
        }
        if (status != null) {
            merged.put("status", status);
        }
        return merged;
    }

    private boolean parsePaged(String pageJson) {
        if (pageJson == null || pageJson.isBlank()) {
            return true;
        }
        try {
            JsonNode root = objectMapper.readTree(pageJson);
            if (root != null && root.isObject()) {
                JsonNode paged = root.get("paged");
                if (paged != null && paged.isBoolean()) {
                    return paged.asBoolean();
                }
            }
            return true;
        } catch (Exception exception) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "列表配置 pageJson 不是合法的 JSON：" + exception.getMessage());
        }
    }

    private record Resource(ListConfigView config,
                            ListQueryMeta meta,
                            QueryDefinition<Object> definition,
                            BaseMapper<Object> mapper,
                            SchemaListGateway gateway,
                            boolean paged,
                            List<String> configuredKeywordFields) {

        /** 取数通道互斥：实体通道 mapper 非空，schema 通道 gateway 非空 */
        boolean hasGateway() {
            return gateway != null;
        }
    }

    private record QueryParams(ListQuery query,
                               Map<String, String> params,
                               String keyword,
                               String aggregates) {
    }
}
