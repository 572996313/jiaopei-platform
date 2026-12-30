package com.cornerstone.module.education;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.cornerstone.core.common.model.QueryDefinition;
import com.cornerstone.core.system.list.ListQueryContext;
import com.cornerstone.module.education.domain.entity.CourseEntity;
import com.cornerstone.module.education.support.CourseCategoryListQueryGuard;
import java.util.Map;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 课程通用列表前置校验 hook：categoryId 是被动等值筛选（不传放行、传了 eq），
 * 不做存在性/归属校验——与旧 listCourses 同口径，不夹带行为变更。
 */
class CourseCategoryListQueryGuardTest {

    @BeforeAll
    static void initEntityTableInfo() {
        // 单测环境没有 MyBatis 启动流程，手动注册实体元数据，QueryDefinition 才能解析出列名
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, CourseEntity.class);
    }

    private final CourseCategoryListQueryGuard guard = new CourseCategoryListQueryGuard();

    @Test
    void withoutCategoryParamPassesThrough() {
        QueryWrapper<Object> wrapper = new QueryWrapper<>();

        assertTrue(guard.apply(context(wrapper, Map.of())));
        assertEquals("", wrapper.getSqlSegment());
    }

    @Test
    void categoryParamAddsEquality() {
        QueryWrapper<Object> wrapper = new QueryWrapper<>();

        assertTrue(guard.apply(context(wrapper, Map.of("categoryId", "7"))));

        String sql = wrapper.getSqlSegment();
        assertTrue(sql.contains("category_id ="), sql);
        assertTrue(wrapper.getParamNameValuePairs().containsValue(7L), sql);
    }

    private ListQueryContext context(QueryWrapper<Object> wrapper, Map<String, String> params) {
        QueryDefinition<Object> definition = cast(QueryDefinition.open(CourseEntity.class));
        return new ListQueryContext("education-courses", null, definition, wrapper, params, null);
    }

    @SuppressWarnings("unchecked")
    private static QueryDefinition<Object> cast(QueryDefinition<?> definition) {
        return (QueryDefinition<Object>) definition;
    }
}
