# 种子表清单：这些表上的行承载项目定制（菜单/功能/角色/字典/列表与表单配置/工作台/
# 系统参数/数据源/动态表/岗位模板/码规则/数据范围绑定），项目上客户可以就地改它们。
# 产品迁移对这些表只许"缺了才插"（INSERT…SELECT…WHERE NOT EXISTS，按业务唯一键判重，
# 样板见 core V193），永远不许 UPDATE / ON DUPLICATE KEY UPDATE / REPLACE INTO 覆盖。
# 口径详见 AGENTS.md「产品→项目升级口径」。新增种子表（低代码登记类等）在这里同步登记，
# 两个消费方：scripts/migration-lint.sh（守卫检查）、scripts/upgrade-plan.sh（影响清单）。
SEED_TABLES=(
  sys_menu
  sys_feature
  sys_feature_api
  sys_role
  sys_role_feature
  sys_role_menu
  sys_dict_type
  sys_dict_item
  sys_list_config
  sys_form_config
  sys_workbench
  sys_workbench_card
  sys_workbench_role_rel
  sys_workbench_user_pref
  sys_system_config
  sys_data_source
  sys_dynamic_table
  sys_code_rule
  sys_data_scope_resource
  sys_data_scope_resource_binding
  sys_job_template
  sys_job_template_item
  sys_job_template_scope
  sys_upgrade_rule
  sys_upgrade_seed_table
)
