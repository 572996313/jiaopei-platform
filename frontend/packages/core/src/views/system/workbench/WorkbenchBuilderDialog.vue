<template>
    <el-dialog
      v-model="visible"
      :title="dialogMode === 'create' ? '新增工作台' : '编辑工作台'"
      width="96vw"
      top="2vh"
      destroy-on-close
      class="workbench-config-dialog workbench-builder-dialog"
    >
      <el-alert
        v-if="dialogError"
        :title="dialogError"
        type="error"
        show-icon
        :closable="false"
        class="education-alert"
      />

      <div class="builder-toolbar">
        <div class="builder-toolbar-main">
          <div class="builder-toolbar-title">
            <span class="builder-toolbar-kicker">{{
              dialogMode === 'create' ? '新建工作台' : '搭建工作台'
            }}</span>
            <el-input
              v-model="form.workbenchName"
              class="builder-name-input"
              maxlength="80"
              placeholder="工作台名称"
            />
            <el-tag v-if="form.isDefault" type="success" size="small">默认</el-tag>
            <el-tag :type="form.status === 'active' ? 'success' : 'info'" size="small">{{
              form.status === 'active' ? '启用' : '停用'
            }}</el-tag>
          </div>
          <div class="builder-toolbar-meta">
            <span class="builder-code">{{ form.workbenchCode || '未填写编码' }}</span>
            <span>·</span>
            <span>{{ form.cards.length }} 张卡片</span>
            <span>·</span>
            <span v-if="form.roleIds.length">已绑定 {{ form.roleIds.length }} 个角色</span>
            <span v-else>未绑定角色（回退默认工作台）</span>
          </div>
        </div>
        <div class="builder-toolbar-actions">
          <el-button @click="basicVisible = !basicVisible">{{
            basicVisible ? '收起基础设置' : '基础设置'
          }}</el-button>
          <el-button :type="builderPreview ? 'warning' : 'default'" @click="toggleBuilderPreview">
            {{ builderPreview ? '退出预览' : '预览' }}
          </el-button>
          <el-button type="primary" :loading="submitting" @click="submit">{{
            dialogMode === 'create' ? '创建工作台' : '保存'
          }}</el-button>
        </div>
      </div>

      <div v-if="basicVisible" class="workbench-basic-panel">
        <div class="workbench-base-grid">
          <div class="workbench-field">
            <label class="workbench-field-label">工作台编码</label>
            <el-input
              v-model="form.workbenchCode"
              :disabled="dialogMode === 'edit'"
              placeholder="如 today-education，小写字母/数字/中划线，建后不可改"
            />
          </div>
          <div class="workbench-field">
            <label class="workbench-field-label">工作台名称</label>
            <el-input v-model="form.workbenchName" maxlength="80" placeholder="如 今日教务" />
          </div>
          <div class="workbench-field">
            <label class="workbench-field-label">状态</label>
            <el-select v-model="form.status">
              <el-option label="启用" value="active" />
              <el-option label="停用" value="disabled" />
            </el-select>
          </div>
          <div class="workbench-field">
            <label class="workbench-field-label">排序号</label>
            <el-input-number
              v-model="form.sortNo"
              :min="0"
              :max="9999"
              controls-position="right"
            />
          </div>
        </div>
        <div class="workbench-base-grid">
          <div class="workbench-field">
            <label class="workbench-field-label">默认工作台</label>
            <div class="workbench-switch-row">
              <el-switch v-model="form.isDefault" />
              <span class="workbench-switch-tip">未绑定角色时回退默认；同一时间只一个默认</span>
            </div>
          </div>
          <div class="workbench-field workbench-field-span3">
            <label class="workbench-field-label">绑定角色</label>
            <el-select
              v-model="form.roleIds"
              multiple
              filterable
              placeholder="选择一个或多个角色；不绑定时仅靠默认工作台兜底"
            >
              <el-option
                v-for="role in roleOptions"
                :key="role.id"
                :label="roleOptionLabel(role)"
                :value="role.id"
              />
            </el-select>
          </div>
        </div>
        <div class="workbench-base-grid">
          <div class="workbench-field workbench-field-span2">
            <label class="workbench-field-label">工作台说明</label>
            <el-input
              v-model="form.description"
              maxlength="500"
              placeholder="选填，说明这个工作台面向哪类角色、放什么内容"
            />
          </div>
          <div class="workbench-field workbench-field-span2">
            <label class="workbench-field-label">备注</label>
            <el-input v-model="form.remark" maxlength="500" placeholder="选填" />
          </div>
        </div>
      </div>

      <div
        class="workbench-builder-layout"
        :class="{ 'is-preview': builderPreview, 'has-basic': basicVisible && !builderPreview }"
      >
        <WorkbenchPalettePanel
          v-if="!builderPreview"
          v-model:keyword="paletteKeyword"
          :groups="paletteGroups"
          :used-count="form.cards.length"
          @drag-start="onPaletteDragStart"
          @drag-end="onBuilderDragEnd"
          @add="addCardOfType"
        />

        <WorkbenchCanvasPane
          :cards="form.cards"
          :preview="builderPreview"
          :selected-index="selectedCardIndex"
          :dragging-index="builderDraggingIndex"
          :drop-index="builderDropIndex"
          :drop-position="builderDropPosition"
          :drag-source="builderDragSource"
          @add-blank="addCard()"
          @select="selectCard"
          @remove="removeCard"
          @card-dragstart="onCanvasCardDragStart"
          @card-dragover="onCanvasCardDragOver"
          @card-drop="onCanvasCardDrop"
          @tail-dragover="onTailDragOver"
          @canvas-dragover="onCanvasDragOver"
          @canvas-drop="onCanvasDrop()"
          @drag-end="onBuilderDragEnd"
        />

        <WorkbenchInspector
          v-if="!builderPreview"
          :card="hasSelectedCard ? edingCard : null"
          :selected-index="selectedCardIndex"
          :card-count="form.cards.length"
          :card-type-choices="cardTypeChoices"
          :adapter-choices="adapterChoices"
          @move="(offset) => moveCard(selectedCardIndex, offset)"
        />
      </div>

      <template #footer>
        <div class="builder-footer">
          <span class="builder-footer-tip"
            >保存后立即对绑定角色生效；用户个人布局会按卡片键自动对齐，新增卡片会追加显示。</span
          >
          <div class="builder-footer-actions">
            <el-button @click="visible = false">取消</el-button>
            <el-button type="primary" :loading="submitting" @click="submit">{{
              dialogMode === 'create' ? '创建工作台' : '保存编辑'
            }}</el-button>
          </div>
        </div>
      </template>
    </el-dialog>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { createWorkbench, updateWorkbench } from '@cornerstone/core/api/system'
