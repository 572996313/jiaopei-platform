import { requestGet } from '@cornerstone/core/api/request'

/**
 * 只读的架构洞察接口：数据字典、接口链路、业务单据链路。
 * 三个接口都由后端从代码/库结构聚合生成，前端只做展示。
 */

/* ------------------------------ 数据字典 ------------------------------ */

/** 维护入口：表 → 管理端页面 */
export interface SchemaMaintenanceEntry {
  tableName: string
  label: string
  path?: string | null
  remark?: string | null
}

export interface SchemaColumn {
  columnName: string
  columnType: string
  nullable: boolean
  defaultValue?: string | null
  comment: string
  primaryKey: boolean
  extra?: string | null
  javaField?: string | null
  javaType?: string | null
  schemaDescription?: string | null
  allowableValues: string[]
}

export interface SchemaTable {
  tableName: string
  tableComment: string
  moduleKey: string
  entityClass?: string | null
  columns: SchemaColumn[]
  maintenance?: SchemaMaintenanceEntry | null
}

export interface SchemaDictionary {
  database: string
  generatedAt: string
  tableCount: number
  columnCount: number
  missingCommentCount: number
  tables: SchemaTable[]
}

/** 数据字典：库结构 + 实体注解的只读聚合，服务端缓存 60 秒 */
export function fetchSchemaDictionary() {
  return requestGet<SchemaDictionary>('/system/schema-dictionary')
}

/* ------------------------------ 接口链路 ------------------------------ */

export interface EndpointChainAction {
  pageMenuCode: string
  actionKey: string
  label: string
  description?: string | null
  sensitive: boolean
}

export interface EndpointChainService {
  interfaceName: string
  className: string
  moduleKey: string
}

export interface EndpointChainTable {
  tableName: string
  tableComment: string
  moduleKey: string
  mapperClass: string
}

export interface EndpointChainEndpoint {
  method: string
  path: string
  summary?: string | null
  description?: string | null
  /** 接口声明的页面功能键（@FeatureApi，多个逗号分隔）；为空表示未声明 */
  permissionCode?: string | null
  moduleKey: string
  controllerClass: string
  controllerMethod: string
  actions: EndpointChainAction[]
  services: EndpointChainService[]
  tables: EndpointChainTable[]
}

export interface EndpointChain {
  generatedAt: string
  note: string
  endpointCount: number
  permissionCount: number
  endpoints: EndpointChainEndpoint[]
}

/** 接口链路：声明依赖的静态链路，服务端缓存 60 秒 */
export function fetchEndpointChains() {
  return requestGet<EndpointChain>('/system/endpoint-chains')
}

/* ------------------------------ 业务单据链路 ------------------------------ */

export interface DocumentLineageNode {
  code: string
  name: string
  moduleKey: string
  primaryTable: string
  relatedTables: string[]
  pagePath?: string | null
  /** 单据所在页面的历史权限码（sys_menu.permission_code，菜单字段本轮仍在） */
  permissionCode?: string | null
  description?: string | null
  confirmed: boolean
  remark?: string | null
  /** true = 模块显式登记的单据；false = 按数据字典补的全表节点 */
  declared: boolean
  /** 业务分组，仅用于页面分列/预设；可能为空 */
  category?: string | null
}

export interface DocumentLineageEdge {
  from: string
  to: string
  relation: string
  linkFields: string[]
  triggerLabel?: string | null
  triggerEndpoint?: string | null
  description?: string | null
  confirmed: boolean
  /** true = 模块显式声明的业务关系；false = 数据库外键自动推导 */
  declared: boolean
}

export interface DocumentLineage {
  generatedAt: string
  note: string
  documentCount: number
  edgeCount: number
  pendingCount: number
  documents: DocumentLineageNode[]
  edges: DocumentLineageEdge[]
}

/** 业务单据链路：各模块在代码里声明的生成/汇总/核销关系，不是运行记录 */
export function fetchDocumentLineage() {
  return requestGet<DocumentLineage>('/system/document-lineage')
}
