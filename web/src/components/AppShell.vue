<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { api, clearSession, session } from '../api'
import { canUseConsole, homePath } from '../access'

const router = useRouter()
const route = useRoute()

interface NavItem {
  to: string
  label: string
  active: boolean
}

interface NavGroup {
  key: string
  label: string
  items: NavItem[]
}

const roleLabels: Record<string, string> = {
  owner: '主管理员',
  deputy: '副管理员',
  member: '成员',
  platform: '平台运维',
}

function pathIs(prefix: string): boolean {
  return route.path === prefix || route.path.startsWith(`${prefix}/`)
}

const navGroups = computed<NavGroup[]>(() => {
  if (!session.user) return []
  const groups: NavGroup[] = []
  if (canUseConsole()) {
    groups.push({
      key: 'org',
      label: '成员与组织',
      items: [
        { to: '/console/members', label: '成员', active: pathIs('/console/members') },
        { to: '/console/virtual-keys', label: '虚拟 Key', active: pathIs('/console/virtual-keys') },
        { to: '/console/departments', label: '部门', active: pathIs('/console/departments') },
        { to: '/console/admins', label: '管理员', active: pathIs('/console/admins') },
        { to: '/console/login-sync', label: '登录与同步', active: pathIs('/console/login-sync') },
      ],
    })
    groups.push({
      key: 'models',
      label: '平台与策略',
      items: [{ to: '/console/models', label: '模型', active: pathIs('/console/models') }],
    })
    groups.push({
      key: 'settings',
      label: '企业设置',
      items: [
        { to: '/console/settings', label: '企业设置', active: pathIs('/console/settings') },
      ],
    })
  }
  groups.push({
    key: 'me',
    label: '我的',
    items: [
      {
        to: '/projects',
        label: '我的项目',
        active: pathIs('/projects') || pathIs('/doc'),
      },
    ],
  })
  return groups
})

const brandHome = computed(() => homePath())
const collapsed = ref<Record<string, boolean>>({})
const navOpen = ref(false)

function toggleGroup(key: string): void {
  collapsed.value = { ...collapsed.value, [key]: !collapsed.value[key] }
}

watch(
  () => route.fullPath,
  () => {
    navOpen.value = false
  },
)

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
  <div class="app-layout">
    <aside class="app-sidebar" :class="{ open: navOpen }">
      <nav class="side-nav" aria-label="主导航">
        <section
          v-for="group in navGroups"
          :key="group.key"
          class="side-nav-group"
          :class="{ collapsed: collapsed[group.key] }"
        >
          <button
            class="side-nav-head"
            type="button"
            :aria-expanded="!collapsed[group.key]"
            @click="toggleGroup(group.key)"
          >
            <span>{{ group.label }}</span>
            <svg
              class="side-nav-chevron"
              width="12"
              height="12"
              viewBox="0 0 16 16"
              fill="none"
              stroke="currentColor"
              stroke-width="1.6"
              stroke-linecap="round"
              stroke-linejoin="round"
            >
              <path d="M4 6l4 4 4-4" />
            </svg>
          </button>
          <div class="side-nav-items">
            <RouterLink
              v-for="item in group.items"
              :key="item.to"
              :to="item.to"
              class="side-nav-item"
              :class="{ active: item.active }"
            >
              {{ item.label }}
            </RouterLink>
          </div>
        </section>
      </nav>
    </aside>
    <div v-if="navOpen" class="nav-scrim" @click="navOpen = false" />

    <div class="main-col">
      <header class="topbar">
        <div class="topbar-left">
          <button class="nav-toggle" type="button" aria-label="菜单" @click="navOpen = !navOpen">
            <svg
              width="16"
              height="16"
              viewBox="0 0 16 16"
              fill="none"
              stroke="currentColor"
              stroke-width="1.6"
              stroke-linecap="round"
            >
              <path d="M2.5 4.5h11M2.5 8h11M2.5 11.5h11" />
            </svg>
          </button>
          <RouterLink :to="brandHome" class="brand">
            <span class="brand-mark">T</span>
            <span class="brand-name">Tako-j</span>
            <span class="brand-sub">企业控制台</span>
          </RouterLink>
        </div>
        <div v-if="session.user" class="topbar-right">
          <span class="user-chip">{{ session.user.name }}</span>
          <span class="role-chip">{{ roleLabels[session.user.role] ?? session.user.role }}</span>
          <button class="btn btn-ghost btn-sm" type="button" @click="logout">退出</button>
        </div>
      </header>
      <slot />
    </div>
  </div>
</template>
