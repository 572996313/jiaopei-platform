<template>
  <section class="education-page">
    <article class="panel-card education-panel">
      <article v-if="sectionError" class="education-empty">
        {{ sectionError }}
      </article>
      <template v-else>
        <div class="table-toolbar">
          <el-button :icon="Refresh" circle :loading="loading" @click="loadAll" />
          <NoteHint label="规则与种子表怎么用" :width="780">
            <p>
              <b>检查规则</b>是迁移档案扫描器的判据：4 条内置规则键与代码里的检查实现一一对应，
              页面只维护<b>启停、名称、说明、严重度、排序与备注</b>，不能新增或修改规则键。
              停用某条规则后，扫描器在<b>下一次启动扫描迁移档案</b>时跳过该检查
              （违规数 / 破坏性标记随之变化）；规则改动不回溯已落库的档案，重启后端即按新规则重扫。
            </p>
            <p>
              <b>种子表清单</b>是种子表纪律的维护对象：清单内的表，产品迁移只许「缺了才插」
              （INSERT IGNORE 或 NOT EXISTS 判重），不许 UPDATE / REPLACE。扫描器运行期优先读这份清单
              （空表才回退代码内置常量）；CI 门禁 <code class="upgrade-code">scripts/migration-lint.sh</code>
              仍读 <code class="upgrade-code">scripts/lib/seed-tables.sh</code>，新增种子表两处要同步。
            </p>
            <p>删除种子表走物理删除（删了可再建同名）；规则页与种子表清单本身也是种子表，迁移只许 INSERT IGNORE。</p>
          </NoteHint>
        </div>

        <el-tabs v-model="activeTab">
          <el-tab-pane :label="`检查规则 (${rules.length})`" name="rules">
            <el-table
              :data="rules"
              border
              row-key="id"
              v-loading="loading"
              max-height="520"
              empty-text="还没有检查规则；请确认 V208 迁移已执行"
            >
              <el-table-column prop="sortNo" label="排序" width="70" align="center" />
              <el-table-column label="规则键" min-width="220" show-overflow-tooltip>
                <template #default="{ row }">
                  <code class="upgrade-code">{{ row.ruleKey }}</code>
                </template>
              </el-table-column>
              <el-table-column prop="ruleName" label="规则名称" min-width="180" show-overflow-tooltip />
              <el-table-column label="严重度" width="110" align="center">
                <template #default="{ row }">
                  <el-tag :type="row.severity === 'BLOCK' ? 'danger' : 'warning'" size="small">
                    {{ row.severity === 'BLOCK' ? '阻断' : '提醒' }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column label="启用" width="90" align="center">
                <template #default="{ row }">
                  <el-switch
                    :model-value="row.enabled"
                    :disabled="!canManage || togglingId === row.id"
                    @change="(value: string | number | boolean) => handleToggle(row, value === true)"
                  />
                </template>
              </el-table-column>
              <el-table-column prop="description" label="规则说明" min-width="320" show-overflow-tooltip />
              <el-table-column prop="remark" label="备注" min-width="180" show-overflow-tooltip />
              <el-table-column label="更新时间" width="170">
                <template #default="{ row }">
                  {{ row.updatedAt ? formatDateTime(row.updatedAt) : '-' }}
                </template>
              </el-table-column>
              <el-table-column v-if="canManage" label="操作" width="90" fixed="right">
                <template #default="{ row }">
                  <el-button text type="primary" @click="openEdit(row)">编辑</el-button>
                </template>
              </el-table-column>
            </el-table>
          </el-tab-pane>

          <el-tab-pane :label="`种子表清单 (${seedTables.length})`" name="seed-tables">
            <div v-if="canManage" class="seed-add">
              <el-input
                v-model="seedForm.tableName"
                placeholder="种子表名：如 sys_menu"
                maxlength="64"
                class="seed-add-name"
              />
              <el-input
                v-model="seedForm.description"
                placeholder="说明：该表上的行承载哪些项目定制"
                maxlength="500"
                class="seed-add-desc"
              />
              <el-button type="primary" :loading="seedSaving" @click="handleAddSeed">
                添加种子表
              </el-button>
            </div>
            <el-table
              :data="seedTables"
              border
              row-key="id"
              v-loading="loading"
              max-height="480"
              empty-text="种子表清单为空（扫描器会回退代码内置常量）"
            >
              <el-table-column label="种子表名" min-width="240" show-overflow-tooltip>
                <template #default="{ row }">
                  <code class="upgrade-code">{{ row.tableName }}</code>
                </template>
              </el-table-column>
              <el-table-column prop="description" label="说明" min-width="360" show-overflow-tooltip />
              <el-table-column label="登记时间" width="170">
                <template #default="{ row }">
                  {{ row.createdAt ? formatDateTime(row.createdAt) : '-' }}
                </template>
              </el-table-column>
              <el-table-column v-if="canManage" label="操作" width="90" fixed="right">
                <template #default="{ row }">
                  <el-button text type="danger" @click="handleDeleteSeed(row)">删除</el-button>
                </template>
              </el-table-column>
            </el-table>
          </el-tab-pane>
        </el-tabs>
      </template>
    </article>

    <!-- 编辑检查规则 -->
    <el-dialog v-model="editorVisible" title="编辑检查规则" width="820px" destroy-on-close>
      <el-alert
        v-if="editorError"
        :title="editorError"
        type="error"
        show-icon
        :closable="false"
        class="education-alert"
      />
      <el-form ref="formRef" :model="form" :rules="formRules" label-position="top">
        <div class="rule-form-grid">
          <el-form-item label="规则键（代码绑定，不可改）">
            <el-input v-model="form.ruleKey" disabled />
          </el-form-item>
          <el-form-item label="规则名称" prop="ruleName">
            <el-input v-model="form.ruleName" maxlength="64" />
          </el-form-item>
          <el-form-item label="严重度">
            <el-select v-model="form.severity" class="rule-form-full">
              <el-option label="阻断（计违规）" value="BLOCK" />
              <el-option label="提醒（不计违规，只标事实）" value="WARN" />
            </el-select>
          </el-form-item>
          <el-form-item label="排序">
            <el-input-number v-model="form.sortNo" :min="0" controls-position="right" />
          </el-form-item>
          <el-form-item label="启用">
            <el-switch v-model="form.enabled" />
            <div class="rule-form-hint">停用后扫描器在下一次启动重扫迁移档案时跳过该规则</div>
          </el-form-item>
        </div>
        <el-form-item label="规则说明">
          <el-input
            v-model="form.description"
            type="textarea"
            :rows="2"
            maxlength="500"
            show-word-limit
          />
        </el-form-item>
        <el-form-item label="备注">
          <el-input
            v-model="form.remark"
            type="textarea"
            :rows="2"
            maxlength="500"
            show-word-limit
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editorVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="handleSave">保存</el-button>
      </template>
    </el-dialog>
  </section>
</template>

<script setup lang="ts">
import { Refresh } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { computed, onMounted, reactive, ref } from 'vue'
import NoteHint from '@cornerstone/core/components/NoteHint.vue'
import { formatDateTime } from '@cornerstone/core/components/ConfigurableList/renderers'
import { useAuthStore } from '@cornerstone/core/stores/auth'
import {
  createUpgradeSeedTable,
  deleteUpgradeSeedTable,
  fetchUpgradeRules,
  fetchUpgradeSeedTables,
  updateUpgradeRule,
} from '@cornerstone/core/api/system'
import type {
  UpgradeRule,
  UpgradeRuleSeverity,
  UpgradeSeedTable,
} from '@cornerstone/core/api/system'
import { toMessage } from './shared'

const auth = useAuthStore()
const canManage = computed(() => auth.hasFeature('upgrade-rule-manage'))

const loading = ref(false)
const sectionError = ref('')
const activeTab = ref('rules')
const rules = ref<UpgradeRule[]>([])
const seedTables = ref<UpgradeSeedTable[]>([])
const togglingId = ref('')

async function loadAll() {
  loading.value = true
  sectionError.value = ''
  try {
    const [ruleRows, seedRows] = await Promise.all([
      fetchUpgradeRules(),
      fetchUpgradeSeedTables(),
    ])
    rules.value = ruleRows
    seedTables.value = seedRows
  } catch (error) {
    rules.value = []
    seedTables.value = []
    sectionError.value = toMessage(error, '规则与种子表清单加载失败')
  } finally {
    loading.value = false
  }
}

// ---------------------------------------------------------------- 检查规则

async function handleToggle(row: UpgradeRule, enabled: boolean) {
  togglingId.value = row.id
  try {
    await updateUpgradeRule(row.id, {
      ruleName: row.ruleName,
      description: row.description ?? '',
      severity: row.severity,
      enabled,
      sortNo: row.sortNo,
      remark: row.remark ?? '',
    })
    ElMessage.success(enabled ? `规则「${row.ruleName}」已启用` : `规则「${row.ruleName}」已停用`)
    await loadAll()
  } catch (error) {
    ElMessage.error(toMessage(error, '切换规则启停失败'))
  } finally {
    togglingId.value = ''
  }
}

const editorVisible = ref(false)
const editorError = ref('')
const editingId = ref('')
const saving = ref(false)
const formRef = ref<FormInstance>()

const form = reactive<{
  ruleKey: string
  ruleName: string
  severity: UpgradeRuleSeverity
  enabled: boolean
  sortNo: number
  description: string
  remark: string
}>({
  ruleKey: '',
  ruleName: '',
  severity: 'BLOCK',
  enabled: true,
  sortNo: 0,
  description: '',
  remark: '',
})

const formRules: FormRules = {
  ruleName: [{ required: true, message: '请填写规则名称', trigger: 'blur' }],
}

function openEdit(row: UpgradeRule) {
  editingId.value = row.id
  editorError.value = ''
  form.ruleKey = row.ruleKey
  form.ruleName = row.ruleName
  form.severity = row.severity === 'WARN' ? 'WARN' : 'BLOCK'
  form.enabled = row.enabled
  form.sortNo = row.sortNo
  form.description = row.description || ''
  form.remark = row.remark || ''
  editorVisible.value = true
}

async function handleSave() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) {
    return
  }
  saving.value = true
  editorError.value = ''
  try {
    await updateUpgradeRule(editingId.value, {
      ruleName: form.ruleName.trim(),
      description: form.description.trim(),
      severity: form.severity,
      enabled: form.enabled,
      sortNo: form.sortNo,
      remark: form.remark.trim(),
    })
    ElMessage.success('检查规则已保存')
    editorVisible.value = false
    await loadAll()
  } catch (error) {
    editorError.value = toMessage(error, '保存检查规则失败')
  } finally {
    saving.value = false
  }
}

