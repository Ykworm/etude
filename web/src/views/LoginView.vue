<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { api, ApiError, saveSession, session, type LoginResponse } from '../api'
import { homePath } from '../access'

interface ClientAuthorizeResponse {
  code: string
  redirectUrl: string
  expiresIn: number
}

const route = useRoute()
const router = useRouter()
// 演示环境：默认预填林知远（负责人，可编辑）；点下面其他演示账号可一键切换
const account = ref('lin.zhiyuan')
const password = ref('etude1234')
const error = ref('')
const submitting = ref(false)
const authorizing = ref(false)
const authError = ref('')
const cancelled = ref(false)

// DSH 客户端登录会带这四个参数打开登录页：登录后不跳首页，改为让用户确认授权并跳回回环地址
const clientDeviceId = computed(() => queryString('deviceId'))
const clientRedirectUri = computed(() => queryString('redirectUri'))
const clientCodeChallenge = computed(() => queryString('codeChallenge'))
const clientCodeChallengeMethod = computed(
  () => queryString('codeChallengeMethod') ?? 'S256',
)
const clientState = computed(() => queryString('state'))
const clientAuth = computed(
  () =>
    !!clientDeviceId.value &&
    !!clientRedirectUri.value &&
    !!clientCodeChallenge.value,
)

const demoAccounts = [
  { account: 'lin.zhiyuan', name: '林知远', note: '官网改版 · 负责人（可编辑）' },
  { account: 'su.wanqing', name: '苏婉青', note: '官网改版 · 成员（可编辑）' },
  { account: 'han.sicheng', name: '韩思成', note: '官网改版 · 只读' },
  { account: 'chen.li', name: '陈立', note: '企业主管理员 · 可进企业控制台' },
  { account: 'shen.jing', name: '沈静', note: '企业副管理员 · 可进企业控制台' },
]

function queryString(key: string): string | null {
  const value = route.query[key]
  return typeof value === 'string' && value.trim() ? value.trim() : null
}

function fill(acc: string) {
  account.value = acc
  password.value = 'etude1234'
  error.value = ''
}

async function submit() {
  if (!account.value.trim() || !password.value) {
    error.value = '请输入账号和密码'
    return
  }
  submitting.value = true
  error.value = ''
  try {
    const res = await api<LoginResponse>('/api/auth/login', {
      method: 'POST',
      body: JSON.stringify({ account: account.value.trim(), password: password.value }),
    })
    saveSession(res)
    if (clientAuth.value) {
      // 留在当前页确认是否授权给 DSH 客户端
      return
    }
    // 主管理员 / 副管理员进入企业控制台，普通成员进入我的项目
    router.push(homePath())
  } catch (e) {
    error.value = e instanceof ApiError ? e.message : '登录失败，请稍后重试'
  } finally {
    submitting.value = false
  }
}

async function confirmAuthorize() {
  if (!clientAuth.value) return
  authorizing.value = true
  authError.value = ''
  try {
    const res = await api<ClientAuthorizeResponse>('/api/client/auth/authorize', {
      method: 'POST',
      body: JSON.stringify({
        deviceId: clientDeviceId.value,
        redirectUri: clientRedirectUri.value,
        codeChallenge: clientCodeChallenge.value,
        codeChallengeMethod: clientCodeChallengeMethod.value,
        state: clientState.value,
      }),
    })
    window.location.href = res.redirectUrl
  } catch (e) {
    authError.value = e instanceof ApiError ? e.message : '授权失败，请稍后重试'
  } finally {
    authorizing.value = false
  }
}

function cancelAuthorize() {
  cancelled.value = true
  authError.value = ''
}
</script>

<template>
  <div class="login-wrap">
    <div class="login-card">
      <div class="login-head">
        <div class="brand-mark large">T</div>
        <div>
          <h1>Etude {{ clientAuth ? '客户端登录授权' : '企业控制台' }}</h1>
          <p v-if="clientAuth">DSH 客户端请求登录你的 etude 账号，确认后浏览器会跳回本机客户端</p>
          <p v-else>员工 AI 工作搭子 · 第一版最小竖切（IAM 最小 + 在线文档）</p>
        </div>
      </div>

      <div v-if="clientAuth && session.token" class="client-auth">
        <div class="client-auth-current">
          <span>当前账号</span>
          <b>{{ session.user?.name }}</b>
          <code>{{ session.user?.id }}</code>
        </div>
        <div class="client-auth-row">
          <span>设备 ID</span>
          <code>{{ clientDeviceId }}</code>
        </div>
        <div class="client-auth-row">
          <span>回调地址</span>
          <code>{{ clientRedirectUri }}</code>
        </div>

        <template v-if="!cancelled">
          <p v-if="authError" class="form-error">{{ authError }}</p>
          <div class="client-auth-actions">
            <button
              class="btn btn-primary"
              type="button"
              :disabled="authorizing"
              @click="confirmAuthorize"
            >
              {{ authorizing ? '授权中…' : '确认授权' }}
            </button>
            <button class="btn" type="button" :disabled="authorizing" @click="cancelAuthorize">
              取消
            </button>
          </div>
        </template>
        <p v-else class="client-auth-cancelled">已取消授权，可以关闭此页面，回到 DSH 重新发起登录。</p>
      </div>

      <template v-else-if="!clientAuth || !session.token">
        <form class="login-form" @submit.prevent="submit">
          <label class="field">
            <span>账号</span>
            <input
              v-model="account"
              class="input"
              type="text"
              placeholder="账号或邮箱，例如 lin.zhiyuan"
              autocomplete="username"
              autofocus
            />
          </label>
          <label class="field">
            <span>密码</span>
            <input
              v-model="password"
              class="input"
              type="password"
              placeholder="演示密码 etude1234"
              autocomplete="current-password"
            />
          </label>
          <p v-if="error" class="form-error">{{ error }}</p>
          <button class="btn btn-primary btn-block" type="submit" :disabled="submitting">
            {{ submitting ? '登录中…' : '登 录' }}
          </button>
        </form>

        <div class="demo-box">
          <div class="demo-title">
            已预填默认账号，直接点「登 录」即可；要换人点下面的演示账号（密码都是 <code>etude1234</code>）
          </div>
          <ul class="demo-list">
            <li v-for="d in demoAccounts" :key="d.account" @click="fill(d.account)">
              <b>{{ d.name }}</b>
              <code>{{ d.account }}</code>
              <span>{{ d.note }}</span>
            </li>
          </ul>
          <p class="demo-tip">
            想同时看两个人编辑：开两个浏览器标签页，各自登录不同账号（会话存在 sessionStorage，按标签页隔离）。
          </p>
        </div>
      </template>
    </div>
  </div>
</template>

<style scoped>
.client-auth {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.client-auth-current,
.client-auth-row {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 14px;
}
.client-auth-current span,
.client-auth-row span {
  color: var(--c-muted, #64748b);
  min-width: 64px;
}
.client-auth-row code {
  word-break: break-all;
}
.client-auth-actions {
  display: flex;
  gap: 12px;
}
.client-auth-cancelled {
  font-size: 14px;
  color: var(--c-muted, #64748b);
}
</style>
