import { reactive } from 'vue'
import { withTraceparent } from './trace'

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

export interface ImageUploadResult {
  id: string
  url: string
  name: string
  mime: string
  size: number
}

export interface FileContentResult {
  id: string
  name: string
  mime: string
  size: number
  contentBase64: string
}

interface ApiResult<T> {
  code: string
  message: string
  data: T
  details?: Record<string, unknown> | null
}

const TOKEN_KEY = 'etude_token'
const REFRESH_KEY = 'etude_refresh'
const USER_KEY = 'etude_user'
const SUCCESS_CODE = '0'
const LOGIN_PATH = '/api/auth/login'
const REFRESH_PATH = '/api/auth/refresh'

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
export const session = reactive<{
  token: string | null
  refreshToken: string | null
  user: UserInfo | null
}>({
  token: sessionStorage.getItem(TOKEN_KEY),
  refreshToken: sessionStorage.getItem(REFRESH_KEY),
  user: readUser(),
})

export function saveSession(login: LoginResponse): void {
  session.token = login.accessToken
  session.refreshToken = login.refreshToken
  session.user = login.user
  sessionStorage.setItem(TOKEN_KEY, login.accessToken)
  sessionStorage.setItem(REFRESH_KEY, login.refreshToken)
  sessionStorage.setItem(USER_KEY, JSON.stringify(login.user))
}

function saveTokens(accessToken: string, refreshToken: string): void {
  session.token = accessToken
  session.refreshToken = refreshToken
  sessionStorage.setItem(TOKEN_KEY, accessToken)
  sessionStorage.setItem(REFRESH_KEY, refreshToken)
}

export function clearSession(): void {
  session.token = null
  session.refreshToken = null
  session.user = null
  sessionStorage.removeItem(TOKEN_KEY)
  sessionStorage.removeItem(REFRESH_KEY)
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

function redirectIfUnauthorized(path: string, status: number): void {
  if (status === 401 && path !== LOGIN_PATH) {
    clearSession()
    if (window.location.pathname !== '/login') {
      window.location.href = '/login'
    }
  }
}

async function parseResult<T>(path: string, res: Response): Promise<T> {
  // 204 No Content（例如删除部门、撤销管理员）：没有响应体，直接当成功处理
  if (res.status === 204) {
    return undefined as T
  }
  let body: ApiResult<T> | null = null
  try {
    body = (await res.json()) as ApiResult<T>
  } catch {
    body = null
  }
  if (!res.ok || !body || body.code !== SUCCESS_CODE) {
    const code = body?.code ?? String(res.status)
    const message = body?.message ?? `请求失败（HTTP ${res.status}）`
    const details = body?.details ?? null
    throw new ApiError(code, res.status, message, details)
  }
  return body.data
}

interface RefreshResponse {
  accessToken: string
  refreshToken: string
  tokenType: string
  expiresIn: number
}

let refreshInFlight: Promise<boolean> | null = null

async function refreshSession(): Promise<boolean> {
  if (!refreshInFlight) {
    refreshInFlight = doRefresh().finally(() => {
      refreshInFlight = null
    })
  }
  return refreshInFlight
}

async function doRefresh(): Promise<boolean> {
  const refreshToken = session.refreshToken
  if (!refreshToken) {
    return false
  }
  try {
    const refreshHeaders = new Headers({ 'Content-Type': 'application/json' })
    withTraceparent(refreshHeaders)
    const res = await fetch(REFRESH_PATH, {
      method: 'POST',
      headers: refreshHeaders,
      body: JSON.stringify({ refreshToken }),
    })
    const data = await parseResult<RefreshResponse>(REFRESH_PATH, res)
    saveTokens(data.accessToken, data.refreshToken)
    return true
  } catch {
    return false
  }
}

function canRetryAfterRefresh(path: string): boolean {
  return path !== LOGIN_PATH && path !== REFRESH_PATH
}

async function send<T>(path: string, init: RequestInit, retry: boolean): Promise<T> {
  const res = await fetch(path, init)
  try {
    return await parseResult<T>(path, res)
  } catch (error) {
    if (
      retry &&
      error instanceof ApiError &&
      error.status === 401 &&
      canRetryAfterRefresh(path) &&
      (await refreshSession())
    ) {
      const headers = new Headers(init.headers)
      if (session.token) {
        headers.set('Authorization', `Bearer ${session.token}`)
      }
      return send<T>(path, { ...init, headers }, false)
    }
    if (error instanceof ApiError) {
      redirectIfUnauthorized(path, error.status)
    }
    throw error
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
  withTraceparent(headers)
  return send<T>(path, { ...init, headers }, true)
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
  withTraceparent(headers)
  const form = new FormData()
  form.append('file', file)
  const path = `/api/tenants/${tenantId}/documents/${documentId}/images`
  return send<ImageUploadResult>(path, { method: 'POST', headers, body: form }, true)
}

/** 提交 multipart/form-data（例如批量导入成员）。api() 会强制 JSON Content-Type，FormData 不能那样发。 */
export async function uploadForm<T>(
  path: string,
  form: FormData,
  extraHeaders: Record<string, string> = {},
): Promise<T> {
  const headers = new Headers(extraHeaders)
  if (session.token) {
    headers.set('Authorization', `Bearer ${session.token}`)
  }
  withTraceparent(headers)
  return send<T>(path, { method: 'POST', headers, body: form }, true)
}

const fileSrcCache = new Map<string, Promise<string>>()

function isStoredFileUrl(src: string): boolean {
  return src.startsWith('/api/files/')
}

function base64ToBlob(contentBase64: string, mime: string): Blob {
  const binary = window.atob(contentBase64)
  const bytes = new Uint8Array(binary.length)
  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i)
  }
  return new Blob([bytes], { type: mime })
}

/** 把正文里保存的 /api/files/F-… 换成可显示的 blob URL。同一文件只拉一次。 */
export function resolveFileSrc(src: string): Promise<string> {
  if (!isStoredFileUrl(src)) {
    return Promise.resolve(src)
  }
  const cached = fileSrcCache.get(src)
  if (cached) {
    return cached
  }
  const pending = api<FileContentResult>(src).then((file) => {
    const blob = base64ToBlob(file.contentBase64, file.mime)
    return URL.createObjectURL(blob)
  })
  fileSrcCache.set(src, pending)
  return pending
}

/** Markdown 预览等 v-html 区域：把 /api/files 图片节点换成 blob URL。 */
export async function hydrateFileImages(root: ParentNode): Promise<void> {
  const images = root.querySelectorAll('img[src^="/api/files/"]')
  await Promise.all(
    [...images].map(async (node) => {
      const img = node as HTMLImageElement
      const src = img.getAttribute('src')
      if (!src) return
      try {
        img.src = await resolveFileSrc(src)
      } catch {
        // 读图失败时保留原地址，页面表现为裂图
      }
    }),
  )
}
