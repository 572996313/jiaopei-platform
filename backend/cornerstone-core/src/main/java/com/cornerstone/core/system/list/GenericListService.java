package com.cornerstone.core.system.list;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cornerstone.core.auth.scope.DataScopeApplier;
import com.cornerstone.core.auth.scope.OrgScopeSupport;
import com.cornerstone.core.common.api.PageResult;
import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.common.model.ListQuery;
import com.cornerstone.core.common.model.QueryConditionSupport;
import com.cornerstone.core.common.model.QueryDefinition;
import com.cornerstone.core.common.web.ExternalIdParser;
import com.cornerstone.core.system.dto.GenericListConditionQuery;
import com.cornerstone.core.system.dto.GenericListPageQuery;
import com.cornerstone.core.system.dto.ListConfigView;
import com.cornerstone.core.system.service.ListConfigService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
 * <p>能力边界由实体 {@code QueryDefinition.open} 决定：客户端字段名只当白名单键，
 * 列名永远由实体元数据推导；固定过滤、数据范围与前置校验 hook 先于客户端 conditions
 * 生效，conditions 只能收窄。复杂联表/聚合语义不强行配置化，继续留在业务接口里。</p>
 */
@Service
public class GenericListService {

    private final ListConfigService listConfigService;
    private final ListQueryEntityRegistry entityRegistry;
    private final DataScopeApplier dataScopeApplier;
    private final Map<String, ListQueryGuard> guards;
    private final ObjectMapper objectMapper;

    public GenericListService(ListConfigService listConfigService,
                              ListQueryEntityRegistry entityRegistry,
                              DataScopeApplier dataScopeApplier,
                              List<ListQueryGuard> guardList,
                              ObjectMapper objectMapper) {
        this.listConfigService = listConfigService;
        this.entityRegistry = entityRegistry;
        this.dataScopeApplier = dataScopeApplier;
        this.objectMapper = objectMapper;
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
            effective.getKeyword(), effective.getKeywordFields(), effective.getAggregates());
        QueryWrapper<Object> wrapper = buildBase(resource, params);
        if (wrapper == null) {
            return new PageResult<>(List.of(), 0, effective.getPage(), effective.getPageSize(), null);
        }
        // conditions + 排序（客户端白名单 / 配置默认序 / 主键稳定列）一次应用
        resource.definition().apply(wrapper, effective);
        Page<Object> page = effective.toPage();
        resource.mapper().selectPage(page, wrapper);
        Map<String, Object> aggregates = aggregates(resource, params);
        return PageResult.of(page, page.getRecords(), aggregates);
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
            effective.getKeyword(), effective.getKeywordFields(), null);
        QueryWrapper<Object> wrapper = buildBase(resource, params);
        if (wrapper == null) {
            return List.of();
        }
        resource.definition().apply(wrapper, effective);
        return resource.mapper().selectList(wrapper);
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
        ListQueryEntityRegistry.Entry entry = entityRegistry.require(config.queryTable().trim());
        QueryDefinition<Object> definition = QueryDefinition.open(entry.entityType());
        ListQueryMeta meta = ListQueryMeta.parse(config.queryMetaJson(), objectMapper);
        if (!meta.defaultSorts().isEmpty()) {
            QueryDefinition.SortKey[] keys = meta.defaultSorts().stream()
                .map(sort -> new QueryDefinition.SortKey(sort.field(), sort.ascending()))
                .toArray(QueryDefinition.SortKey[]::new);
            definition = definition.defaultSorts(keys);
        }
        return new Resource(config, meta, definition, entry.mapper(), parsePaged(config.pageJson()));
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
        definition.applyKeyword(wrapper, params.keyword(), params.keywordFields());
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
        resource.definition().applyAggregates(wrapper, specs);
        List<Map<String, Object>> rows = resource.mapper().selectMaps(wrapper);
        Map<String, Object> row = rows.isEmpty() || rows.get(0) == null ? Map.of() : rows.get(0);
        Map<String, Object> result = new LinkedHashMap<>();
        for (QueryDefinition.AggregateSpec spec : specs) {
            result.put(spec.field(), row.get(spec.alias()));
        }
        return result;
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
                            boolean paged) {
    }

    private record QueryParams(ListQuery query,
                               Map<String, String> params,
                               String keyword,
                               String keywordFields,
                               String aggregates) {
    }
}
