<template>
  <section class="education-page">
    <article class="panel-card education-panel">
      <div class="table-toolbar">
        <el-button
          v-if="permissions.canWriteInstitution"
          type="primary"
          :loading="institutionSubmitting"
          @click="submitInstitutionProfile"
          >保存机构资料</el-button
        >
        <el-button @click="helpVisible = true">帮助</el-button>
        <el-button
          :icon="Refresh"
          circle
          :loading="institutionLoading"
          @click="loadCurrentInstitutionProfile"
        />
      </div>

      <el-alert
        v-if="institutionSectionError"
        :title="institutionSectionError"
        type="error"
        show-icon
        :closable="false"
        class="education-alert"
      />

      <div v-loading="institutionLoading" class="institution-profile-shell">
        <div class="dashboard-grid education-stat-grid">
          <article class="stat-card">
            <div class="stat-label">当前机构</div>
            <div class="stat-value institution-stat-text">{{ currentInstitutionTitle }}</div>
            <div class="stat-hint">{{ currentInstitution?.shortName || '未设置简称' }}</div>
          </article>
          <article class="stat-card">
            <div class="stat-label">机构编码</div>
            <div class="stat-value institution-stat-text">
              {{ currentInstitution?.orgCode || '-' }}
            </div>
            <div class="stat-hint">只读,由后端机构档案返回</div>
          </article>
          <article class="stat-card">
            <div class="stat-label">联系人</div>
            <div class="stat-value institution-stat-text">
              {{ currentInstitution?.contactName || '-' }}
            </div>
            <div class="stat-hint">{{ currentInstitution?.contactPhone || '未设置联系电话' }}</div>
          </article>
          <article class="stat-card">
            <div class="stat-label">机构状态</div>
            <div class="stat-value institution-stat-text">
              {{ statusLabel(currentInstitution?.status, statusLabelMap) }}
            </div>
            <div class="stat-hint">用于当前机构基础启停展示</div>
          </article>
        </div>

        <!-- 表单字段来自「列表配置」的 form_json；未配置时组件内会给出提示 -->
        <ConfigurableForm
          ref="institutionFormRef"
          class="education-form"
          :resource-code="INSTITUTION_RESOURCE_CODE"
          mode="edit"
          :initial="institutionInitial"
          :disabled="institutionSubmitting"
        />
      </div>
    </article>

    <PageHelpDialog v-model="helpVisible" title="机构资料说明" :sections="helpSections" />
  </section>
</template>

<script setup lang="ts">
import { ElMessage } from 'element-plus'
import { computed, onMounted, ref } from 'vue'
import { Refresh } from '@element-plus/icons-vue'
import ConfigurableForm from '@cornerstone/core/components/ConfigurableForm/index.vue'
import PageHelpDialog from '@cornerstone/core/components/PageHelpDialog.vue'
import { useAuthStore } from '@cornerstone/core/stores/auth'
import { fetchCurrentInstitution, updateCurrentInstitution } from '@cornerstone/core/api/system'
import type {
  CurrentInstitutionProfile,
  CurrentInstitutionUpdatePayload,
} from '@cornerstone/core/api/system'
import {
  ensureStatusDictLoaded,
  statusLabel,
  toMessage,
  useStatusLabelMap,
  useSystemPermissions,
} from './shared'

const auth = useAuthStore()
const permissions = useSystemPermissions()

/** 表单配置资源编码：在「列表配置」里按这个编码维护字段 */
const INSTITUTION_RESOURCE_CODE = 'system-institution'

/**
 * 机构档案保存接口当前接受的文本字段。
 * 配置里配了别的字段名也不会提交——后端只认这些字段，未知字段会被静默丢弃。
 */
const PROFILE_TEXT_FIELDS = [
  'shortName',
  'contactName',
  'contactPhone',
  'address',
  'remark',
] as const

/** 页面帮助：布局怎么配、资料存哪里，都收进弹窗，避免在页面上常驻说明 */
const helpVisible = ref(false)
const helpSections = [
  {
    title: '页面口径',
    text: '本页只维护当前登录账号所属的那一个机构，不提供机构切换；机构 ID 与机构编码由后端生成，只读。',
  },
  {
    title: '表单字段在哪里配置',
    text: '字段标题、顺序、控件类型、必填、占位提示、编辑时禁用等，由管理员在「系统管理 → 列表配置」里找到资源「system-institution（机构资料）」的「表单」页签维护，保存后刷新本页生效。配置本身存放在数据库 sys_list_config 表，但不需要手工改库，也不需要在数据库里逐条维护字段。',
  },
  {
    title: '配置能改什么、不能改什么',
    text: '配置只能调整后端机构档案已支持的字段（机构名称、简称、联系人、联系电话、地址、状态、备注）：可以隐藏字段、调顺序、换控件类型、设为必填。保存时只提交本页配置里出现的字段，配置里没有的字段保持原值。要新增一个真正入库的新字段（如统一社会信用代码、办学许可证号），仍需开发改后端实体与保存接口并加数据库迁移，只改配置不会生效。',
  },
  {
    title: '机构资料本身在哪里维护',
    text: '机构名称、联系方式等业务数据就在本页填写，点「保存机构资料」写入机构表，与上面的「表单长什么样」是两回事。',
  },
  {
    title: '权限说明',
    text: '修改机构资料需要「机构资料维护」权限（tenant:write）；修改表单布局还需要「列表配置」管理权限（system:list-config:manage）。没有后者的账号能改资料，但看不到配置入口。',
  },
]

