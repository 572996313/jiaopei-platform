-- ============================================================================
-- V141：移除「机构资料」页（底座基线镜像，须与教培侧 app 的 V152 SQL 部分一字不差）
--
-- 背景：组织架构页（菜单 id=29）已能维护组织的名称、联系人、电话、地址与状态，
--      「机构资料」这种"只维护当前登录机构"的单记录页与它重复，正式下线。
--
-- 处置：
--   1) tenant:read 在 V105 起挂在「机构资料」页节点 8 上（读码归位到页面节点），页面下线后
--      必须把码挪到接替它的两个页面：组织架构页 29 与部门管理页 30。组织树/部门树的 GET
--      仍要 tenant:read，且权限总览以注解注册表为权威源，码没有页面节点会显示成"已登记未挂菜单"；
--      两页分别挂一份，是为了让"只勾部门管理"的角色也能读部门树，不必连带勾组织架构页。
--   2) 8（机构资料页面节点）与 114（机构资料维护按钮节点）连同授权行一并物理删除；
--      tenant:write 仍由 125（组织架构维护）与 126（部门维护）承载。
--   3) 删除列表配置 system-institution（V131 种下的 1017 行），页面没了配置也不留。
--
-- 归属：sys_menu / sys_list_config 都是底座表，本文件须与教培侧
--      app/src/main/resources/db/migration/V152 的 SQL 内容一字不差。
--
-- 生产兼容自查：纯 DML，无 DDL、无 CTE/窗口函数/IF()/PREPARE；UPDATE 按显式 id 且值固定，
--      DELETE 均按显式条件，整脚本重放结果一致（再跑一次 UPDATE 同为相同值，DELETE 删 0 行）。
-- ============================================================================

UPDATE `sys_menu`
SET `permission_code` = 'tenant:read',
    `remark` = '组织架构页；勾选即授组织树读取码，维护仍由「组织架构维护」按钮授予'
WHERE `id` = 29 AND `deleted` = 0;

UPDATE `sys_menu`
SET `permission_code` = 'tenant:read',
    `remark` = '部门管理页；勾选即授组织树/部门树读取码，维护仍由「部门维护」按钮授予'
WHERE `id` = 30 AND `deleted` = 0;

DELETE FROM `sys_role_menu` WHERE `menu_id` IN (8, 114);

DELETE FROM `sys_menu` WHERE `id` IN (8, 114);

DELETE FROM `sys_list_config` WHERE `resource_code` = 'system-institution';
