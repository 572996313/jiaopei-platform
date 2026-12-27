-- ============================================================================
-- V228：补写部门弹窗表单的注册表控件声明（修复 V227 的静默空操作）
--
-- 背景：V227 给 system-departments:dialog 的两个 type=custom 字段写 control/clearsOn
--       时，用 REPLACE(JSON_UNQUOTE(JSON_SEARCH(...)), '$.field', '$.control') 推导
--       JSON 路径——但 '$.fields[1].field' 里 '.field'/'$.field' 子串出现两次
--       （"fields" 里也有一份），REPLACE 全量替换后得到 '$.controls[1].control'：
--       路径语法合法、容器不存在，JSON_SET 静默跳过，语句"成功"却什么都没改。
--       本文件改用 REGEXP_REPLACE 锚定路径末尾（'\.field$' → '.control'/'.clearsOn'），
--       对 V227 之后的行补齐两处控件声明：
--         parentId  → control=departmentParentTree、clearsOn=["institutionId"]
--         leaderUserId → control=departmentLeaderSelect、clearsOn=["institutionId"]
--
--       按 field 名 JSON_SEARCH 定位，字段顺序无关；同值重放结果一致，可重复执行。
--       无 DDL/CTE/窗口函数/IF()/PREPARE。
--
-- 归属：菜单与表单都是底座持有的行，本文件须与核心侧
--   cornerstone-core/src/main/resources/cornerstone/migration/V195__department_form_control_keys.sql
--   的 SQL 内容一字不差。
-- ============================================================================

UPDATE `sys_form_config`
SET `config_json` = JSON_SET(
        `config_json`,
        REGEXP_REPLACE(JSON_UNQUOTE(JSON_SEARCH(`config_json`, 'one', 'parentId', NULL, '$.fields[*].field')), '\\.field$', '.control'),
        'departmentParentTree',
        REGEXP_REPLACE(JSON_UNQUOTE(JSON_SEARCH(`config_json`, 'one', 'leaderUserId', NULL, '$.fields[*].field')), '\\.field$', '.control'),
        'departmentLeaderSelect',
        REGEXP_REPLACE(JSON_UNQUOTE(JSON_SEARCH(`config_json`, 'one', 'parentId', NULL, '$.fields[*].field')), '\\.field$', '.clearsOn'),
        CAST('["institutionId"]' AS JSON),
        REGEXP_REPLACE(JSON_UNQUOTE(JSON_SEARCH(`config_json`, 'one', 'leaderUserId', NULL, '$.fields[*].field')), '\\.field$', '.clearsOn'),
        CAST('["institutionId"]' AS JSON)
    )
WHERE `form_key` = 'system-departments:dialog'
  AND `deleted` = 0
  AND JSON_SEARCH(`config_json`, 'one', 'parentId', NULL, '$.fields[*].field') IS NOT NULL
  AND JSON_SEARCH(`config_json`, 'one', 'leaderUserId', NULL, '$.fields[*].field') IS NOT NULL;
