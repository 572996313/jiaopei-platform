<template>
  <!--
    公告中心：配置化列表（resource_code=education-announcements）。
    列 / 筛选 / 按钮来自 sys_list_config；本页只保留代码侧装不下的部分：
    新建/编辑表单（套模板、试算触达人数、校区与班级范围）、详情弹窗、模板维护、小程序码。
    机构范围由登录态决定，不走 fixedParams，也不放进 query_json。
    行按钮按状态显隐：草稿可编辑/发布/删除，已发布只能撤回，三种状态都能查看。
  -->
  <ConfigurableCrudPage ref="announcementPageRef" resource-code="education-announcements" :crud="announcementCrud" />

  <el-dialog
    v-model="formVisible"
    :title="formTitle"
    width="760px"
    top="6vh"
    :close-on-click-modal="false"
  >
    <div class="ann-form-body">
      <el-alert
        v-if="formError"
        :title="formError"
        type="error"
        show-icon
        :closable="false"
        class="education-alert"
      />

      <el-form
        ref="annFormRef"
        :model="form"
        :rules="annRules"
        label-position="top"
        class="education-form"
        scroll-to-error
        @submit.prevent
      >
        <el-form-item label="套用模板">
          <el-select
            v-model="templateId"
            clearable
            filterable
            placeholder="不套用，从零写"
            @change="applyTemplate"
          >
            <el-option
              v-for="item in templates"
              :key="item.id"
              :label="item.name"
              :value="item.id"
            />
          </el-select>
          <div class="ann-field-hint">
            套用只把模板的标题、正文与范围预填进下面这张表单，套完照样能改；模板备注不会带进公告。
          </div>
        </el-form-item>
        <el-form-item label="公告标题" prop="title">
          <el-input
            v-model="form.title"
            maxlength="120"
            show-word-limit
            placeholder="例如：国庆放假安排"
          />
        </el-form-item>
        <el-form-item label="公告类型" prop="typeCode">
          <DictSelect
            v-model="form.typeCode"
            type-code="announcement_type"
            placeholder="选择公告类型"
          />
        </el-form-item>
        <el-form-item label="正文" prop="content">
          <el-input
            v-model="form.content"
            type="textarea"
            :rows="8"
            maxlength="2000"
            show-word-limit
            placeholder="发布时会按原文冻结快照，不做变量渲染"
          />
        </el-form-item>
        <el-form-item label="接收对象">
          <el-checkbox-group v-model="form.audienceCodes">
            <el-checkbox v-for="item in AUDIENCE_OPTIONS" :key="item.value" :value="item.value">
              {{ item.label }}
            </el-checkbox>
          </el-checkbox-group>
          <div class="ann-field-hint">
            教师取已绑定登录账号的档案，家长取在读学员绑定的账号，「全部登录账号」不受校区限制。
          </div>
        </el-form-item>
        <el-form-item label="校区范围">
          <el-radio-group v-model="form.campusScope">
            <el-radio v-if="!campusRestricted" value="all">全部校区</el-radio>
            <el-radio value="part">指定校区</el-radio>
          </el-radio-group>
          <div v-if="campusRestricted" class="ann-field-hint">
            当前角色只能向已授权的校区发布公告。
          </div>
        </el-form-item>
        <el-form-item v-if="form.campusScope === 'part'" label="指定校区" prop="campusIds">
          <el-select v-model="form.campusIds" multiple filterable placeholder="选择一个或多个校区">
            <el-option
              v-for="item in campuses"
              :key="item.id"
              :label="item.campusName || item.campusCode || `校区 #${item.id}`"
              :value="item.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="限定班级（留空=按校区全发家长）">
          <ClassMultiSelect
            v-model="form.classIds"
            :institution-id="institutionId"
            placeholder="不限班级"
          />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="2" placeholder="只在管理端可见" />
        </el-form-item>
        <el-form-item label="置顶">
          <el-switch v-model="form.top" />
          <span class="ann-field-hint">置顶的公告在接收端排最前</span>
        </el-form-item>
      </el-form>

      <div class="ann-preview">
        <div class="ann-preview-head">
          <span>预计触达</span>
          <el-button size="small" :loading="previewing" @click="runPreview">按当前范围试算</el-button>
        </div>
        <div v-if="preview" class="ann-preview-body">
          <div class="ann-preview-total">{{ preview.total }} 人</div>
          <div class="ann-preview-split">
            教师 {{ preview.teacherCount }} · 家长 {{ preview.parentCount }} · 全部账号
            {{ preview.accountCount }}
          </div>
          <ul v-if="preview.notices.length" class="ann-preview-notices">
            <li v-for="item in preview.notices" :key="item">{{ item }}</li>
          </ul>
        </div>
        <div v-else class="ann-preview-body ann-muted">
          填好接收对象后点「按当前范围试算」。范围为 0 人时发布会被拒绝。
        </div>
      </div>
    </div>

    <template #footer>
      <el-button @click="formVisible = false">取消</el-button>
      <el-button :loading="saving" @click="submit(false)">保存草稿</el-button>
      <el-button type="primary" :loading="publishing" @click="submit(true)">保存并发布</el-button>
    </template>
  </el-dialog>

  <el-dialog v-model="detailVisible" title="公告详情" width="680px">
    <div v-if="detail" class="ann-detail">
      <h3 class="ann-detail-title">
        <el-tag v-if="detail.top" type="danger" size="small" class="ann-top-tag">置顶</el-tag>
        {{ detail.title }}
      </h3>
      <div class="ann-detail-meta">
        {{ typeLabel(detail.typeCode) }} · {{ statusLabel(detail.status) }} ·
        {{ audienceText(detail.audienceCodes ?? []) }} · {{ scopeText(detail) }}
      </div>
      <p class="ann-detail-content">{{ detail.content }}</p>
      <el-descriptions :column="1" border size="small">
        <el-descriptions-item label="接收人数（分母）">{{
          detail.receiverTotal ?? 0
        }}</el-descriptions-item>
        <el-descriptions-item label="已读人数">{{ detail.readCount ?? 0 }}</el-descriptions-item>
        <el-descriptions-item label="发布">
          {{
            detail.publishedAt
              ? `${detail.publishedByName || '—'} · ${formatTime(detail.publishedAt)}`
              : '未发布'
          }}
        </el-descriptions-item>
        <el-descriptions-item v-if="detail.recalledAt" label="撤回">
          {{
            `${detail.recalledByName || '—'} · ${formatTime(detail.recalledAt)} · ${detail.recallReason || '未填原因'}`
          }}
        </el-descriptions-item>
        <el-descriptions-item v-if="detail.remark" label="备注">{{
          detail.remark
        }}</el-descriptions-item>
      </el-descriptions>
    </div>
    <template #footer>
      <!-- 只有已发布能出图：草稿没有接收人，撤回的公告扫码也看不到，后端同一口径硬拦 -->
      <el-button
        v-if="canWrite && detail?.status === 'published'"
        type="primary"
        @click="wxacodeVisible = true"
      >
        生成小程序码
      </el-button>
      <el-button @click="detailVisible = false">关闭</el-button>
    </template>
  </el-dialog>

  <AnnouncementWxacodeDialog v-model="wxacodeVisible" :announcement="detail" />

  <AnnouncementTemplateDialog v-model="templateVisible" />
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import ConfigurableCrudPage from '@cornerstone/core/components/ConfigurableCrudPage/index.vue'
import { runSelectedRows } from '@cornerstone/core/components/ConfigurableCrudPage/actions'
import type { CrudPageOptions } from '@cornerstone/core/components/ConfigurableCrudPage/types'
import DictSelect from '@cornerstone/core/components/DictSelect.vue'
import AnnouncementTemplateDialog from '@cornerstone/module-education/views/announcement/AnnouncementTemplateDialog.vue'
import AnnouncementWxacodeDialog from '@cornerstone/module-education/views/announcement/AnnouncementWxacodeDialog.vue'
import { useAuthStore } from '@cornerstone/core/stores/auth'
import { useDictStore } from '@cornerstone/core/stores/dict'
import { useInstitutionStore } from '@cornerstone/core/stores/institution'
import { toMessage } from '@cornerstone/core/utils/error'
import { fetchCampuses, type CampusSummary } from '@cornerstone/module-organization/api/organization'
import { useEducationScopeStore } from '@cornerstone/module-organization/stores/educationScope'
import ClassMultiSelect from '../components/ClassMultiSelect.vue'
import {
  ANNOUNCEMENT_STATUS_OPTIONS,
  AUDIENCE_OPTIONS,
  createAnnouncement,
  deleteAnnouncement,
  fetchAnnouncement,
  fetchAnnouncementTemplates,
  previewAnnouncementRecipients,
  publishAnnouncement,
  recallAnnouncement,
  updateAnnouncement,
  type AnnouncementPayload,
  type AnnouncementRecipientPreview,
  type AnnouncementRecord,
  type AnnouncementTemplate,
} from '@cornerstone/module-education/api/announcement'

