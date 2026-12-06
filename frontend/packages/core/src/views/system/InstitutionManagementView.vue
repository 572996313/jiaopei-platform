<template>
  <section class="education-page">
    <article class="panel-card education-panel">
      <div class="table-toolbar">
        <el-button
          v-if="permissions.canWriteInstitution"
          type="primary"
          :icon="Plus"
          @click="openCreate()"
          >新增顶级组织</el-button
        >
        <el-button @click="helpVisible = true">帮助</el-button>
        <el-button :icon="Refresh" circle :loading="loading" @click="loadTree" />
      </div>

      <el-alert
        v-if="error"
        :title="error"
        type="error"
        show-icon
        :closable="false"
        class="education-alert"
      />

      <TableFillBox v-slot="{ height }">
        <el-table
          :data="tree"
          row-key="id"
          border
          default-expand-all
          :tree-props="{ children: 'children' }"
          v-loading="loading"
          :height="height"
          empty-text="暂无组织"
        >
          <el-table-column
            prop="orgName"
            label="组织名称"
            min-width="220"
            show-overflow-tooltip
            fixed="left"
          />
          <el-table-column prop="orgCode" label="组织编码" width="160" />
          <el-table-column label="类型" width="100">
            <template #default="{ row }">{{ orgTypeLabel(row.orgType) }}</template>
          </el-table-column>
          <el-table-column prop="orgLevel" label="层级" width="80" />
          <el-table-column prop="sortNo" label="排序" width="80" />
          <el-table-column label="状态" width="100">
            <template #default="{ row }">{{ statusLabel(row.status) }}</template>
          </el-table-column>
          <el-table-column prop="remark" label="备注" min-width="180" show-overflow-tooltip />
          <el-table-column
            v-if="permissions.canWriteInstitution"
            label="操作"
            width="220"
            fixed="right"
          >
            <template #default="{ row }">
              <el-button link type="primary" @click="openCreate(row)">新增下级</el-button>
              <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
              <el-button link type="danger" @click="remove(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </TableFillBox>
    </article>

    <el-dialog
      v-model="dialogVisible"
      :title="dialogMode === 'create' ? '新增组织' : '编辑组织'"
      width="720px"
      destroy-on-close
    >
      <el-alert
        v-if="formError"
        :title="formError"
        type="error"
        show-icon
        :closable="false"
        class="education-alert"
      />

      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        label-position="top"
        class="education-form"
        scroll-to-error
        @submit.prevent
      >
        <div class="system-form-grid">
          <el-form-item label="上级组织">
            <el-tree-select
              v-model="form.parentId"
              :data="parentOptions"
              node-key="id"
              check-strictly
              default-expand-all
              :props="{ label: 'orgName', children: 'children' }"
              placeholder="不选则为顶级组织"
              clearable
            />
          </el-form-item>
          <el-form-item label="组织名称" prop="orgName">
            <el-input v-model="form.orgName" maxlength="128" placeholder="请输入组织名称" />
          </el-form-item>
          <el-form-item label="组织编码">
            <el-input
              v-model="form.orgCode"
              :disabled="dialogMode === 'edit'"
              maxlength="64"
              placeholder="留空自动生成"
            />
          </el-form-item>
          <el-form-item label="组织类型">
            <el-select v-model="form.orgType">
              <el-option
                v-for="item in orgTypeOptions"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="排序">
            <el-input-number
              v-model="form.sortNo"
              :min="0"
              :max="99999"
              controls-position="right"
            />
          </el-form-item>
          <el-form-item label="状态">
            <el-select v-model="form.status">
              <el-option
                v-for="item in statusOptions"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="联系人">
            <el-input v-model="form.contactName" maxlength="64" placeholder="请输入联系人" />
          </el-form-item>
          <el-form-item label="联系电话">
            <el-input v-model="form.contactPhone" maxlength="32" placeholder="请输入联系电话" />
          </el-form-item>
          <el-form-item label="地址" class="organization-form-span">
            <el-input v-model="form.address" maxlength="255" placeholder="请输入地址" />
          </el-form-item>
          <el-form-item label="备注" class="organization-form-span">
            <el-input
              v-model="form.remark"
              type="textarea"
              :rows="3"
              maxlength="500"
              placeholder="补充组织说明"
            />
          </el-form-item>
        </div>
      </el-form>

      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">保存</el-button>
      </template>
    </el-dialog>

    <PageHelpDialog v-model="helpVisible" title="组织架构说明" :sections="helpSections" />
  </section>
