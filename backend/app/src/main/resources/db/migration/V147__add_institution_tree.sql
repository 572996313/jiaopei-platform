-- ============================================================================
-- V147：机构表升级为组织层级树（教培侧镜像，须与 cornerstone-core 的 V136 一字不差）
--
-- 背景：上市拆分后同一套系统里存在多个企业节点（如河南利源集团、河南利源股份集团），
--      需要在 sys_institution 上表达上下级。新增列全部可空或带默认值，存量数据零影响：
--      原有机构一律成为顶级组织（org_level=1，org_path=/<id>/）。
--
-- 口径：
--   parent_id  NULL=顶级组织；
--   org_path   物化路径 /1/12/，子树查询用前缀 LIKE，不递归、不用 CTE；
--   org_level  顶级=1，逐级 +1；
--   org_type   GROUP集团 / COMPANY企业 / BRANCH分支机构，存量默认 COMPANY；
--   sort_no    同级排序，默认 0。
--
-- 归属：机构是底座表（sys_ 前缀），本文件须与核心侧 cornerstone/migration/V136 一字不差。
--
-- 生产兼容自查：
--   1) 普通 ALTER + 一次回填 UPDATE + 两个普通索引，无 CTE/窗口函数/JSON_TABLE/IF()；
--   2) VARCHAR 加列显式 COLLATE=utf8mb4_unicode_ci；
--   3) 无 MariaDB IF [NOT] EXISTS 方言；
--   4) 半实施失败时按「迁移脚本生产兼容检查」第 5 条手工续跑（ADD COLUMN 重放会 1060）。
-- ============================================================================

ALTER TABLE `sys_institution`
    ADD COLUMN `parent_id` BIGINT NULL COMMENT '上级机构ID，NULL=顶级组织' AFTER `id`,
    ADD COLUMN `org_path` VARCHAR(512) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT '' COMMENT '组织物化路径，形如/1/12/' AFTER `parent_id`,
    ADD COLUMN `org_level` INT NOT NULL DEFAULT 1 COMMENT '组织层级，顶级=1' AFTER `org_path`,
    ADD COLUMN `org_type` VARCHAR(32) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'COMPANY' COMMENT '组织类型：GROUP集团/COMPANY企业/BRANCH分支机构' AFTER `org_level`,
    ADD COLUMN `sort_no` INT NOT NULL DEFAULT 0 COMMENT '同级排序' AFTER `org_type`;

UPDATE `sys_institution`
SET `org_path` = CONCAT('/', `id`, '/'),
    `org_level` = 1
WHERE `deleted` = 0
  AND `org_path` = '';

CREATE INDEX `idx_sys_institution_parent` ON `sys_institution` (`parent_id`);
CREATE INDEX `idx_sys_institution_path` ON `sys_institution` (`org_path`);