import type { SystemRoleSummary, WorkbenchSummary } from '@cornerstone/core/api/system'
import {
  getWorkbenchCardType,
  workbenchCardTypeChoices,
  workbenchDataAdapterChoices,
} from '@cornerstone/core/extension/module-extensions'
// 副作用 import：登记底座内置的八种卡片样式，类型下拉、组件面板与预览才有可选值
import '@cornerstone/core/views/workbench/workbenchCardTypes'
import { toMessage, trimToUndefined } from '@cornerstone/core/views/system/shared'
import {
  DRAG_PAYLOAD_MIME,
  EMPTY_CARD,
  buildPaletteGroups,
  cardPayload,
  createEmptyWorkbenchForm,
  newCardDraft,
  validateWorkbenchForm,
  workbenchFormFromSummary,
} from '@cornerstone/core/views/system/workbench/workbenchModel'
import type {
  BuilderDragPayload,
  CardEditItem,
  PaletteGroup,
  WorkbenchForm,
} from '@cornerstone/core/views/system/workbench/workbenchModel'
import WorkbenchCanvasPane from '@cornerstone/core/views/system/workbench/WorkbenchCanvasPane.vue'
import WorkbenchInspector from '@cornerstone/core/views/system/workbench/WorkbenchInspector.vue'
import WorkbenchPalettePanel from '@cornerstone/core/views/system/workbench/WorkbenchPalettePanel.vue'

/**
 * 工作台搭建器弹窗：顶部工具条 + 折叠基础信息 + 左组件面板 + 中可拖拽画布 + 右属性面板。
 *
 * <p>从 WorkbenchManagementView.vue 拆出，每次打开由 v-if 重新挂载，草稿状态天然重置；
 * 保存成功后 emit saved 由列表页刷新，关闭时 emit close。草稿转换与卡片编辑辅助在
 * workbenchModel.ts / cardEditing.ts。</p>
 */

const props = defineProps<{
  mode: 'create' | 'edit'
  sourceRow: WorkbenchSummary | null
  roleOptions: SystemRoleSummary[]
  defaultSortNo: number
}>()

