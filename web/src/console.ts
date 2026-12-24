import { ApiError, uploadForm } from './api'

/* ---------- 接口类型（与 server VO 对应） ---------- */

export interface VirtualKey {
  name: string
  status: string
  value?: string | null
  createdAt?: string | null
  expiresAt?: string | null
  rotatedAt?: string | null
}

export interface VirtualKeyItem {
  memberId: string
  memberName: string
  account: string
  deptId?: string | null
  deptName?: string | null
  name: string
  status: string
  value?: string | null
  createdAt?: string | null
  expiresAt?: string | null
  rotatedAt?: string | null
}

export interface VirtualKeyList {
  items: VirtualKeyItem[]
  page: PageInfo
}

export interface MemberUsage {
  from: string
  to: string
  calls: number
  tokens: number
  dailyAvgCalls: number
  series: Array<{ date: string; calls: number; tokens: number }>
  byModel: Array<{ modelId: string; modelName: string; calls: number; tokens: number }>
}

export interface Member {
  id: string
  name: string
  account: string
  email?: string | null
  phone?: string | null
  deptId?: string | null
  deptName?: string | null
  role: string
  status: string
  source?: string | null
  virtualKey?: VirtualKey | null
  lastLoginAt?: string | null
  createdAt?: string | null
  version?: number | null
  usage?: MemberUsage | null
}

export interface MemberProject {
  id: string
  name: string
  deptId?: string | null
  deptName?: string | null
  role: string
}

export interface PageInfo {
  page: number
  pageSize: number
  total: number
}

export interface ProviderOption {
  provider: string
  name: string
  baseUrl?: string
  baseUrlLocked?: boolean
  keyHint?: string
}

export interface ProviderKey {
  id: string
  gatewayKeyId: string
  provider: string
  providerName: string
  name: string
  maskedValue: string
  baseUrl: string
  models: string[]
  enabled: boolean
  status: string
  updatedAt?: string | null
  version: number
}

export interface ProviderKeyList {
  items: ProviderKey[]
  availableProviders: ProviderOption[]
  page: PageInfo
}

export interface ProviderModelDiscover {
  models: string[]
}

export interface ModelItem {
  id: string
  name: string
  vendorId: string
  vendorName: string
  contextLen?: number | null
  priceIn?: number | null
  priceOut?: number | null
  enabled: boolean
  visible: { type: string; departments: string[]; members: string[] }
  updatedAt?: string | null
  version: number
}

export interface ModelList {
  items: ModelItem[]
  page: PageInfo
}

export interface MemberList {
  items: Member[]
  page: PageInfo
}

export interface MemberProjectList {
  items: MemberProject[]
  page: PageInfo
}

export interface ImportItem {
  row: number
  id: string
  name: string
  account: string
  deptId?: string | null
  status: string
}

export interface ImportFailedItem {
  row: number
  name?: string | null
  account?: string | null
  code: string
  reason: string
}

export interface ImportResult {
  total: number
  added: number
  updated: number
  failed: number
  items: ImportItem[]
  failedItems: ImportFailedItem[]
}

export interface Department {
  id: string
  name: string
  leadMemberId?: string | null
  leadName?: string | null
  leadRole?: string | null
  memberCount: number
  createdAt?: string | null
  version?: number | null
}

export interface DepartmentList {
  items: Department[]
  page: PageInfo
}

export interface DepartmentQuota {
  id: string
  deptId: string
  period: string
  tokenQuota: number
  usedTokens: number
  remainingTokens: number
  usedPercent: number
}

export interface EnterpriseQuota {
  id: string
  tenantId: string
  period: string
  resetDuration: string
  tokenQuota: number
  usedTokens: number
  departmentQuotaTotal: number
  allocatedTokens: number
  unallocatedTokens: number
  usagePercent: number
  setByPlatform: boolean
}

export interface DepartmentQuotaItem {
  id: string
  deptId: string
  deptName: string
  period: string
  resetDuration: string
  tokenQuota: number
  usedTokens: number
  remainTokens: number
  usagePercent: number
  version: number
}

export interface DepartmentQuotaTotals {
  tokenQuota: number
  usedTokens: number
  deptCount: number
}

export interface DepartmentQuotaList {
  items: DepartmentQuotaItem[]
  totals: DepartmentQuotaTotals
  page: PageInfo
}

export interface AdminOwner {
  id: string
  name: string
  account: string
  email?: string | null
  deptId?: string | null
  deptName?: string | null
  status: string
  lastLoginAt?: string | null
}

export interface Deputy {
  id: string
  name: string
  account: string
  email?: string | null
  deptId?: string | null
  deptName?: string | null
  status: string
  lastLoginAt?: string | null
  appointedAt?: string | null
}

export interface AdminList {
  owner: AdminOwner
  deputies: { items: Deputy[]; page: PageInfo }
  memberCount: number
  appointableCount: number
}

export interface SyncSummary {
  enabled: boolean
  range: string
  cron: string
  lastSyncAt?: string | null
}

export interface LoginMethod {
  id: string
  name: string
  description: string
  enabled: boolean
  sync?: SyncSummary | null
  version: number
}

