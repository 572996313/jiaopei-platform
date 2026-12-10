import { ElMessage, ElMessageBox } from 'element-plus'
import { saveBlob } from '@cornerstone/core/api/blob'
import type { ActionHandler } from '../ConfigurableList/types'

/**
 * ConfigurableCrudPage 内置动作构建器。
 * 依据 actions_json 的 actionType,由引擎为 create/edit/delete/toggle-status 提供默认处理:
 *   - create / edit:打开内置弹窗(状态与提交流程在 useCrudModal);
 *   - delete / toggle-status:确认框 → 调宿主 api → 提示 → reload(与三个系统页面现状一致的样板)。
 * reset-password / assign-roles / assign-menus 等业务强相关动作由宿主在 extraActions 中提供,
 * 引擎不猜测其弹窗形态(如重置密码需展示新密码 alert)。
 */

export interface BuiltActionContext {
  /** 提交后刷新列表(宿主/组件提供) */
  reload: () => Promise<void> | void
  /** 错误→中文展示 */
  toMessage: (error: unknown, fallback: string) => string
  /** 资源显示名,用于提示文案 */
  resourceName: string
  /** 行数据 → 展示名(确认框/提示用),缺省取 name/displayName */
  formatRowName?: (row?: Record<string, any>) => string
}

function rowName(ctx: BuiltActionContext, row?: Record<string, any>): string {
  if (ctx.formatRowName) {
    return ctx.formatRowName(row)
  }
  return String(row?.name || row?.displayName || row?.id || '该记录')
}