const auth = useAuthStore()
const dictStore = useDictStore()
const institutionStore = useInstitutionStore()
const scopeStore = useEducationScopeStore()
const campusRestricted = computed(() => scopeStore.campusRestricted)

const institutionId = computed(() => institutionStore.currentInstitutionId)
const canWrite = computed(() => ['announcement-create', 'announcement-edit', 'announcement-publish', 'announcement-recall'].some((key) => auth.hasFeature(key)))

const announcementPageRef = ref<InstanceType<typeof ConfigurableCrudPage> | null>(null)
const campuses = ref<CampusSummary[]>([])

const formVisible = ref(false)
const templateVisible = ref(false)
const detailVisible = ref(false)
const detail = ref<AnnouncementRecord | null>(null)
const wxacodeVisible = ref(false)
const editingId = ref<string | null>(null)
const saving = ref(false)
const publishing = ref(false)
const previewing = ref(false)
const formError = ref('')
const preview = ref<AnnouncementRecipientPreview | null>(null)
const templates = ref<AnnouncementTemplate[]>([])
const templateId = ref<string | null>(null)

const form = reactive<AnnouncementPayload>({
  title: '',
  content: '',
  typeCode: '',
  audienceCodes: [],
  campusScope: 'all',
  campusIds: [],
  classIds: [],
  top: false,
  remark: '',
})

