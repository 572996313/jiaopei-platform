-- ============================================================================
-- V238：下线单表列表的旧接口功能绑定（A 类收尾）
--
-- 背景：校区/教室/学期/班型/收费项目 5 个全量数组列表早在 V214 就切到了通用列表
--       /system/lists/{resource_code}/list，查询语义全部落进 sys_list_config。
--       旧接口代码（Controller#list + Service 方法）本次随代码删除，这里把
--       sys_feature_api 里指向这些已删除方法的绑定行软删，避免权限洞察的
--       接口链路出现孤儿行。绑定软删后不复活（FeatureBootstrap 把 deleted=1
--       视为管理员主动解绑），通用列表资源的绑定早已由
--       GenericListBindingBootstrap 按 menu_code 幂等补齐，权限不受影响。
--
-- 范围（handler_key 全串精确等值，绝不用 LIKE 模糊）：
--   CampusController#list / ClassroomController#list / TermController#list /
--   ClassTypeController#list / FeeItemController#list —— 共 5 个 GET 列表方法。
--   各控制器的下拉/写接口（CourseController#list、TimeSlotController#list、
--   #create/#update/#delete/#batch-delete 等）一律不动。
--
-- 兼容自查：纯 DML；handler_key 全串等值命中（与 FeatureEndpointCatalog 生成规则
--   一致：控制器全限定类名 + #方法名(参数全限定名)），只软删 deleted=0 的行，
--   整脚本重放结果一致；无 DDL / CTE / 窗口函数 / IF() / PREPARE。
-- ============================================================================

UPDATE `sys_feature_api`
SET `deleted` = 1
WHERE `deleted` = 0
  AND `handler_key` IN (
    'com.cornerstone.module.organization.controller.CampusController#list(java.lang.Long,com.cornerstone.core.common.model.ConditionQuery)',
    'com.cornerstone.module.organization.controller.ClassroomController#list(java.lang.String,com.cornerstone.core.common.model.ConditionQuery)',
    'com.cornerstone.module.organization.controller.TermController#list(java.lang.String,com.cornerstone.core.common.model.ConditionQuery)',
    'com.cornerstone.module.education.course.controller.ClassTypeController#list(java.lang.String,com.cornerstone.core.common.model.ConditionQuery)',
    'com.cornerstone.module.education.fee.controller.FeeItemController#list(java.lang.String,java.lang.String,com.cornerstone.core.common.model.ConditionQuery)'
  );
