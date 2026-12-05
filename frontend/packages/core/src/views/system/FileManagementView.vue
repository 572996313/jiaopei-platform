<template>
  <!--
    文件管理：配置化列表（resource_code=system-files）。
    列 / 筛选 / 按钮来自 sys_list_config；下载、删除（按业务绑定禁用）与清理孤儿文件
    是宿主侧动作，走 extraActions。本页没有新增/编辑表单，form_json 为空。
    上传时间区间由 query_json 的 datetimerange 发出 createdFrom / createdTo 两个平铺参数。
  -->
  <ConfigurableCrudPage ref="fileCrudPageRef" resource-code="system-files" :crud="fileCrud" />
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import ConfigurableCrudPage from '@cornerstone/core/components/ConfigurableCrudPage/index.vue'
import { runSelectedRows } from '@cornerstone/core/components/ConfigurableCrudPage/actions'
import type { CrudPageOptions } from '@cornerstone/core/components/ConfigurableCrudPage/types'
import { cleanupOrphanFiles, deleteFile, saveFile } from '@cornerstone/core/api/file'
import type { FileListView } from '@cornerstone/core/api/file'

const fileCrudPageRef = ref<InstanceType<typeof ConfigurableCrudPage> | null>(null)

const fileCrud: CrudPageOptions = {
  resourceName: '文件',
  /** 文件行的主键是 fileId,不显式给会让表格按下标认行 */
  rowKey: 'fileId',
  /** 行展示名是文件名，不在引擎默认猜的名单里，确认框必须显式给 */
  formatRowName: (row) => row?.fileName || (row?.fileId ? `文件 #${row.fileId}` : '该文件'),
  /** 已绑定业务数据的文件不可删除，因此也不给勾选(避免混进批量删除) */
  rowSelectable: (row) => !row?.bizId,
  extraActions: {
    'file-cleanup': {
      handler: () => {
        void cleanup()
      },
    },
    'file-download': {
      handler: (row) => {
        if (row) {
          void download(row as FileListView)
        }
      },
    },
    'file-delete': {
      // 工具栏:处理勾选行;行内:只处理当前行。确认与逐条调用统一在 removeRows 里做
      handler: (row, rows) => {
        const target = row ? [row] : (rows ?? [])
        void removeRows(target as FileListView[])
      },
      // 已绑定业务数据的文件不能直接删：与原页面禁用按钮 + tooltip 的口径一致
      disabled: (row) => Boolean(row?.bizId),
      disabledTip: (row) =>
        row?.bizId ? '文件已被业务数据引用，请在业务处解除绑定后再删除' : '',
      toolbarDisabled: (rows) => rows.length === 0,
      toolbarDisabledTip: () => '请先勾选要删除的文件',
    },
  },
}

async function download(row: FileListView) {
  try {
    await saveFile(row.fileId, row.fileName)
  } catch (error) {
    ElMessage.error(
      error instanceof Error && error.message ? error.message : '下载失败，请稍后重试'
    )
  }
}

async function removeRows(rows: FileListView[]) {
  await runSelectedRows(
    {
      reload: () => fileCrudPageRef.value?.reload(),
      toMessage: (error, fallback) =>
        error instanceof Error && error.message ? error.message : fallback,
      resourceName: '文件',
      formatRowName: (row) => row?.fileName || '该文件',
    },
    {
      rows,
      // 双保险:rowSelectable 已把这些行挡在勾选之外,行内/异常数据仍在此过滤
      eligible: (row) => !row?.bizId,
      skippedLabel: '已绑定业务数据',
      actionWord: '删除',
      confirmTitle: '删除文件',
      run: (row) => deleteFile(String(row.fileId)),
      clearSelection: () => fileCrudPageRef.value?.clearSelection(),
    }
  )
}

async function cleanup() {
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
    await fileCrudPageRef.value?.reload()
  } catch (error) {
    ElMessage.error(
      error instanceof Error && error.message ? error.message : '清理失败，请稍后重试'
    )
  }
}
</script>