const annFormRef = ref<FormInstance | null>(null)

/**
 * 配置化列表的宿主画像：公告的写动作全是「弹窗 + 业务校验 + 试算」，没有一条能走引擎内置的
 * create/edit/delete 样板，所以按钮 actionType 统一 custom，处理器在这里手写。
 * 行级显隐按状态给：草稿才可编辑/发布/删除，已发布才可撤回——不可用的动作不出现，而不是灰着占位。
 */
const announcementCrud = computed<CrudPageOptions>(() => ({
  resourceName: '公告',
  // 操作列宽不写死：草稿行是 查看/编辑/发布 + 更多（配置里共 5 个行动作、平铺上限 3 个），
  // 由引擎按「3 个平铺 + 更多」估算才能正好装下；之前写 200 把「更多」裁掉了。
  formatRowName: (row) => String(row?.title ?? '该公告'),
  /** 编辑/删除只对草稿开放，因此只有草稿行可勾选；已发布公告的撤回是行内业务动作 */
  rowSelectable: (row) => row?.status === 'draft',
  extraActions: {
    'announcement-create': {
      handler: () => openForm(),
    },
    'announcement-templates': {
      handler: () => {
        templateVisible.value = true
      },
    },
    'announcement-detail': {
      handler: (row) => {
        if (row) {
          void openDetail(row as AnnouncementRecord)
        }
      },
    },
    'announcement-edit': {
      // 工具栏:必须恰好勾选 1 条草稿;行内:当前行
      handler: (row, rows) => {
        const target = row ?? (rows?.length === 1 ? rows[0] : null)
        if (!target) {
          ElMessage.warning(
            rows?.length ? '编辑仅支持单条公告，请只勾选一条' : '请先勾选要编辑的公告草稿'
          )
          return
        }
        openForm(target as AnnouncementRecord)
      },
      visible: (row) => row?.status === 'draft',
      toolbarDisabled: (rows) => rows.length !== 1,
      toolbarDisabledTip: (rows) =>
        rows.length === 0 ? '请先勾选要编辑的公告草稿' : '编辑仅支持单条公告，请只勾选一条',
    },
    'announcement-publish': {
      handler: (row) => {
        if (row) {
          void confirmPublish(row as AnnouncementRecord)
        }
      },
      visible: (row) => row?.status === 'draft',
    },
    'announcement-delete': {
      // 工具栏:处理勾选草稿;行内:当前行。确认与逐条调用统一在 deleteRows 里做
      handler: (row, rows) => {
        void deleteRows(row ? [row as AnnouncementRecord] : ((rows ?? []) as AnnouncementRecord[]))
      },
      visible: (row) => row?.status === 'draft',
      toolbarDisabled: (rows) => rows.length === 0,
      toolbarDisabledTip: () => '请先勾选要删除的公告草稿',
    },
    'announcement-recall': {
      handler: (row) => {
        if (row) {
          void confirmRecall(row as AnnouncementRecord)
        }
      },
      visible: (row) => row?.status === 'published',
    },
  },
}))

