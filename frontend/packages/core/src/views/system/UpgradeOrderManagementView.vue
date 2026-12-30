<template>
  <section class="education-page">
    <article class="panel-card education-panel">
      <article v-if="sectionError" class="education-empty">
        {{ sectionError }}
      </article>
      <template v-else>
        <div class="table-toolbar">
          <el-button v-if="canManage" type="primary" @click="openCreate">新建升级工单</el-button>
          <el-select
            v-model="projectFilter"
            placeholder="全部项目"
            clearable
            filterable
            class="upgrade-filter-project"
            @change="loadOrders"
          >
            <el-option
              v-for="project in projects"
              :key="project.id"
              :label="`${project.projectName}（${project.projectCode}）`"
              :value="project.id"
            />
          </el-select>
          <el-select
            v-model="statusFilter"
            placeholder="全部状态"
            clearable
            class="upgrade-filter-select"
            @change="loadOrders"
          >
            <el-option
              v-for="option in orderStatusOptions"
              :key="option.value"
              :label="option.label"
              :value="option.value"
            />
          </el-select>
          <el-button :icon="Refresh" circle :loading="loading" @click="reloadAll" />
          <NoteHint label="升级工单怎么用" :width="780">
            <p>
              升级工单把「产品升了、项目怎么跟着升」流程化：选项目与目标版本建单，系统按
              <b>版本区间</b>从迁移档案生成核对清单（一条迁移一行，建单时快照，档案重扫不影响在途工单）。
            </p>
            <p>
              逐条核对清单并签核：<b>已确认</b>（对照过项目偏差，确认无风险）、
              <b>有风险</b>（需先处理，处理完重新签核）、<b>摘出</b>（本次升级不执行该迁移）。
              全部签核且无「有风险」后，按 核对完成 → 回放已验证 → 已执行 → 已验收 顺位推进。
            </p>
            <p>
              <b>工具只摆事实，合并决策永远人工。</b>验收通过时系统把目标版本与验收时间回写到项目台账；
              同一项目同时只允许一张进行中的工单。
            </p>
          </NoteHint>
        </div>

        <TableFillBox v-slot="{ height }">
          <el-table
            :data="orders"
            border
            row-key="id"
            highlight-current-row
            v-loading="loading"
            :height="height"
            empty-text="暂无升级工单，点击「新建升级工单」按版本区间生成核对清单"
          >
            <el-table-column label="工单" width="110" fixed="left">
              <template #default="{ row }">
                <el-tooltip :content="`工单 ID：${row.id}`" placement="top">
                  <span class="upgrade-order-id">#{{ shortId(row.id) }}</span>
                </el-tooltip>
              </template>
            </el-table-column>
            <el-table-column
              prop="projectName"
              label="项目名称"
              min-width="170"
              show-overflow-tooltip
              sortable
            />
            <el-table-column label="升级区间（app 轨）" width="150" align="center">
              <template #default="{ row }">
                <span class="upgrade-version-range">
                  V{{ row.fromAppVersion }}
                  <span class="upgrade-version-arrow">→</span>
                  <strong>V{{ row.targetAppVersion }}</strong>
                </span>
              </template>
            </el-table-column>
            <el-table-column label="升级区间（core 轨）" width="150" align="center">
              <template #default="{ row }">
                <span class="upgrade-version-range">
                  V{{ row.fromCoreVersion }}
                  <span class="upgrade-version-arrow">→</span>
                  <strong>V{{ row.targetCoreVersion }}</strong>
                </span>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="110">
              <template #default="{ row }">
                <el-tag :type="orderStatusMeta(row.status).type" effect="plain">
                  {{ orderStatusMeta(row.status).label }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="核对进度" min-width="200">
              <template #default="{ row }">
                <div class="upgrade-progress-cell">
                  <span>已签核 {{ row.itemTotal - row.itemPending }} / {{ row.itemTotal }}</span>
                  <el-tag v-if="row.itemPending > 0" size="small" type="info" effect="plain">
                    待核对 {{ row.itemPending }}
                  </el-tag>
                  <el-tag v-if="row.itemRisky > 0" size="small" type="danger" effect="plain">
                    有风险 {{ row.itemRisky }}
                  </el-tag>
                </div>
              </template>
            </el-table-column>
            <el-table-column prop="remark" label="备注" min-width="160" show-overflow-tooltip />
            <el-table-column label="创建时间" width="170">
              <template #default="{ row }">{{
                row.createdAt ? formatDateTime(row.createdAt) : '-'
              }}</template>
            </el-table-column>
            <el-table-column label="操作" width="150" fixed="right">
              <template #default="{ row }">
                <div class="system-operation-group">
                  <el-button text type="primary" @click="openDetail(row.id)">详情</el-button>
                  <el-button
                    v-if="canManage && !isTerminal(row.status)"
                    text
                    type="danger"
                    @click="handleCancel(row)"
                    >取消</el-button
                  >
                </div>
              </template>
            </el-table-column>
          </el-table>
        </TableFillBox>
      </template>
    </article>

    <!-- 新建升级工单 -->
    <el-dialog v-model="createVisible" title="新建升级工单" width="860px" destroy-on-close>
      <el-alert
        v-if="createError"
        :title="createError"
        type="error"
        show-icon
        :closable="false"
        class="education-alert"
      />
      <el-form label-position="top">
        <el-form-item label="升级项目" required>
          <el-select
            v-model="createForm.projectId"
            filterable
            placeholder="选择要升级的项目"
            class="upgrade-form-full"
            @change="onCreateProjectChange"
          >
            <el-option
              v-for="project in projects"
              :key="project.id"
              :label="`${project.projectName}（${project.projectCode}）`"
              :value="project.id"
            >
              <span>{{ project.projectName }}（{{ project.projectCode }}）</span>
              <span class="upgrade-option-meta">
                当前 app V{{ project.appVersion }} / core V{{ project.coreVersion }}
              </span>
            </el-option>
          </el-select>
          <div v-if="selectedCreateProject" class="upgrade-form-hint">
            项目当前版本：app 轨 V{{ selectedCreateProject.appVersion }}、core 轨
            V{{ selectedCreateProject.coreVersion }}。目标版本必须不低于当前版本，且至少一轨更高。
          </div>
        </el-form-item>
        <div class="upgrade-form-grid">
          <el-form-item label="目标 app 轨版本" required>
            <el-input-number
              v-model="createForm.targetAppVersion"
              :min="selectedCreateProject?.appVersion ?? 0"
              controls-position="right"
            />
          </el-form-item>
          <el-form-item label="目标 core 轨版本" required>
            <el-input-number
              v-model="createForm.targetCoreVersion"
              :min="selectedCreateProject?.coreVersion ?? 0"
              controls-position="right"
            />
          </el-form-item>
        </div>
        <el-form-item label="备注">
          <el-input
            v-model="createForm.remark"
            type="textarea"
            :rows="2"
            maxlength="500"
            show-word-limit
            placeholder="本次升级的背景、窗口期等说明"
          />
        </el-form-item>
        <el-alert
          type="info"
          show-icon
          :closable="false"
          title="建单后系统会按 (当前版本, 目标版本] 的区间从迁移档案生成核对清单；区间内没有迁移档案时不能建单。"
        />
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="creating" @click="handleCreate">创建工单</el-button>
      </template>
    </el-dialog>

    <!-- 工单详情 -->
    <el-dialog
      v-model="detailVisible"
      :title="detail ? `升级工单 #${shortId(detail.order.id)} - ${detail.order.projectName}` : '升级工单详情'"
      width="1240px"
      top="4vh"
      destroy-on-close
    >
      <el-alert
        v-if="detailError"
        :title="detailError"
        type="error"
        show-icon
        :closable="false"
        class="education-alert"
      />
      <div v-loading="detailLoading" class="upgrade-detail-body">
        <template v-if="detail">
          <el-descriptions :column="4" border size="small">
            <el-descriptions-item label="项目">{{ detail.order.projectName }}</el-descriptions-item>
            <el-descriptions-item label="状态">
              <el-tag :type="orderStatusMeta(detail.order.status).type" effect="plain">
                {{ orderStatusMeta(detail.order.status).label }}
              </el-tag>
            </el-descriptions-item>
            <el-descriptions-item label="升级前版本（建单快照）">
              app V{{ detail.order.fromAppVersion }} / core V{{ detail.order.fromCoreVersion }}
            </el-descriptions-item>
            <el-descriptions-item label="目标版本">
              app V{{ detail.order.targetAppVersion }} / core V{{ detail.order.targetCoreVersion }}
            </el-descriptions-item>
            <el-descriptions-item label="创建时间">
              {{ detail.order.createdAt ? formatDateTime(detail.order.createdAt) : '-' }}
            </el-descriptions-item>
            <el-descriptions-item label="核对完成">
              {{ detail.order.checklistDoneAt ? formatDateTime(detail.order.checklistDoneAt) : '-' }}
            </el-descriptions-item>
            <el-descriptions-item label="回放验证">
              {{ detail.order.replayVerifiedAt ? formatDateTime(detail.order.replayVerifiedAt) : '-' }}
            </el-descriptions-item>
            <el-descriptions-item label="执行时间">
              {{ detail.order.executedAt ? formatDateTime(detail.order.executedAt) : '-' }}
            </el-descriptions-item>
            <el-descriptions-item label="验收时间">
              {{ detail.order.acceptedAt ? formatDateTime(detail.order.acceptedAt) : '-' }}
            </el-descriptions-item>
            <el-descriptions-item label="取消时间">
              {{ detail.order.cancelledAt ? formatDateTime(detail.order.cancelledAt) : '-' }}
            </el-descriptions-item>
            <el-descriptions-item label="备注" :span="2">
              {{ detail.order.remark || '-' }}
            </el-descriptions-item>
          </el-descriptions>

          <el-alert
            v-if="detail.order.status === 'CANCELLED'"
            title="工单已取消，不再推进；如需继续升级请重新建单。"
            type="warning"
            show-icon
            :closable="false"
            class="upgrade-detail-alert"
          />
          <el-steps
            v-else
            :active="stepActive"
            finish-status="success"
            align-center
            class="upgrade-detail-steps"
          >
            <el-step title="待核对" description="逐条签核清单" />
            <el-step title="核对完成" description="无待核对、无有风险" />
            <el-step title="回放已验证" description="本地回放迁移通过" />
            <el-step title="已执行" description="项目库已执行迁移" />
            <el-step title="已验收" description="回写项目版本" />
          </el-steps>

          <div v-if="canManage && !isTerminal(detail.order.status)" class="upgrade-detail-actions">
            <el-button
              v-if="nextActionLabel"
              type="primary"
              :loading="acting"
              @click="handleAdvance"
            >
              {{ nextActionLabel }}
            </el-button>
            <el-button type="danger" plain :loading="acting" @click="handleCancel(detail.order)">
              取消工单
            </el-button>
            <span class="upgrade-detail-hint">{{ nextActionHint }}</span>
          </div>

          <el-tabs v-model="detailTab" class="upgrade-detail-tabs">
            <el-tab-pane :label="`核对清单（${detail.items.length}）`" name="items">
              <el-table
                :data="detail.items"
                border
                row-key="id"
                max-height="380"
                empty-text="版本区间内没有迁移"
              >
                <el-table-column label="轨道" width="96">
                  <template #default="{ row }">
                    <el-tag :type="row.track === 'core' ? 'warning' : 'info'" size="small" effect="plain">
                      {{ trackLabel(row.track) }}
                    </el-tag>
                  </template>
                </el-table-column>
                <el-table-column label="版本" width="80">
                  <template #default="{ row }">
                    <strong>V{{ row.version }}</strong>
                  </template>
                </el-table-column>
                <el-table-column prop="title" label="迁移标题" min-width="220" show-overflow-tooltip />
                <el-table-column label="分类" width="110">
                  <template #default="{ row }">
                    <el-tag :type="categoryMeta(row.category).type" size="small">
                      {{ categoryMeta(row.category).label }}
                    </el-tag>
                  </template>
                </el-table-column>
                <el-table-column prop="seedTables" label="涉及种子表" min-width="180" show-overflow-tooltip>
                  <template #default="{ row }">
                    <code v-if="row.seedTables" class="upgrade-code">{{ row.seedTables }}</code>
                    <span v-else>-</span>
                  </template>
                </el-table-column>
                <el-table-column label="违规" width="70" align="center">
                  <template #default="{ row }">
                    <el-tag v-if="row.violations > 0" type="danger" size="small">
                      {{ row.violations }}
                    </el-tag>
                    <span v-else>0</span>
                  </template>
                </el-table-column>
                <el-table-column label="破坏性" width="80" align="center">
                  <template #default="{ row }">
                    <el-tag v-if="row.destructive" type="danger" size="small">含</el-tag>
                    <span v-else>-</span>
                  </template>
                </el-table-column>
                <el-table-column label="核对结论" width="100">
                  <template #default="{ row }">
                    <el-tag :type="checkResultMeta(row.checkResult).type" size="small">
                      {{ checkResultMeta(row.checkResult).label }}
                    </el-tag>
                  </template>
                </el-table-column>
                <el-table-column prop="checkNote" label="核对备注" min-width="180" show-overflow-tooltip>
                  <template #default="{ row }">{{ row.checkNote || '-' }}</template>
                </el-table-column>
                <el-table-column label="核对时间" width="165">
                  <template #default="{ row }">
                    {{ row.checkedAt ? formatDateTime(row.checkedAt) : '-' }}
                  </template>
                </el-table-column>
                <el-table-column
                  v-if="canManage && detail.order.status === 'CHECKLIST_PENDING'"
                  label="操作"
                  width="80"
                  fixed="right"
                >
                  <template #default="{ row }">
                    <el-button text type="primary" @click="openCheck(row)">签核</el-button>
                  </template>
                </el-table-column>
              </el-table>
            </el-tab-pane>
            <el-tab-pane :label="`项目偏差登记（${detail.deviations.length}）`" name="deviations">
              <el-alert
                type="info"
                show-icon
                :closable="false"
                title="以下是项目当前登记的偏差（建单后新登记的也会出现在这里），核对清单时逐条对照；偏差在「项目台账」页维护。"
                class="upgrade-detail-alert"
              />
              <el-table
                :data="detail.deviations"
                border
                row-key="id"
                max-height="330"
                empty-text="该项目还没有登记偏差；如项目上改过表结构、配置或代码，请先到「项目台账」登记"
              >
                <el-table-column label="类型" width="90">
                  <template #default="{ row }">
                    <el-tag :type="deviationTypeMeta(row.deviationType).type" size="small">
                      {{ deviationTypeMeta(row.deviationType).label }}
                    </el-tag>
                  </template>
                </el-table-column>
                <el-table-column prop="targetName" label="偏差对象" min-width="200" show-overflow-tooltip>
                  <template #default="{ row }">
                    <code class="upgrade-code">{{ row.targetName }}</code>
                  </template>
                </el-table-column>
                <el-table-column prop="description" label="偏差说明" min-width="360" show-overflow-tooltip />
                <el-table-column label="登记时间" width="170">
                  <template #default="{ row }">
                    {{ row.createdAt ? formatDateTime(row.createdAt) : '-' }}
                  </template>
                </el-table-column>
              </el-table>
            </el-tab-pane>
          </el-tabs>
        </template>
      </div>
    </el-dialog>

    <!-- 清单签核 -->
    <el-dialog
      v-model="checkVisible"
      :title="checkTarget ? `签核清单：${trackLabel(checkTarget.track)} V${checkTarget.version} ${checkTarget.title || ''}` : '签核清单'"
      width="760px"
      destroy-on-close
    >
      <el-alert
        v-if="checkError"
        :title="checkError"
        type="error"
        show-icon
        :closable="false"
        class="education-alert"
      />
      <el-form label-position="top">
        <el-form-item label="核对结论" required>
          <el-radio-group v-model="checkForm.checkResult">
            <el-radio value="CONFIRMED">已确认无风险</el-radio>
            <el-radio value="RISKY">有风险需处理</el-radio>
            <el-radio value="WAIVED">摘出本次不执行</el-radio>
          </el-radio-group>
          <div class="upgrade-form-hint">{{ checkResultHint }}</div>
        </el-form-item>
        <el-form-item label="核对备注">
          <el-input
            v-model="checkForm.checkNote"
            type="textarea"
            :rows="3"
            maxlength="500"
            show-word-limit
            placeholder="对照了哪些项目偏差、怎么处理的、为什么摘出等"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="checkVisible = false">取消</el-button>
        <el-button type="primary" :loading="checkSaving" @click="handleCheck">保存签核</el-button>
      </template>
    </el-dialog>
  </section>
