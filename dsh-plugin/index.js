/**
 * tako-j DSH 插件 Host 半：
 * - 跑浏览器回环登录（PKCE + state + 一次性授权码）
 * - 令牌存系统钥匙串（macOS 用 /usr/bin/security，不落明文文件）
 * - 通过 Cordis RPC 给 Client 半面板提供登录状态 / 登录 / 退出，并暴露 takoAuth 共享服务
 */
import { createHash, randomBytes, randomUUID } from 'node:crypto'
import { execFile, spawn } from 'node:child_process'
import http from 'node:http'
import { promisify } from 'node:util'

const execFileAsync = promisify(execFile)

export const name = 'tako-j-plugin'

const RPC_CHANNEL = '/tako-j-auth'
const KEYCHAIN_SERVICE = 'tako-j-login'
const KEYCHAIN_ACCOUNT_DEVICE = 'device'
const KEYCHAIN_ACCOUNT_SESSION = 'session'
const LOGIN_TIMEOUT_MS = 5 * 60 * 1000
const REFRESH_AHEAD_MS = 30 * 1000
const DEFAULT_SERVER_URL = 'http://127.0.0.1:8090'
const DEFAULT_WEB_URL = 'http://127.0.0.1:5174'

function base64Url(buffer) {
  return buffer.toString('base64url')
}

function createPkce() {
  const verifier = base64Url(randomBytes(32))
  const challenge = base64Url(createHash('sha256').update(verifier).digest())
  return { verifier, challenge }
}

function createState() {
  return randomBytes(16).toString('hex')
}

function requireMacKeychain() {
  if (process.platform !== 'darwin') {
    throw new Error('暂只支持 macOS 钥匙串存取令牌（后续再补 Windows / Linux）')
  }
}

async function keychainRead(account) {
  requireMacKeychain()
  try {
    const { stdout } = await execFileAsync('/usr/bin/security', [
      'find-generic-password',
      '-s',
      KEYCHAIN_SERVICE,
      '-a',
      account,
      '-w',
    ])
    return stdout.replace(/\r?\n$/, '')
  } catch (error) {
    if (error && error.code === 44) return null
    if (error && error.code === 25308) {
      throw new Error('登录钥匙串已锁定，请先解锁系统钥匙串再重试')
    }
    throw new Error(`读取钥匙串失败：${error instanceof Error ? error.message : String(error)}`)
  }
}

async function keychainWrite(account, secret) {
  requireMacKeychain()
  try {
    await execFileAsync('/usr/bin/security', [
      'add-generic-password',
      '-U',
      '-a',
      account,
      '-s',
      KEYCHAIN_SERVICE,
      '-w',
      secret,
    ])
  } catch (error) {
    throw new Error(`写入钥匙串失败：${error instanceof Error ? error.message : String(error)}`)
  }
}

async function keychainDelete(account) {
  requireMacKeychain()
  try {
    await execFileAsync('/usr/bin/security', [
      'delete-generic-password',
      '-s',
      KEYCHAIN_SERVICE,
      '-a',
      account,
    ])
  } catch (error) {
    if (error && (error.code === 44 || error.code === 45)) return
    throw new Error(`删除钥匙串条目失败：${error instanceof Error ? error.message : String(error)}`)
  }
}

function openExternal(url) {
  let command
  let args
  if (process.platform === 'darwin') {
    command = 'open'
    args = [url]
  } else if (process.platform === 'win32') {
    command = 'cmd'
    args = ['/c', 'start', '', url]
  } else {
    command = 'xdg-open'
    args = [url]
  }
  const child = spawn(command, args, { detached: true, stdio: 'ignore' })
  child.on('error', () => {})
  child.unref()
}

function callbackHtml(ok, message) {
  const title = ok ? 'tako-j 登录成功' : 'tako-j 登录失败'
  return `<!doctype html>
<html lang="zh-CN">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>${title}</title>
  <style>
    body { font-family: -apple-system, "PingFang SC", "Microsoft YaHei", sans-serif; padding: 48px; color: #1f2937; }
    h1 { font-size: 20px; margin-bottom: 12px; }
    p { font-size: 14px; color: #4b5563; }
  </style>
</head>
<body>
  <h1>${title}</h1>
  <p>${message}</p>
</body>
</html>`
}

/**
 * 起一个只监听 127.0.0.1 随机端口的回调服务，等浏览器把授权码送回来。
 */
