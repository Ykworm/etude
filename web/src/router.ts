import { createRouter, createWebHistory } from 'vue-router'
import LoginView from './views/LoginView.vue'
import ProjectsView from './views/ProjectsView.vue'
import ProjectDocsView from './views/ProjectDocsView.vue'
import DocView from './views/DocView.vue'
import MembersView from './views/MembersView.vue'
import MemberDetailView from './views/MemberDetailView.vue'
import DepartmentsView from './views/DepartmentsView.vue'
import AdminsView from './views/AdminsView.vue'
import LoginSyncView from './views/LoginSyncView.vue'
import SettingsView from './views/SettingsView.vue'
import ModelsView from './views/ModelsView.vue'
import VirtualKeysView from './views/VirtualKeysView.vue'
import ForbiddenView from './views/ForbiddenView.vue'
import { session } from './api'
import { canUseConsole, homePath } from './access'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/login', name: 'login', component: LoginView },
    { path: '/', redirect: () => homePath() },
    { path: '/forbidden', name: 'forbidden', component: ForbiddenView },
    { path: '/projects', name: 'projects', component: ProjectsView },
    { path: '/projects/:projectId', name: 'project-docs', component: ProjectDocsView },
    { path: '/doc/:documentId', name: 'doc', component: DocView },
    {
      path: '/console',
      redirect: () => '/console/members',
    },
    {
      path: '/console/members',
      name: 'console-members',
      component: MembersView,
      meta: { console: true },
    },
    {
      path: '/console/members/:memberId',
      name: 'console-member-detail',
      component: MemberDetailView,
      meta: { console: true },
    },
    {
      path: '/console/virtual-keys',
      name: 'console-virtual-keys',
      component: VirtualKeysView,
      meta: { console: true },
    },
    {
      path: '/console/departments',
      name: 'console-departments',
      component: DepartmentsView,
      meta: { console: true },
    },
    {
      path: '/console/admins',
      name: 'console-admins',
      component: AdminsView,
      meta: { console: true },
    },
    {
      path: '/console/login-sync',
      name: 'console-login-sync',
      component: LoginSyncView,
      meta: { console: true },
    },
    {
      path: '/console/settings',
      name: 'console-settings',
      component: SettingsView,
      meta: { console: true },
    },
    {
      path: '/console/models',
      name: 'console-models',
      component: ModelsView,
      meta: { console: true },
    },
  ],
})

// DSH 客户端登录会带这些参数打开 /login，已登录时不能直接跳回首页，要留在页面上确认授权
function isClientAuthLogin(query: Record<string, unknown>): boolean {
  return (
    typeof query.deviceId === 'string' &&
    typeof query.redirectUri === 'string' &&
    typeof query.codeChallenge === 'string'
  )
}

router.beforeEach((to) => {
  if (to.path !== '/login' && !session.token) {
    return { path: '/login' }
  }
  if (to.path === '/login' && session.token && !isClientAuthLogin(to.query)) {
    return { path: homePath() }
  }
  if (to.meta.console && !canUseConsole()) {
    return { name: 'forbidden' }
  }
  return true
})

export default router