</template>

<script setup lang="ts">
import { Refresh } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { computed, onMounted, reactive, ref } from 'vue'
import TableFillBox from '@cornerstone/core/components/TableFillBox.vue'
import NoteHint from '@cornerstone/core/components/NoteHint.vue'
import { formatDateTime } from '@cornerstone/core/components/ConfigurableList/renderers'
import { useAuthStore } from '@cornerstone/core/stores/auth'
import {
  advanceUpgradeOrder,
  cancelUpgradeOrder,
  checkUpgradeOrderItem,
  createUpgradeOrder,
  fetchUpgradeOrder,
  fetchUpgradeOrders,
  fetchUpgradeProjects,
} from '@cornerstone/core/api/system'
import type {
  UpgradeItemCheckResult,
  UpgradeOrder,
  UpgradeOrderDetail,
  UpgradeOrderItem,
  UpgradeOrderStatus,
  UpgradeProject,
} from '@cornerstone/core/api/system'
import { toMessage } from './shared'

const auth = useAuthStore()
const canManage = computed(() => auth.hasFeature('upgrade-order-manage'))

type TagType = 'primary' | 'success' | 'warning' | 'danger' | 'info'

const orderStatusOptions: Array<{ value: UpgradeOrderStatus; label: string }> = [
  { value: 'CHECKLIST_PENDING', label: '待核对' },
  { value: 'CHECKLIST_DONE', label: '核对完成' },
  { value: 'REPLAY_VERIFIED', label: '回放已验证' },
  { value: 'EXECUTED', label: '已执行' },
  { value: 'ACCEPTED', label: '已验收' },
  { value: 'CANCELLED', label: '已取消' },
]