async function startCallbackServer(expectedState) {
  let resolveCode
  let rejectCode
  let settled = false
  const codePromise = new Promise((resolve, reject) => {
    resolveCode = resolve
    rejectCode = reject
  })

  const server = http.createServer((req, res) => {
    const url = new URL(req.url || '/', 'http://127.0.0.1')
    if (url.pathname !== '/callback') {
      res.writeHead(404, { 'Content-Type': 'text/plain; charset=utf-8' })
      res.end('Not found')
      return
    }
    const code = url.searchParams.get('code') || ''
    const state = url.searchParams.get('state') || ''
    const error = url.searchParams.get('error') || ''
    res.writeHead(200, { 'Content-Type': 'text/html; charset=utf-8' })
    if (settled) {
      res.end(callbackHtml(true, '登录已完成，可以关闭此页面并回到 DSH。'))
      return
    }
    settled = true
    if (error) {
      res.end(callbackHtml(false, `授权没有完成：${error}`))
      rejectCode(new Error(`授权失败：${error}`))
    } else if (state !== expectedState) {
      res.end(callbackHtml(false, 'state 校验失败，请回到 DSH 重新发起登录。'))
      rejectCode(new Error('state 校验失败'))
    } else {
      res.end(callbackHtml(true, '可以关闭此标签页，回到 DSH 查看登录状态。'))
      resolveCode(code)
    }
  })

  await new Promise((resolve, reject) => {
    server.once('error', reject)
    server.listen(0, '127.0.0.1', () => resolve())
  })
  const port = server.address().port

  let timer = null
  const waitForCode = new Promise((resolve, reject) => {
    timer = setTimeout(() => {
      if (settled) return
      settled = true
      reject(new Error('登录超时（5 分钟），请重新发起登录'))
    }, LOGIN_TIMEOUT_MS)
    codePromise.then(
      (code) => {
        clearTimeout(timer)
        resolve(code)
      },
      (error) => {
        clearTimeout(timer)
        reject(error)
      },
    )
  })
  const close = () =>
    new Promise((resolve) => {
      if (timer) clearTimeout(timer)
      server.closeAllConnections?.()
      server.close(() => resolve())
    })

  return { port, waitForCode, close }
}

