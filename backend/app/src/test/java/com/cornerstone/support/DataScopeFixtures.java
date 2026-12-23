package com.cornerstone.support;

import com.cornerstone.core.auth.scope.DataScopeBinding;
import com.cornerstone.core.auth.scope.DataScopeColumnMode;
import com.cornerstone.core.auth.scope.DataScopeResource;
import com.cornerstone.module.education.support.EducationDataScopeResources;
import com.cornerstone.module.organization.service.support.OrganizationDataScopeResources;
import java.util.List;

/**
 * 单测用数据范围资源夹具：与 V211 迁移初始化的业务表资源保持一致。
 *
 * <p>线上资源绑定来自数据库配置，单测不启动数据库时用这里的固定资源驱动
 * {@code DataScopeResourceRegistry}，验证显式入口、拦截器与业务服务行为。</p>
 */
public final class DataScopeFixtures {

    private DataScopeFixtures() {
    }

    public static List<DataScopeResource> organizationResources() {
        return List.of(
            new DataScopeResource(OrganizationDataScopeResources.CAMPUS, "校区", List.of(
                new DataScopeBinding("CAMPUS", "id", DataScopeColumnMode.DIRECT),
                new DataScopeBinding("ORG", "institution_id", DataScopeColumnMode.DIRECT)
            )),
            new DataScopeResource(OrganizationDataScopeResources.CLASSROOM, "教室", List.of(
                new DataScopeBinding("CAMPUS", "campus_id", DataScopeColumnMode.DIRECT)
            )),
            new DataScopeResource(OrganizationDataScopeResources.TIME_SLOT_TEMPLATE, "时段模板", List.of(
                new DataScopeBinding("CAMPUS", "campus_id", DataScopeColumnMode.INCLUDING_NULL),
                new DataScopeBinding("ORG", "institution_id", DataScopeColumnMode.DIRECT)
            )),
            new DataScopeResource(OrganizationDataScopeResources.TIME_SLOT, "节次明细", List.of(
                new DataScopeBinding("CAMPUS", "campus_id", DataScopeColumnMode.INCLUDING_NULL),
                new DataScopeBinding("ORG", "institution_id", DataScopeColumnMode.DIRECT)
            ))
        );
    }

    public static List<DataScopeResource> educationResources() {
        return List.of(
            new DataScopeResource(EducationDataScopeResources.TEACHER, "教师档案", List.of(
                new DataScopeBinding("CAMPUS", "campus_id", DataScopeColumnMode.INCLUDING_NULL),
                new DataScopeBinding("ORG", "institution_id", DataScopeColumnMode.DIRECT)
            )),
            new DataScopeResource(EducationDataScopeResources.TEACHING_CLASS, "班级档案", List.of(
                new DataScopeBinding("CAMPUS", "campus_id", DataScopeColumnMode.DIRECT),
                new DataScopeBinding("CLASS", "id", DataScopeColumnMode.DIRECT),
                new DataScopeBinding("ORG", "institution_id", DataScopeColumnMode.DIRECT)
            )),
            new DataScopeResource(EducationDataScopeResources.FEE_PRICE, "收费价目", List.of(
                new DataScopeBinding("CAMPUS", "campus_id",
                    DataScopeColumnMode.WITH_ALL_SENTINEL, 0L),
                new DataScopeBinding("CLASS", "class_id",
                    DataScopeColumnMode.WITH_ALL_SENTINEL, 0L),
                new DataScopeBinding("ORG", "institution_id", DataScopeColumnMode.DIRECT)
            )),
            new DataScopeResource(EducationDataScopeResources.FEE_LEDGER, "收费台账", List.of(
                new DataScopeBinding("CAMPUS", "campus_id", DataScopeColumnMode.DIRECT),
                new DataScopeBinding("CLASS", "class_id", DataScopeColumnMode.DIRECT),
                new DataScopeBinding("ORG", "institution_id", DataScopeColumnMode.DIRECT)
            )),
            new DataScopeResource(EducationDataScopeResources.SCHOOL_CALENDAR_DAY, "校区日历", List.of(
                new DataScopeBinding("CAMPUS", "campus_id",
                    DataScopeColumnMode.WITH_ALL_SENTINEL, 0L),
                new DataScopeBinding("ORG", "institution_id", DataScopeColumnMode.DIRECT)
            )),
            new DataScopeResource(EducationDataScopeResources.SCHEDULE_PLAN, "排课计划", List.of(
                new DataScopeBinding("CAMPUS", "campus_id", DataScopeColumnMode.DIRECT),
                new DataScopeBinding("CLASS", "class_id", DataScopeColumnMode.DIRECT),
                new DataScopeBinding("ORG", "institution_id", DataScopeColumnMode.DIRECT)
            )),
            new DataScopeResource(EducationDataScopeResources.SCHEDULE_LESSON, "课次", List.of(
                new DataScopeBinding("CAMPUS", "campus_id", DataScopeColumnMode.DIRECT),
                new DataScopeBinding("CLASS", "class_id", DataScopeColumnMode.DIRECT),
                new DataScopeBinding("ORG", "institution_id", DataScopeColumnMode.DIRECT)
            )),
            new DataScopeResource(EducationDataScopeResources.SCHEDULE_AUTO_BATCH, "自动排课批次", List.of(
                new DataScopeBinding("CAMPUS", "campus_id", DataScopeColumnMode.DIRECT),
                new DataScopeBinding("ORG", "institution_id", DataScopeColumnMode.DIRECT)
            )),
            new DataScopeResource(EducationDataScopeResources.CLASS_CHANGE_NOTICE, "班级异动通知", List.of(
                new DataScopeBinding("CAMPUS", "campus_id", DataScopeColumnMode.INCLUDING_NULL),
                new DataScopeBinding("CLASS", "class_id", DataScopeColumnMode.DIRECT),
                new DataScopeBinding("ORG", "institution_id", DataScopeColumnMode.DIRECT)
            ))
        );
    }

    public static List<DataScopeResource> allResources() {
        return java.util.stream.Stream.concat(
                organizationResources().stream(), educationResources().stream())
            .toList();
    }
}
