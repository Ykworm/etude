<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { api, ApiError, saveSession, type LoginResponse } from '../api'
import { homePath } from '../access'

const router = useRouter()
// 演示环境：默认预填林知远（负责人，可编辑）；点下面其他演示账号可一键切换
const account = ref('lin.zhiyuan')
const password = ref('tako1234')
const error = ref('')
const submitting = ref(false)

const demoAccounts = [
  { account: 'lin.zhiyuan', name: '林知远', note: '官网改版 · 负责人（可编辑）' },
  { account: 'su.wanqing', name: '苏婉青', note: '官网改版 · 成员（可编辑）' },
  { account: 'han.sicheng', name: '韩思成', note: '官网改版 · 只读' },
  { account: 'chen.li', name: '陈立', note: '企业主管理员 · 可进企业控制台' },
  { account: 'shen.jing', name: '沈静', note: '企业副管理员 · 可进企业控制台' },
]

function fill(acc: string) {
  account.value = acc
  password.value = 'tako1234'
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
    // 主管理员 / 副管理员进入企业控制台，普通成员进入我的项目
    router.push(homePath())
  } catch (e) {
    error.value = e instanceof ApiError ? e.message : '登录失败，请稍后重试'
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <div class="login-wrap">
    <div class="login-card">
      <div class="login-head">
        <div class="brand-mark large">T</div>
        <div>
          <h1>Tako-j 企业控制台</h1>
          <p>员工 AI 工作搭子 · 第一版最小竖切（IAM 最小 + 在线文档）</p>
        </div>
      </div>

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
            placeholder="演示密码 tako1234"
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
          已预填默认账号，直接点「登 录」即可；要换人点下面的演示账号（密码都是 <code>tako1234</code>）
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
    </div>
  </div>
</template>
