-- ============================================================================
-- V174：列表配置去定制化——操作日志/注册凭证/文件改用通用列配置
--
-- 背景：renderers.ts 里堆了 23 个单元格渲染器，其中不少只是「值→中文」映射或
--       空值文案，通用列类型本就能表达。本次把简单映射全部改成配置，渲染器只留
--       多字段合成/组件/运行时上下文这类真复合列：
--       1) 操作日志「操作人」去渲染器，走默认文本（空值显示 -，不再特判「未知」）；
--       2) 操作日志「端口」改 type=map + valueMap + tagTypeMap（保留三色标签）；
--       3) 操作日志「类型」改 type=map + valueMap；
--       4) 注册凭证「类型」改 type=map + valueMap；
--       5) 注册凭证「有效期至」改 type=datetime + emptyText=长期；
--       6) 文件管理「业务类型」去渲染器 + emptyText=未绑定；
--       7) 操作日志详情表单的「类型」「端口」改 type=map（详情字段已支持 valueMap/tagTypeMap）。
--
-- 归属：操作日志/注册凭证是底座概念，core 基线有镜像
--       （cornerstone/migration/V163__simplify_operlog_invitation_columns.sql），
--       本仓库只加载 app 侧 db/migration；两份正文须一字不差。
--
-- 做法：列表列按列定义做字符串替换，不整段覆盖 columns_json——管理员改过的列宽/标题
--       不能被迁移冲掉（与 V144 同一口径）。替换串与 V133/V129/V132 种子逐字一致；
--       重复执行时旧片段已不存在，无匹配即幂等空操作。
--       详情表单整段覆盖 config_json：它是种子自有内容，且不同环境被可视化编辑器
--       重排过格式，按字符串替换匹配不可靠；覆盖后 version 自增，避免乐观锁读到旧值。
--
-- 兜底：若管理员改过列表列导致替换不命中，操作人会正常回退成文本；端口/类型会显示
--       后端原始 code（admin / CREATE），可在列表配置里手工把该列改成 type=map 并补
--       valueMap（需要标签色再加 tagTypeMap）。
--
-- 兼容自查：纯 DML，无 DDL、无 CTE/窗口函数/IF()/PREPARE；条件带 id+resource_code+deleted=0。
-- 半实施续跑：四条 UPDATE 相互独立，任一失败后重跑整脚本即可（均幂等）。
-- ============================================================================

UPDATE `sys_list_config`
SET `columns_json` = REPLACE(
        REPLACE(
            REPLACE(
                `columns_json`,
                '"prop":"username","label":"操作人","width":120,"sortable":true,"renderer":"operLogOperator"',
                '"prop":"username","label":"操作人","width":120,"sortable":true'
            ),
            '"prop":"portal","label":"端口","width":90,"sortable":true,"renderer":"operLogPortal"',
            '"prop":"portal","label":"端口","width":90,"sortable":true,"type":"map","valueMap":{"admin":"管理后台","student":"学生端","parent":"家长端"},"tagTypeMap":{"admin":"primary","student":"warning","parent":"success"}'
        ),
        '"prop":"actionType","label":"类型","width":90,"sortable":true,"renderer":"operLogActionType"',
        '"prop":"actionType","label":"类型","width":90,"sortable":true,"type":"map","valueMap":{"CREATE":"新增","UPDATE":"修改","DELETE":"删除","LOGIN":"登录","LOGOUT":"登出","OTHER":"其他"}'
    ),
    `updated_at` = CURRENT_TIMESTAMP
WHERE `id` = 1009
  AND `resource_code` = 'system-operlogs'
  AND `deleted` = 0;

UPDATE `sys_list_config`
SET `columns_json` = REPLACE(
        REPLACE(
            `columns_json`,
            '"prop":"kind","label":"类型","width":90,"sortable":true,"renderer":"invitationKind"',
            '"prop":"kind","label":"类型","width":90,"sortable":true,"type":"map","valueMap":{"INVITE":"邀请码","ACTIVATE":"激活码"}'
        ),
        '"prop":"expiresAt","label":"有效期至","width":170,"sortable":true,"renderer":"invitationExpires"',
        '"prop":"expiresAt","label":"有效期至","width":170,"sortable":true,"type":"datetime","emptyText":"长期"'
    ),
    `updated_at` = CURRENT_TIMESTAMP
WHERE `id` = 1005
  AND `resource_code` = 'system-invitations'
  AND `deleted` = 0;

UPDATE `sys_list_config`
SET `columns_json` = REPLACE(
        `columns_json`,
        '"prop":"bizType","label":"业务类型","minWidth":150,"renderer":"fileBizType"',
        '"prop":"bizType","label":"业务类型","minWidth":150,"emptyText":"未绑定"'
    ),
    `updated_at` = CURRENT_TIMESTAMP
WHERE `id` = 1008
  AND `resource_code` = 'system-files'
  AND `deleted` = 0;

UPDATE `sys_form_config`
SET `config_json` = '{
   "title": "操作日志详情",
   "width": "560px",
   "labelWidth": "96px",
   "labelPosition": "right",
   "dataSource": {"type": "row"},
   "fields": [
     {"field": "createdAt", "label": "操作时间", "type": "datetime", "gridSpan": 2},
     {"field": "operation", "label": "操作名称", "type": "text", "gridSpan": 2},
     {"field": "actionType", "label": "操作类型", "type": "map", "valueMap": {"CREATE": "新增", "UPDATE": "修改", "DELETE": "删除", "LOGIN": "登录", "LOGOUT": "登出", "OTHER": "其他"}, "gridSpan": 1},
     {"field": "success", "label": "状态", "type": "renderer", "renderer": "operLogSuccess", "gridSpan": 1},
     {"field": "username", "label": "操作人", "type": "text", "gridSpan": 1},
     {"field": "portal", "label": "端口", "type": "map", "valueMap": {"admin": "管理后台", "student": "学生端", "parent": "家长端"}, "tagTypeMap": {"admin": "primary", "student": "warning", "parent": "success"}, "gridSpan": 1},
     {"field": "loginProvider", "label": "登录渠道", "type": "text", "gridSpan": 1},
     {"field": "method", "label": "请求方法", "type": "text", "gridSpan": 1},
     {"field": "path", "label": "请求路径", "type": "text", "gridSpan": 2},
     {"field": "clientIp", "label": "客户端IP", "type": "text", "gridSpan": 1},
     {"field": "durationMs", "label": "耗时", "type": "text", "suffix": " ms", "gridSpan": 1},
     {"field": "traceId", "label": "链路ID", "type": "text", "gridSpan": 2},
     {"field": "userAgent", "label": "User-Agent", "type": "pre", "gridSpan": 2},
     {"field": "params", "label": "请求参数", "type": "pre", "gridSpan": 2},
     {"field": "errorMsg", "label": "异常信息", "type": "pre", "gridSpan": 2}
   ]
 }',
    `version` = `version` + 1
WHERE `id` = 2001
  AND `form_key` = 'system-operlogs:detail'
  AND `deleted` = 0;