/** 必填校验统一交给 el-form：标签红星 + 输入框红边 + 框下行内提示，不靠顶部一条总文案 */
const annRules: FormRules = {
  title: [{ required: true, whitespace: true, message: '请填写公告标题', trigger: 'blur' }],
  typeCode: [{ required: true, message: '请选择公告类型', trigger: 'change' }],
  content: [{ required: true, whitespace: true, message: '请填写公告正文', trigger: 'blur' }],
  campusIds: [
    {
      // 指定校区只在 campusScope=part 时才渲染，所以在这里直接按必填数组校验；
      // 接收对象不在这里拦，后端明确允许草稿先空着、发布前再补
      required: true,
      type: 'array',
      message: '指定校区范围至少要选一个校区',
      trigger: 'change',
    },
  ],
}

// 切到「指定校区」时立刻校验，别等点保存才告诉用户还差这一步；
// 表单尚未显示（程序化 reset/预填）时不标红
watch(
  () => form.campusScope,
  (scope) => {
    if (scope !== 'part' || !formVisible.value) {
      return
    }
    void nextTick(() => annFormRef.value?.validateField('campusIds').catch(() => undefined))
  }
)

const formTitle = computed(() => (editingId.value ? '编辑公告草稿' : '新建公告'))

function formatTime(value?: string | null) {
  return value ? value.replace('T', ' ').slice(0, 16) : '—'
}

function typeLabel(value?: string | null) {
  return dictStore.displayLabel('announcement_type', value)
}

function statusOption(value?: string | null) {
  return ANNOUNCEMENT_STATUS_OPTIONS.find((item) => item.value === value)
}

function statusLabel(value?: string | null) {
  return statusOption(value)?.label ?? value ?? '—'
}

function audienceText(values: string[]) {
  return values
    .map((value) => AUDIENCE_OPTIONS.find((item) => item.value === value)?.label ?? value)
    .join('、')
}

function scopeText(row: AnnouncementRecord) {
  const parts: string[] = []
  parts.push(row.campusScope === 'part' ? `${row.campusIds?.length ?? 0} 个校区` : '全校区')
  if (row.classIds?.length) {
    parts.push(`${row.classIds.length} 个班级`)
  }
  return parts.join(' · ')
}

/** 列表刷新统一走配置化页面的 reload：新增/编辑/发布/撤回/删除后都调它 */
function reloadList() {
  void announcementPageRef.value?.reload()
}

async function loadLookups() {
  if (!institutionId.value) {
    campuses.value = []
    return
  }
  try {
    campuses.value = await fetchCampuses(institutionId.value)
  } catch (error) {
    ElMessage.error(toMessage(error, '校区数据加载失败'))
  }
}

