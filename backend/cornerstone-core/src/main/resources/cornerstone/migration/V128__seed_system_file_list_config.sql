-- ============================================================================
-- V128：文件管理改为可配置列表（底座基线镜像）
--
-- 文件是底座概念（sys_file），app 侧 V132 已种同一行；
-- 本脚本供全新项目把 cornerstone.flyway.locations 指到 cornerstone/migration 时
-- 直接获得同样的列表配置。两份内容须一字不差（id/resource_code/六段 JSON）。
--
-- 下载、删除、清理孤儿文件是宿主动作（删除要按业务绑定禁用，清理是全局动作），
-- 走 extraActions；本页没有新增/编辑表单，form_json 为空。
--
-- 时间筛选：FilePageQuery 的 createdFrom/createdTo 是 LocalDateTime（ISO 绑定），
--           query_json 用 datetimerange + valueFormat=YYYY-MM-DDTHH:mm:ss，
--           两个值分别作为 createdFrom / createdTo 两个平铺参数发出。
--
-- 兼容自查：纯 DML，无 DDL、无 CTE/窗口函数/IF()/PREPARE；INSERT IGNORE + 显式 id，
--          唯一键 (resource_code, deleted)，整脚本重放结果一致。
-- ============================================================================

INSERT IGNORE INTO `sys_list_config`
    (`id`, `resource_code`, `resource_name`, `endpoint`, `page_size`,
     `columns_json`, `query_json`, `actions_json`, `form_json`, `page_json`, `dialog_json`,
     `status`, `remark`, `deleted`)
VALUES
(1008, 'system-files', '文件管理', '/system/files/page', 20,
 '[
   {"prop":"fileId","label":"预览","width":76,"align":"center","renderer":"fileThumbnail"},
   {"prop":"fileName","label":"文件名","minWidth":220,"sortable":true,"showOverflowTooltip":true},
   {"prop":"extension","label":"类型","width":90,"renderer":"fileExtension"},
   {"prop":"sizeBytes","label":"大小","width":110,"align":"right","sortable":true,"renderer":"fileSize"},
   {"prop":"bizType","label":"业务类型","minWidth":150,"renderer":"fileBizType"},
   {"prop":"uploadedBy","label":"上传人","width":130,"renderer":"fileUploader"},
   {"prop":"createdAt","label":"上传时间","width":170,"sortable":true,"type":"datetime"}
 ]',
 '[
   {"field":"keyword","label":"文件名","type":"input","operator":"eq","placeholder":"模糊匹配"},
   {"field":"bizType","label":"业务类型","type":"input","operator":"eq","placeholder":"如 student_photo"},
   {"field":"createdFrom","fieldEnd":"createdTo","label":"上传时间","type":"datetimerange","operator":"eq","valueFormat":"YYYY-MM-DDTHH:mm:ss","placeholder":"开始时间"}
 ]',
 '[
   {"action":"file-cleanup","label":"清理孤儿文件","position":"toolbar","permission":"system:file:manage","actionType":"custom"},
   {"action":"file-download","label":"下载","position":"row","permission":"system:file:manage","actionType":"custom"},
   {"action":"file-delete","label":"删除","position":"row","buttonType":"danger","permission":"system:file:manage","actionType":"custom"}
 ]',
 NULL,
 '{"emptyText":"当前筛选范围下暂无文件。","description":"业务数据只保存文件 ID，文件本身在文件服务里；已绑定业务数据的文件需先在业务处解除绑定才能删除。未绑定业务且超过保留时长的文件会被定时清理，「清理孤儿文件」可手动触发一次。"}',
 NULL,
 'active', '系统-文件管理列表（配置化）', 0);
