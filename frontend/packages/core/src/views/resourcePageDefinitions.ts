/**
 * 通用配置化列表页（ConfigurableListPage.vue）的宿主扩展表。
 *
 * 常规 CRUD 页面（列表/查询/按钮/表单/接口/payload/行规则/页面壳/弹窗壳）
 * 全部由 sys_list_config 的 JSON 列驱动，不需要在这里登记。
 * 当前底座页面（操作日志、系统参数）都已是零宿主业务代码。
 *
 * 只有「配置装不下」的能力才登记到这里：
 *   - fixedParams 这类机构/校区安全范围（必须按当前登录上下文计算）；
 *   - 跨字段校验、自定义多表/工作区弹窗、复杂业务动作处理器；
 *   - 表单 optionsLoader 需要的业务数据源上下文。
 *
 * 接入业务模块后建议按模块拆成「模块 index.ts 导出 definitions、模板合并」，
 * 避免本文件膨胀成 god file。
 */
import { ElMessage, ElMessageBox } from 'element-plus'
import type { CrudPageOptions } from '@cornerstone/core/components/ConfigurableCrudPage/types'
import type { ActionContext } from '@cornerstone/core/components/ConfigurableList/types'
import type { RenderContext } from '@cornerstone/core/components/ConfigurableList/renderers'
import { cleanupOrphanFiles, deleteFile, saveFile } from '@cornerstone/core/api/file'
import type { FileListView } from '@cornerstone/core/api/file'

export interface ResourcePageDefinition {
  /** 宿主侧 CRUD 实现；静态对象或读取响应式范围参数的工厂函数 */
  crud?: CrudPageOptions | (() => CrudPageOptions)
  /** 表单 optionsLoader 数据源 */
  formContext?: () => RenderContext
  /** 列表渲染上下文（机构名称映射、查询下拉数据源等） */
  listContext?: () => RenderContext
  /** 页面挂载后的预热（如状态字典加载） */
  onMounted?: () => void | Promise<void>
}

/** 下载文件：浏览器另存为，失败时展示后端中文提示 */
async function downloadFile(row: FileListView) {
  try {
    await saveFile(row.fileId, row.fileName)
  } catch (error) {
    ElMessage.error(
      error instanceof Error && error.message ? error.message : '下载失败，请稍后重试'
    )
  }
}

/** 清理孤儿文件：确认 → 调接口 → 提示条数 → 刷新列表 */
async function cleanupOrphanFilesAction(ctx?: ActionContext) {
  try {
    await ElMessageBox.confirm(
      '将删除所有未绑定业务、且超过保留时长的文件，删除后不可恢复。',
      '清理孤儿文件',
      { type: 'warning', confirmButtonText: '开始清理', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  try {
    const removed = await cleanupOrphanFiles()
    ElMessage.success(`本次清理 ${removed ?? 0} 个文件`)
    await ctx?.reload()
  } catch (error) {
    ElMessage.error(
      error instanceof Error && error.message ? error.message : '清理失败，请稍后重试'
    )
  }
}

/** 资源编码 → 宿主扩展；未登记的页面按「配置即可用」处理 */
export const resourcePageDefinitions: Record<string, ResourcePageDefinition> = {
  /**
   * 文件管理：列/筛选/按钮/页面壳全部来自 sys_list_config（resource_code=system-files）。
   * 这里只补配置装不下的部分：
   *   - 行主键叫 fileId、展示名是 fileName；
   *   - 已绑定业务数据的文件不可勾选、也不可删；
   *   - 删除走内置 delete（deleteApi=deleteFile），下载/清理孤儿文件是宿主动作。
   */
  'system-files': {
    crud: {
      resourceName: '文件',
      rowKey: 'fileId',
      formatRowName: (row) => row?.fileName || (row?.fileId ? `文件 #${row.fileId}` : '该文件'),
      /** 已绑定业务数据的文件不渲染勾选框，避免混进批量删除 */
      rowSelectable: (row) => !row?.bizId,
      deleteApi: (id) => deleteFile(id),
      actionExtras: {
        delete: {
          confirmTitle: '删除文件',
          /** 双保险：勾选守卫已挡住，异常数据仍在此过滤 */
          disabled: (row) => Boolean(row?.bizId),
        },
      },
      extraActions: {
        'file-cleanup': {
          handler: (_row, _rows, _command, ctx) => cleanupOrphanFilesAction(ctx),
        },
        'file-download': {
          handler: (row) => {
            if (row) {
              void downloadFile(row as FileListView)
            }
          },
        },
      },
    },
  },
}
