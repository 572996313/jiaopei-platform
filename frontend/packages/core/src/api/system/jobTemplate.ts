import { requestDelete, requestGet, requestPost, requestPut } from '@cornerstone/core/api/request'
import type { RoleDataScopeLevel, RoleDataScopeLevelCode } from '@cornerstone/core/api/system/roleAuth'

/** 岗位模板里某个维度的数据范围档位（已翻译成中文） */
export interface JobTemplateScope {
  dimensionKey: string
  dimensionLabel: string
  scopeLevel: RoleDataScopeLevelCode
  scopeLabel: string
}

export interface JobTemplate {
  id: string
  templateCode: string
  templateName: string
  description?: string | null
  builtIn?: boolean | null
  sortNo?: number | null
  status?: string | null
  remark?: string | null
  menuIds: string[]
  featureIds: string[]
  scopes: JobTemplateScope[]
}

export interface JobTemplateScopeOption {
  dimensionKey: string
  dimensionLabel: string
  levels: RoleDataScopeLevel[]
}

export interface JobTemplateScopeSavePayload {
  dimensionKey: string
  scopeLevel: RoleDataScopeLevelCode
}

export interface JobTemplateSavePayload {
  templateCode: string
  templateName: string
  description?: string
  sortNo?: number
  status?: string
  remark?: string
  menuIds: string[]
  featureIds: string[]
  scopes: JobTemplateScopeSavePayload[]
}

function normalizeJobTemplate(template: JobTemplate): JobTemplate {
  return {
    ...template,
    id: String(template.id),
    menuIds: (template.menuIds || []).map((item) => String(item)),
    featureIds: (template.featureIds || []).map((item) => String(item)),
    scopes: (template.scopes || []).map((scope) => ({
      ...scope,
      scopeLevel: scope.scopeLevel as RoleDataScopeLevelCode,
    })),
  }
}

export function fetchJobTemplates() {
  return requestGet<JobTemplate[]>('/system/job-templates').then((items) =>
    (items || []).map(normalizeJobTemplate)
  )
}

export function fetchJobTemplate(id: string) {
  return requestGet<JobTemplate>(`/system/job-templates/${id}`).then(normalizeJobTemplate)
}

export function fetchJobTemplateScopeOptions() {
  return requestGet<JobTemplateScopeOption[]>('/system/job-templates/scope-options').then((items) =>
    (items || []).map((option) => ({
      ...option,
      levels: (option.levels || []).map((level) => ({
        ...level,
        requiresValues: level.requiresValues === true,
      })),
    }))
  )
}

export function createJobTemplate(payload: JobTemplateSavePayload) {
  return requestPost<JobTemplate>('/system/job-templates', payload).then(normalizeJobTemplate)
}

export function updateJobTemplate(id: string, payload: JobTemplateSavePayload) {
  return requestPut<JobTemplate>(`/system/job-templates/${id}`, payload).then(normalizeJobTemplate)
}

export function deleteJobTemplate(id: string) {
  return requestDelete<void>(`/system/job-templates/${id}`)
}

/** 按岗位模板整组替换角色的页面、功能与数据范围档位 */
export function applyRoleTemplate(
  roleId: string,
  templateId: string,
  institutionId?: string | null
) {
  return requestPost<void>(
    `/system/roles/${roleId}/apply-template`,
    { templateId },
    institutionId ? { institutionId } : undefined
  )
}