function resetForm(row?: AnnouncementRecord) {
  templateId.value = null
  form.title = row?.title ?? ''
  form.content = row?.content ?? ''
  form.typeCode = row?.typeCode ?? ''
  form.audienceCodes = [...(row?.audienceCodes ?? [])]
  // 受限角色不能发布/保持全校区公告：编辑历史 all 公告时强制改为指定校区，由用户重新选择
  form.campusScope = campusRestricted.value || row?.campusScope === 'part' ? 'part' : 'all'
  form.campusIds = [...(row?.campusIds ?? [])]
  form.classIds = [...(row?.classIds ?? [])]
  form.top = Boolean(row?.top)
  form.remark = row?.remark ?? ''
  formError.value = ''
  preview.value = null
}

function openForm(row?: AnnouncementRecord) {
  editingId.value = row?.id ?? null
  resetForm(row)
  formVisible.value = true
  // 上一次弹窗留下的红框不能带给新一次填写
  void nextTick(() => annFormRef.value?.clearValidate())
  // 模板可能刚在「模板维护」里改过，每次开表单重拉一次，套用的下拉才不会列出已删的模板
  void loadTemplates()
}

async function loadTemplates() {
  try {
    templates.value = await fetchAnnouncementTemplates()
  } catch {
    // 拉不到模板只是少了预填入口，公告本身照样能写
    templates.value = []
  }
}

/** 套用 = 把模板的范围与正文搬进当前表单，不是绑定：之后表单怎么改都不回写模板 */
function applyTemplate(id: string | null) {
  const template = templates.value.find((item) => item.id === id)
  if (!template) {
    return
  }
  form.title = template.title
  form.content = template.content
  form.typeCode = template.typeCode ?? ''
  form.audienceCodes = [...(template.audienceCodes ?? [])]
  form.campusScope = template.campusScope === 'part' ? 'part' : 'all'
  form.campusIds = [...(template.campusIds ?? [])]
  form.classIds = [...(template.classIds ?? [])]
  form.top = Boolean(template.top)
  preview.value = null
  formError.value = ''
}

async function openDetail(row: AnnouncementRecord) {
  try {
    detail.value = await fetchAnnouncement(row.id)
    detailVisible.value = true
  } catch (error) {
    ElMessage.error(toMessage(error, '公告详情加载失败'))
  }
}

function payload(): AnnouncementPayload {
  return {
    title: form.title.trim(),
    content: form.content.trim(),
    typeCode: form.typeCode,
    audienceCodes: form.audienceCodes,
    campusScope: form.campusScope,
    campusIds: form.campusScope === 'part' ? form.campusIds : [],
    classIds: form.classIds,
    top: form.top,
    remark: form.remark?.trim() || undefined,
  }
}

/** 试算与保存共用：校验失败时 el-form 已经在各字段上标红并给出提示，不再补一条顶部总文案 */
async function validateForm() {
  const valid = await annFormRef.value?.validate().catch(() => false)
  return valid !== false
}

async function runPreview() {
  if (!(await validateForm())) {
    return
  }
  formError.value = ''
  previewing.value = true
  try {
    preview.value = await previewAnnouncementRecipients(payload())
  } catch (error) {
    preview.value = null
    formError.value = toMessage(error, '触达人数试算失败')
  } finally {
    previewing.value = false
  }
}

async function submit(andPublish: boolean) {
  if (!(await validateForm())) {
    return
  }
  const busy = andPublish ? publishing : saving
  busy.value = true
  formError.value = ''
  try {
    const saved = editingId.value
      ? await updateAnnouncement(editingId.value, payload())
      : await createAnnouncement(payload())
    // 新建成功后记住这条草稿：发布被拒时再点一次是改范围重发，不是又建一条
    editingId.value = saved.id
    if (andPublish) {
      await publishAnnouncement(saved.id)
      ElMessage.success('公告已发布')
    } else {
      ElMessage.success('草稿已保存')
    }
    formVisible.value = false
    reloadList()
  } catch (error) {
    // 发布被拒（例如范围解析出 0 人）时弹窗不关，操作员可以直接改范围重试
    formError.value = toMessage(error, andPublish ? '发布失败' : '保存失败')
  } finally {
    busy.value = false
  }
}