const statusLabelMap = useStatusLabelMap()

const institutionSectionError = ref('')
const institutionLoading = ref(false)
const institutionSubmitting = ref(false)
const currentInstitution = ref<CurrentInstitutionProfile | null>(null)

const institutionFormRef = ref<InstanceType<typeof ConfigurableForm> | null>(null)

/** 表单回填值：只在机构资料变化时重建，编辑过程中不会覆盖用户输入 */
const institutionInitial = computed<Record<string, unknown>>(() => {
  const profile = currentInstitution.value
  return {
    id: profile?.id ?? '',
    orgCode: profile?.orgCode ?? '',
    name: profile?.name ?? '',
    shortName: profile?.shortName ?? '',
    contactName: profile?.contactName ?? '',
    contactPhone: profile?.contactPhone ?? '',
    address: profile?.address ?? '',
    status: profile?.status ?? '',
    remark: profile?.remark ?? '',
  }
})

const currentInstitutionTitle = computed(() => {
  const profile = currentInstitution.value
  if (!profile) {
    return formatInstitution(auth.currentUser?.institutionId)
  }
  return profile.name || profile.shortName || profile.orgCode || `机构 #${profile.id}`
})

function formatInstitution(id?: string | null) {
  if (!id) {
    return '未设置'
  }
  return currentInstitution.value?.id === id
    ? currentInstitution.value.name ||
        currentInstitution.value.shortName ||
        currentInstitution.value.orgCode ||
        `机构 #${id}`
    : `机构 #${id}`
}

/** 表单值统一转成去空白字符串；空串由后端归一成 null（即清空该字段） */
function normalizeText(value: unknown) {
  if (value === null || value === undefined) {
    return ''
  }
  return typeof value === 'string' ? value.trim() : String(value).trim()
}

/** 只组装接口认识的字段；配置里删掉的字段不出现在 values() 里，因而保持原值 */
function buildInstitutionPayload(values: Record<string, any>): CurrentInstitutionUpdatePayload {
  const payload: CurrentInstitutionUpdatePayload = {
    name: normalizeText(values.name ?? currentInstitution.value?.name),
    status: normalizeText(values.status) || currentInstitution.value?.status || 'active',
  }
  for (const field of PROFILE_TEXT_FIELDS) {
    if (!(field in values)) {
      continue
    }
    payload[field] = normalizeText(values[field])
  }
  return payload
}

async function loadCurrentInstitutionProfile() {
  institutionLoading.value = true
  institutionSectionError.value = ''
  try {
    const profile = await fetchCurrentInstitution()
    currentInstitution.value = profile
  } catch (error) {
    currentInstitution.value = null
    institutionSectionError.value = toMessage(error, '当前机构资料加载失败,请确认账号权限')
  } finally {
    institutionLoading.value = false
  }
}

async function submitInstitutionProfile() {
  const form = institutionFormRef.value
  if (!form) {
    institutionSectionError.value = '表单配置尚未加载完成,请稍后重试或联系管理员检查「列表配置」'
    return
  }
  // 校验失败时表单已经在字段上标红并给出提示,这里不再补一条顶部总文案
  const valid = await form.validate()
  if (!valid) {
    return
  }
  const payload = buildInstitutionPayload(form.values())
  if (!payload.name) {
    institutionSectionError.value = '机构名称不能为空'
    return
  }

  institutionSubmitting.value = true
  institutionSectionError.value = ''
  try {
    const profile = await updateCurrentInstitution(payload)
    currentInstitution.value = profile
    ElMessage.success('机构资料已保存')
  } catch (error) {
    institutionSectionError.value = toMessage(error, '机构资料保存失败,请确认账号权限')
  } finally {
    institutionSubmitting.value = false
  }
}

onMounted(async () => {
  await Promise.allSettled([ensureStatusDictLoaded(), loadCurrentInstitutionProfile()])
})
</script>
