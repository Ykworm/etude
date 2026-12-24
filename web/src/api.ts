import { reactive } from 'vue'

export interface UserInfo {
  id: string
  name: string
  role: string
  enterpriseId: string | null
  deptId: string | null
  source?: string
}

export interface LoginResponse {
  accessToken: string
  refreshToken: string
  tokenType: string
  expiresIn: number
  user: UserInfo
}

export interface ProjectItem {
  id: string
  name: string
  description: string
  myRole: string
  leadId: string | null
  leadName: string | null
  docCount: number
  status: string
  createdAt: string
}

export interface ProjectsResponse {
  items: ProjectItem[]
  page: { page: number; pageSize: number; total: number }
  summary: { total: number; leadCount: number; memberCount: number; readonlyCount: number }
}

export interface ProjectDetail extends Omit<ProjectItem, 'docCount'> {
  documents: Array<{
    id: string
    title: string
    docType: string
    updatedAt: string
    lockedBy: 'member' | 'agent' | null
  }>
}

export interface LockInfo {
  holderType: 'member' | 'agent'
  holderId: string
  holderName: string
  taskId: string | null
  lockedAt: string
}

export interface DocumentDetail {
  id: string
  projectId: string
  projectName: string
  title: string
  docType: string
  updatedBy: string | null
  updatedByName: string | null
  updatedAt: string
  agentBlocks: number
  lock: LockInfo | null
  editableCount: number
  readonlyCount: number
  myRole: string
  canWrite: boolean
}

const TOKEN_KEY = 'tako_token'
const USER_KEY = 'tako_user'

function readUser(): UserInfo | null {
  const raw = sessionStorage.getItem(USER_KEY)
  if (!raw) return null
  try {
    return JSON.parse(raw) as UserInfo
  } catch {
    return null
  }
}

// 用 sessionStorage：同一个浏览器的不同标签页可以登录不同账号，方便演示「两个人同时编辑」
export const session = reactive<{ token: string | null; user: UserInfo | null }>({
  token: sessionStorage.getItem(TOKEN_KEY),
  user: readUser(),
})

export function saveSession(login: LoginResponse): void {
  session.token = login.accessToken
  session.user = login.user
  sessionStorage.setItem(TOKEN_KEY, login.accessToken)
  sessionStorage.setItem(USER_KEY, JSON.stringify(login.user))
}

export function clearSession(): void {
  session.token = null
  session.user = null
  sessionStorage.removeItem(TOKEN_KEY)
  sessionStorage.removeItem(USER_KEY)
}

export class ApiError extends Error {
  code: string
  status: number
  details: Record<string, unknown> | null

  constructor(code: string, status: number, message: string, details: Record<string, unknown> | null = null) {
    super(message)
    this.code = code
    this.status = status
    this.details = details
  }
}

export async function api<T>(path: string, init: RequestInit = {}): Promise<T> {
  const headers = new Headers(init.headers)
  if (init.body && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json')
  }
  if (session.token) {
    headers.set('Authorization', `Bearer ${session.token}`)
  }
  const res = await fetch(path, { ...init, headers })
  if (!res.ok) {
    let code = String(res.status)
    let message = `请求失败（HTTP ${res.status}）`
    let details: Record<string, unknown> | null = null
    try {
      const body = (await res.json()) as {
        error?: { code?: string; message?: string; details?: Record<string, unknown> }
      }
      if (body.error) {
        code = body.error.code ?? code
        message = body.error.message ?? message
        details = body.error.details ?? null
      }
    } catch {
      // 非 JSON 错误体，用默认文案
    }
    if (res.status === 401 && path !== '/api/auth/login') {
      clearSession()
      if (window.location.pathname !== '/login') {
        window.location.href = '/login'
      }
    }
    throw new ApiError(code, res.status, message, details)
  }
  return (await res.json()) as T
}

export interface ImageUploadResult {
  id: string
  url: string
  name: string
  mime: string
  size: number
}

/** 上传文档图片（multipart/form-data）。不走 api()：它会强制 JSON Content-Type，FormData 不能那样发。 */
export async function uploadDocumentImage(
  tenantId: string,
  documentId: string,
  file: File,
): Promise<ImageUploadResult> {
  const headers = new Headers()
  if (session.token) {
    headers.set('Authorization', `Bearer ${session.token}`)
  }
  const form = new FormData()
  form.append('file', file)
  const res = await fetch(`/api/tenants/${tenantId}/documents/${documentId}/images`, {
    method: 'POST',
    headers,
    body: form,
  })
  if (!res.ok) {
    let code = String(res.status)
    let message = `上传失败（HTTP ${res.status}）`
    try {
      const body = (await res.json()) as { error?: { code?: string; message?: string } }
      if (body.error) {
        code = body.error.code ?? code
        message = body.error.message ?? message
      }
    } catch {
      // 非 JSON 错误体，用默认文案
    }
    if (res.status === 401) {
      clearSession()
      if (window.location.pathname !== '/login') {
        window.location.href = '/login'
      }
    }
    throw new ApiError(code, res.status, message)
  }
  return (await res.json()) as ImageUploadResult
}
