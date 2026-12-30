<template>
  <section class="education-page">
    <div class="table-toolbar">
      <el-button
        v-if="canInspect"
        type="primary"
        :loading="inspecting"
        @click="handleInspect"
      >
        立即巡检
      </el-button>
      <el-button :icon="Refresh" circle :loading="loading" @click="loadAll" />
      <NoteHint label="监督看板怎么用" :width="760">
        <p>
          看板把升级治理的事实摊开：<b>迁移合规</b>（档案里违规/破坏性的迁移）、
          <b>项目滞后</b>（启用项目当前版本落后于产品最新版本）、
          <b>未闭环工单</b>（未验收/未取消的升级工单，建单滞留超过 14 天记为超期）。
        </p>
        <p>
          指标是打开页面时的<b>实时对账</b>；「立即巡检」会把此刻的发现项落成一条巡检记录快照
          （系统每天 08:00 也会自动巡检一次），历史快照在「巡检历史」里回看。
        </p>
        <p>
          工具只摆事实，合并决策永远人工：看板不替任何人改项目版本、不自动关闭工单，
          发现项点进去由项目台账 / 升级工单 / 规则维护页人工处理。
        </p>
      </NoteHint>
    </div>

    <el-alert
      v-if="error"
      :title="error"
      type="error"
      show-icon
      :closable="false"
      class="education-alert"
    />

    <template v-else>
      <div class="dashboard-grid education-stat-grid">
        <article class="stat-card">
          <div class="stat-label">迁移档案</div>
          <div class="stat-value">{{ dashboard?.archiveTotal ?? 0 }}</div>
          <div class="stat-hint">
            产品最新 app V{{ dashboard?.latestAppVersion ?? 0 }} / core V{{
              dashboard?.latestCoreVersion ?? 0
            }}
          </div>
        </article>
        <article class="stat-card">
          <div class="stat-label">违规迁移</div>
          <div
            class="stat-value"
            :class="{ 'stat-value-danger': (dashboard?.archiveViolationCount ?? 0) > 0 }"
          >
            {{ dashboard?.archiveViolationCount ?? 0 }}
          </div>
          <div class="stat-hint">无守卫种子 INSERT / 种子 UPDATE / 建表缺 COLLATE</div>
        </article>
        <article class="stat-card">
          <div class="stat-label">破坏性迁移</div>
          <div class="stat-value">{{ dashboard?.archiveDestructiveCount ?? 0 }}</div>
          <div class="stat-hint">DROP / MODIFY COLUMN 类，升级前逐项目评估</div>
        </article>
        <article class="stat-card">
          <div class="stat-label">滞后项目</div>
          <div
            class="stat-value"
            :class="{ 'stat-value-danger': (dashboard?.laggingProjectCount ?? 0) > 0 }"
          >
            {{ dashboard?.laggingProjectCount ?? 0 }}
          </div>
          <div class="stat-hint">
            启用项目 {{ dashboard?.activeProjectCount ?? 0 }} / 共
            {{ dashboard?.projectTotal ?? 0 }}，落后于产品最新版本
          </div>
        </article>
        <article class="stat-card">
          <div class="stat-label">未闭环工单</div>
          <div class="stat-value">{{ dashboard?.openOrderCount ?? 0 }}</div>
          <div class="stat-hint">
            超期滞留 {{ dashboard?.overdueOrderCount ?? 0 }} 张（建单超过 14 天）
          </div>
        </article>
        <article class="stat-card">
          <div class="stat-label">停用规则</div>
          <div
            class="stat-value"
            :class="{ 'stat-value-danger': (dashboard?.ruleDisabledCount ?? 0) > 0 }"
          >
            {{ dashboard?.ruleDisabledCount ?? 0 }}
          </div>
          <div class="stat-hint">
            共 {{ dashboard?.ruleTotal ?? 0 }} 条规则，种子表清单
            {{ dashboard?.seedTableCount ?? 0 }} 张
          </div>
        </article>
      </div>

      <article class="panel-card education-panel">
        <el-tabs v-model="activeTab">
          <el-tab-pane :label="`当前发现项 (${dashboard?.findings.length ?? 0})`" name="findings">
            <el-table
              :data="dashboard?.findings ?? []"
              border
              max-height="420"
              empty-text="当前没有发现项"
            >
              <el-table-column label="级别" width="90" align="center">
                <template #default="{ row }">
                  <el-tag :type="row.level === 'WARN' ? 'warning' : 'info'" size="small">
                    {{ row.level === 'WARN' ? '待关注' : '提示' }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column prop="code" label="类型" width="180" show-overflow-tooltip>
                <template #default="{ row }">
                  <code class="upgrade-code">{{ row.code }}</code>
                </template>
              </el-table-column>
              <el-table-column prop="title" label="标题" width="180" show-overflow-tooltip />
              <el-table-column prop="detail" label="说明" min-width="380" show-overflow-tooltip />
              <el-table-column label="关联" width="130">
                <template #default="{ row }">
                  <span v-if="row.orderId">工单 #{{ row.orderId }}</span>
                  <span v-else-if="row.projectId">项目 #{{ row.projectId }}</span>
                  <span v-else>-</span>
                </template>
              </el-table-column>
            </el-table>
          </el-tab-pane>

          <el-tab-pane
            :label="`滞后项目 (${dashboard?.laggingProjects.length ?? 0})`"
            name="lagging"
          >
            <el-table
              :data="dashboard?.laggingProjects ?? []"
              border
              row-key="projectId"
              max-height="420"
              empty-text="没有滞后项目"
            >
              <el-table-column prop="projectCode" label="项目编码" min-width="150" show-overflow-tooltip>
                <template #default="{ row }">
                  <code class="upgrade-code">{{ row.projectCode }}</code>
                </template>
              </el-table-column>
              <el-table-column prop="projectName" label="项目名称" min-width="160" show-overflow-tooltip />
              <el-table-column label="当前 app 轨版本" width="130" align="center">
                <template #default="{ row }">
                  {{ row.appVersion > 0 ? `V${row.appVersion}` : '未登记' }}
                </template>
              </el-table-column>
              <el-table-column label="当前 core 轨版本" width="130" align="center">
                <template #default="{ row }">
                  {{ row.coreVersion > 0 ? `V${row.coreVersion}` : '未登记' }}
                </template>
              </el-table-column>
              <el-table-column label="落后 app 轨" width="110" align="center">
                <template #default="{ row }">
                  <span :class="{ 'lag-count-danger': row.appLagCount > 0 }">
                    {{ row.appLagCount }} 个
                  </span>
                </template>
              </el-table-column>
              <el-table-column label="落后 core 轨" width="110" align="center">
                <template #default="{ row }">
                  <span :class="{ 'lag-count-danger': row.coreLagCount > 0 }">
                    {{ row.coreLagCount }} 个
                  </span>
                </template>
              </el-table-column>
              <el-table-column label="最近升级验收" width="170">
                <template #default="{ row }">
                  {{ row.lastUpgradeAt ? formatDateTime(row.lastUpgradeAt) : '未验收过' }}
                </template>
              </el-table-column>
            </el-table>
          </el-tab-pane>

          <el-tab-pane :label="`未闭环工单 (${dashboard?.openOrders.length ?? 0})`" name="orders">
            <el-table
              :data="dashboard?.openOrders ?? []"
              border
              row-key="orderId"
              max-height="420"
              empty-text="没有未闭环的升级工单"
            >
              <el-table-column label="工单" width="100">
                <template #default="{ row }">
                  <code class="upgrade-code">#{{ row.orderId }}</code>
                </template>
              </el-table-column>
              <el-table-column prop="projectName" label="项目名称" min-width="160" show-overflow-tooltip />
              <el-table-column label="状态" width="110">
                <template #default="{ row }">
                  <el-tag :type="orderStatusMeta(row.status).type" size="small">
                    {{ orderStatusMeta(row.status).label }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column label="目标版本" width="160" align="center">
                <template #default="{ row }">
                  app V{{ row.targetAppVersion }} / core V{{ row.targetCoreVersion }}
                </template>
              </el-table-column>
              <el-table-column label="核对进度" width="120" align="center">
                <template #default="{ row }">
                  {{ row.itemTotal - row.itemPending }} / {{ row.itemTotal }}
                </template>
              </el-table-column>
              <el-table-column label="有风险" width="90" align="center">
                <template #default="{ row }">
                  <span :class="{ 'lag-count-danger': row.itemRisky > 0 }">{{ row.itemRisky }}</span>
                </template>
              </el-table-column>
              <el-table-column label="滞留天数" width="120" align="center">
                <template #default="{ row }">
                  <span :class="{ 'lag-count-danger': row.overdue }">{{ row.ageDays }} 天</span>
                  <el-tag v-if="row.overdue" type="danger" size="small" class="overdue-tag">
                    超期
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column label="建单时间" width="170">
                <template #default="{ row }">
                  {{ row.createdAt ? formatDateTime(row.createdAt) : '-' }}
                </template>
              </el-table-column>
            </el-table>
          </el-tab-pane>

          <el-tab-pane
            :label="`违规迁移 (${dashboard?.violationMigrations.length ?? 0})`"
            name="violations"
          >
            <el-table
              :data="dashboard?.violationMigrations ?? []"
              border
              row-key="archiveId"
              max-height="420"
              empty-text="迁移档案里没有违规迁移"
            >
              <el-table-column label="轨道" width="90" align="center">
                <template #default="{ row }">
                  <el-tag :type="row.track === 'app' ? 'primary' : 'info'" size="small">
                    {{ row.track }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column label="版本" width="90" align="center">
                <template #default="{ row }">V{{ row.version }}</template>
              </el-table-column>
              <el-table-column prop="fileName" label="迁移文件" min-width="240" show-overflow-tooltip>
                <template #default="{ row }">
                  <code class="upgrade-code">{{ row.fileName }}</code>
                </template>
              </el-table-column>
              <el-table-column prop="category" label="分类" width="90" align="center" />
              <el-table-column prop="violations" label="违规数" width="90" align="center">
                <template #default="{ row }">
                  <span class="lag-count-danger">{{ row.violations }}</span>
                </template>
              </el-table-column>
              <el-table-column prop="violationDetail" label="违规摘要" min-width="320" show-overflow-tooltip />
              <el-table-column label="破坏性" width="90" align="center">
                <template #default="{ row }">
                  <el-tag v-if="row.destructive" type="warning" size="small">是</el-tag>
                  <span v-else>-</span>
                </template>
              </el-table-column>
            </el-table>
          </el-tab-pane>

          <el-tab-pane :label="`巡检历史 (${inspections.length})`" name="inspections">
            <div v-if="dashboard?.latestInspection" class="latest-inspection">
              <span class="latest-inspection-label">最近一次巡检：</span>
              <span>{{ formatDateTime(dashboard.latestInspection.runAt) }}</span>
              <el-tag size="small" type="info">
                {{ triggerLabel(dashboard.latestInspection.triggerType) }}
              </el-tag>
              <span>
                发现 {{ dashboard.latestInspection.findingCount }} 项，待关注
                {{ dashboard.latestInspection.warnCount }} 项
              </span>
              <el-button text type="primary" @click="openSnapshot(dashboard.latestInspection)">
                查看快照
              </el-button>
            </div>
            <div v-else class="latest-inspection">
              还没有巡检记录；点「立即巡检」落第一份快照，或等待每天 08:00 的定时巡检。
            </div>
            <el-table
              :data="inspections"
              border
              row-key="id"
              max-height="420"
              empty-text="暂无巡检记录"
            >
              <el-table-column label="巡检时间" width="170">
                <template #default="{ row }">
                  {{ row.runAt ? formatDateTime(row.runAt) : '-' }}
                </template>
              </el-table-column>
              <el-table-column label="触发方式" width="100" align="center">
                <template #default="{ row }">
                  <el-tag size="small" type="info">{{ triggerLabel(row.triggerType) }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column prop="findingCount" label="发现" width="80" align="center" />
              <el-table-column label="待关注" width="90" align="center">
                <template #default="{ row }">
                  <span :class="{ 'lag-count-danger': row.warnCount > 0 }">{{ row.warnCount }}</span>
                </template>
              </el-table-column>
              <el-table-column prop="summary" label="摘要" min-width="360" show-overflow-tooltip />
              <el-table-column label="操作" width="100" fixed="right">
                <template #default="{ row }">
                  <el-button text type="primary" @click="openSnapshot(row)">查看快照</el-button>
                </template>
              </el-table-column>
            </el-table>
          </el-tab-pane>
        </el-tabs>
      </article>
    </template>

    <!-- 巡检快照 -->
    <el-dialog
      v-model="snapshotVisible"
      :title="snapshot ? `巡检快照 - ${formatDateTime(snapshot.runAt)}` : '巡检快照'"
      width="1100px"
      top="6vh"
      destroy-on-close
    >
      <div v-if="snapshot" class="snapshot-summary">
        <span>触发方式：{{ triggerLabel(snapshot.triggerType) }}</span>
        <span>发现 {{ snapshot.findingCount }} 项，待关注 {{ snapshot.warnCount }} 项</span>
        <span>{{ snapshot.summary }}</span>
      </div>
      <el-table
        :data="snapshot?.findings ?? []"
        border
        max-height="460"
        empty-text="这次巡检没有发现项"
      >
        <el-table-column label="级别" width="90" align="center">
          <template #default="{ row }">
            <el-tag :type="row.level === 'WARN' ? 'warning' : 'info'" size="small">
              {{ row.level === 'WARN' ? '待关注' : '提示' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="code" label="类型" width="180" show-overflow-tooltip>
          <template #default="{ row }">
            <code class="upgrade-code">{{ row.code }}</code>
          </template>
        </el-table-column>
        <el-table-column prop="title" label="标题" width="180" show-overflow-tooltip />
        <el-table-column prop="detail" label="说明" min-width="380" show-overflow-tooltip />
      </el-table>
    </el-dialog>
  </section>
</template>

<script setup lang="ts">
import { Refresh } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { computed, onMounted, ref } from 'vue'
import NoteHint from '@cornerstone/core/components/NoteHint.vue'
import { formatDateTime } from '@cornerstone/core/components/ConfigurableList/renderers'
import { useAuthStore } from '@cornerstone/core/stores/auth'
import {
  fetchUpgradeDashboard,
  fetchUpgradeInspections,
  runUpgradeInspection,
} from '@cornerstone/core/api/system'
import type { UpgradeDashboard, UpgradeInspection } from '@cornerstone/core/api/system'
import { toMessage } from './shared'

type TagType = 'primary' | 'success' | 'warning' | 'danger' | 'info'

const auth = useAuthStore()
const canInspect = computed(() => auth.hasFeature('upgrade-dashboard-inspect'))

const loading = ref(false)
const inspecting = ref(false)
const error = ref('')
const dashboard = ref<UpgradeDashboard | null>(null)
const inspections = ref<UpgradeInspection[]>([])
const activeTab = ref('findings')

const snapshotVisible = ref(false)
const snapshot = ref<UpgradeInspection | null>(null)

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

function triggerLabel(triggerType: string) {
  if (triggerType === 'SCHEDULED') {
    return '定时'
  }
  if (triggerType === 'MANUAL') {
    return '手动'
  }
  return triggerType || '-'
}

async function loadAll() {
  loading.value = true
  error.value = ''
  try {
    const [dashboardData, inspectionRows] = await Promise.all([
      fetchUpgradeDashboard(),
      fetchUpgradeInspections(20),
    ])
    dashboard.value = dashboardData
    inspections.value = inspectionRows
  } catch (err) {
    dashboard.value = null
    inspections.value = []
    error.value = toMessage(err, '监督看板加载失败')
  } finally {
    loading.value = false
  }
}

async function handleInspect() {
  inspecting.value = true
  try {
    const result = await runUpgradeInspection()
    ElMessage.success(
      `巡检完成：发现 ${result.findingCount} 项，待关注 ${result.warnCount} 项`
    )
    activeTab.value = 'inspections'
    await loadAll()
  } catch (err) {
    ElMessage.error(toMessage(err, '巡检失败'))
  } finally {
    inspecting.value = false
  }
}

function openSnapshot(row: UpgradeInspection) {
  snapshot.value = row
  snapshotVisible.value = true
}

onMounted(() => {
  void loadAll()
})
</script>

<style scoped>
.upgrade-code {
  font-family: var(--el-font-family-mono, monospace);
  font-size: 12px;
  color: var(--tint-ink);
  background: var(--tint-bg);
  border-radius: 4px;
  padding: 1px 6px;
}

.lag-count-danger {
  color: var(--el-color-danger);
  font-weight: 600;
}

.overdue-tag {
  margin-left: 4px;
}

.latest-inspection {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  margin-bottom: 12px;
  font-size: 13px;
  color: var(--text-secondary, var(--text-primary));
}

.latest-inspection-label {
  font-weight: 600;
  color: var(--text-primary);
}

.snapshot-summary {
  display: flex;
  flex-wrap: wrap;
  gap: 16px;
  margin-bottom: 12px;
  font-size: 13px;
  color: var(--text-secondary, var(--text-primary));
}
</style>
