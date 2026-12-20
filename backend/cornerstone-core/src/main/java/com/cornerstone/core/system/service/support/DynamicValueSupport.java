package com.cornerstone.core.system.service.support;

import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import com.cornerstone.core.common.status.CommonStatus;
import com.cornerstone.core.system.dto.DynamicColumnView;
import com.cornerstone.core.system.dto.DynamicSchema;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;

/**
 * 请求 payload 的字段白名单与类型转换。
 *
 * <p>只写表结构允许写的列；id、审计列、删除列、机构列即便传了也忽略——
 * 它们的值只能由接口维护。类型不匹配一律 400，错误消息带列中文名便于前端定位。</p>
 */
public final class DynamicValueSupport {

    /** 兼容旧引用的别名：取值统一收口到 {@link CommonStatus} */
    public static final String STATUS_ACTIVE = CommonStatus.ACTIVE;
    public static final String STATUS_DISABLED = CommonStatus.DISABLED;

    private static final ObjectMapper JSON = new ObjectMapper();

    private DynamicValueSupport() {
    }

    /**
     * 把 payload 中可写的业务字段转换后放进 {@code values}。
     *
     * <p>{@code status} 由调用方单独处理（创建默认启用、编辑只在变化时记事件），
     * 这里跳过；不认识的字段直接拒绝，避免前端拼错列名却静默丢失。</p>
     */
    public static void collectWritableValues(DynamicSchema schema,
                                             Map<String, Object> input,
                                             Map<String, Object> values) {
        for (Map.Entry<String, Object> entry : input.entrySet()) {
            String key = entry.getKey();
            if ("status".equals(key)) {
                continue;
            }
            DynamicColumnView column = schema.resolve(key).orElseThrow(() ->
                new BusinessException(ResultCode.BAD_REQUEST, "不支持的字段：" + key));
            if (!column.writable()) {
                // 系统托管列（id/审计/删除）传了也忽略，值只能由接口维护
                continue;
            }
            if ("institution_id".equalsIgnoreCase(column.columnName())) {
                // 机构列只认登录态，不信前端
                continue;
            }
            Object value = coerceValue(column, entry.getValue());
            if (value == null && !column.nullable()) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "字段「" + column.label() + "」不能为空");
            }
            values.put(column.columnName(), value);
        }
    }

    /** 状态只接受 active/disabled，口径与 {@link CommonStatus} 对齐；留空/非法都拒绝。 */
    public static String parseStatus(Object raw) {
        String status = raw == null ? "" : String.valueOf(raw).trim();
        if (!CommonStatus.ALL.contains(status)) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "状态取值无效，可选值：active(启用)/disabled(停用)");
        }
        return status;
    }

    /** 按状态写对应的启用/停用时间与人，另一对保留最近一次，不清空。 */
    public static void applyStatusAudit(Map<String, Object> values,
                                        String status,
                                        LocalDateTime now,
                                        Long userId) {
        if (CommonStatus.ACTIVE.equals(status)) {
            values.put("enabled_at", now);
            values.put("enabled_by", userId);
        } else {
            values.put("disabled_at", now);
            values.put("disabled_by", userId);
        }
    }

    /** 机构列只写登录态里的机构；没有机构且列不可空时拒绝写入。 */
    public static void putInstitutionValue(DynamicSchema schema,
                                           Map<String, Object> values,
                                           Long institutionId) {
        if (institutionId != null) {
            values.put("institution_id", institutionId);
            return;
        }
        DynamicColumnView column = schema.resolve("institutionId").orElse(null);
        if (column != null && !column.nullable()) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "当前账号没有归属机构，无法写入带 institution_id 的动态表");
        }
    }

    private static Object coerceValue(DynamicColumnView column, Object raw) {
        if (raw == null) {
            return null;
        }
        if (raw instanceof String text && text.isEmpty()) {
            return null;
        }
        return switch (column.dataType()) {
            case "text" -> coerceText(column, raw);
            case "number" -> coerceNumber(column, raw);
            case "boolean" -> coerceBoolean(column, raw);
            case "date" -> coerceDate(column, raw);
            case "datetime" -> coerceDateTime(column, raw);
            default -> throw new BusinessException(ResultCode.BAD_REQUEST,
                "字段「" + column.label() + "」不支持写入");
        };
    }

    private static Object coerceText(DynamicColumnView column, Object raw) {
        String value;
        if (raw instanceof Map<?, ?> || raw instanceof List<?>) {
            try {
                value = JSON.writeValueAsString(raw);
            } catch (JsonProcessingException ex) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                    "字段「" + column.label() + "」不是有效的 JSON");
            }
        } else {
            value = String.valueOf(raw);
        }
        if (column.maxLength() != null && value.length() > column.maxLength()) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "字段「" + column.label() + "」长度不能超过 " + column.maxLength() + " 个字符");
        }
        return value;
    }

    private static Object coerceNumber(DynamicColumnView column, Object raw) {
        if (raw instanceof Number number) {
            return number;
        }
        try {
            return new BigDecimal(String.valueOf(raw).trim());
        } catch (NumberFormatException ex) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "字段「" + column.label() + "」必须是数字");
        }
    }

    private static Object coerceBoolean(DynamicColumnView column, Object raw) {
        if (raw instanceof Boolean bool) {
            return bool;
        }
        if (raw instanceof Number number) {
            return number.intValue() != 0;
        }
        String value = String.valueOf(raw).trim();
        if ("true".equalsIgnoreCase(value) || "1".equals(value) || "是".equals(value)) {
            return true;
        }
        if ("false".equalsIgnoreCase(value) || "0".equals(value) || "否".equals(value)) {
            return false;
        }
        throw new BusinessException(ResultCode.BAD_REQUEST,
            "字段「" + column.label() + "」必须是是/否");
    }

    private static Object coerceDate(DynamicColumnView column, Object raw) {
        if (raw instanceof LocalDate date) {
            return date;
        }
        try {
            return LocalDate.parse(String.valueOf(raw).trim());
        } catch (DateTimeParseException ex) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "字段「" + column.label() + "」必须是 yyyy-MM-dd 格式的日期");
        }
    }

    private static Object coerceDateTime(DynamicColumnView column, Object raw) {
        if (raw instanceof LocalDateTime dateTime) {
            return dateTime;
        }
        try {
            return DynamicQuerySupport.parseDateTime(String.valueOf(raw).trim());
        } catch (DateTimeParseException ex) {
            throw new BusinessException(ResultCode.BAD_REQUEST,
                "字段「" + column.label() + "」必须是 yyyy-MM-dd HH:mm:ss 格式的时间");
        }
    }
}