function orderStatusMeta(status: string): { label: string; type: TagType } {
  switch (status) {
    case 'CHECKLIST_PENDING':
      return { label: '待核对', type: 'warning' }
    case 'CHECKLIST_DONE':
      return { label: '核对完成', type: 'primary' }
    case 'REPLAY_VERIFIED':
      return { label: '回放已验证', type: 'primary' }
    case 'EXECUTED':
      return { label: '已执行', type: 'primary' }
    case 'ACCEPTED':
      return { label: '已验收', type: 'success' }
    case 'CANCELLED':
      return { label: '已取消', type: 'info' }
    default:
      return { label: status, type: 'info' }
  }
}

function checkResultMeta(result: string): { label: string; type: TagType } {
  switch (result) {
    case 'CONFIRMED':
      return { label: '已确认', type: 'success' }
    case 'RISKY':
      return { label: '有风险', type: 'danger' }
    case 'WAIVED':
      return { label: '摘出', type: 'warning' }
    case 'PENDING':
      return { label: '待核对', type: 'info' }
    default:
      return { label: result, type: 'info' }
  }
}

function categoryMeta(category?: string | null): { label: string; type: TagType } {
  switch (category) {
    case 'SEED':
      return { label: '种子补缺', type: 'info' }
    case 'FIX':
      return { label: '种子改写', type: 'warning' }
    case 'SEED_FIX':
      return { label: '种子改+补', type: 'warning' }
    case 'BREAK':
      return { label: '破坏性DDL', type: 'danger' }
    case 'DDL':
      return { label: '普通DDL', type: 'info' }
    case 'DML':
      return { label: '数据迁移', type: 'info' }
    default:
      return { label: category || '-', type: 'info' }
  }
}

