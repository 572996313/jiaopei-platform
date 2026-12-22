package com.cornerstone.core.auth.scope;

import com.baomidou.mybatisplus.extension.plugins.handler.MultiDataPermissionHandler;
import com.cornerstone.core.config.properties.CornerstoneProperties;
import java.util.List;
import java.util.Locale;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.schema.Table;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 数据范围 MyBatis 拦截处理器：按当前请求的 {@code @DataScope} 上下文与资源声明，
 * 为命中的表追加条件。
 *
 * <p>只有接口显式标注 {@link DataScopeMode#AUTO} 且全局运行模式不是 OFF 时才介入；
 * SHADOW 模式只记录将追加的条件、不改写 SQL，用于与现有显式守卫对照。</p>
 */
@Component("dataScopePermissionHandler")
public class DataScopePermissionHandler implements MultiDataPermissionHandler {

    private static final Logger log = LoggerFactory.getLogger(DataScopePermissionHandler.class);

    private final DataScopeApplier dataScopeApplier;
    private final CornerstoneProperties properties;

    public DataScopePermissionHandler(DataScopeApplier dataScopeApplier,
                                      CornerstoneProperties properties) {
        this.dataScopeApplier = dataScopeApplier;
        this.properties = properties;
    }

    @Override
    public Expression getSqlSegment(Table table, Expression where, String mappedStatementId) {
        DataScopeRequestContext context = DataScopeContextHolder.current();
        if (context == null || context.mode() != DataScopeMode.AUTO) {
            return null;
        }
        DataScopeRuntimeMode runtimeMode = properties.getDataScope().getMode();
        if (runtimeMode == null || runtimeMode == DataScopeRuntimeMode.OFF) {
            return null;
        }
        String tableName = normalizeTableName(table.getName());
        String resourceKey = context.resources().stream()
            .filter(resource -> normalizeTableName(resource).equals(tableName))
            .findFirst()
            .orElse(null);
        if (resourceKey == null) {
            return null;
        }
        String alias = table.getAlias() == null ? null : stripQuotes(table.getAlias().getName());
        List<String> conditions = dataScopeApplier.conditions(resourceKey, alias);
        if (conditions.isEmpty()) {
            return null;
        }
        String sql = String.join(" AND ", conditions);
        if (runtimeMode == DataScopeRuntimeMode.SHADOW) {
            log.info("数据范围影子模式（未改写 SQL）：statement={}, 接口={}, 表={}, 条件=[{}]",
                mappedStatementId, context.handlerKey(), tableName, sql);
            return null;
        }
        try {
            return CCJSqlParserUtil.parseCondExpression(sql);
        } catch (JSQLParserException exception) {
            throw new IllegalStateException("数据范围条件解析失败：" + sql, exception);
        }
    }

    private String normalizeTableName(String name) {
        if (name == null) {
            return "";
        }
        String normalized = stripQuotes(name).toLowerCase(Locale.ROOT);
        int dot = normalized.lastIndexOf('.');
        return dot >= 0 ? normalized.substring(dot + 1) : normalized;
    }

    private String stripQuotes(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("`", "").replace("\"", "").trim();
    }
}
