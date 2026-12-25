-- ============================================================================
-- V216：新增顶层隐藏页面「系统能力」（底座侧镜像见 cornerstone-core 的 V186，
--       两份 DML 一字不差）
--
-- 背景：小程序端访问、文件上传这类能力不属于任何业务页面，却被兜底挂在
--       「页面功能」页下，角色授权时语义不干净。这里建一个不可见页面承载它们：
--       visible=0 → 不进侧边栏、不生成路由；menu_type=menu → 仍可作为页面功能宿主。
--
-- 功能行的迁移不放在这里：全新库 Flyway 先于 FeatureBootstrap 执行，此时功能还不存在。
-- 由启动任务 CapabilityFeatureBootstrap（@Order(110)）按 legacy_permission_code 幂等迁移。
--
-- 生产兼容自查：纯 INSERT + UPDATE；不改历史脚本，不依赖 JSON 函数。
-- ============================================================================

INSERT INTO sys_menu (`id`, `portal`, `parent_id`, `menu_code`, `menu_name`, `menu_type`,
                      `path`, `component`, `props_json`, `permission_code`, `icon`, `sort_no`,
                      `visible`, `status`, `remark`, `deleted`)
VALUES (224, 'admin', NULL, 'system_capabilities', '系统能力', 'menu',
        NULL, NULL, NULL, NULL, 'SetUp', 90,
        0, 'active', '系统内置：跨页面能力（小程序端访问、文件上传等），不进入侧边栏', 0);

-- 功能名仍写着旧概念，统一改成「功能」
UPDATE sys_feature
SET `feature_name` = '授权页面与功能'
WHERE `feature_key` = 'role-assign-menus'
  AND `feature_name` = '授权页面与按钮';