// ---------------------------------------------------------------- 种子表清单

const seedSaving = ref(false)
const seedForm = reactive({
  tableName: '',
  description: '',
})

async function handleAddSeed() {
  const tableName = seedForm.tableName.trim()
  if (!tableName) {
    ElMessage.warning('请填写种子表名')
    return
  }
  seedSaving.value = true
  try {
    await createUpgradeSeedTable({
      tableName,
      description: seedForm.description.trim() || undefined,
    })
    ElMessage.success('种子表已新增')
    seedForm.tableName = ''
    seedForm.description = ''
    await loadAll()
  } catch (error) {
    ElMessage.error(toMessage(error, '新增种子表失败'))
  } finally {
    seedSaving.value = false
  }
}

async function handleDeleteSeed(row: UpgradeSeedTable) {
  try {
    await ElMessageBox.confirm(
      `确定从种子表清单移除「${row.tableName}」吗？移除后扫描器不再把它当种子表校验，` +
        'CI 脚本 scripts/lib/seed-tables.sh 需另行同步。',
      '删除种子表',
      { type: 'warning', confirmButtonText: '确认删除', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  try {
    await deleteUpgradeSeedTable(row.id)
    ElMessage.success('种子表已删除')
    await loadAll()
  } catch (error) {
    ElMessage.error(toMessage(error, '删除种子表失败'))
  }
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

.seed-add {
  display: flex;
  gap: 8px;
  margin-bottom: 12px;
}

.seed-add-name {
  width: 260px;
  flex: none;
}

.seed-add-desc {
  flex: 1;
}

.rule-form-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0 16px;
}

.rule-form-full {
  width: 100%;
}

.rule-form-hint {
  margin-top: 2px;
  font-size: 12px;
  line-height: 1.5;
  color: var(--text-secondary, var(--text-primary));
}
</style>
