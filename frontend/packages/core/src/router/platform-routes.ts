import type { RouteRecordRaw } from 'vue-router'

/**
 * 底座路由：登录、改密与系统管理。
 * 不含工作台首页——首页内容属于具体项目，由壳工程在自己的清单里登记。
 */
export const publicRoutes: RouteRecordRaw[] = [
  {
    path: '/login',
    name: 'login',
    meta: {
      public: true,
    },
    component: () => import('@cornerstone/core/views/auth/LoginView.vue'),
  },
  {
    path: '/register',
    name: 'register',
    meta: {
      public: true,
    },
    component: () => import('@cornerstone/core/views/auth/RegisterView.vue'),
  },
  {
    path: '/activate',
    name: 'activate',
    meta: {
      public: true,
    },
    component: () => import('@cornerstone/core/views/auth/ActivateView.vue'),
  },
  {
    // 第三方登录回调：票据在 #ticket=… 里，只做换票，不渲染业务内容
    path: '/oauth/callback',
    name: 'oauth-callback',
    meta: {
      public: true,
    },
    component: () => import('@cornerstone/core/views/auth/OauthCallbackView.vue'),
  },
  {
    // 同一第三方账号绑定多个系统账号时的选择页
    path: '/oauth/select',
    name: 'oauth-select',
    meta: {
      public: true,
    },
    component: () => import('@cornerstone/core/views/auth/OauthSelectView.vue'),
  },
  {
    path: '/change-password',
    name: 'change-password',
    meta: {
      allowForceChange: true,
    },
    component: () => import('@cornerstone/core/views/auth/ChangePasswordView.vue'),
  },
]

