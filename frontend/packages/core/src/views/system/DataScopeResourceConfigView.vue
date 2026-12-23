<template>
  <section class="education-page">
    <article class="panel-card education-panel">
      <article v-if="sectionError" class="education-empty">
        {{ sectionError }}
      </article>
      <template v-else>
        <div class="table-toolbar">
          <el-button @click="guideVisible = true">帮助</el-button>
          <el-button :icon="Refresh" circle :loading="loading" @click="loadRecords" />
        </div>

        <TableFillBox v-slot="{ height }">
          <el-table
            :data="records"
            border
            row-key="resourceKey"
            highlight-current-row
            v-loading="loading"
            :height="height"
          >
            <el-table-column
              prop="resourceKey"
              label="资源键（物理表）"
              min-width="190"
              show-overflow-tooltip
              fixed="left"
              sortable
            >
              <template #default="{ row }">
                <code class="scope-code">{{ row.resourceKey }}</code>
              </template>
            </el-table-column>
            <el-table-column
              prop="label"
              label="名称"
              min-width="150"
              show-overflow-tooltip
              sortable
            />
            <el-table-column label="来源" width="130">
              <template #default="{ row }">
                <div class="scope-tag-group">
                  <el-tag v-if="row.codeDeclared" size="small">代码声明</el-tag>
                  <el-tag v-if="row.dynamicTable" size="small" type="info">动态表</el-tag>
                </div>
              </template>
            </el-table-column>
            <el-table-column label="配置状态" width="110">
              <template #default="{ row }">
                <el-tag v-if="row.codeDeclared && row.configured" type="warning" size="small"
                  >页面覆盖</el-tag
                >
                <el-tag v-else-if="row.codeDeclared" type="success" size="small">代码默认</el-tag>
                <el-tag v-else-if="row.configured" type="success" size="small">已配置</el-tag>
                <el-tag v-else type="info" size="small">未配置</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="生效绑定" min-width="360">
              <template #default="{ row }">
                <div v-if="row.effectiveBindings.length" class="scope-tag-group">
                  <el-tag
                    v-for="binding in row.effectiveBindings"
                    :key="binding.dimensionKey"
                    size="small"
                    type="info"
                    >{{ bindingLabel(binding) }}</el-tag
                  >
                </div>
                <span v-else class="scope-muted">未配置（不做行级过滤）</span>
              </template>
            </el-table-column>
            <el-table-column
              v-if="permissions.canManageDataScopes"
              label="操作"
              width="100"
              fixed="right"
            >
              <template #default="{ row }">
                <el-button text type="primary" @click="openDialog(row)">配置</el-button>
              </template>
            </el-table-column>
          </el-table>
        </TableFillBox>
      </template>
    </article>

    <DataScopeConfigDialog
      v-model="dialogVisible"
      :resource-key="activeKey"
      @saved="loadRecords"
      @cleared="loadRecords"
    />

    <el-dialog v-model="guideVisible" title="数据范围配置说明" width="720px">
      <div class="guide-section">
        <h4 class="guide-title">这是什么?</h4>
        <p class="guide-text">
          这里集中维护所有参与行级数据范围过滤的资源，包括代码声明的业务表和已登记动态表。
          页面配置按资源键整体覆盖代码声明的默认绑定，保存后相关查询接口立即按新绑定过滤。
        </p>
      </div>
      <div class="guide-section">
        <h4 class="guide-title">代码声明和页面配置谁生效?</h4>
        <ul class="guide-list">
          <li>未配置页面覆盖时，以代码声明的绑定为准（状态显示「代码默认」）。</li>
          <li>保存页面配置后覆盖代码默认（状态显示「页面覆盖」），可随时重新编辑。</li>
          <li>
            点击「恢复代码默认」会删除页面配置，代码声明的资源回到代码默认绑定；
            动态表则恢复不做行级过滤。
          </li>
        </ul>
      </div>
      <div class="guide-section">
        <h4 class="guide-title">配置规则</h4>
        <ul class="guide-list">
          <li>
            维度必须已有后端执行器，且收窄方式在维度开放范围内（所属组织维度仅支持「仅本范围」）。
          </li>
          <li>归属列必须是物理表里真实存在的数字列，同一维度只能绑定一条。</li>
          <li>
            「仅本范围」：列必须有归属，受限时只保留白名单内的行；「含空值」：空值视为机构通用；
            「含哨兵值」：等于哨兵值的行对所有受限账号可见。
          </li>
        </ul>
      </div>
      <div class="guide-section">
        <h4 class="guide-title">边界说明</h4>
        <p class="guide-text">
          页面配置只改变「直接归属列」的查询过滤口径；写操作校验、经关联表推导的复杂范围
          仍由各业务服务的显式守卫负责。配置前请确认改写的列与模式符合该业务表的归属语义。
        </p>
      </div>
    </el-dialog>
  </section>
</template>

<script setup lang="ts">
import { Refresh } from '@element-plus/icons-vue'
import { onMounted, ref } from 'vue'
import TableFillBox from '@cornerstone/core/components/TableFillBox.vue'
import { fetchDataScopeResources } from '@cornerstone/core/api/system'
import type {
  DataScopeResourceSummary,
  DynamicDataScopeBinding,
} from '@cornerstone/core/api/system'
import DataScopeConfigDialog from './DataScopeConfigDialog.vue'
import { dataScopeModeLabel, toMessage, useSystemPermissions } from './shared'

const permissions = useSystemPermissions()

const sectionError = ref('')
const loading = ref(false)
const records = ref<DataScopeResourceSummary[]>([])

const dialogVisible = ref(false)
const activeKey = ref('')
const guideVisible = ref(false)

function bindingLabel(binding: DynamicDataScopeBinding) {
  const mode =
    binding.mode === 'WITH_ALL_SENTINEL'
      ? `${dataScopeModeLabel(binding.mode)}=${binding.sentinelValue ?? 0}`
      : dataScopeModeLabel(binding.mode)
  return `${binding.dimensionKey} → ${binding.column}（${mode}）`
}

async function loadRecords() {
  loading.value = true
  sectionError.value = ''
  try {
    records.value = await fetchDataScopeResources()
  } catch (error) {
    records.value = []
    sectionError.value = toMessage(error, '数据范围资源加载失败')
  } finally {
    loading.value = false
  }
}

function openDialog(row: DataScopeResourceSummary) {
  activeKey.value = row.resourceKey
  dialogVisible.value = true
}

onMounted(() => {
  void loadRecords()
})
</script>

<style scoped>
.scope-code {
  font-family: var(--el-font-family-mono, monospace);
  font-size: 12px;
  color: var(--tint-ink);
  background: var(--tint-bg);
  border-radius: 4px;
  padding: 1px 6px;
}

.scope-tag-group {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}

.scope-muted {
  font-size: 12px;
  color: var(--text-secondary, var(--text-primary));
}

.guide-section {
  margin-bottom: 18px;
}

.guide-title {
  margin: 0 0 6px;
  font-size: 14px;
  color: var(--tint-ink);
}

.guide-text {
  margin: 0 0 8px;
  font-size: 13px;
  line-height: 1.7;
  color: var(--text-primary);
}

.guide-list {
  margin: 0;
  padding-left: 20px;
  font-size: 13px;
  line-height: 1.9;
  color: var(--text-primary);
}
</style>
