package com.cornerstone.core.common.status;

import com.cornerstone.core.common.api.ResultCode;
import com.cornerstone.core.common.exception.BusinessException;
import java.util.Set;

/**
 * 基座通用状态：全库实体状态列的唯一内置口径，只有 启用(active)/停用(disabled) 两档。
 *
 * <p>口径（AGENTS「状态口径」节）：基座只内置启停这一种状态语义，规划中/草稿/归档/停办/
 * 维修中之类的"摆设状态"一律不设——实体不用了就是停用，删除走 {@code deleted} 逻辑删除字段，
 * 状态列不承担"下线/墓碑"职责。工作流与事实型状态（公告草稿/发布/撤回、通知待处理/已处理、
 * 课次、考勤、名册退班/结业、学员在读/退学、教师在职/离职、消息双轨、台账在收/已结清）
 * 不属于本类管辖，按各自业务域定义。</p>
 *
 * <p>是否入系统字典的判据沿用 V64 裁决：看是否存在代码分支依赖该值的具体取值——
 * 依赖（如本类管辖的启停）就在代码里白名单校验、不入字典；纯展示标签（如教师/学员状态）
 * 入字典让运维扩值。</p>
 */
public final class CommonStatus {

    /** 启用。 */
    public static final String ACTIVE = "active";

    /** 停用。 */
    public static final String DISABLED = "disabled";

    /** 全部合法取值。 */
    public static final Set<String> ALL = Set.of(ACTIVE, DISABLED);

    private CommonStatus() {
    }

    /** 去空格；null/空串返回 null，是否给默认值由调用方按新建/更新语义决定。 */
    public static String normalize(String status) {
        if (status == null) {
            return null;
        }
        String trimmed = status.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /** 新建语义：留空按启用兜底，非空值必须是合法取值。 */
    public static String requireValidOrDefault(String fieldLabel, String status) {
        String normalized = requireValidIfPresent(fieldLabel, status);
        return normalized == null ? ACTIVE : normalized;
    }

    /** 更新语义：null/空串表示"不修改"原样放行；非空值必须是合法取值。 */
    public static String requireValidIfPresent(String fieldLabel, String status) {
        String normalized = normalize(status);
        if (normalized != null && !ALL.contains(normalized)) {
            // 允许值写成「中文(代码)」，与 DictValueValidator 的报错口径一致
            throw new BusinessException(ResultCode.BAD_REQUEST,
                fieldLabel + "取值无效，可选值：active(启用)/disabled(停用)");
        }
        return normalized;
    }
}