</template>

<script setup lang="ts">
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { computed, onMounted, reactive, ref } from 'vue'
import { Plus, Refresh } from '@element-plus/icons-vue'
import PageHelpDialog from '@cornerstone/core/components/PageHelpDialog.vue'
import TableFillBox from '@cornerstone/core/components/TableFillBox.vue'
import {
  createInstitution,
  deleteInstitution,
  fetchInstitutionTree,
  updateInstitution,
  type InstitutionTreeNode,
} from '@cornerstone/core/api/tenant'
import { useSystemPermissions } from './shared'
import { useInstitutionStore } from '@cornerstone/core/stores/institution'
import { toMessage } from '@cornerstone/core/utils/error'

const permissions = useSystemPermissions()
const institutionStore = useInstitutionStore()

const tree = ref<InstitutionTreeNode[]>([])
const loading = ref(false)
const error = ref('')

const dialogVisible = ref(false)
const dialogMode = ref<'create' | 'edit'>('create')
const editingId = ref<string | null>(null)
const submitting = ref(false)
const formError = ref('')
const formRef = ref<FormInstance>()

const form = reactive({
  orgName: '',
  shortName: '',
  orgCode: '',
  parentId: null as string | null,
  orgType: 'COMPANY',
  sortNo: 0,
  status: 'draft',
  contactName: '',
  contactPhone: '',
  address: '',
  remark: '',
})

const rules: FormRules = {
  orgName: [{ required: true, message: '请输入组织名称', trigger: 'blur' }],
}

const orgTypeOptions = [
  { value: 'GROUP', label: '集团' },
  { value: 'COMPANY', label: '企业' },
  { value: 'BRANCH', label: '分支机构' },
]

const statusOptions = [
  { value: 'draft', label: '草稿' },
  { value: 'active', label: '启用' },
  { value: 'disabled', label: '停用' },
]

const helpVisible = ref(false)
const helpSections = [
  {
    title: '树怎么用',
    text: '组织即企业层级：顶级组织是集团或独立企业，下级可以是子公司、分公司。一个组织可以没有校区，也可以有多个校区，校区通过 institution_id 挂在组织节点上。',
  },
  {
    title: '改上级的影响',
    text: '把节点拖到别的上级下会整棵子树一起移动，层级与路径自动重算。上级不能选自己或自己的下级。组织树只允许平台管理员维护。',
  },
  {
    title: '编码',
    text: '组织编码创建后不可修改；留空时由编号规则自动生成。',
  },
  {
    title: '删除限制',
    text: '只有叶子节点能删：有下级组织、部门、用户账号，或校区等业务数据还挂在上面时会被拒绝，提示里会列出是哪几张表在挡。删除是物理删除，删掉后同编码、同名称可以重新创建；当前登录账号所属的组织不能删。',
  },
]

/** 编辑时不能把节点挂到自己或自己的下级下面，这里把整棵子树从候选里剪掉 */
const parentOptions = computed(() => {
  if (dialogMode.value !== 'edit' || !editingId.value) {
    return tree.value
  }
  return pruneTree(tree.value, editingId.value)
})

function pruneTree(nodes: InstitutionTreeNode[], id: string): InstitutionTreeNode[] {
  return nodes
    .filter((node) => node.id !== id)
    .map((node) => ({
      ...node,
      children: node.children ? pruneTree(node.children, id) : [],
    }))
}