function deviationTypeMeta(type: string): { label: string; type: TagType } {
  if (type === 'SCHEMA') {
    return { label: '表结构', type: 'warning' }
  }
  if (type === 'CONFIG') {
    return { label: '配置', type: 'info' }
  }
  if (type === 'CODE') {
    return { label: '代码', type: 'danger' }
  }
  return { label: type, type: 'info' }
}

function trackLabel(track: string) {
  return track === 'core' ? '底座 core' : '应用 app'
}

function shortId(id: string) {
  return id.length > 10 ? id.slice(-8) : id
}

function isTerminal(status: string) {
  return status === 'ACCEPTED' || status === 'CANCELLED'
}

// ---------------------------------------------------------------- 列表

const sectionError = ref('')
const loading = ref(false)
const orders = ref<UpgradeOrder[]>([])
const projects = ref<UpgradeProject[]>([])
const projectFilter = ref('')
const statusFilter = ref('')

async function loadOrders() {
  loading.value = true
  sectionError.value = ''
  try {
    orders.value = await fetchUpgradeOrders({
      projectId: projectFilter.value || undefined,
      status: statusFilter.value || undefined,
    })
  } catch (error) {
    orders.value = []
    sectionError.value = toMessage(error, '升级工单加载失败')
  } finally {
    loading.value = false
  }
}

