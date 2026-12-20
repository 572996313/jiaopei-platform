-- 用户管理列表的「角色」列从角色编码改为角色名称
-- 背景：列表此前渲染 roleCodes（T_ROLE_EVEN_MENU 这类编码），业务人员看不懂；
-- 后端 UserView 已新增 roleNames（与 roleCodes 一一对应），本迁移把列配置切到 roleNames。
-- 幂等口径：精确子串替换，只有旧配置存在时才更新，重复执行不产生变化。

UPDATE sys_list_config
SET columns_json = REPLACE(
    columns_json,
    '{"prop": "roleCodes", "type": "tags", "label": "角色", "minWidth": 160}',
    '{"prop": "roleNames", "type": "tags", "label": "角色", "minWidth": 160}')
WHERE resource_code = 'system-users'
  AND deleted = 0
  AND columns_json LIKE '%"prop": "roleCodes", "type": "tags", "label": "角色"%';
