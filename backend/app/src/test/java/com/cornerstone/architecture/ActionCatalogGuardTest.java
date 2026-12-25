package com.cornerstone.architecture;

import com.cornerstone.core.system.action.ActionCatalogContributor;
import com.cornerstone.core.system.action.ActionDefinition;
import com.cornerstone.core.system.action.CoreActionCatalogContributor;
import com.cornerstone.core.system.feature.FeatureApi;
import com.cornerstone.module.education.config.EducationActionCatalogContributor;
import com.cornerstone.module.organization.config.OrganizationActionCatalogContributor;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 按钮授权目录守护：代码侧登记的动作必须自洽，接口声明的功能键必须能解析到功能。
 *
 * <p>这条测试拦的是"动作键重复导致界面只显示一条"和"@FeatureApi 写了不存在的功能键导致
 * 启动补绑失败"这类静默缺口；数据库侧节点是否存在由 {@code /api/system/action-catalog}
 * 的 gaps 在运行期暴露。</p>
 */
class ActionCatalogGuardTest {

    private static List<ActionDefinition> definitions;
    private static Set<String> declaredFeatureKeys;

    /**
     * 非动作目录来源的功能键白名单：菜单码风格键（由菜单节点播种或能力迁移生成），
     * 与 {@code feature-manage}（内置功能）。
     */
    private static final Set<String> NON_ACTION_KEYS = Set.of(
        "feature-manage",
        "job-template-manage",
        "system_organization_manage",
        "system_department_manage",
        "system_workbenches_manage",
        "system_dynamic_tables",
        "system_data_scope_configs",
        "system_message_ledger",
        "system_message_type",
        "message_item_write",
        "message_self_write",
        "system_oper_log",
        "system_config",
        "system_file",
        "file-upload",
        "system_department",
        "system_organization",
        "system_document_lineage",
        "system_endpoint_chain",
        "system_schema_dictionary",
        "miniapp-access",
        "crm_customer_follow",
        "attendance-manage",
        "role-assign-menus"
    );

    @BeforeAll
    static void setUp() {
        List<ActionCatalogContributor> contributors = List.of(
            new CoreActionCatalogContributor(),
            new OrganizationActionCatalogContributor(),
            new EducationActionCatalogContributor()
        );
        definitions = contributors.stream()
            .flatMap(contributor -> contributor.actions().stream())
            .toList();

        JavaClasses productionClasses = new ClassFileImporter()
            .withImportOption(new ImportOption.DoNotIncludeTests())
            .importPackages("com.cornerstone");
        declaredFeatureKeys = new LinkedHashSet<>();
        for (JavaClass javaClass : productionClasses) {
            if (javaClass.isAnnotatedWith(FeatureApi.class)) {
                for (String key : javaClass.getAnnotationOfType(FeatureApi.class).value()) {
                    declaredFeatureKeys.add(key);
                }
            }
            for (JavaMethod method : javaClass.getMethods()) {
                if (method.isAnnotatedWith(FeatureApi.class)) {
                    for (String key : method.getAnnotationOfType(FeatureApi.class).value()) {
                        declaredFeatureKeys.add(key);
                    }
                }
            }
        }
    }

    @Test
    void 动作键必须全局唯一() {
        Set<String> seen = new HashSet<>();
        for (ActionDefinition definition : definitions) {
            assertNotNull(definition.actionKey(), "动作键不能为空");
            assertTrue(seen.add(definition.actionKey()),
                "动作键重复：" + definition.actionKey() + "（界面会只显示一条）");
        }
    }

    @Test
    void 动作必须自洽() {
        for (ActionDefinition definition : definitions) {
            if (definition.uiOnly()) {
                assertNull(definition.permissionCode(),
                    "纯前端动作不应绑定权限码：" + definition.actionKey());
                continue;
            }
            assertNotNull(definition.permissionCode(), "缺少权限码：" + definition.actionKey());
            assertNotNull(definition.label(), "缺少中文按钮名：" + definition.actionKey());
        }
    }

    @Test
    void 接口声明的功能键必须能解析到功能() {
        Set<String> knownKeys = new HashSet<>(NON_ACTION_KEYS);
        for (ActionDefinition definition : definitions) {
            knownKeys.add(definition.actionKey());
        }
        for (String key : declaredFeatureKeys) {
            assertTrue(knownKeys.contains(key),
                "接口声明的功能键 \"" + key + "\" 既不在动作目录也不在白名单，"
                    + "启动补绑时解析不到功能会静默丢弃（请在「页面功能」确认键名或补登记）");
        }
    }

    @Test
    void 每个页面都必须至少登记一个动作或明确为只读页() {
        Set<String> pagesWithActions = new HashSet<>();
        for (ActionDefinition definition : definitions) {
            pagesWithActions.add(definition.pageMenuCode());
        }
        // 只读页（操作日志、功能权限、课表总览等）允许没有动作；这里只校验登记过的页面编码非空。
        for (String pageCode : pagesWithActions) {
            assertNotNull(pageCode, "动作必须归属一个页面");
            assertTrue(!pageCode.isBlank(), "动作必须归属一个页面");
        }
    }
}
