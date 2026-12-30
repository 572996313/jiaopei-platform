package com.cornerstone.core.system.upgrade;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 迁移脚本静态规则引擎（「产品 → 项目升级口径」的系统侧实现）。
 *
 * <p>口径与 {@code scripts/migration-lint.sh} 保持一致（脚本管 CI 门禁，这里管迁移档案），
 * 两处改口径必须同步：种子表清单、守卫判据（NOT EXISTS 判重 / INSERT IGNORE）、
 * 破坏性 DDL 词表（只认 DROP/ALTER 动词语句，建表注释里的词样不算）、建表缺 COLLATE。</p>
 *
 * <p>只做静态分析，不执行任何语句；精度按行剥注释 + 分号断句，与脚本同档，
 * 字符串字面量里恰好出现 {@code --} 或分号的极端情况允许误判——档案是核对清单的
 * 生成依据，宁可多标一条人工核对，不可漏标。</p>
 */
public final class MigrationLintRules {

    /**
     * 种子表清单：这些表上的行承载项目定制（菜单/功能/角色/字典/列表与表单配置/工作台/
     * 系统参数/数据源/动态表/码规则/数据范围绑定/岗位模板），产品迁移只许缺了才插。
     * 与 {@code scripts/lib/seed-tables.sh} 同步维护，改一边必须改另一边。
     */
    public static final Set<String> SEED_TABLES = Set.of(
        "sys_menu", "sys_feature", "sys_feature_api",
        "sys_role", "sys_role_feature", "sys_role_menu",
        "sys_dict_type", "sys_dict_item",
        "sys_list_config", "sys_form_config",
        "sys_workbench", "sys_workbench_card", "sys_workbench_role_rel", "sys_workbench_user_pref",
        "sys_system_config", "sys_data_source", "sys_dynamic_table", "sys_code_rule",
        "sys_data_scope_resource", "sys_data_scope_resource_binding",
        "sys_job_template", "sys_job_template_item", "sys_job_template_scope");

    /** 主分类：涉及种子写 / 种子改写 / 两者 / 破坏性 DDL / 普通 DDL / 纯数据迁移 */
    public static final String CATEGORY_SEED = "SEED";
    public static final String CATEGORY_FIX = "FIX";
    public static final String CATEGORY_SEED_FIX = "SEED_FIX";
    public static final String CATEGORY_BREAK = "BREAK";
    public static final String CATEGORY_DDL = "DDL";
    public static final String CATEGORY_DML = "DML";

    /** 违规明细摘要单条截断长度与总长上限，超长截断——档案列是 text，不是全文存档 */
    private static final int DETAIL_LINE_MAX = 120;
    private static final int DETAIL_TOTAL_MAX = 500;

    /**
     * 静态分析结果。
     *
     * @param category        主分类（种子写与种子改写并存时归 SEED_FIX；破坏性信息看 destructive）
     * @param seedTables      涉及的种子表，逗号分隔（INSERT 与 UPDATE 合并去重）
     * @param guarded         种子 INSERT 是否全部带守卫（无种子 INSERT 时恒 true）
     * @param violations      违规语句数（无守卫种子 INSERT + 种子 UPDATE/REPLACE + 建表缺 COLLATE）
     * @param violationDetail 违规语句摘要，换行分隔，超长截断
     * @param destructive     是否含破坏性 DDL（DROP TABLE/COLUMN、MODIFY/CHANGE COLUMN）
     */
    public record Result(String category, String seedTables, boolean guarded,
                         int violations, String violationDetail, boolean destructive) {
    }

    private MigrationLintRules() {
    }

    /** 分析一个迁移脚本内容。空脚本归 DML（无 DDL 无种子操作）。 */
    public static Result analyze(String sql) {
        List<String> seedInserts = new ArrayList<>();
        List<String> seedUpdates = new ArrayList<>();
        List<String> violations = new ArrayList<>();
        Set<String> seedTables = new LinkedHashSet<>();
        boolean destructive = false;
        boolean hasAddDdl = false;
        boolean hasOtherDml = false;
        boolean unguardedInsert = false;

        for (String stmt : splitStatements(sql)) {
            String verb = verbOf(stmt);
            String table = targetTable(stmt, verb);
            boolean seed = table != null && SEED_TABLES.contains(table.toLowerCase(Locale.ROOT));
            switch (verb) {
                case "insert" -> {
                    if (seed) {
                        seedTables.add(table);
                        seedInserts.add(stmt);
                        if (!isGuarded(stmt)) {
                            unguardedInsert = true;
                            violations.add("INSERT 无守卫 → " + table + "：" + abbreviate(stmt));
                        }
                    } else {
                        hasOtherDml = true;
                    }
                }
                case "replace" -> {
                    if (seed) {
                        seedTables.add(table);
                        seedUpdates.add(stmt);
                        violations.add("REPLACE INTO 种子表 → " + table + "：" + abbreviate(stmt));
                    } else {
                        hasOtherDml = true;
                    }
                }
                case "update" -> {
                    if (seed) {
                        seedTables.add(table);
                        seedUpdates.add(stmt);
                        violations.add("UPDATE 种子表 → " + table + "：" + abbreviate(stmt));
                    } else {
                        hasOtherDml = true;
                    }
                }
                case "create" -> {
                    if (stmt.toLowerCase(Locale.ROOT).contains("create table")) {
                        hasAddDdl = true;
                        if (!mentionsCollate(stmt)) {
                            violations.add("CREATE TABLE 未写 COLLATE：" + abbreviate(stmt));
                        }
                    }
                }
                case "alter", "drop" -> {
                    if (isDestructive(stmt)) {
                        destructive = true;
                    } else {
                        hasAddDdl = true;
                    }
                }
                case "delete" -> hasOtherDml = true;
                default -> { /* 其他语句（如 SET）不影响分类 */ }
            }
        }

        String category = classify(seedInserts, seedUpdates, destructive, hasAddDdl, hasOtherDml);
        String detail = String.join("\n", violations);
        if (detail.length() > DETAIL_TOTAL_MAX) {
            detail = detail.substring(0, DETAIL_TOTAL_MAX);
        }
        return new Result(category, String.join(",", seedTables),
            !unguardedInsert, violations.size(), detail, destructive);
    }