function createRuntime(rawConfig) {
  const config = rawConfig && typeof rawConfig === 'object' ? rawConfig : {}
  const serverUrl = String(
    config.serverUrl || process.env.TAKO_SERVER_URL || DEFAULT_SERVER_URL,
  ).replace(/\/+$/, '')
  const webUrl = String(config.webUrl || process.env.TAKO_WEB_URL || DEFAULT_WEB_URL).replace(
    /\/+$/,
    '',
  )
  let loginInFlight = null

  async function postJson(path, body) {
    let res
    try {
      res = await fetch(`${serverUrl}${path}`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(body),
      })
    } catch (error) {
      throw new Error(
        `连接 tako-j 服务失败（${serverUrl}）：${error instanceof Error ? error.message : String(error)}`,
      )
    }
    let payload = null
    try {
      payload = await res.json()
    } catch {
      payload = null
    }
    if (!res.ok || !payload || payload.code !== '0') {
      const message =
        payload && typeof payload.message === 'string'
          ? payload.message
          : `请求失败（HTTP ${res.status}）`
      throw new Error(message)
    }
    return payload.data
  }

  async function getDeviceId() {
    const existing = await keychainRead(KEYCHAIN_ACCOUNT_DEVICE)
    if (existing) return existing
    const deviceId = randomUUID()
    await keychainWrite(KEYCHAIN_ACCOUNT_DEVICE, deviceId)
    return deviceId
  }

  async function readSession() {
    const raw = await keychainRead(KEYCHAIN_ACCOUNT_SESSION)
    if (!raw) return null
    try {
      // security -w 遇到非 ASCII（中文用户名）会输出十六进制，所以存 Base64 纯 ASCII
      const parsed = JSON.parse(Buffer.from(raw.trim(), 'base64').toString('utf8'))
      if (!parsed || typeof parsed !== 'object' || !parsed.accessToken) return null
      return parsed
    } catch {
      return null
    }
  }

  async function writeSession(session) {
    const encoded = Buffer.from(JSON.stringify(session), 'utf8').toString('base64')
    await keychainWrite(KEYCHAIN_ACCOUNT_SESSION, encoded)
  }

  async function status() {
    const session = await readSession()
    const deviceId = await getDeviceId()
    if (!session) {
      return {
        loggedIn: false,
        deviceId,
        serverUrl,
        storage: process.platform === 'darwin' ? 'macos-keychain' : 'unsupported',
      }
    }
    return {
      loggedIn: true,
      deviceId,
      serverUrl,
      user: session.user ?? null,
      expiresAt: session.expiresAt ?? null,
      expired: typeof session.expiresAt === 'number' ? session.expiresAt <= Date.now() : false,
      storage: process.platform === 'darwin' ? 'macos-keychain' : 'unsupported',
    }
  }

  async function login() {
    if (loginInFlight) return loginInFlight
    loginInFlight = (async () => {
      const deviceId = await getDeviceId()
      const { verifier, challenge } = createPkce()
      const state = createState()
      const callback = await startCallbackServer(state)
      const redirectUri = `http://127.0.0.1:${callback.port}/callback`
      const authUrl = new URL(`${webUrl}/login`)
      authUrl.searchParams.set('deviceId', deviceId)
      authUrl.searchParams.set('redirectUri', redirectUri)
      authUrl.searchParams.set('state', state)
      authUrl.searchParams.set('codeChallenge', challenge)
      authUrl.searchParams.set('codeChallengeMethod', 'S256')
      try {
        openExternal(authUrl.toString())
        const code = await callback.waitForCode
        const data = await postJson('/api/client/auth/token', {
          code,
          deviceId,
          codeVerifier: verifier,
        })
        const session = {
          version: 1,
          serverUrl,
          deviceId,
          accessToken: data.accessToken,
          refreshToken: data.refreshToken,
          expiresAt: Date.now() + Number(data.expiresIn || 0) * 1000,
          user: data.user ?? null,
        }
        await writeSession(session)
        return await status()
      } finally {
        await callback.close()
      }
    })()
    try {
      return await loginInFlight
    } finally {
      loginInFlight = null
    }
  }

  async function refresh() {
    const session = await readSession()
    if (!session) throw new Error('尚未登录 tako-j')
    const data = await postJson('/api/client/auth/refresh', {
      refreshToken: session.refreshToken,
      deviceId: session.deviceId,
    })
    const next = {
      ...session,
      accessToken: data.accessToken,
      refreshToken: data.refreshToken,
      expiresAt: Date.now() + Number(data.expiresIn || 0) * 1000,
      user: data.user ?? session.user ?? null,
    }
    await writeSession(next)
    return status()
  }

  async function logout() {
    const session = await readSession()
    if (session) {
      try {
        await postJson('/api/client/auth/logout', {
          refreshToken: session.refreshToken,
          deviceId: session.deviceId,
        })
      } catch {
        // 服务端不可达也删本地会话，避免卡在已登录状态
      }
    }
    await keychainDelete(KEYCHAIN_ACCOUNT_SESSION)
    return status()
  }

  async function getAccessToken() {
    const session = await readSession()
    if (!session) return null
    if (typeof session.expiresAt === 'number' && session.expiresAt <= Date.now() + REFRESH_AHEAD_MS) {
      await refresh()
      const next = await readSession()
      return next ? next.accessToken : null
    }
    return session.accessToken
  }

  const service = { status, login, logout, refresh, getAccessToken }

  async function handleRpc(method, payload) {
    try {
      if (method === 'status') return { ok: true, value: await status() }
      if (method === 'login') return { ok: true, value: await login() }
      if (method === 'logout') return { ok: true, value: await logout() }
      if (method === 'refresh') return { ok: true, value: await refresh() }
      if (method === 'accessToken') return { ok: true, value: await getAccessToken() }
      return {
        ok: false,
        error: { code: 'tako-j/unknown-method', message: `未知方法：${String(method)}`, details: {} },
      }
    } catch (error) {
      return {
        ok: false,
        error: {
          code: 'tako-j/request-failed',
          message: error instanceof Error ? error.message : 'tako-j 登录请求失败',
          details: {},
        },
      }
    }
  }

  return { service, handleRpc }
}

export { createRuntime }

export function apply(ctx, config) {
  const runtime = createRuntime(config)
  if (typeof ctx.provide === 'function') {
    ctx.provide('takoAuth', runtime.service)
  }
  ctx.inject(['connection', 'webServer'], (scope) => {
    scope.connection.rpc.handle(RPC_CHANNEL, (method, payload) => runtime.handleRpc(method, payload))
  })
}
