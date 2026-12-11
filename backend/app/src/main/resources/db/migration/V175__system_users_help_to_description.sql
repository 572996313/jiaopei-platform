-- ============================================================================
-- V175：用户管理页帮助收进列表配置 description
--
-- 背景：用户管理页把「两个页签的分工 / 左侧组织与部门树 / 注销的后果」写在宿主
--       UserManagementView.vue 的 PageHelpDialog 里，并在模板顶部手写一颗「帮助」
--       按钮。配置化列表已有统一通道：page_json.description 由 ConfigurableCrudPage
--       作为 note 传给 ConfigurableList，自动在工具栏生成「帮助」按钮（圆形刷新左侧）
--       并打开同一个弹窗。本脚本把页面级说明落到 system-users 的 description，
--       宿主不再自铺按钮和弹窗。
--
-- 说明：description 用 \n 分三段（前端按 pre-line 渲染换行），分别对应原来三个小节。
--       小程序账号 system-users-miniapp 自带 description，不动；它的帮助按钮只在自己的
--       页签出现，与后台账号互不重复。
--
-- 归属：sys_list_config 是底座表，core 基线有镜像
--       （cornerstone/migration/V164__system_users_help_to_description.sql），
--       本仓库只加载 app 侧 db/migration；两份正文须一字不差。
--
-- 兼容自查：纯 DML + MySQL 8 JSON 函数，无 DDL、无 CTE/窗口函数/IF()/PREPARE；
--          条件带 id+resource_code+deleted=0。
-- 半实施续跑：单条 UPDATE，重跑即覆盖为同一文案，幂等。
-- ============================================================================

UPDATE `sys_list_config`
SET `page_json` = JSON_SET(
        COALESCE(`page_json`, '{}'),
        '$.description',
        '两个页签的分工：「后台账号」是能在后台登录的账号，按组织与部门维护，可新增、导入、重置密码、分配角色；「小程序账号」是微信小程序自助注册的账号，没有后台登录口令，只能改资料、启停用或注销。\n左侧组织与部门树：选中组织看该组织（含下级组织）的全部账号；选中部门会连带它下面各级子部门的账号；「未分配部门」只列没有挂部门的账号。换组织/部门后列表自动回到第一页。\n注销的后果：注销会删除账号、角色分配与注册凭证，不可恢复；账号关联的业务档案保留，但会解除归属，微信绑定需要重新注册。启用中的账号要先停用才能注销。'
    ),
    `updated_at` = CURRENT_TIMESTAMP
WHERE `id` = 1
  AND `resource_code` = 'system-users'
  AND `deleted` = 0;