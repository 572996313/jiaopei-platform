/**
 * 系统域接口的桶文件：按业务域拆分到本目录各文件，这里统一 re-export。
 * 外部统一从 '@cornerstone/core/api/system' 导入，域内文件之间用相对路径互引。
 */
export * from './authProvider'
export * from './codeRule'
export * from './dataSource'
export * from './dict'
export * from './dynamicTable'
export * from './feature'
export * from './formConfig'
export * from './insight'
export * from './jobTemplate'
export * from './listConfig'
export * from './menu'
export * from './navigation'
export * from './operLog'
export * from './permissionInsight'
export * from './permissionOverview'
export * from './role'
export * from './roleAuth'
export * from './systemConfig'
export * from './user'
export * from './workbench'