export const platformChildRoutes: RouteRecordRaw[] = [
  {
    // 已删除的「全部功能」整页路由，改成了悬浮面板（layouts/AllPagesDialog.vue）。
    // 留着这条重定向是为了旧书签、旧页签和旧浏览记录：指过来时落到首页，而不是空白内容区。
    // 不写死 /dashboard——落地页属于壳工程，core 只回到根路由由壳决定去哪。
    path: 'all-pages',
    redirect: '/',
  },
  {
    path: 'system',
    redirect: '/system/users',
  },
  {
    path: 'system/users',
    name: 'system-users',
    component: () => import('@cornerstone/core/views/system/UserManagementView.vue'),
  },
  {
    // 小程序账号：从用户管理页拆出的独立页面（菜单 system_users_miniapp，迁移 V232/V199）。
    // path 故意不嵌套在 /system/users 下——导航高亮与页签标题按路径段前缀匹配，
    // 嵌套路径会让两个入口同时高亮、标题被「用户管理」抢占。
    path: 'system/miniapp-users',
    name: 'system-miniapp-users',
    component: () => import('@cornerstone/core/views/system/MiniappUserManagementView.vue'),
  },
  {
    path: 'system/roles',
    name: 'system-roles',
    component: () => import('@cornerstone/core/views/system/RoleManagementView.vue'),
  },
  {
    path: 'system/menus',
    name: 'system-menus',
    component: () => import('@cornerstone/core/views/system/MenuManagementView.vue'),
  },
  {
    path: 'system/dicts',
    name: 'system-dicts',
    component: () => import('@cornerstone/core/views/system/DictManagementView.vue'),
  },
  {
    path: 'system/list-configs',
    name: 'system-list-configs',
    component: () => import('@cornerstone/core/views/system/ListConfigManagementView.vue'),
  },
  {
    // 列表配置新增/编辑：从全屏弹窗改为路由页签，复用全站页签栏（切走不丢草稿、可同时开多条配置）。
    // 编辑按 id 分路径、天然各占一个页签；新增只有一条路径，预选菜单走 query（?menuCode=）。
    // ownTitle：页签名与横幅标题由页面按数据动态改写，不走菜单前缀匹配（否则会被认成「列表配置」）；
    // hideInHistory：编辑页签不进「最近查看」，免得把历史记录刷满。
    path: 'system/list-configs/create',
    name: 'system-list-config-create',
    meta: {
      title: '新增列表配置',
      ownTitle: true,
      hideInHistory: true,
    },
    component: () => import('@cornerstone/core/views/system/listConfig/ListConfigEditView.vue'),
  },
  {
    path: 'system/list-configs/edit/:id',
    name: 'system-list-config-edit',
    meta: {
      title: '编辑列表配置',
      ownTitle: true,
      hideInHistory: true,
    },
    component: () => import('@cornerstone/core/views/system/listConfig/ListConfigEditView.vue'),
  },
  {
    path: 'system/form-configs',
    name: 'system-form-configs',
    component: () => import('@cornerstone/core/views/system/FormConfigManagementView.vue'),
  },
  {
    // 低代码「页面配置」统一维护页：以页面为中心，一处查看并维护页面的列表配置与表单。
    // 两个旧页（list-configs / form-configs）保留，迁移 V237/V204 只补入口不撤旧页。
    path: 'system/lowcode-pages',
    name: 'system-lowcode-pages',
    component: () => import('@cornerstone/core/views/system/lowcode/LowcodeConfigView.vue'),
  },
  {
    path: 'system/workbenches',
    name: 'system-workbenches',
    component: () => import('@cornerstone/core/views/system/WorkbenchManagementView.vue'),
  },
  {
    path: 'system/permission-overview',
    name: 'system-permission-overview',
    component: () => import('@cornerstone/core/views/system/PermissionOverviewView.vue'),
  },
  {
    path: 'system/schema-dictionary',
    name: 'system-schema-dictionary',
    component: () => import('@cornerstone/core/views/system/SchemaDictionaryView.vue'),
  },
  {
    path: 'system/endpoint-chain',
    name: 'system-endpoint-chain',
    component: () => import('@cornerstone/core/views/system/EndpointChainView.vue'),
  },
  {
    path: 'system/document-lineage',
    name: 'system-document-lineage',
    component: () => import('@cornerstone/core/views/system/DocumentLineageView.vue'),
  },
  {
    path: 'system/data-sources',
    name: 'system-data-sources',
    component: () => import('@cornerstone/core/views/system/DataSourceManagementView.vue'),
  },
  {
    path: 'system/dynamic-tables',
    name: 'system-dynamic-tables',
    component: () => import('@cornerstone/core/views/system/DynamicTableManagementView.vue'),
  },
  {
    // 数据范围配置：集中维护业务表资源与已登记动态表的行级数据范围维度绑定。
    path: 'system/data-scope-resources',
    name: 'system-data-scope-resources',
    component: () => import('@cornerstone/core/views/system/DataScopeResourceConfigView.vue'),
  },
  {
    path: 'system/auth-providers',
    name: 'system-auth-providers',
    component: () => import('@cornerstone/core/views/system/AuthProviderManagementView.vue'),
  },
  {
    path: 'system/invitations',
    name: 'system-invitations',
    component: () => import('@cornerstone/core/views/system/InvitationManagementView.vue'),
  },
  // 编号规则（/system/code-rules）已迁菜单驱动：菜单节点 138 component=configurable-list，
  // 由兜底路由 MenuDrivenPage 渲染 ConfigurableListPage；配置装不下的部分
  // （未配置用默认值预填、保存后失效取号缓存、编号形态预览）在
  // views/resourcePageDefinitions.ts 的 system-code-rules 定义里登记。故此处不再保留静态路由。
  {
    path: 'system/navigation',
    name: 'system-navigation',
    component: () => import('@cornerstone/core/views/system/NavigationView.vue'),
  },
  {
    // 页面功能维护：业务人员按页面维护「有哪些功能、功能能访问哪些接口」。
    // 角色授权不再直接维护权限码，接口准入按功能绑定判定。
    path: 'system/features',
    name: 'system-features',
    component: () => import('@cornerstone/core/views/system/FeatureManagementView.vue'),
  },
  {
    // 岗位模板维护：把典型岗位的「页面 + 功能 + 数据范围」组合预置成模板，建角色后一键套用。
    path: 'system/job-templates',
    name: 'system-job-templates',
    component: () => import('@cornerstone/core/views/system/JobTemplateManagementView.vue'),
  },
  {
    // 权限洞察：页面权限档案 + 权限解释器——看每个页面被哪些权限层管着、
    // 某个账号在某个页面实际能看到什么（三层权限在一处摊开）。
    path: 'system/permission-insight',
    name: 'system-permission-insight',
    component: () => import('@cornerstone/core/views/system/PermissionInsightView.vue'),
  },
  {
    // 升级治理二期：项目台账——登记要升级的项目、当前迁移版本与项目偏差台账。
    path: 'system/upgrade-projects',
    name: 'system-upgrade-projects',
    component: () => import('@cornerstone/core/views/system/UpgradeProjectManagementView.vue'),
  },
  {
    // 升级治理二期：升级工单——按版本区间从迁移档案生成核对清单、逐条签核并顺位推进状态机。
    path: 'system/upgrade-orders',
    name: 'system-upgrade-orders',
    component: () => import('@cornerstone/core/views/system/UpgradeOrderManagementView.vue'),
  },
  {
    // 升级治理三期：监督看板——迁移合规、项目滞后、未闭环工单实时对账与巡检记录。
    path: 'system/upgrade-dashboard',
    name: 'system-upgrade-dashboard',
    component: () => import('@cornerstone/core/views/system/UpgradeDashboardView.vue'),
  },
  {
    // 升级治理三期：规则维护——检查规则启停与种子表清单维护（规则数据化）。
    path: 'system/upgrade-rules',
    name: 'system-upgrade-rules',
    component: () => import('@cornerstone/core/views/system/UpgradeRuleManagementView.vue'),
  },
  {
    // 菜单驱动的兜底路由：静态路由按路径打分优先命中，走不到静态路由的地址落到这里。
    // MenuDrivenPage 用当前用户已授权的菜单树按 path 找节点，再按 component 注册键渲染。
    // 操作日志 / 系统参数（V164）、文件管理（V167）、组织架构（V165）、部门管理（V166）
    // 已迁到该机制，后续零代码列表页不再新增静态路由。
    path: ':pathMatch(.*)*',
    name: 'menu-page',
    component: () => import('@cornerstone/core/views/MenuDrivenPage.vue'),
  },
]