async function loadProjects() {
  try {
    projects.value = await fetchUpgradeProjects()
  } catch {
    // 项目列表加载失败不阻断工单列表，建单弹窗会再次提示
    projects.value = []
  }
}

async function reloadAll() {
  await Promise.all([loadOrders(), loadProjects()])
}

// ---------------------------------------------------------------- 新建工单

const createVisible = ref(false)
const createError = ref('')
const creating = ref(false)
const createForm = reactive({
  projectId: '',
  targetAppVersion: 0,
  targetCoreVersion: 0,
  remark: '',
})

const selectedCreateProject = computed(
  () => projects.value.find((project) => project.id === createForm.projectId) ?? null
)

function openCreate() {
  createError.value = ''
  createForm.projectId = ''
  createForm.targetAppVersion = 0
  createForm.targetCoreVersion = 0
  createForm.remark = ''
  createVisible.value = true
  void loadProjects()
}

function onCreateProjectChange() {
  const project = selectedCreateProject.value
  if (project) {
    createForm.targetAppVersion = project.appVersion
    createForm.targetCoreVersion = project.coreVersion
  }
}

async function handleCreate() {
  if (!createForm.projectId) {
    ElMessage.warning('请选择要升级的项目')
    return
  }
  const project = selectedCreateProject.value
  if (
    project &&
    createForm.targetAppVersion === project.appVersion &&
    createForm.targetCoreVersion === project.coreVersion
  ) {
    ElMessage.warning('目标版本未高于项目当前版本，无需升级')
    return
  }
  creating.value = true
  createError.value = ''
  try {
    const detail = await createUpgradeOrder({
      projectId: createForm.projectId,
      targetAppVersion: createForm.targetAppVersion,
      targetCoreVersion: createForm.targetCoreVersion,
      remark: createForm.remark.trim() || undefined,
    })
    createVisible.value = false
    ElMessage.success(`升级工单已创建，生成 ${detail.items.length} 条核对清单`)
    await loadOrders()
    showDetail(detail)
  } catch (error) {
    createError.value = toMessage(error, '创建升级工单失败')
  } finally {
    creating.value = false
  }
}

