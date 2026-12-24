package com.cornerstone.core.system.list;

import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 列表配置 {@code query_meta_json} 的解析结果。
 *
 * <p>只描述查询语义，不描述展示：固定过滤、默认排序、前置校验 hook 与旧接口路径。
 * 所有字段值只作为配置读取，客户端传入的字段名仍要经过实体 {@code QueryDefinition}
 * 白名单校验；列名永远由实体元数据推导。</p>
 */
public record ListQueryMeta(
    String legacyEndpoint,
    List<FixedFilter> fixedFilters,
    List<DefaultSort> defaultSorts,
    String preGuard
) {

    public static final String TYPE_ORG_SCOPE = "ORG_SCOPE";
    public static final String TYPE_PARAM_EQ = "PARAM_EQ";

    private static final Set<String> FIXED_FILTER_TYPES = Set.of(TYPE_ORG_SCOPE, TYPE_PARAM_EQ);
    private static final Set<String> PARAM_NAMES = Set.of("institutionId", "campusId", "status");
    private static final Set<String> VALUE_TYPES = Set.of("STRING", "LONG");
    private static final int MAX_DEFAULT_SORTS = 5;

    public ListQueryMeta {
        fixedFilters = fixedFilters == null ? List.of() : List.copyOf(fixedFilters);
        defaultSorts = defaultSorts == null ? List.of() : List.copyOf(defaultSorts);
    }

    public static ListQueryMeta empty() {
        return new ListQueryMeta(null, List.of(), List.of(), null);
    }

    /**
     * 固定过滤项。
     *
     * @param type      ORG_SCOPE（按登录机构收窄）/ PARAM_EQ（请求参数等值收窄）
     * @param param     PARAM_EQ 对应的请求参数名：institutionId/campusId/status
     * @param field     实体属性名，列名由 QueryDefinition 推导
     * @param valueType PARAM_EQ 的值类型：STRING/LONG
     * @param subject   ORG_SCOPE 的报错对象名（如「校区」）
     */
    public record FixedFilter(String type, String param, String field, String valueType, String subject) {

        public boolean orgScope() {
            return TYPE_ORG_SCOPE.equals(type);
        }

        public boolean paramEq() {
            return TYPE_PARAM_EQ.equals(type);
        }
    }

    public record DefaultSort(String field, String order) {

        public boolean ascending() {
            return !"desc".equalsIgnoreCase(order);
        }
    }

    /** 解析并校验配置；空配置返回空对象。配置错误按中文 400 返回，避免运行期才暴露。 */
    public static ListQueryMeta parse(String json, ObjectMapper objectMapper) {
        if (json == null || json.isBlank()) {
            return empty();
        }
        JsonNode root;
        try {
            root = objectMapper.readTree(json);
        } catch (Exception exception) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "通用查询配置 queryMetaJson 不是合法的 JSON：" + exception.getMessage());
        }
        if (root == null || !root.isObject()) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "通用查询配置 queryMetaJson 必须是 JSON 对象");
        }
        String legacyEndpoint = optionalText(root.get("legacyEndpoint"),
            "通用查询配置 queryMetaJson 的 legacyEndpoint");
        if (legacyEndpoint != null && !legacyEndpoint.startsWith("/")) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "通用查询配置 queryMetaJson 的 legacyEndpoint 必须以 / 开头");
        }
        String preGuard = optionalText(root.get("preGuard"), "通用查询配置 queryMetaJson 的 preGuard");
        List<FixedFilter> fixedFilters = parseFixedFilters(root.get("fixedFilters"));
        List<DefaultSort> defaultSorts = parseDefaultSorts(root.get("defaultSorts"));
        return new ListQueryMeta(legacyEndpoint, fixedFilters, defaultSorts, preGuard);
    }

    private static List<FixedFilter> parseFixedFilters(JsonNode node) {
        if (node == null || node.isNull()) {
            return List.of();
        }
        if (!node.isArray()) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "通用查询配置 queryMetaJson 的 fixedFilters 必须是数组");
        }
        List<FixedFilter> result = new ArrayList<>(node.size());
        for (int index = 0; index < node.size(); index++) {
            JsonNode item = node.get(index);
            String where = "通用查询配置 queryMetaJson 的 fixedFilters[" + index + "]";
            if (item == null || !item.isObject()) {
                throw new BusinessException(ResultCode.BAD_REQUEST, where + " 必须是 JSON 对象");
            }
            String type = optionalText(item.get("type"), where + ".type");
            if (type == null || !FIXED_FILTER_TYPES.contains(type)) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    where + ".type 只支持 ORG_SCOPE、PARAM_EQ");
            }
            if (TYPE_ORG_SCOPE.equals(type)) {
                String subject = optionalText(item.get("subject"), where + ".subject");
                result.add(new FixedFilter(type, null, null, null, subject == null ? "列表" : subject));
                continue;
            }
            String param = optionalText(item.get("param"), where + ".param");
            if (param == null || !PARAM_NAMES.contains(param)) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    where + ".param 只支持 institutionId、campusId、status");
            }
            String field = optionalText(item.get("field"), where + ".field");
            if (field == null) {
                throw new BusinessException(ResultCode.BAD_REQUEST, where + ".field 不能为空");
            }
            String valueType = optionalText(item.get("valueType"), where + ".valueType");
            valueType = valueType == null ? "STRING" : valueType.toUpperCase(Locale.ROOT);
            if (!VALUE_TYPES.contains(valueType)) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    where + ".valueType 只支持 STRING、LONG");
            }
            result.add(new FixedFilter(type, param, field, valueType, null));
        }
        return result;
    }

    private static List<DefaultSort> parseDefaultSorts(JsonNode node) {
        if (node == null || node.isNull()) {
            return List.of();
        }
        if (!node.isArray()) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "通用查询配置 queryMetaJson 的 defaultSorts 必须是数组");
        }
        if (node.size() > MAX_DEFAULT_SORTS) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "通用查询配置 queryMetaJson 的 defaultSorts 最多 " + MAX_DEFAULT_SORTS + " 列");
        }
        List<DefaultSort> result = new ArrayList<>(node.size());
        Set<String> seen = new java.util.HashSet<>();
        for (int index = 0; index < node.size(); index++) {
            JsonNode item = node.get(index);
            String where = "通用查询配置 queryMetaJson 的 defaultSorts[" + index + "]";
            if (item == null || !item.isObject()) {
                throw new BusinessException(ResultCode.BAD_REQUEST, where + " 必须是 JSON 对象");
            }
            String field = optionalText(item.get("field"), where + ".field");
            if (field == null) {
                throw new BusinessException(ResultCode.BAD_REQUEST, where + ".field 不能为空");
            }
            if (!seen.add(field)) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    where + ".field 重复：" + field);
            }
            String order = optionalText(item.get("order"), where + ".order");
            order = order == null ? "asc" : order.toLowerCase(Locale.ROOT);
            if (!"asc".equals(order) && !"desc".equals(order)) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    where + ".order 只支持 asc 或 desc");
            }
            result.add(new DefaultSort(field, order));
        }
        return result;
    }

    private static String optionalText(JsonNode node, String where) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (!node.isTextual()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, where + " 必须是字符串");
        }
        String value = node.asText();
        return value == null || value.isBlank() ? null : value.trim();
    }
}