/** 删除:确认 → 删除 → 提示 → reload。disabled 由宿主按行动态提供(如系统内置禁删)。 */
export function buildDeleteHandler(
  ctx: BuiltActionContext,
  options: {
    deleteApi: (id: string) => Promise<unknown>
    /** 取行主键(rowKey 可能不是 id,如文件是 fileId);缺省取 row.id */
    idOf?: (row: Record<string, any>) => string
    disabled?: (row?: Record<string, any>) => boolean
    confirmTitle?: string
    /** 确认正文模板,{name} 为行展示名,{Resource} 为资源名 */
    confirmMessage?: string
    successMessage?: (row?: Record<string, any>) => string
  }
): ActionHandler {
  return {
    handler: async (row) => {
      const name = rowName(ctx, row)
      const confirm = await ElMessageBox.confirm(
        (options.confirmMessage ?? '确定删除「{name}」吗?')
          .replace('{name}', name)
          .replace('{Resource}', ctx.resourceName),
        options.confirmTitle || '删除确认',
        { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' }
      ).catch(() => null)
      if (confirm === null) {
        return
      }
      try {
        const id = options.idOf ? options.idOf(row!) : String(row?.id)
        await options.deleteApi(id)
        ElMessage.success(
          (options.successMessage ? options.successMessage(row) : '') || `${ctx.resourceName}已删除`
        )
        await ctx.reload()
      } catch (error) {
        ElMessage.error(ctx.toMessage(error, `${ctx.resourceName}删除失败`))
      }
    },
    disabled: options.disabled,
  }
}

/**
 * 批量删除:一次确认 → 删除选中行 → 汇总提示 → 清空勾选 → reload。
 *
 * 两种删除通道:
 *   - 宿主给了 batchDeleteApi:一次请求交给后端(原子性由后端保证);
 *   - 否则按 idOf 逐条调 deleteApi:沿用单删的权限/范围/禁删判断,N 条失败时汇总回报。
 * 逐条模式不是原子操作,所以提示必须写清成功/失败条数与原因。
 *
 * rowGuard 用于过滤「可编辑但不可删」的行(如系统内置参数):被过滤的行不会进入
 * 请求体——后端 batch-delete 是全有或全无,混入一条禁删行会让整批 400。
 */
export function buildBatchDeleteHandler(
  ctx: BuiltActionContext,
  options: {
    deleteApi?: (id: string) => Promise<unknown>
    batchDeleteApi?: (rows: Record<string, any>[]) => Promise<unknown>
    getSelectedRows: () => Record<string, any>[]
    clearSelection?: () => void
    /** 取行主键(rowKey 可能不是 id,如文件是 fileId) */
    idOf: (row: Record<string, any>) => string
    confirmTitle?: string
    confirmMessage?: (rows: Record<string, any>[]) => string
    /** 返回 true 表示该行不可删除,会被跳过而不是发给后端 */
    rowGuard?: (row: Record<string, any>) => boolean
    /** 被跳过行的原因短语,如「系统内置参数」 */
    skippedLabel?: string
  }
): ActionHandler {
  return {
    handler: async () => {
      const rows = options.getSelectedRows()
      if (rows.length === 0) {
        ElMessage.warning('请先勾选要删除的记录')
        return
      }

      const allowed = options.rowGuard ? rows.filter((row) => !options.rowGuard!(row)) : rows
      const skipped = rows.length - allowed.length
      if (allowed.length === 0) {
        const reason = options.skippedLabel ? `（${options.skippedLabel}）` : ''
        ElMessage.warning(`选中的 ${rows.length} 条${ctx.resourceName}均不可删除${reason}`)
        return
      }

      const total = allowed.length
      const preview = allowed
        .slice(0, 3)
        .map((row) => rowName(ctx, row))
        .join('、')
      const skipNote =
        skipped > 0 && options.skippedLabel
          ? `；已跳过 ${skipped} 条（${options.skippedLabel}）`
          : ''
      const message =
        options.confirmMessage?.(allowed) ??
        `确定删除选中的 ${total} 条${ctx.resourceName}吗?${allowed.length > 3 ? `${preview} 等` : preview}${skipNote}`
      const confirm = await ElMessageBox.confirm(message, options.confirmTitle || '批量删除确认', {
        type: 'warning',
        confirmButtonText: '删除',
        cancelButtonText: '取消',
      }).catch(() => null)
      if (confirm === null) {
        return
      }

      if (options.batchDeleteApi) {
        try {
          await options.batchDeleteApi(allowed)
        } catch (error) {
          ElMessage.error(ctx.toMessage(error, `${ctx.resourceName}批量删除失败`))
          return
        }
        ElMessage.success(`已删除 ${total} 条${ctx.resourceName}${skipNote}`)
        options.clearSelection?.()
        await ctx.reload()
        return
      }

      if (!options.deleteApi) {
        ElMessage.error(`未配置${ctx.resourceName}删除接口,无法批量删除`)
        return
      }

      // 逐条删除:单条失败不影响已删行,失败原因汇总展示(不打印雪花 id)
      const failures: { name: string; message: string }[] = []
      for (const row of allowed) {
        try {
          await options.deleteApi(options.idOf(row))
        } catch (error) {
          failures.push({ name: rowName(ctx, row), message: ctx.toMessage(error, '删除失败') })
        }
      }

      const succeeded = total - failures.length
      if (failures.length === 0) {
        ElMessage.success(`已删除 ${total} 条${ctx.resourceName}${skipNote}`)
      } else {
        const detail = failures
          .slice(0, 3)
          .map((item) => `${item.name}：${item.message}`)
          .join('；')
        const more = failures.length > 3 ? ` 等 ${failures.length} 条` : ''
        ElMessage.warning(
          `成功 ${succeeded} 条，失败 ${failures.length} 条${more}：${detail}${skipNote}`
        )
      }
      options.clearSelection?.()
      await ctx.reload()
    },
    toolbarDisabled: (rows) => rows.length === 0,
    toolbarDisabledTip: () => '请先勾选要删除的记录',
  }
}

/**
 * 启停:
 *   - 行内点击(row 非空):翻转当前行,label 动态显示「停用/启用」;
 *   - 工具栏下拉(command = enable/disable):把勾选行统一设为目标状态,
 *     已处于目标状态的行跳过,不重复调用接口。
 * 工具栏路径完成后清空勾选并 reload;逐行失败会汇总,不打印雪花 id。
 */
export function buildToggleStatusHandler(
  ctx: BuiltActionContext,
  options: {
    toggleStatusApi: (row: Record<string, any>, targetStatus?: string) => Promise<unknown>
    label?: (row?: Record<string, any>) => string
    disabled?: (row?: Record<string, any>) => boolean
    statusField?: string
    activeValue?: string
    inactiveValue?: string
    clearSelection?: () => void
    /** 行内确认文案;缺省「确定{word}「{name}」吗?」 */
    confirmMessage?: (row?: Record<string, any>) => string
    /** 工具栏确认文案;缺省「确定{word}选中的 N 条{资源}吗?」 */
    batchConfirmMessage?: (rows: Record<string, any>[], word: string) => string
    successMessage?: (row?: Record<string, any>) => string
  }
): ActionHandler {
  const statusField = options.statusField || 'status'
  const activeValue = options.activeValue || 'active'
  const inactiveValue = options.inactiveValue || 'disabled'
  const statusOf = (row?: Record<string, any>) => row?.[statusField]
  const actionWord = (row?: Record<string, any>) =>
    statusOf(row) === activeValue ? '停用' : '启用'

  const applyToRows = async (rows: Record<string, any>[], targetStatus: string) => {
    if (rows.length === 0) {
      ElMessage.warning('请先勾选要启停的记录')
      return
    }
    const word = targetStatus === activeValue ? '启用' : '停用'
    const pending = rows.filter(
      (row) => statusOf(row) !== targetStatus && !(options.disabled?.(row) ?? false)
    )
    const skipped = rows.length - pending.length
    if (pending.length === 0) {
      ElMessage.info(`选中的记录已是${word}状态，无需重复操作`)
      return
    }

    const preview = pending
      .slice(0, 3)
      .map((row) => rowName(ctx, row))
      .join('、')
    const skipNote = skipped > 0 ? `；已跳过 ${skipped} 条（状态已是${word}或不可操作）` : ''
    const message =
      options.batchConfirmMessage?.(pending, word) ??
      `确定${word}选中的 ${pending.length} 条${ctx.resourceName}吗?${pending.length > 3 ? `${preview} 等` : preview}${skipNote}`
    const confirm = await ElMessageBox.confirm(message, '操作确认', {
      type: 'warning',
      confirmButtonText: word,
      cancelButtonText: '取消',
    }).catch(() => null)
    if (confirm === null) {
      return
    }

    const failures: { name: string; message: string }[] = []
    for (const row of pending) {
      try {
        await options.toggleStatusApi(row, targetStatus)
      } catch (error) {
        failures.push({
          name: rowName(ctx, row),
          message: ctx.toMessage(error, `${word}失败`),
        })
      }
    }

    const succeeded = pending.length - failures.length
    if (failures.length === 0) {
      ElMessage.success(`已${word} ${succeeded} 条${ctx.resourceName}${skipNote}`)
    } else {
      const detail = failures
        .slice(0, 3)
        .map((item) => `${item.name}：${item.message}`)
        .join('；')
      const more = failures.length > 3 ? ` 等 ${failures.length} 条` : ''
      ElMessage.warning(
        `成功 ${succeeded} 条，失败 ${failures.length} 条${more}：${detail}${skipNote}`
      )
    }
    options.clearSelection?.()
    await ctx.reload()
  }

  return {
    handler: async (row, rows, command) => {
      if (command) {
        await applyToRows(rows ?? [], command === 'enable' ? activeValue : inactiveValue)
        return
      }

      // 行内:保留原有单行翻转语义
      const name = rowName(ctx, row)
      const word = actionWord(row)
      const confirm = await ElMessageBox.confirm(
        options.confirmMessage?.(row) ?? `确定${word}「${name}」吗?`,
        '操作确认',
        { type: 'warning', confirmButtonText: word, cancelButtonText: '取消' }
      ).catch(() => null)
      if (confirm === null) {
        return
      }
      try {
        await options.toggleStatusApi(row!, undefined)
        ElMessage.success(options.successMessage?.(row) || `${name}已${word}`)
        await ctx.reload()
      } catch (error) {
        ElMessage.error(ctx.toMessage(error, `${ctx.resourceName}状态更新失败`))
      }
    },
    label: options.label ?? ((row) => actionWord(row)),
    disabled: options.disabled,
    toolbarDisabled: (rows) => rows.length === 0,
    toolbarDisabledTip: () => '请先勾选要启停的记录',
    toolbarMenu: () => [
      { key: 'enable', label: '启用' },
      { key: 'disable', label: '停用' },
    ],
  }
}

/** 把 {id} / {字段名} 占位替换成行值;行值缺失时保留占位,交给后端报错而不是发出半截路径 */
export function fillActionPath(
  path: string,
  row: Record<string, any> | undefined,
  rowKey: string
): string {
  if (!row) {
    return path
  }
  return path.replace(/\{(\w+)\}/g, (placeholder, field: string) => {
    const value = field === 'id' ? row[rowKey] : row[field]
    return value === null || value === undefined || value === ''
      ? placeholder
      : encodeURIComponent(String(value))
  })
}

/** 路径里是否含 {xxx} 占位:有占位的工具栏动作必须先勾选且只勾选一行 */
export function hasPathPlaceholder(path: string): boolean {
  return /\{\w+\}/.test(path)
}

function resultText(value: unknown): string {
  if (value === null || value === undefined) {
    return ''
  }
  return typeof value === 'object' ? (JSON.stringify(value) ?? '') : String(value)
}

/**
 * 下载/导出:按行取 {id} 拼路径,走 Blob 另存为。
 *
 * <p>不能复用 requestByMethod:普通请求会按 ApiResponse 解包,二进制响应会把 Blob 当 JSON 读。
 * 文件名优先取动作级 submit.fileName 模板,其次取 page_json.displayField 对应的行字段,
 * 最后退化为行展示名,保证浏览器拿到的一定是非空文件名。</p>
 */
export function buildDownloadHandler(
  ctx: BuiltActionContext,
  options: {
    api: string
    rowKey: string
    /** 页面展示字段,作为未配置 fileName 时的文件名来源(如文件管理配 fileName) */
    displayField?: string
    /** 文件名模板,支持 {name} 与 {Resource} */
    fileName?: string
  }
): ActionHandler {
  const fileNameOf = (row: Record<string, any>) => {
    const template = options.fileName?.trim()
    if (template) {
      return template.replace('{name}', rowName(ctx, row)).replace('{Resource}', ctx.resourceName)
    }
    const fromRow = options.displayField ? row?.[options.displayField] : undefined
    return String(fromRow ?? '').trim() || rowName(ctx, row) || '下载文件'
  }
  return {
    handler: async (row, rows) => {
      const target = row ?? (rows?.length === 1 ? rows[0] : undefined)
      if (!target) {
        ElMessage.warning(
          rows?.length ? '下载仅支持单条记录，请只勾选一条' : '请先勾选要下载的记录'
        )
        return
      }
      try {
        await saveBlob(fillActionPath(options.api, target, options.rowKey), fileNameOf(target))
      } catch (error) {
        ElMessage.error(ctx.toMessage(error, '下载失败'))
      }
    },
    toolbarDisabled: (rows) => rows.length !== 1,
    toolbarDisabledTip: (rows) =>
      rows.length === 0 ? '请先勾选要下载的记录' : '下载仅支持单条记录，请只勾选一条',
  }
}

/**
 * 通用请求:确认(可选)→ 调接口 → 成功提示 → 刷新列表。
 *
 * <p>用于「清理孤儿文件」这类一次性动作:接口路径不含占位时工具栏直接执行,
 * 含 {id}/{字段名} 时必须先勾选且只勾选一行。成功提示模板里的 {result}
 * 会被替换成响应 data,便于展示「本次清理 N 个文件」。</p>
 */
export function buildRequestHandler(
  ctx: BuiltActionContext,
  options: {
    api: string
    method?: string
    rowKey: string
    /** 按钮文案,用于默认确认/成功/失败提示 */
    label: string
    confirmTitle?: string
    confirmMessage?: string
    successMessage?: string
    reloadAfterSubmit?: boolean
    reload: () => Promise<void> | void
    request: (method: string, path: string) => Promise<unknown>
  }
): ActionHandler {
  const needsRow = hasPathPlaceholder(options.api)
  return {
    handler: async (row, rows) => {
      const target = row ?? (rows?.length === 1 ? rows[0] : undefined)
      if (needsRow && !target) {
        ElMessage.warning(
          rows?.length ? '该操作仅支持单条记录，请只勾选一条' : '请先勾选要操作的记录'
        )
        return
      }
      const name = target ? rowName(ctx, target) : ''
      if (options.confirmTitle || options.confirmMessage) {
        const message = (options.confirmMessage ?? `确定执行「${options.label}」吗?`)
          .replace('{name}', name || ctx.resourceName)
          .replace('{Resource}', ctx.resourceName)
        const confirm = await ElMessageBox.confirm(message, options.confirmTitle || '操作确认', {
          type: 'warning',
          confirmButtonText: options.label,
          cancelButtonText: '取消',
        }).catch(() => null)
        if (confirm === null) {
          return
        }
      }
      try {
        const result = await options.request(
          options.method || 'POST',
          fillActionPath(options.api, target, options.rowKey)
        )
        const success = (options.successMessage ?? `{name}${options.label}成功`)
          .replace('{result}', resultText(result))
          .replace('{name}', name)
          .replace('{Resource}', ctx.resourceName)
        ElMessage.success(success || `${options.label}成功`)
        if (options.reloadAfterSubmit !== false) {
          await options.reload()
        }
      } catch (error) {
        ElMessage.error(ctx.toMessage(error, `${options.label}失败`))
      }
    },
    toolbarDisabled: needsRow ? (rows) => rows.length !== 1 : undefined,
    toolbarDisabledTip: needsRow
      ? (rows) =>
          rows.length === 0 ? '请先勾选要操作的记录' : '该操作仅支持单条记录，请只勾选一条'
      : undefined,
  }
}

/**
 * 对选中行执行同一个动作(files/announcements/invitations 的 custom 删除/停用在工具栏复用)。
 * 流程:过滤 → 0 条警告 → 一次确认 → 逐条 await → 成功/失败汇总 → 清空勾选 → reload。
 *
 * 行内调用时传 `[row]` 即可复用同一套确认与提示,避免宿主各写一遍循环。
 */
export async function runSelectedRows(
  ctx: BuiltActionContext,
  options: {
    rows: Record<string, any>[]
    /** 返回 false 的行会被跳过(如仅草稿可删、仅 active 可停用) */
    eligible?: (row: Record<string, any>) => boolean
    /** 被跳过行的原因短语,如「仅草稿可删除」 */
    skippedLabel?: string
    /** 动作词,缺省「删除」;用于默认确认/成功/失败文案 */
    actionWord?: string
    confirmTitle?: string
    confirmMessage?: (rows: Record<string, any>[]) => string
    run: (row: Record<string, any>) => Promise<unknown>
    clearSelection?: () => void
    successMessage?: (count: number, skipped: number) => string
  }
): Promise<void> {
  const word = options.actionWord || '删除'
  const rows = options.rows
  if (rows.length === 0) {
    ElMessage.warning(`请先勾选要${word}的记录`)
    return
  }

  const allowed = options.eligible ? rows.filter(options.eligible) : rows
  const skipped = rows.length - allowed.length
  if (allowed.length === 0) {
    const reason = options.skippedLabel ? `（${options.skippedLabel}）` : ''
    ElMessage.warning(`选中的 ${rows.length} 条${ctx.resourceName}均不可${word}${reason}`)
    return
  }

  const preview = allowed
    .slice(0, 3)
    .map((row) => rowName(ctx, row))
    .join('、')
  const skipNote =
    skipped > 0 && options.skippedLabel ? `；已跳过 ${skipped} 条（${options.skippedLabel}）` : ''
  const message =
    options.confirmMessage?.(allowed) ??
    `确定${word}选中的 ${allowed.length} 条${ctx.resourceName}吗?${allowed.length > 3 ? `${preview} 等` : preview}${skipNote}`
  const confirm = await ElMessageBox.confirm(message, options.confirmTitle || `${word}确认`, {
    type: 'warning',
    confirmButtonText: word,
    cancelButtonText: '取消',
  }).catch(() => null)
  if (confirm === null) {
    return
  }

  const failures: { name: string; message: string }[] = []
  for (const row of allowed) {
    try {
      await options.run(row)
    } catch (error) {
      failures.push({
        name: rowName(ctx, row),
        message: ctx.toMessage(error, `${word}失败`),
      })
    }
  }

  const succeeded = allowed.length - failures.length
  if (failures.length === 0) {
    ElMessage.success(
      options.successMessage
        ? options.successMessage(succeeded, skipped)
        : `已${word} ${succeeded} 条${ctx.resourceName}${skipNote}`
    )
  } else {
    const detail = failures
      .slice(0, 3)
      .map((item) => `${item.name}：${item.message}`)
      .join('；')
    const more = failures.length > 3 ? ` 等 ${failures.length} 条` : ''
    ElMessage.warning(
      `成功 ${succeeded} 条，失败 ${failures.length} 条${more}：${detail}${skipNote}`
    )
  }
  options.clearSelection?.()
  await ctx.reload()
}