// ---------------------------------------------------------------- 工单详情与状态机

const detailVisible = ref(false)
const detailLoading = ref(false)
const detailError = ref('')
const detail = ref<UpgradeOrderDetail | null>(null)
const detailTab = ref('items')
const acting = ref(false)

const stepActive = computed(() => {
  switch (detail.value?.order.status) {
    case 'CHECKLIST_PENDING':
      return 0
    case 'CHECKLIST_DONE':
      return 1
    case 'REPLAY_VERIFIED':
      return 2
    case 'EXECUTED':
      return 3
    case 'ACCEPTED':
      return 5
    default:
      return 0
  }
})

const nextActionLabel = computed(() => {
  switch (detail.value?.order.status) {
    case 'CHECKLIST_PENDING':
      return '完成核对'
    case 'CHECKLIST_DONE':
      return '标记回放已验证'
    case 'REPLAY_VERIFIED':
      return '标记已执行'
    case 'EXECUTED':
      return '验收通过并回写版本'
    default:
      return ''
  }
})

const nextActionHint = computed(() => {
  switch (detail.value?.order.status) {
    case 'CHECKLIST_PENDING':
      return detail.value.order.itemPending > 0 || detail.value.order.itemRisky > 0
        ? '清单全部签核为「已确认」或「摘出」后才能完成核对'
        : '清单已全部签核且无有风险项，可以完成核对'
    case 'CHECKLIST_DONE':
      return '已在本地/测试库回放本次区间迁移并通过后，再标记回放已验证'
    case 'REPLAY_VERIFIED':
      return '在项目库执行完本次区间迁移后，标记已执行'
    case 'EXECUTED':
      return '验收通过会把项目台账当前版本回写为目标版本，并把验收时间记为最近升级时间'
    default:
      return ''
  }
})

