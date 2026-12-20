package com.cornerstone.core.auth.scope;

import java.util.List;

/**
 * 数据范围档位：企业级 / 企业及以下级 / 部门级 / 部门及以下级 / 个人级 / 自定义。
 *
 * <p>档位语义按「包含关系」排列，而不是按界面展示顺序。数据行落在某个机构下，
 * 机构本身又是一棵树，所以「企业及以下级」覆盖的机构集合包含「企业级」：
 * 企业级只取当前机构节点，企业及以下级还要带上它的下级组织。</p>
 *
 * <pre>
 * 企业及以下级 ⊃ 企业级 ⊃ 部门及以下级 ⊃ 部门级 ⊃ 个人级
 * </pre>
 *
 * <p>除 {@link #CUSTOM} 外都不需要管理员选节点：档位以「登录用户」为锚点
 * （本人机构、本人部门、本人账号），查询时再按物化路径展开，所以调岗、移部门能立即生效。
 * CUSTOM 才把所选节点写进 {@code sys_role_data_scope.scope_value}。</p>
 */
public final class DataScopeLevel {

    /** 企业级：本机构（当前机构节点）的数据。 */
    public static final String ALL = "ALL";
    /** 企业及以下级：本机构及其下级组织的数据。 */
    public static final String ORG_AND_BELOW = "ORG_AND_BELOW";
    /** 部门级：登录用户所在部门。 */
    public static final String DEPT = "DEPT";
    /** 部门及以下级：登录用户所在部门及其下级部门。 */
    public static final String DEPT_AND_BELOW = "DEPT_AND_BELOW";
    /** 个人级：只到自己名下。 */
    public static final String SELF = "SELF";
    /**
     * 关联级：按登录用户在本业务中的关联关系动态推导，不保存节点。
     *
     * <p>具体关联口径由维度实现（如班级维度 = 本人任教班级），登录时只把档位写进快照，
     * 每次请求再由业务模块注册的 {@code RoleDataScopeAssignmentExpander} 展开成节点集合，
     * 所以换班、加助教等关系变化立即生效，不需要重新登录。</p>
     */
    public static final String RELATED = "RELATED";
    /** 自定义：管理员显式选择的节点白名单。 */
    public static final String CUSTOM = "CUSTOM";

    /** 界面展示顺序：由宽到窄按档位层级排列。 */
    public static final List<String> DISPLAY_ORDER =
        List.of(ALL, ORG_AND_BELOW, DEPT, DEPT_AND_BELOW, SELF, RELATED, CUSTOM);

    /**
     * 包含关系顺序（下标越小覆盖越广）：多角色合并时取最宽的档位。
     *
     * <p>{@code ORG_AND_BELOW} 排在 {@code ALL} 之前是因为它把下级机构的数据也算了进来，
     * 覆盖的机构集合严格包含「企业级」。</p>
     *
     * <p>{@code RELATED} 排在 {@code CUSTOM} 之前：多角色合并时「关联级 ∪ 自定义白名单」
     * 仍按关联级返回并叠加白名单，不会因为取了更窄档位而丢掉关联范围。</p>
     */
    public static final List<String> WIDTH_ORDER =
        List.of(ORG_AND_BELOW, ALL, DEPT_AND_BELOW, DEPT, RELATED, SELF, CUSTOM);

    private DataScopeLevel() {
    }

    public static boolean isValid(String level) {
        return level != null && DISPLAY_ORDER.contains(level);
    }

    /** 宽窄序号：越小覆盖越广；未知档位按最窄处理，避免脏数据意外放大范围。 */
    public static int rank(String level) {
        int index = WIDTH_ORDER.indexOf(level);
        return index < 0 ? WIDTH_ORDER.size() : index;
    }

    /** 只有自定义档需要显式选节点，其余档位由登录用户的位置推导。 */
    public static boolean requiresValues(String level) {
        return CUSTOM.equals(level);
    }

    public static String defaultLabel(String level) {
        return switch (level == null ? "" : level) {
            case ALL -> "企业级";
            case ORG_AND_BELOW -> "企业及以下级";
            case DEPT -> "部门级";
            case DEPT_AND_BELOW -> "部门及以下级";
            case SELF -> "个人级";
            case RELATED -> "本人关联";
            case CUSTOM -> "自定义";
            default -> level;
        };
    }
}
