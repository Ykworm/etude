<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { api, clearSession, session } from '../api'
import { canUseConsole, homePath } from '../access'

const router = useRouter()
const route = useRoute()

function navActive(prefix: string): boolean {
  return route.path === prefix || route.path.startsWith(`${prefix}/`)
}

const roleLabels: Record<string, string> = {
  owner: '主管理员',
  deputy: '副管理员',
  member: '成员',
  platform: '平台运维',
}

const canConsole = computed(() => canUseConsole())
const brandHome = computed(() => homePath())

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
    <div class="topbar-left">
      <RouterLink :to="brandHome" class="brand">
        <span class="brand-mark">T</span>
        <span class="brand-name">Tako-j</span>
        <span class="brand-sub">企业控制台</span>
      </RouterLink>
      <nav v-if="session.user" class="topnav" aria-label="主导航">
        <template v-if="canConsole">
          <RouterLink
            to="/console/members"
            :class="{ 'router-link-active': navActive('/console/members') }"
          >
            成员
          </RouterLink>
          <RouterLink
            to="/console/departments"
            :class="{ 'router-link-active': navActive('/console/departments') }"
          >
            部门
          </RouterLink>
          <RouterLink
            to="/console/admins"
            :class="{ 'router-link-active': navActive('/console/admins') }"
          >
            管理员
          </RouterLink>
          <RouterLink
            to="/console/login-sync"
            :class="{ 'router-link-active': navActive('/console/login-sync') }"
          >
            登录与同步
          </RouterLink>
          <RouterLink
            to="/console/settings"
            :class="{ 'router-link-active': navActive('/console/settings') }"
          >
            企业设置
          </RouterLink>
        </template>
        <RouterLink
          to="/projects"
          :class="{ 'router-link-active': navActive('/projects') || navActive('/doc') }"
        >
          我的项目
        </RouterLink>
      </nav>
    </div>
    <div v-if="session.user" class="topbar-right">
      <span class="user-chip">{{ session.user.name }}</span>
      <span class="role-chip">{{ roleLabels[session.user.role] ?? session.user.role }}</span>
      <button class="btn btn-ghost btn-sm" type="button" @click="logout">退出</button>
    </div>
  </header>
</template>