function showDetail(detailView: UpgradeOrderDetail) {
  detail.value = detailView
  detailTab.value = 'items'
  detailVisible.value = true
}

async function loadDetail(id: string) {
  detailLoading.value = true
  detailError.value = ''
  try {
    detail.value = await fetchUpgradeOrder(id)
  } catch (error) {
    detailError.value = toMessage(error, '升级工单详情加载失败')
  } finally {
    detailLoading.value = false
  }
}

async function openDetail(id: string) {
  detail.value = null
  detailError.value = ''
  detailVisible.value = true
  await loadDetail(id)
}

async function handleAdvance() {
  const current = detail.value
  if (!current) {
    return
  }
  const status = current.order.status
  if (status === 'CHECKLIST_PENDING') {
    if (current.order.itemPending > 0 || current.order.itemRisky > 0) {
      ElMessage.warning(nextActionHint.value)
      return
    }
  } else if (status === 'EXECUTED') {
    try {
      await ElMessageBox.confirm(
        `验收通过后，项目「${current.order.projectName}」的当前版本将回写为 ` +
          `app 轨 V${current.order.targetAppVersion} / core 轨 V${current.order.targetCoreVersion}。` +
          '确定项目库已执行完本次迁移并验收通过吗？',
        '验收确认',
        { type: 'warning', confirmButtonText: '验收通过', cancelButtonText: '再检查一下' }
      )
    } catch {
      return
    }
  }
  acting.value = true
  detailError.value = ''
  try {
    detail.value = await advanceUpgradeOrder(current.order.id)
    ElMessage.success(`工单已推进到「${orderStatusMeta(detail.value.order.status).label}」`)
    await reloadAll()
  } catch (error) {
    detailError.value = toMessage(error, '推进工单失败')
  } finally {
    acting.value = false
  }
}

async function handleCancel(order: UpgradeOrder) {
  try {
    await ElMessageBox.confirm(
      `确定取消项目「${order.projectName}」的升级工单 #${shortId(order.id)} 吗？取消后不能恢复，需重新建单。`,
      '取消升级工单',
      { type: 'warning', confirmButtonText: '确认取消', cancelButtonText: '再想想' }
    )
  } catch {
    return
  }
  acting.value = true
  try {
    const updated = await cancelUpgradeOrder(order.id)
    if (detailVisible.value && detail.value?.order.id === order.id) {
      detail.value = updated
    }
    ElMessage.success('工单已取消')
    await reloadAll()
  } catch (error) {
    ElMessage.error(toMessage(error, '取消工单失败'))
  } finally {
    acting.value = false
  }
}

