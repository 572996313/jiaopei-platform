package com.cornerstone.module.education.support;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.cornerstone.core.common.web.ExternalIdParser;
import com.cornerstone.core.system.list.ListQueryContext;
import com.cornerstone.core.system.list.ListQueryGuard;
import org.springframework.stereotype.Component;

/**
 * 课程通用列表的前置校验 hook（配置键 COURSE_CATEGORY_GUARD）。
 *
 * <p>保持原课程列表的分类语义：categoryId 是被动等值筛选（传了才收窄，传不存在的分类
 * 得到空结果，不做存在性/归属校验），机构维度保持旧行为——institutionId 由配置里的
 * PARAM_EQ 固定过滤被动等值收窄，「未传 institutionId 读全库」的已知缺口原样保留。</p>
 */
@Component
public class CourseCategoryListQueryGuard implements ListQueryGuard {

    public static final String KEY = "COURSE_CATEGORY_GUARD";

    @Override
    public String key() {
        return KEY;
    }

    @Override
    public boolean apply(ListQueryContext context) {
        Long categoryId = ExternalIdParser.parseOptional(context.param("categoryId"), "categoryId");
        if (categoryId == null) {
            return true;
        }
        context.wrapper().eq(context.definition().column("categoryId"), categoryId);
        return true;
    }
}
