-- ============================================================================
-- V129：注册凭证改为可配置列表（sys_list_config 新增一行）
--
-- 背景：注册凭证页原为手写表格 + 手写筛选 + 手写分页，本次改为「配置 + 几十行宿主」。
--       创建邀请码 / 生成激活码是两套不同 payload 的弹窗，停用是单向动作，
--       都保留在宿主通过 extraActions 注入；配置只管列表列、筛选与按钮。
--
-- 归属：注册凭证是底座概念（sys_auth_invitation），core 基线里有一份同内容镜像
--       （cornerstone/migration/V127__seed_system_invitation_list_config.sql），
--       本仓库只加载 app 侧 db/migration，两份内容须保持一致。
--
-- 兼容自查：纯 DML，无 DDL、无 CTE/窗口函数/IF()/PREPARE；INSERT IGNORE + 显式 id，
--          唯一键 (resource_code, deleted)，整脚本重放结果一致。
--          id 取 1005：小号段 1~3 留给底座种子，业务/系统资源从 1004 起顺延。
-- ============================================================================

INSERT IGNORE INTO `sys_list_config`
    (`id`, `resource_code`, `resource_name`, `endpoint`, `page_size`,
     `columns_json`, `query_json`, `actions_json`, `form_json`, `page_json`, `dialog_json`,
     `status`, `remark`, `deleted`)
VALUES
(1005, 'system-invitations', '注册凭证', '/system/invitations/page', 20,
 '[
   {"prop":"code","label":"凭证码","minWidth":190,"fixed":"left","sortable":true,"renderer":"invitationCode"},
   {"prop":"kind","label":"类型","width":90,"sortable":true,"renderer":"invitationKind"},
   {"prop":"institutionName","label":"机构","minWidth":140,"showOverflowTooltip":true},
   {"prop":"roleName","label":"角色 / 目标账号","minWidth":150,"showOverflowTooltip":true,"renderer":"invitationTarget"},
   {"prop":"usedCount","label":"用量","width":100,"align":"right","sortable":true,"renderer":"invitationUsage"},
   {"prop":"expiresAt","label":"有效期至","width":170,"sortable":true,"renderer":"invitationExpires"},
   {"prop":"status","label":"状态","width":110,"sortable":true,"renderer":"invitationAvailability"},
   {"prop":"remark","label":"备注","minWidth":140,"showOverflowTooltip":true,"sortable":true}
 ]',
 '[
   {"field":"keyword","label":"关键字","type":"input","operator":"eq","placeholder":"凭证码 / 备注"},
   {"field":"kind","label":"类型","type":"select","operator":"eq","placeholder":"全部类型","options":[{"label":"邀请码","value":"INVITE"},{"label":"激活码","value":"ACTIVATE"}]},
   {"field":"status","label":"状态","type":"select","operator":"eq","placeholder":"全部状态","options":[{"label":"启用","value":"active"},{"label":"停用","value":"disabled"}]}
 ]',
 '[
   {"action":"invitation-create-activation","label":"生成激活码","position":"toolbar","permission":"system:invitation:manage","actionType":"custom"},
   {"action":"invitation-create-invite","label":"创建邀请码","position":"toolbar","buttonType":"primary","permission":"system:invitation:manage","actionType":"custom"},
   {"action":"invitation-disable","label":"停用","position":"row","buttonType":"danger","permission":"system:invitation:manage","actionType":"custom"}
 ]',
 NULL,
 '{"emptyText":"当前筛选范围下暂无凭证。"}',
 NULL,
 'active', '系统-注册凭证列表（配置化）', 0);
