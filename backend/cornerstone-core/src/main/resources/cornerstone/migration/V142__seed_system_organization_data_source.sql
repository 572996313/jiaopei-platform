-- ============================================================================
-- V142：组织下拉通用数据源（底座基线镜像，须与教培侧 app 的 V153 SQL 部分一字不差）
--
-- 背景：部门弹窗要选「所属组织」，以后其他页面/列表配置也要能配组织下拉。
--      统一走 sys_data_source：编码 organizations，接口取专用下拉端点
--      GET /api/organizations/institutions/options（登录即可，只回 id/编码/名称，
--      平台管理员全量、其他账号只回本机构）。
--
-- 口径：id 取 7（与教培侧 app 的 V33 种子对齐：那边 1-6 已被机构/校区/学期/教室/时段/角色占用；
--      底座 V101 只种了 1 机构与 6 角色，2-5 留给下游业务侧按同一顺序补，7 都不会撞车）。
--      与 1-6 一样属于内置数据源：允许编辑、不允许删除（DataSourceServiceImpl 的禁删区间同步到 7）。
--
-- 归属：sys_data_source 是底座表，本文件须与教培侧
--      app/src/main/resources/db/migration/V153 的 SQL 内容一字不差。
-- 生产兼容自查：纯 DML，INSERT IGNORE + 显式 id；唯一键 uk_data_source_code(source_code)
--      兜底，整脚本重放结果一致。
-- ============================================================================

INSERT IGNORE INTO `sys_data_source`
    (`id`, `source_code`, `source_name`, `endpoint`, `method`, `value_key`, `label_key`,
     `param_defs`, `source_type`, `dict_type`, `description`, `status`, `remark`, `deleted`)
VALUES
    (7, 'organizations', '组织列表', '/organizations/institutions/options', 'GET', 'id', 'orgName',
     '[{"name":"keyword","required":false}]', 'api', NULL,
     '组织下拉选项（组织架构节点），供部门/用户等表单与列表配置使用', 'active',
     '内置数据源，对应 /api/organizations/institutions/options', 0);