const emit = defineEmits<{
  (e: 'close'): void
  (e: 'saved'): void
}>()

const visible = ref(true)
watch(visible, (value) => {
  if (!value) {
    emit('close')
  }
})

const dialogMode = computed(() => props.mode)
const dialogError = ref('')
const submitting = ref(false)

/* ---------------- 搭建器状态（组件面板 / 画布拖拽 / 预览） ---------------- */

const basicVisible = ref(props.mode === 'create')
const builderPreview = ref(false)
const paletteKeyword = ref('')
const builderDragSource = ref<BuilderDragPayload | null>(null)
const builderDraggingIndex = ref(-1)
const builderDropIndex = ref(-1)
const builderDropPosition = ref<'before' | 'after'>('before')

function initialForm(): WorkbenchForm {
  if (props.mode === 'edit' && props.sourceRow) {
    return workbenchFormFromSummary(props.sourceRow)
  }
  const blank = createEmptyWorkbenchForm()
  blank.sortNo = props.defaultSortNo
  return blank
}

const form = ref<WorkbenchForm>(initialForm())
const selectedCardIndex = ref(
  props.mode === 'edit' && form.value.cards.length > 0 ? 0 : -1
)

const cardTypeChoices = computed(() => workbenchCardTypeChoices())
const adapterChoices = computed(() => workbenchDataAdapterChoices())
const paletteGroups = computed<PaletteGroup[]>(() => buildPaletteGroups(paletteKeyword.value))

const hasSelectedCard = computed(
  () => selectedCardIndex.value >= 0 && selectedCardIndex.value < form.value.cards.length
)

const edingCard = computed<CardEditItem>(
  () => form.value.cards[selectedCardIndex.value] || EMPTY_CARD
)

function roleOptionLabel(role: SystemRoleSummary) {
  return role.roleName ? `${role.roleName}（${role.roleCode}）` : role.roleCode
}

/* ---------------- 打开 / 关闭 ---------------- */

function clearBuilderDrag() {
  builderDragSource.value = null
  builderDraggingIndex.value = -1
  builderDropIndex.value = -1
  builderDropPosition.value = 'before'
}

function selectCard(index: number) {
  if (index >= 0 && index < form.value.cards.length) {
    selectedCardIndex.value = index
  }
}

function toggleBuilderPreview() {
  builderPreview.value = !builderPreview.value
  clearBuilderDrag()
}

/* ---------------- 卡片编排 ---------------- */

/** 顺序变化后按位置重排排序号（保存在提交时按这里的顺序写回库里） */
function applyCardOrder(cards: CardEditItem[]) {
  cards.forEach((card, cardIndex) => {
    card.sortNo = (cardIndex + 1) * 10
  })
  form.value.cards = cards
}

function insertCardAt(draft: CardEditItem, insertAt: number) {
  const next = [...form.value.cards]
  const index = Math.max(0, Math.min(insertAt, next.length))
  next.splice(index, 0, draft)
  applyCardOrder(next)
  selectedCardIndex.value = index
}

function addCardOfType(type: string) {
  if (!getWorkbenchCardType(type)) {
    return
  }
  const draft = newCardDraft(type, form.value.cards)
  insertCardAt(draft, form.value.cards.length)
}

function addCard() {
  addCardOfType('stat')
}

function removeCard(index: number) {
  if (index < 0 || index >= form.value.cards.length) {
    return
  }
  const next = [...form.value.cards]
  next.splice(index, 1)
  applyCardOrder(next)
  if (next.length === 0) {
    selectedCardIndex.value = -1
  } else if (selectedCardIndex.value >= next.length) {
    selectedCardIndex.value = next.length - 1
  } else if (selectedCardIndex.value > index) {
    selectedCardIndex.value = selectedCardIndex.value - 1
  }
  clearBuilderDrag()
}

/** 上移/下移后顺带重排排序号，保存在提交时按这里的顺序写回库里 */
function moveCard(index: number, offset: -1 | 1) {
  const target = index + offset
  if (target < 0 || target >= form.value.cards.length) {
    return
  }
  const next = [...form.value.cards]
  const [moved] = next.splice(index, 1)
  next.splice(target, 0, moved)
  applyCardOrder(next)
  if (selectedCardIndex.value === index) {
    selectedCardIndex.value = target
  } else if (selectedCardIndex.value === target) {
    selectedCardIndex.value = index
  }
}

