package com.cornerstone.core.auth.scope;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 动态档位（RELATED「本人关联」）的统一展开入口。
 *
 * <p>登录快照里只存档位本身；具体节点在请求期按业务关系现算。
 * 登录快照重建（{@code AuthApplicationServiceImpl}）与权限洞察（离线解释）都必须走这里，
 * 保证两条链路的展开口径完全一致。</p>
 */
public final class DataScopeExpanders {

    private DataScopeExpanders() {
    }

    /**
     * 把快照里的动态档位展开成具体节点集合：只对注册了展开器的维度生效，其余维度原样带过。
     * 展开结果为空集时仍保留受限赋值，由守卫按失败方向收紧处理。
     */
    public static Map<String, DataScopeAssignment> expand(
        List<RoleDataScopeAssignmentExpander> expanders,
        DataScopeContext context,
        Map<String, DataScopeAssignment> source) {
        if (source == null || source.isEmpty() || expanders == null || expanders.isEmpty()) {
            return source;
        }
        Map<String, DataScopeAssignment> expanded = new LinkedHashMap<>(source);
        for (RoleDataScopeAssignmentExpander expander : expanders) {
            DataScopeAssignment assignment = expanded.get(expander.dimensionKey());
            if (assignment == null) {
                continue;
            }
            DataScopeAssignment next = expander.expand(context, assignment);
            if (next != null) {
                expanded.put(expander.dimensionKey(), next);
            }
        }
        return expanded;
    }
}
