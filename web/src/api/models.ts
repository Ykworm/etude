import { api } from '../api'
import {
  newIdempotencyKey,
  type DepartmentQuota,
  type DepartmentQuotaList,
  type EnterpriseQuota,
  type ModelList,
  type ProviderKey,
  type ProviderKeyList,
  type ProviderModelDiscover,
} from '../console'

export interface DiscoverModelsPayload {
  provider: string
  baseUrl: string
  value?: string
  keyId?: string
}

export interface CreateProviderKeyPayload {
  provider: string
  name: string
  value: string
  baseUrl: string
  models: string[]
  enabled: boolean
}

export interface UpdateProviderKeyPayload {
  name: string
  baseUrl: string
  models: string[]
  enabled: boolean
  version: number
  value?: string
}

/** 分页获取本企业供应商密钥列表。 */
export function fetchProviderKeys(tenantId: string, page: number, pageSize: number) {
  return api<ProviderKeyList>(
    `/api/tenants/${tenantId}/provider-keys?page=${page}&pageSize=${pageSize}`,
  )
}

/** 获取企业月度额度。 */
export function fetchEnterpriseQuota(tenantId: string) {
  return api<EnterpriseQuota>(`/api/tenants/${tenantId}/quota`)
}

/** 分页获取部门月度额度列表。 */
export function fetchDepartmentQuotas(tenantId: string, page: number, pageSize: number) {
  return api<DepartmentQuotaList>(
    `/api/tenants/${tenantId}/department-quotas?page=${page}&pageSize=${pageSize}`,
  )
}

/** 分页获取本企业可用模型列表。 */
export function fetchTenantModels(tenantId: string, page: number, pageSize: number, q?: string) {
  const query = new URLSearchParams({
    page: String(page),
    pageSize: String(pageSize),
  })
  if (q) query.set('q', q)
  return api<ModelList>(`/api/tenants/${tenantId}/models?${query.toString()}`)
}

/** 向网关探测该密钥可用的模型列表。 */
export function discoverProviderModels(tenantId: string, payload: DiscoverModelsPayload) {
  return api<ProviderModelDiscover>(
    `/api/tenants/${tenantId}/provider-keys/discover-models`,
    { method: 'POST', body: JSON.stringify(payload) },
  )
}

/** 幂等新增供应商密钥。 */
export function createProviderKey(tenantId: string, payload: CreateProviderKeyPayload) {
  return api<ProviderKey>(`/api/tenants/${tenantId}/provider-keys`, {
    method: 'POST',
    headers: { 'Idempotency-Key': newIdempotencyKey() },
    body: JSON.stringify(payload),
  })
}

/** 更新供应商密钥配置。 */
export function updateProviderKey(
  tenantId: string,
  keyId: string,
  payload: UpdateProviderKeyPayload,
) {
  return api<ProviderKey>(
    `/api/tenants/${tenantId}/provider-keys/${encodeURIComponent(keyId)}`,
    { method: 'PUT', body: JSON.stringify(payload) },
  )
}

/** 启用或停用供应商密钥。 */
export function toggleProviderKeyStatus(
  tenantId: string,
  keyId: string,
  enabled: boolean,
  version: number,
) {
  return api<ProviderKey>(
    `/api/tenants/${tenantId}/provider-keys/${encodeURIComponent(keyId)}/status`,
    { method: 'PATCH', body: JSON.stringify({ enabled, version }) },
  )
}

/** 删除供应商密钥。 */
export function deleteProviderKey(tenantId: string, keyId: string) {
  return api(`/api/tenants/${tenantId}/provider-keys/${encodeURIComponent(keyId)}`, {
    method: 'DELETE',
  })
}

/** 调整部门月度额度。 */
export function patchDepartmentQuota(
  tenantId: string,
  quotaId: string,
  tokenQuota: number,
  period: string,
  version: number,
) {
  return api<DepartmentQuota>(
    `/api/tenants/${tenantId}/department-quotas/${encodeURIComponent(quotaId)}`,
    {
      method: 'PATCH',
      body: JSON.stringify({ tokenQuota, period, version }),
    },
  )
}