/* ---------------- 搭建器拖拽 ---------------- */

function writeDragPayload(event: DragEvent, payload: BuilderDragPayload) {
  builderDragSource.value = payload
  try {
    event.dataTransfer?.setData(DRAG_PAYLOAD_MIME, JSON.stringify(payload))
    event.dataTransfer?.setData('text/plain', JSON.stringify(payload))
  } catch {
    /* 个别环境不支持自定义 MIME，拖拽状态仍由内存中的 builderDragSource 兜底 */
  }
}

function onPaletteDragStart(cardType: string, event: DragEvent) {
  if (event.dataTransfer) {
    event.dataTransfer.effectAllowed = 'copy'
  }
  writeDragPayload(event, { source: 'palette', cardType })
}

function onCanvasCardDragStart(index: number, event: DragEvent) {
  if (event.dataTransfer) {
    event.dataTransfer.effectAllowed = 'move'
  }
  builderDraggingIndex.value = index
  writeDragPayload(event, { source: 'card', index })
}

function dropPositionOf(event: DragEvent, target: Element | null): 'before' | 'after' {
  if (!target) {
    return 'before'
  }
  const rect = target.getBoundingClientRect()
  const insideRow = event.clientY >= rect.top && event.clientY <= rect.bottom
  if (insideRow) {
    return event.clientX > rect.left + rect.width / 2 ? 'after' : 'before'
  }
  return event.clientY > rect.top + rect.height / 2 ? 'after' : 'before'
}

function onCanvasCardDragOver(index: number, event: DragEvent) {
  if (!builderDragSource.value) {
    return
  }
  builderDropIndex.value = index
  builderDropPosition.value = dropPositionOf(event, event.currentTarget as Element | null)
}

function onTailDragOver() {
  if (!builderDragSource.value) {
    return
  }
  builderDropIndex.value = form.value.cards.length
  builderDropPosition.value = 'before'
}

function onCanvasDragOver(event: DragEvent) {
  if (!builderDragSource.value) {
    return
  }
  if (event.target === event.currentTarget) {
    builderDropIndex.value = form.value.cards.length
    builderDropPosition.value = 'before'
  }
}

function applyDropAt(targetIndex: number, position: 'before' | 'after') {
  const payload = builderDragSource.value
  if (!payload) {
    return
  }
  const cards = [...form.value.cards]
  const insertAt =
    targetIndex < 0 || targetIndex >= cards.length
      ? cards.length
      : position === 'after'
        ? targetIndex + 1
        : targetIndex

  if (payload.source === 'palette') {
    if (!getWorkbenchCardType(payload.cardType)) {
      clearBuilderDrag()
      return
    }
    const draft = newCardDraft(payload.cardType, cards)
    cards.splice(Math.max(0, Math.min(insertAt, cards.length)), 0, draft)
    applyCardOrder(cards)
    selectedCardIndex.value = Math.max(0, Math.min(insertAt, cards.length - 1))
    clearBuilderDrag()
    return
  }

  const from = payload.index
  if (from < 0 || from >= cards.length) {
    clearBuilderDrag()
    return
  }
  let target = insertAt
  if (from < target) {
    target -= 1
  }
  if (target === from) {
    selectedCardIndex.value = from
    clearBuilderDrag()
    return
  }
  const [moved] = cards.splice(from, 1)
  cards.splice(target, 0, moved)
  applyCardOrder(cards)
  selectedCardIndex.value = target
  clearBuilderDrag()
}

function onCanvasCardDrop(index: number, event: DragEvent) {
  const position = dropPositionOf(event, event.currentTarget as Element | null)
  applyDropAt(index, position)
}

/** 拖到画布空白处或末尾追加区：统一追加到末尾 */
function onCanvasDrop() {
  applyDropAt(form.value.cards.length, 'before')
}

function onBuilderDragEnd() {
  clearBuilderDrag()
}

/* ---------------- 提交 ---------------- */

