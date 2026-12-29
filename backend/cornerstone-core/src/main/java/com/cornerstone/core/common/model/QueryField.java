package com.cornerstone.core.common.model;

import com.cornerstone.core.common.model.QueryConditionSupport.ValueType;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 声明实体字段参与分页查询/排序的能力。
 *
 * <p>查询能力写在实体上（服务端代码即能力边界），{@code sys_list_config} 只能选择或收窄：
 * 配置里没出现的字段仍然可以被客户端按协议查询，但列表页不会自动渲染它；配置里出现的字段
 * 若实体未声明，后端会返回中文 400，而不是把它当列名拼进 SQL。</p>
 *
 * <p>不标注即不可查、不可排序（{@link QueryDefinition#of(Class)} 白名单模式）。做通用查询的
 * 表改用 {@link QueryDefinition#open(Class)} 整表开放：持久化列默认可查可排，本注解降级为
 * 细化（改名、收窄操作符、关键字、默认序、禁排序）与显式排除（{@link #ignore()}）。列名由
 * {@code @TableId}/{@code @TableField} 或驼峰转下划线推导，客户端永远不能指定列名。</p>
 *
 * <p>值类型缺省按 Java 字段类型推断：String→STRING、Long/Integer/Short→LONG、
 * Boolean→BOOLEAN、LocalDate→LOCAL_DATE、LocalDateTime→LOCAL_DATE_TIME、
 * LocalTime→LOCAL_TIME、BigDecimal→BIG_DECIMAL；其它类型必须显式声明 {@link #type()}。</p>
 */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface QueryField {

    /** 前端字段名，缺省取 Java 字段名（与 JSON 序列化字段一致） */
    String value() default "";

    /**
     * 允许的查询方式，缺省空数组（等价于 {@code eq}；整表开放模式按字段类型推断默认组合），
     * 需要自定义组合时使用。取值与 {@link QueryConditionSupport} 同一词表：
     * eq/ne/gt/gte/lt/lte/contains/in/isNull/isNotNull。
     *
     * <p>绝大多数字段直接用 {@link #preset()} 选常用组合即可；{@code preset} 与 {@code ops}
     * 只能二选一，同时声明会在启动期报错。</p>
     */
    String[] ops() default {};

    /**
     * 常用查询方式组合，缺省 {@link OpsPreset#NONE}（按 {@link #ops()} 或 {@code eq}）。
     *
     * <p>按业务语义命名，避免每个字段重复手写操作符数组：</p>
     * <ul>
     *   <li>{@link OpsPreset#EXACT}：精确匹配，适合外键、布尔、固定枚举码；</li>
     *   <li>{@link OpsPreset#TEXT}：精确或模糊，适合账号、名称、路径、IP；</li>
     *   <li>{@link OpsPreset#KEYWORD}：只做模糊，适合备注、描述、错误信息；</li>
     *   <li>{@link OpsPreset#ENUM}：单值或多选，适合状态、类型、渠道；</li>
     *   <li>{@link OpsPreset#RANGE}：上下界区间，适合日期时间、金额、耗时。</li>
     * </ul>
     *
     * <p>组合仍走与 {@code ops} 相同的启动期校验：{@code contains} 只能用于字符串列，
     * 布尔列不能声明大小比较。</p>
     */
    OpsPreset preset() default OpsPreset.NONE;

    /** 是否允许表头排序，缺省允许；列表配置的 {@code columns_json.sortable} 只能在此基础上再收窄 */
    boolean sortable() default true;

    /**
     * 是否参与缺省关键字模糊搜索，缺省不参与。
     *
     * <p>仅 {@code of()} 白名单模式消费本属性：标了它的字段组成服务端的关键字候选集，
     * Service 调 {@link QueryDefinition#applyKeyword} 时未传 {@code keywordFields} 就匹配
     * 全部候选字段，配置/请求可用 {@code keywordFields} 选子集。字段必须支持
     * {@code contains}（即 {@code preset=TEXT/KEYWORD} 或 ops 里含 contains），否则启动期报错。</p>
     *
     * <p><b>通用列表（{@code QueryDefinition.open} 配置驱动链路）不读本属性</b>：
     * 关键字匹配字段由列表配置 {@code query_json} 的 {@code field=keyword} 控件用
     * {@code keywordFields} 显式声明——配置即事实源，配了什么就匹配什么，未配置则关键字
     * 不生效；代码只做明确禁止校验（{@link QueryDefinition#applyConfiguredKeyword}）。</p>
     */
    boolean keyword() default false;

    /**
     * 客户端未传 {@code sortField} 时的默认排序。
     *
     * <p>缺省 {@link SortOrder#NONE}：由 {@link QueryDefinition} 自动回退到
     * {@code createdAt DESC}（实体没有该字段时用主键 DESC）。只有默认序不是创建时间倒序时
     * 才需要显式声明，例如字典表按 {@code sortOrder ASC} 排。同一实体最多一个字段声明，
     * 且该字段必须 {@link #sortable()}。</p>
     *
     * <p>优先级：客户端表头排序 &gt; 列表配置 {@code page_json.defaultSort}（前端显式下发）
     * &gt; 本注解 &gt; 框架回退。</p>
     */
    SortOrder defaultSort() default SortOrder.NONE;

    /** 默认排序方向；{@code NONE} 表示未声明，走框架回退 */
    enum SortOrder {
        NONE,
        ASC,
        DESC
    }

    /**
     * 常用查询方式组合。每个值对应一组固定操作符，语义见 {@link #preset()}。
     *
     * <p>{@link #NONE} 只作缺省哨兵，不产生操作符；选择它等价于没配 preset。</p>
     */
    enum OpsPreset {
        /** 未选择组合：回退到 {@code ops}，两者都没配时按 {@code eq} */
        NONE,
        /** 精确匹配：eq */
        EXACT("eq"),
        /** 文本：eq + contains（先精确、再模糊） */
        TEXT("eq", "contains"),
        /** 关键词：contains（只做模糊） */
        KEYWORD("contains"),
        /** 枚举：eq + in（单选或多选） */
        ENUM("eq", "in"),
        /** 区间：gte + lte（上下界） */
        RANGE("gte", "lte");

        private final String[] operators;

        OpsPreset(String... operators) {
            this.operators = operators;
        }

        /** 组合包含的操作符；返回副本，避免调用方改动枚举内部数组 */
        public String[] operators() {
            return operators.clone();
        }
    }

    /** 值类型，缺省按 Java 字段类型推断（{@link ValueType#AUTO}） */
    ValueType type() default ValueType.AUTO;

    /**
     * 仅用于 {@link QueryDefinition#open(Class)} 整表开放模式：显式声明该列不开放查询与排序。
     *
     * <p>整表开放已固定排除主键、逻辑删除列、审计列、机构范围列和敏感命名；
     * 仍有个别业务列（如内部密钥、仅展示的配置原文、业务模块自己的范围列）需要额外排除时
     * 在字段上标本属性。白名单模式（{@code QueryDefinition.of}）本就只开放标注字段，本属性不生效。</p>
     */
    boolean ignore() default false;
}