async function confirmPublish(row: AnnouncementRecord) {
  try {
    await ElMessageBox.confirm(
      `确定发布「${row.title}」吗？发布后正文冻结，接收端立即可见。`,
      '发布确认',
      { type: 'warning', confirmButtonText: '发布', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  try {
    await publishAnnouncement(row.id)
    ElMessage.success('公告已发布')
    reloadList()
  } catch (error) {
    ElMessage.error(toMessage(error, '发布失败'))
  }
}

async function confirmRecall(row: AnnouncementRecord) {
  let reason = ''
  try {
    const result = await ElMessageBox.prompt(
      `撤回后「${row.title}」在接收端立即不可见，接收记录保留。请填写撤回原因。`,
      '撤回公告',
      {
        confirmButtonText: '撤回',
        cancelButtonText: '取消',
        inputPlaceholder: '例如：日期写错，另发一条更正公告',
        inputValidator: (value: string) => (value && value.trim() ? true : '撤回原因不能为空'),
      }
    )
    reason = String(result.value ?? '').trim()
  } catch {
    return
  }
  try {
    await recallAnnouncement(row.id, reason)
    ElMessage.success('公告已撤回')
    reloadList()
  } catch (error) {
    ElMessage.error(toMessage(error, '撤回失败'))
  }
}

async function deleteRows(rows: AnnouncementRecord[]) {
  await runSelectedRows(
    {
      reload: reloadList,
      toMessage,
      resourceName: '公告',
      formatRowName: (row) => String(row?.title ?? '该公告'),
    },
    {
      rows,
      // 双保险:rowSelectable 已挡住非草稿行,行内/异常数据仍在此过滤
      eligible: (row) => row?.status === 'draft',
      skippedLabel: '仅草稿可删除',
      actionWord: '删除',
      confirmTitle: '删除确认',
      run: (row) => deleteAnnouncement(String(row.id)),
      clearSelection: () => announcementPageRef.value?.clearSelection(),
    }
  )
}

watch(
  () => institutionStore.currentInstitutionId,
  async () => {
    await loadLookups()
    // 切换机构后回到第一页重查：停在旧页码会看着像「没数据」
    await announcementPageRef.value?.resetAndReload()
  }
)

onMounted(() => {
  void loadLookups()
})
</script>

<style scoped>
/* 正文表单比视口高，滚这一层而不是滚整个弹窗：底部三个按钮要一直在视口里。
   写成 :deep(.el-dialog__body) 是无效的——弹窗面板元素由 ElDialog 自己的模板渲染，不带本组件的 scope 属性 */
.ann-form-body {
  max-height: 66vh;
  overflow-y: auto;
}

.ann-top-tag {
  margin-right: 6px;
}

.ann-muted {
  color: var(--text-muted);
}

.ann-field-hint {
  margin-left: 12px;
  color: var(--text-muted);
  font-size: 12px;
  line-height: 1.6;
}

.ann-preview {
  border: 1px solid var(--border);
  border-radius: 6px;
  padding: 12px 14px;
  background: var(--subtle-bg);
}

.ann-preview-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-weight: 600;
  color: var(--text-primary);
}

.ann-preview-body {
  margin-top: 8px;
}

.ann-preview-total {
  font-size: 22px;
  font-weight: 600;
  color: var(--text-primary);
}

.ann-preview-split {
  color: var(--text-secondary);
  font-size: 13px;
}

.ann-preview-notices {
  margin: 8px 0 0;
  padding-left: 18px;
  color: var(--text-muted);
  font-size: 12px;
  line-height: 1.7;
}

.ann-detail-title {
  margin: 0 0 6px;
  font-size: 17px;
  color: var(--text-primary);
}

.ann-detail-meta {
  color: var(--text-secondary);
  font-size: 13px;
}

.ann-detail-content {
  margin: 14px 0 18px;
  padding: 12px 14px;
  border-radius: 6px;
  background: var(--subtle-bg);
  color: var(--text-primary);
  line-height: 1.8;
  white-space: pre-wrap;
}
</style>