export interface LoginMethodList {
  items: LoginMethod[]
  page: PageInfo
  enabledCount: number
}

export interface SyncConfig {
  methodId: string
  name: string
  enabled: boolean
  range: string
  cron: string
  lastSyncAt?: string | null
  version: number
}

export interface SyncConfigList {
  items: SyncConfig[]
  page: PageInfo
}

export interface SyncLog {
  id: string
  source: string
  time: string
  result: string
  added: number
  updated: number
  disabled: number
  message?: string | null
}

export interface SyncLogList {
  items: SyncLog[]
  page: PageInfo
}

export interface Settings {
  id: string
  name: string
  mark: string
  status: string
  ownerName?: string | null
  adminAccount?: string | null
  createdAt?: string | null
  memberCount: number
  departmentCount: number
  projectCount: number
  version: number
}

/* ---------- 展示辅助 ---------- */

const roleLabels: Record<string, string> = {
  owner: '主管理员',
  deputy: '副管理员',
  member: '普通成员',
}

export function roleLabel(role?: string | null): string {
  if (!role) return '—'
  return roleLabels[role] ?? role
}

const sourceLabels: Record<string, string> = {
  manual: '手动添加',
  wecom: '企业微信同步',
  feishu: '飞书同步',
  import: '批量导入',
}

export function sourceLabel(source?: string | null): string {
  if (!source) return '—'
  return sourceLabels[source] ?? source
}

const syncSourceLabels: Record<string, string> = {
  wecom: '企业微信',
  feishu: '飞书',
  manual: '手动导入',
}

export function syncSourceLabel(source?: string | null): string {
  if (!source) return '—'
  return syncSourceLabels[source] ?? source
}

export function statusBadgeClass(status?: string | null): string {
  if (status === '正常' || status === '已开通' || status === '成功') return 'badge badge-ok'
  if (status === '停用中' || status === '部分失败') return 'badge badge-warn'
  return 'badge badge-muted'
}

export function resultBadgeClass(result?: string | null): string {
  if (result === '成功') return 'badge badge-ok'
  if (result === '部分失败') return 'badge badge-warn'
  return 'badge badge-muted'
}

export function roleBadgeClass(role?: string | null): string {
  if (role === 'owner') return 'badge badge-primary'
  if (role === 'deputy') return 'badge badge-info'
  return 'badge badge-muted'
}

const numberFmt = new Intl.NumberFormat('zh-CN')

export function fmtNumber(value?: number | null): string {
  return numberFmt.format(value ?? 0)
}

export function fmtTokens(value?: number | null): string {
  const n = value ?? 0
  const abs = Math.abs(n)
  if (abs >= 1e8) return `${trimZero((n / 1e8).toFixed(1))} 亿`
  if (abs >= 1e4) return `${trimZero((n / 1e4).toFixed(1))} 万`
  return numberFmt.format(n)
}

function trimZero(text: string): string {
  return text.endsWith('.0') ? text.slice(0, -2) : text
}

export function currentPeriod(): string {
  const now = new Date()
  const month = String(now.getMonth() + 1).padStart(2, '0')
  return `${now.getFullYear()}-${month}`
}

export function newIdempotencyKey(): string {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID()
  }
  return `k-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`
}

export async function copyText(text: string): Promise<boolean> {
  try {
    if (navigator.clipboard && window.isSecureContext) {
      await navigator.clipboard.writeText(text)
      return true
    }
  } catch {
    // 走下面的兜底
  }
  try {
    const area = document.createElement('textarea')
    area.value = text
    area.style.position = 'fixed'
    area.style.opacity = '0'
    document.body.appendChild(area)
    area.select()
    const ok = document.execCommand('copy')
    area.remove()
    return ok
  } catch {
    return false
  }
}

/** 把后端的 ApiError 转成一句可读的提示：优先把 details 里的原因带上。 */
export function errText(error: unknown): string {
  if (error instanceof ApiError) {
    const details = error.details
    if (details) {
      const reason = details.reason
      if (typeof reason === 'string' && reason) {
        return error.message.includes(reason) ? error.message : `${error.message}：${reason}`
      }
      const memberCount = details.memberCount
      if (typeof memberCount === 'number') {
        return `${error.message}（部门下还有 ${memberCount} 名成员）`
      }
      const projectCount = details.projectCount
      if (typeof projectCount === 'number') {
        return `${error.message}（部门下还挂着 ${projectCount} 个项目）`
      }
      const usedTokens = details.usedTokens
      if (typeof usedTokens === 'number') {
        return `${error.message}（本期已用 ${fmtNumber(usedTokens)} 令牌）`
      }
      const expectedColumns = details.expectedColumns
      if (Array.isArray(expectedColumns)) {
        return `${error.message}（需要的列：${expectedColumns.join('、')}）`
      }
    }
    return error.message
  }
  return '操作失败，请稍后重试'
}

/* ---------- 接口封装（多段使用的地方） ---------- */

export function importMembers(tenantId: string, file: File): Promise<ImportResult> {
  const form = new FormData()
  form.append('file', file)
  return uploadForm<ImportResult>(`/api/tenants/${tenantId}/members/import`, form, {
    'Idempotency-Key': newIdempotencyKey(),
  })
}