function orgTypeLabel(value?: string | null) {
  return orgTypeOptions.find((item) => item.value === value)?.label || value || '-'
}

function statusLabel(value?: string | null) {
  return statusOptions.find((item) => item.value === value)?.label || value || '-'
}

async function loadTree() {
  loading.value = true
  error.value = ''
  try {
    tree.value = await fetchInstitutionTree()
  } catch (exception) {
    error.value = toMessage(exception, '组织架构加载失败')
  } finally {
    loading.value = false
  }
}

function resetForm() {
  Object.assign(form, {
    orgName: '',
    shortName: '',
    orgCode: '',
    parentId: null,
    orgType: 'COMPANY',
    sortNo: 0,
    status: 'draft',
    contactName: '',
    contactPhone: '',
    address: '',
    remark: '',
  })
  formError.value = ''
}

function openCreate(parent?: InstitutionTreeNode) {
  dialogMode.value = 'create'
  editingId.value = null
  resetForm()
  if (parent) {
    form.parentId = parent.id
    form.orgType = parent.orgType || 'COMPANY'
  }
  dialogVisible.value = true
}

function openEdit(row: InstitutionTreeNode) {
  dialogMode.value = 'edit'
  editingId.value = row.id
  formError.value = ''
  Object.assign(form, {
    orgName: row.orgName || '',
    shortName: row.shortName || '',
    orgCode: row.orgCode || '',
    parentId: row.parentId || null,
    orgType: row.orgType || 'COMPANY',
    sortNo: row.sortNo ?? 0,
    status: row.status || 'draft',
    contactName: row.contactName || '',
    contactPhone: row.contactPhone || '',
    address: row.address || '',
    remark: row.remark || '',
  })
  dialogVisible.value = true
}

async function submit() {
  if (!formRef.value) {
    return
  }
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) {
    return
  }
  submitting.value = true
  formError.value = ''
  try {
    if (dialogMode.value === 'create') {
      await createInstitution({
        orgCode: form.orgCode || undefined,
        orgName: form.orgName,
        shortName: form.shortName || undefined,
        contactName: form.contactName || undefined,
        contactPhone: form.contactPhone || undefined,
        address: form.address || undefined,
        status: form.status,
        remark: form.remark || undefined,
        parentId: form.parentId,
        orgType: form.orgType,
        sortNo: form.sortNo,
      })
      ElMessage.success('组织已创建')
    } else if (editingId.value) {
      await updateInstitution(editingId.value, {
        orgName: form.orgName,
        shortName: form.shortName || undefined,
        parentId: form.parentId,
        orgType: form.orgType,
        sortNo: form.sortNo,
        status: form.status,
        contactName: form.contactName || undefined,
        contactPhone: form.contactPhone || undefined,
        address: form.address || undefined,
        remark: form.remark || undefined,
      })
      ElMessage.success('组织已保存')
    }
    dialogVisible.value = false
    await loadTree()
  } catch (exception) {
    formError.value = toMessage(exception, '保存失败')
  } finally {
    submitting.value = false
  }
}

async function remove(row: InstitutionTreeNode) {
  try {
    await ElMessageBox.confirm(
      `确定删除组织「${row.orgName}」吗？有下级组织、部门、用户或业务数据时会被拒绝。`,
      '删除组织',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  try {
    await deleteInstitution(row.id)
    ElMessage.success('组织已删除')
    if (institutionStore.currentInstitutionId === row.id) {
      // 删的是当前机构：loadInstitutions 在 loaded 为真时直接返回，必须先 reset 才能重新拉取，
      // 否则顶栏机构芯片会指向一个已经删掉的机构
      institutionStore.reset()
      await institutionStore.loadInstitutions()
    }
    await loadTree()
  } catch (exception) {
    ElMessage.error(toMessage(exception, '删除失败'))
  }
}

onMounted(loadTree)
</script>

<style scoped>
.organization-form-span {
  grid-column: 1 / -1;
}
</style>
