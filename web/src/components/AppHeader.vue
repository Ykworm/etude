<script setup lang="ts">
import { useRouter } from 'vue-router'
import { api, clearSession, session } from '../api'

const router = useRouter()

const roleLabels: Record<string, string> = {
  owner: '主管理员',
  deputy: '副管理员',
  member: '成员',
  platform: '平台运维',
}

async function logout() {
  try {
    await api('/api/auth/logout', { method: 'POST' })
  } catch {
    // 退出失败也清掉本地会话
  }
  clearSession()
  router.push('/login')
}
</script>

<template>
  <header class="topbar">
    <RouterLink to="/projects" class="brand">
      <span class="brand-mark">T</span>
      <span class="brand-name">Tako-j</span>
      <span class="brand-sub">企业控制台</span>
    </RouterLink>
    <div v-if="session.user" class="topbar-right">
      <span class="user-chip">{{ session.user.name }}</span>
      <span class="role-chip">{{ roleLabels[session.user.role] ?? session.user.role }}</span>
      <button class="btn btn-ghost btn-sm" type="button" @click="logout">退出</button>
    </div>
  </header>
</template>
