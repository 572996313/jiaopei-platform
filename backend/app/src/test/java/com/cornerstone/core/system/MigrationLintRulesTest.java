package com.cornerstone.core.system;

import com.cornerstone.core.system.upgrade.MigrationLintRules;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 升级治理：迁移脚本静态规则引擎（{@link MigrationLintRules}）单元测试。
 *
 * <p>锁定的行为边界：内置默认口径与 shell 脚本同判据（无守卫种子 INSERT / 种子 UPDATE /
 * 建表缺 COLLATE 计违规，破坏性 DDL 只标事实）；三期规则数据化后，RuleConfig 停用规则
 * 会跳过对应检查、自定义种子表清单会改变哪些表被当种子表。纯静态分析，不连数据库。</p>
 */
class MigrationLintRulesTest {

    @Test
    void defaultConfigFlagsUnguardedSeedInsert() {
        MigrationLintRules.Result result = MigrationLintRules.analyze(
            "INSERT INTO sys_menu (id, menu_code) VALUES (1, 'demo');");

        assertEquals(1, result.violations());
        assertFalse(result.guarded());
        assertTrue(result.violationDetail().contains("INSERT 无守卫"), result.violationDetail());
        assertEquals(MigrationLintRules.CATEGORY_SEED, result.category());
    }

    @Test
    void defaultConfigAcceptsGuardedSeedInserts() {
        String sql = """
            INSERT IGNORE INTO sys_menu (id, menu_code) VALUES (1, 'demo');
            INSERT INTO sys_dict_item (id, item_code)
            SELECT 2, 'x' FROM DUAL
            WHERE NOT EXISTS (SELECT 1 FROM sys_dict_item WHERE id = 2);
            """;

        MigrationLintRules.Result result = MigrationLintRules.analyze(sql);

        assertEquals(0, result.violations());
        assertTrue(result.guarded());
        assertEquals(MigrationLintRules.CATEGORY_SEED, result.category());
        assertTrue(result.seedTables().contains("sys_menu"));
        assertTrue(result.seedTables().contains("sys_dict_item"));
    }

    @Test
    void defaultConfigFlagsSeedUpdateAndReplace() {
        String sql = """
            UPDATE sys_role SET role_name = 'x' WHERE id = 1;
            REPLACE INTO sys_system_config (id, config_key) VALUES (1, 'k');
            """;

        MigrationLintRules.Result result = MigrationLintRules.analyze(sql);

        assertEquals(2, result.violations());
        assertTrue(result.violationDetail().contains("UPDATE 种子表"), result.violationDetail());
        assertTrue(result.violationDetail().contains("REPLACE INTO 种子表"), result.violationDetail());
        assertEquals(MigrationLintRules.CATEGORY_FIX, result.category());
    }

    @Test
    void defaultConfigFlagsCreateTableWithoutCollate() {
        MigrationLintRules.Result missing = MigrationLintRules.analyze(
            "CREATE TABLE `t` (`id` bigint NOT NULL COMMENT '主键ID') ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;");
        assertEquals(1, missing.violations());
        assertTrue(missing.violationDetail().contains("COLLATE"), missing.violationDetail());
        assertEquals(MigrationLintRules.CATEGORY_DDL, missing.category());

        MigrationLintRules.Result ok = MigrationLintRules.analyze(
            "CREATE TABLE `t` (`id` bigint NOT NULL COMMENT '主键ID') "
                + "ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;");
        assertEquals(0, ok.violations());
    }

    @Test
    void defaultConfigMarksDestructiveDdlWithoutCountingViolation() {
        MigrationLintRules.Result result = MigrationLintRules.analyze(
            "ALTER TABLE `t` MODIFY COLUMN `c` varchar(8) NOT NULL COMMENT '列';");

        assertEquals(0, result.violations());
        assertTrue(result.destructive());
        assertEquals(MigrationLintRules.CATEGORY_BREAK, result.category());
    }

    @Test
    void disabledInsertGuardRuleSkipsViolationButStillMarksUnguarded() {
        MigrationLintRules.RuleConfig config = new MigrationLintRules.RuleConfig(
            MigrationLintRules.SEED_TABLES, Set.of(
                MigrationLintRules.RULE_SEED_UPDATE_FORBIDDEN,
                MigrationLintRules.RULE_DDL_COLLATE_REQUIRED,
                MigrationLintRules.RULE_DDL_DESTRUCTIVE_WARN));

        MigrationLintRules.Result result = MigrationLintRules.analyze(
            "INSERT INTO sys_menu (id, menu_code) VALUES (1, 'demo');", config);

        assertEquals(0, result.violations());
        assertFalse(result.guarded());
        assertEquals(MigrationLintRules.CATEGORY_SEED, result.category());
    }

    @Test
    void disabledDestructiveRuleTurnsBreakIntoPlainDdl() {
        MigrationLintRules.RuleConfig config = new MigrationLintRules.RuleConfig(
            MigrationLintRules.SEED_TABLES, Set.of(
                MigrationLintRules.RULE_SEED_INSERT_GUARD,
                MigrationLintRules.RULE_SEED_UPDATE_FORBIDDEN,
                MigrationLintRules.RULE_DDL_COLLATE_REQUIRED));

        MigrationLintRules.Result result = MigrationLintRules.analyze(
            "ALTER TABLE `t` MODIFY COLUMN `c` varchar(8) NOT NULL COMMENT '列';", config);

        assertFalse(result.destructive());
        assertEquals(MigrationLintRules.CATEGORY_DDL, result.category());
    }

    @Test
    void customSeedTableListReplacesBuiltInList() {
        MigrationLintRules.RuleConfig config = new MigrationLintRules.RuleConfig(
            Set.of("CUSTOM_SEED"), MigrationLintRules.DEFAULT_ENABLED_RULES);

        // 自定义清单外的 sys_menu 不再当种子表：无守卫 INSERT 不计违规、不归 SEED
        MigrationLintRules.Result notSeed = MigrationLintRules.analyze(
            "INSERT INTO sys_menu (id, menu_code) VALUES (1, 'demo');", config);
        assertEquals(0, notSeed.violations());
        assertTrue(notSeed.seedTables().isEmpty());
        assertEquals(MigrationLintRules.CATEGORY_DML, notSeed.category());

        // 清单内的表名大小写不敏感
        MigrationLintRules.Result seed = MigrationLintRules.analyze(
            "INSERT INTO custom_seed (id) VALUES (1);", config);
        assertEquals(1, seed.violations());
        assertEquals("custom_seed", seed.seedTables());
    }

    @Test
    void ruleConfigNullFieldsFallBackToDefaults() {
        MigrationLintRules.RuleConfig config = new MigrationLintRules.RuleConfig(null, null);

        assertTrue(config.ruleEnabled(MigrationLintRules.RULE_SEED_INSERT_GUARD));
        assertTrue(config.seedTables().containsAll(MigrationLintRules.SEED_TABLES));
        assertEquals(MigrationLintRules.DEFAULT_ENABLED_RULES, config.enabledRuleKeys());
    }

    @Test
    void builtInSeedTablesIncludeUpgradeGovernanceConfigTables() {
        assertTrue(MigrationLintRules.SEED_TABLES.contains("sys_upgrade_rule"));
        assertTrue(MigrationLintRules.SEED_TABLES.contains("sys_upgrade_seed_table"));
        assertEquals(4, MigrationLintRules.DEFAULT_ENABLED_RULES.size());
    }
}