// ---------------------------------------------------------------- 清单签核

const checkVisible = ref(false)
const checkError = ref('')
const checkSaving = ref(false)
const checkTarget = ref<UpgradeOrderItem | null>(null)
const checkForm = reactive<{
  checkResult: Exclude<UpgradeItemCheckResult, 'PENDING'>
  checkNote: string
}>({
  checkResult: 'CONFIRMED',
  checkNote: '',
})

const checkResultHint = computed(() => {
  switch (checkForm.checkResult) {
    case 'CONFIRMED':
      return '对照项目偏差登记确认该迁移不会破坏项目上的手工改动，可以按原样执行'
    case 'RISKY':
      return '该迁移会影响项目上的手工改动，需先处理（如改造项目侧、登记偏差），处理完再重新签核'
    case 'WAIVED':
      return '本次升级不执行该迁移（项目侧已具备等价变更或确认不需要），需在备注写明原因'
    default:
      return ''
  }
})

function openCheck(item: UpgradeOrderItem) {
  checkTarget.value = item
  checkError.value = ''
  checkForm.checkResult = item.checkResult === 'PENDING' ? 'CONFIRMED' : item.checkResult
  checkForm.checkNote = item.checkNote || ''
  checkVisible.value = true
}

async function handleCheck() {
  const target = checkTarget.value
  if (!target || !detail.value) {
    return
  }
  checkSaving.value = true
  checkError.value = ''
  try {
    detail.value = await checkUpgradeOrderItem(detail.value.order.id, target.id, {
      checkResult: checkForm.checkResult,
      checkNote: checkForm.checkNote.trim() || undefined,
    })
    checkVisible.value = false
    ElMessage.success('清单已签核')
    await loadOrders()
  } catch (error) {
    checkError.value = toMessage(error, '保存签核失败')
  } finally {
    checkSaving.value = false
  }
}

onMounted(() => {
  void reloadAll()
})
</script>

<style scoped>
.upgrade-filter-project {
  width: 260px;
}

.upgrade-filter-select {
  width: 140px;
}

.upgrade-order-id {
  font-family: var(--el-font-family-mono, monospace);
  font-size: 12px;
  color: var(--tint-ink);
  background: var(--tint-bg);
  border-radius: 4px;
  padding: 1px 6px;
}

.upgrade-code {
  font-family: var(--el-font-family-mono, monospace);
  font-size: 12px;
  color: var(--tint-ink);
  background: var(--tint-bg);
  border-radius: 4px;
  padding: 1px 6px;
}

.upgrade-version-range {
  font-family: var(--el-font-family-mono, monospace);
  font-size: 12px;
}

.upgrade-version-arrow {
  margin: 0 2px;
  color: var(--text-secondary, var(--text-primary));
}

.upgrade-progress-cell {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 4px;
  font-size: 12px;
}

.upgrade-option-meta {
  float: right;
  margin-left: 16px;
  font-size: 12px;
  color: var(--text-secondary, var(--text-primary));
}

.upgrade-form-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0 16px;
}

.upgrade-form-full {
  width: 100%;
}

.upgrade-form-hint {
  margin-top: 4px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--text-secondary, var(--text-primary));
}

.upgrade-detail-body {
  min-height: 200px;
}

.upgrade-detail-alert {
  margin-top: 12px;
}

.upgrade-detail-steps {
  margin-top: 18px;
}

.upgrade-detail-actions {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: 16px;
}

.upgrade-detail-hint {
  font-size: 12px;
  color: var(--text-secondary, var(--text-primary));
}

.upgrade-detail-tabs {
  margin-top: 12px;
}
</style>