async function submit() {
  const error = validateWorkbenchForm(form.value, dialogMode.value)
  if (error) {
    dialogError.value = error
    return
  }
  submitting.value = true
  dialogError.value = ''
  const common = {
    workbenchName: form.value.workbenchName.trim(),
    description: trimToUndefined(form.value.description),
    isDefault: form.value.isDefault === true,
    status: form.value.status || 'active',
    sortNo: Number(form.value.sortNo ?? 0) || 0,
    remark: trimToUndefined(form.value.remark),
    cards: form.value.cards.map(cardPayload),
    roleIds: form.value.roleIds.map((item) => String(item)),
  }
  try {
    if (dialogMode.value === 'create') {
      await createWorkbench({
        ...common,
        workbenchCode: form.value.workbenchCode.trim(),
      })
      ElMessage.success('工作台已创建')
    } else {
      await updateWorkbench(form.value.id, common)
      ElMessage.success('工作台已更新')
    }
    emit('saved')
  } catch (error) {
    dialogError.value = toMessage(
      error,
      dialogMode.value === 'create' ? '创建工作台失败' : '保存工作台失败'
    )
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
.workbench-config-dialog {
  max-width: 96vw;
}

.workbench-base-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 0 14px;
}

.workbench-field {
  min-width: 0;
  margin-bottom: 12px;
}

.workbench-field-span2 {
  grid-column: span 2;
}

.workbench-field-span3 {
  grid-column: span 3;
}

.workbench-field-label {
  display: block;
  margin-bottom: 6px;
  font-size: 13px;
  font-weight: 600;
  color: var(--text-secondary);
}

.workbench-switch-row {
  display: flex;
  align-items: center;
  gap: 10px;
  min-height: 36px;
}

.workbench-switch-tip {
  font-size: 12px;
  line-height: 1.5;
  color: var(--text-muted);
}

@media (max-width: 1080px) {
  .workbench-base-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .workbench-field-span3 {
    grid-column: span 2;
  }

  .workbench-editor-layout {
    grid-template-columns: 1fr;
  }

  .workbench-field-span2 {
    grid-column: auto;
  }
}
/* ---------------- 搭建器样式 ---------------- */

.builder-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  padding: 10px 14px;
  border: 1px solid var(--border);
  border-radius: var(--radius-block);
  background: var(--card-bg);
}

.builder-toolbar-main {
  min-width: 0;
}

.builder-toolbar-title {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.builder-toolbar-kicker {
  font-size: 12px;
  font-weight: 600;
  color: var(--tint-ink);
  letter-spacing: 0.04em;
}

.builder-name-input {
  width: 240px;
}

.builder-toolbar-meta {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 4px;
  font-size: 12px;
  color: var(--text-muted);
}

.builder-code {
  font-family: var(--el-font-family-mono, monospace);
  word-break: break-all;
}

.builder-toolbar-actions {
  display: flex;
  align-items: center;
  flex: none;
  gap: 8px;
}

.workbench-basic-panel {
  margin-top: 12px;
  padding: 14px 14px 2px;
  border: 1px solid var(--border);
  border-radius: var(--radius-block);
  background: var(--subtle-bg);
}

.workbench-builder-layout {
  display: grid;
  grid-template-columns: 190px minmax(0, 1fr) 330px;
  gap: 10px;
  align-items: stretch;
  height: clamp(460px, calc(86vh - 180px), 640px);
  margin-top: 12px;
}

.workbench-builder-layout.is-preview {
  grid-template-columns: minmax(0, 1fr);
}

.workbench-builder-layout.has-basic {
  height: clamp(420px, calc(86vh - 360px), 560px);
}

.builder-palette,
.builder-inspector,
.builder-canvas-pane {
  display: flex;
  flex-direction: column;
  min-width: 0;
  min-height: 0;
  overflow: hidden;
  border: 1px solid var(--border);
  border-radius: var(--radius-block);
  background: var(--subtle-bg);
}

.builder-canvas-pane {
  background: var(--subtle-bg);
}

.builder-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}

.builder-footer-tip {
  font-size: 12px;
  line-height: 1.5;
  color: var(--text-muted);
  text-align: left;
}

.builder-footer-actions {
  display: flex;
  flex: none;
  align-items: center;
  gap: 8px;
}

@media (max-width: 1180px) {
  .workbench-builder-layout {
    grid-template-columns: 176px minmax(0, 1fr) 300px;
  }
}

@media (max-width: 860px) {
  .workbench-builder-layout {
    grid-template-columns: 1fr;
    height: auto;
  }

  .builder-palette,
  .builder-canvas-pane,
  .builder-inspector {
    max-height: 480px;
  }

  .builder-footer {
    flex-direction: column;
    align-items: stretch;
  }

  .builder-footer-actions {
    justify-content: flex-end;
  }
}
</style>
