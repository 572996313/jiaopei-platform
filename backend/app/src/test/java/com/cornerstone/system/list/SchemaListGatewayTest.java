package com.cornerstone.system.list;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cornerstone.core.common.model.QueryDefinition;
import com.cornerstone.core.system.list.SchemaListGateway;
import com.cornerstone.core.system.mapper.SchemaListQueryMapper;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

/**
 * schema 取数网关：锁「列清单来自登记事实且带驼峰别名、标识符校验兜底、
 * 条件只经 wrapper 占位绑定」这几个安全契约。
 */
class SchemaListGatewayTest {

    private static List<QueryDefinition.SchemaColumn> columns() {
        return List.of(
            new QueryDefinition.SchemaColumn("id", "bigint", "bigint(20)"),
            new QueryDefinition.SchemaColumn("institution_id", "bigint", "bigint(20)"),
            new QueryDefinition.SchemaColumn("student_name", "varchar", "varchar(64)"));
    }

    @Test
    void 构造期生成带驼峰别名的显式列清单() {
        SchemaListQueryMapper mapper = Mockito.mock(SchemaListQueryMapper.class);
        SchemaListGateway gateway = new SchemaListGateway(mapper, "v_class_roster", columns());

        QueryWrapper<Object> wrapper = new QueryWrapper<>();
        wrapper.eq("student_name", "廖");
        gateway.selectPage(new Page<>(), wrapper);

        ArgumentCaptor<String> select = ArgumentCaptor.forClass(String.class);
        verify(mapper).selectSchemaPage(Mockito.any(Page.class),
            Mockito.eq("v_class_roster"), select.capture(), Mockito.same(wrapper));

        // 显式列清单 + 驼峰别名：行键与查询白名单字段名一致
        assertEquals("`id` AS `id`, `institution_id` AS `institutionId`, "
            + "`student_name` AS `studentName`", select.getValue());
        // 条件仍然全部走 wrapper 占位绑定（同一 wrapper 实例透传）；
        // 本套 MP 的参数对在 getSqlSegment 渲染时才落袋，先取片段再断言
        String segment = wrapper.getSqlSegment();
        assertTrue(segment.contains("student_name"), segment);
        org.assertj.core.api.Assertions.assertThat(
                wrapper.getParamNameValuePairs().values()).containsExactly("廖");
    }

    @Test
    void 非法表名或列名构造期即拒绝() {
        SchemaListQueryMapper mapper = Mockito.mock(SchemaListQueryMapper.class);
        assertThrows(IllegalStateException.class,
            () -> new SchemaListGateway(mapper, "v-1;drop", columns()));
        assertThrows(IllegalStateException.class, () -> new SchemaListGateway(mapper, "v_ok",
            List.of(new QueryDefinition.SchemaColumn("stu`name", "varchar", "varchar(64)"))));
        assertThrows(IllegalStateException.class,
            () -> new SchemaListGateway(mapper, "v_ok", List.of()));
    }

    @Test
    void 聚合统计走自定义SELECT片段且空片段拒绝() {
        SchemaListQueryMapper mapper = Mockito.mock(SchemaListQueryMapper.class);
        SchemaListGateway gateway = new SchemaListGateway(mapper, "v_class_roster", columns());
        QueryWrapper<Object> wrapper = new QueryWrapper<>();

        gateway.selectAggregates(wrapper, "SUM(joined_year) AS agg_0");
        verify(mapper).selectSchemaList("v_class_roster", "SUM(joined_year) AS agg_0", wrapper);

        assertThrows(IllegalStateException.class, () -> gateway.selectAggregates(wrapper, " "));
    }

    @Test
    void 全量数组查询委托mapper() {
        SchemaListQueryMapper mapper = Mockito.mock(SchemaListQueryMapper.class);
        SchemaListGateway gateway = new SchemaListGateway(mapper, "v_class_roster", columns());
        when(mapper.selectSchemaList(Mockito.anyString(), Mockito.anyString(),
            Mockito.any())).thenReturn(List.of(Map.of("id", 1L)));

        QueryWrapper<Object> wrapper = new QueryWrapper<>();
        wrapper.eq("id", 1L);
        List<Map<String, Object>> rows = gateway.selectList(wrapper);

        assertEquals(1L, rows.get(0).get("id"));
        verify(mapper).selectSchemaList("v_class_roster",
            "`id` AS `id`, `institution_id` AS `institutionId`, "
                + "`student_name` AS `studentName`", wrapper);
    }
}
