package com.cornerstone.core.system.list;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cornerstone.core.common.model.QueryDefinition;
import com.cornerstone.core.system.mapper.SchemaListQueryMapper;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 只读视图的取数网关：把 registry 登记事实（视图名 + INFORMATION_SCHEMA 列清单）
 * 包装成一个绑定到具体视图的只读执行器，替代实体 Mapper 在通用列表里的位置。
 *
 * <p>安全模型与实体通道完全一致：</p>
 * <ul>
 *   <li>表名与列清单来自登记事实，构造期再过一遍普通标识符校验兜底；</li>
 *   <li>SELECT 清单显式按登记列生成（{@code `col` AS `驼峰`}），行键与查询白名单
 *       字段名一致，且列被删时立即报错而不是静默多列；</li>
 *   <li>条件与排序全部经 wrapper 占位绑定，请求侧字符串永远不直接进 SQL。</li>
 * </ul>
 *
 * <p>本类是不可变值对象，由 registry 在命中只读视图登记时构建并缓存在 Entry 里；
 * 不做成 Spring Bean——它绑定具体视图，生命周期跟随 Entry 的缓存。</p>
 */
public final class SchemaListGateway {

    private final SchemaListQueryMapper mapper;
    private final String table;
    /** 显式登记列清单（`col` AS `驼峰别名`），构造期生成，执行期只读复用 */
    private final String selectColumns;

    public SchemaListGateway(SchemaListQueryMapper mapper, String table,
                             List<QueryDefinition.SchemaColumn> columns) {
        if (mapper == null) {
            throw new IllegalStateException("schema 取数网关缺少 Mapper：" + table);
        }
        String name = table == null ? "" : table.trim();
        if (!QueryDefinition.isSchemaIdentifier(name)) {
            throw new IllegalStateException("查询表名只能是字母、数字和下划线：" + name);
        }
        if (columns == null || columns.isEmpty()) {
            throw new IllegalStateException("查询表没有任何字段：" + name);
        }
        this.mapper = mapper;
        this.table = name;
        this.selectColumns = columns.stream()
            .map(column -> {
                String name0 = column == null || column.column() == null
                    ? "" : column.column().trim();
                if (!QueryDefinition.isSchemaIdentifier(name0)) {
                    throw new IllegalStateException(
                        "查询表 " + name + " 列名只能是字母、数字和下划线：" + name0);
                }
                return quote(name0) + " AS " + quote(QueryDefinition.underlineToCamel(name0));
            })
            .collect(Collectors.joining(", "));
    }

    /** 分页查询；分页拦截器按 Page 参数自动 LIMIT + COUNT */
    public Page<Map<String, Object>> selectPage(Page<Map<String, Object>> page,
                                                QueryWrapper<?> wrapper) {
        return mapper.selectSchemaPage(page, table, selectColumns, wrapper);
    }

    /** 全量数组查询（/list 接口） */
    public List<Map<String, Object>> selectList(QueryWrapper<?> wrapper) {
        return mapper.selectSchemaList(table, selectColumns, wrapper);
    }

    /** 聚合统计查询：SELECT 清单换成服务端按白名单生成的聚合片段（SUM(col) AS agg_0…） */
    public List<Map<String, Object>> selectAggregates(QueryWrapper<?> wrapper,
                                                      String aggregateColumns) {
        if (aggregateColumns == null || aggregateColumns.isBlank()) {
            throw new IllegalStateException("聚合统计的 SELECT 片段不能为空");
        }
        return mapper.selectSchemaList(table, aggregateColumns, wrapper);
    }

    private static String quote(String identifier) {
        return "`" + identifier + "`";
    }
}