    /** 行级剥 {@code --} 注释后按分号断句（与 shell 脚本同精度）。 */
    static List<String> splitStatements(String sql) {
        List<String> statements = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String line : sql.split("\n", -1)) {
            int comment = line.indexOf("--");
            String stripped = comment >= 0 ? line.substring(0, comment) : line;
            current.append(stripped).append('\n');
            int semicolon;
            while ((semicolon = current.indexOf(";")) >= 0) {
                String stmt = current.substring(0, semicolon).trim();
                current.delete(0, semicolon + 1);
                if (!stmt.isEmpty()) {
                    statements.add(stmt);
                }
            }
        }
        String rest = current.toString().trim();
        if (!rest.isEmpty()) {
            statements.add(rest);
        }
        return statements;
    }

    /** 语句首动词（小写），无法识别返回空串。 */
    private static String verbOf(String stmt) {
        String s = stmt.trim().toLowerCase(Locale.ROOT);
        if (s.startsWith("insert")) {
            return "insert";
        }
        if (s.startsWith("update")) {
            return "update";
        }
        if (s.startsWith("replace")) {
            return "replace";
        }
        if (s.startsWith("delete")) {
            return "delete";
        }
        if (s.startsWith("create")) {
            return "create";
        }
        if (s.startsWith("alter")) {
            return "alter";
        }
        if (s.startsWith("drop")) {
            return "drop";
        }
        return "";
    }

    /** 目标表名：INSERT [IGNORE] INTO x / UPDATE x / REPLACE INTO x 的 x，小写；识别不出返回 null。 */
    private static String targetTable(String stmt, String verb) {
        String s = stmt.replaceAll("\\s+", " ").trim();
        String prefix = switch (verb) {
            case "insert" -> s.toLowerCase(Locale.ROOT).startsWith("insert ignore")
                ? "INSERT IGNORE INTO " : "INSERT INTO ";
            case "update" -> "UPDATE ";
            case "replace" -> "REPLACE INTO ";
            default -> null;
        };
        if (prefix == null) {
            return null;
        }
        int at = indexOfIgnoreCase(s, prefix);
        if (at < 0) {
            return null;
        }
        String rest = s.substring(at + prefix.length()).trim();
        if (rest.startsWith("`")) {
            int end = rest.indexOf('`', 1);
            return end > 0 ? rest.substring(1, end).toLowerCase(Locale.ROOT) : null;
        }
        int end = rest.indexOf(' ');
        String name = end > 0 ? rest.substring(0, end) : rest;
        // 带别名/列清单等后续内容时已由空格截断；纯表名场景直接返回
        return name.isEmpty() ? null : name.toLowerCase(Locale.ROOT);
    }

    /** 守卫判据：INSERT IGNORE（按主键缺了才插）或语句含 NOT EXISTS 判重（WHERE/AND 前缀都认）。 */
    private static boolean isGuarded(String stmt) {
        String s = stmt.toLowerCase(Locale.ROOT);
        return s.startsWith("insert ignore") || s.contains("not exists");
    }

    /** 破坏性 DDL：DROP TABLE/COLUMN、MODIFY/CHANGE COLUMN（与脚本词表一致）。 */
    private static boolean isDestructive(String stmt) {
        String s = stmt.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        return s.contains("drop table") || s.contains("drop column")
            || s.contains("modify column") || s.contains("change column");
    }

    /** 建表语句是否显式写了 COLLATE（COLLATE= 或 COLLATE 空格）。 */
    private static boolean mentionsCollate(String stmt) {
        return stmt.toUpperCase(Locale.ROOT).matches("(?s).*COLLATE[=\\s].*");
    }

    private static String abbreviate(String stmt) {
        String s = stmt.replaceAll("\\s+", " ").trim();
        return s.length() <= DETAIL_LINE_MAX ? s : s.substring(0, DETAIL_LINE_MAX);
    }

    private static int indexOfIgnoreCase(String haystack, String needle) {
        return haystack.toLowerCase(Locale.ROOT).indexOf(needle.toLowerCase(Locale.ROOT));
    }

    private static String classify(List<String> seedInserts, List<String> seedUpdates,
                                   boolean destructive, boolean hasAddDdl, boolean hasOtherDml) {
        boolean seedWrite = !seedInserts.isEmpty();
        boolean seedFix = !seedUpdates.isEmpty();
        if (seedWrite && seedFix) {
            return CATEGORY_SEED_FIX;
        }
        if (seedWrite) {
            return CATEGORY_SEED;
        }
        if (seedFix) {
            return CATEGORY_FIX;
        }
        if (destructive) {
            return CATEGORY_BREAK;
        }
        if (hasAddDdl) {
            return CATEGORY_DDL;
        }
        return CATEGORY_DML;
    }
}
