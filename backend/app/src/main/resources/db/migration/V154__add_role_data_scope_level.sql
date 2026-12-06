-- ============================================================================
-- V154：角色数据范围补「档位」（教培侧，须与 cornerstone-core 的 V143 SQL 部分一字不差）
--
-- 背景：原先 sys_role_data_scope 只有「全部(scope_value=0) / 指定白名单」两态，
--      角色授权界面缺 企业级 / 企业及以下级 / 部门级 / 部门及以下级 / 个人级 / 自定义 六档。
--      本次给每行补 scope_level 记录档位，维度仍由 scope_type 承载。
--
-- 口径：
--   ALL            企业级，整机构可见；落一行 scope_value = 0
--   ORG_AND_BELOW  企业及以下级，登录机构及其下级组织；落一行 scope_value = 0
--   DEPT           部门级，values 为部门 ID
--   DEPT_AND_BELOW 部门及以下级，values 为部门 ID（含下级部门）
--   SELF           个人级，只到自己名下；落一行 scope_value = 0
--   CUSTOM         自定义，values 为白名单节点
--
-- 存量回填：scope_value = 0 的行原本就是「全部」，回填为 ALL；其余保持 CUSTOM，
--          行为与升级前一致（原先的「指定」即自定义白名单）。
--          唯一键不含 scope_level，物理删除仍按 (角色, 机构, 维度) 整组清，不会撞键。
--
-- 归属：sys_role_data_scope 是底座表，本文件须与核心侧 cornerstone/migration/V143
--      的 SQL 部分一字不差（仅头部归属说明不同）。
-- 生产兼容自查：普通 ALTER + UPDATE，无 CTE/窗口函数/IF()；列显式声明 COLLATE，
--      不随服务器默认字符集漂移。
-- 半实施失败处理：若 ALTER 已成功、UPDATE 失败，只需重跑下面这一条 UPDATE；
--      若 ALTER 本身失败则整脚本重跑（ADD COLUMN 非 IF NOT EXISTS，重复执行会报 1060，
--      先人工确认列不存在再重跑）。
-- ============================================================================

ALTER TABLE `sys_role_data_scope`
    ADD COLUMN `scope_level` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'CUSTOM'
        COMMENT '数据范围档位：ALL/ORG_AND_BELOW/DEPT/DEPT_AND_BELOW/SELF/CUSTOM'
        AFTER `scope_value`;

-- 存量「全部」行（哨兵 0）回填为 ALL，其余保留默认 CUSTOM
UPDATE `sys_role_data_scope` SET `scope_level` = 'ALL' WHERE `scope_value` = 0;
