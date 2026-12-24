import { createRouter, createWebHistory } from 'vue-router'
import LoginView from './views/LoginView.vue'
import ProjectsView from './views/ProjectsView.vue'
import ProjectDocsView from './views/ProjectDocsView.vue'
import DocView from './views/DocView.vue'
import { session } from './api'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/login', name: 'login', component: LoginView },
    { path: '/', redirect: '/projects' },
    { path: '/projects', name: 'projects', component: ProjectsView },
    { path: '/projects/:projectId', name: 'project-docs', component: ProjectDocsView },
    { path: '/doc/:documentId', name: 'doc', component: DocView },
  ],
})

router.beforeEach((to) => {
  if (to.path !== '/login' && !session.token) {
    return { path: '/login' }
  }
  if (to.path === '/login' && session.token) {
    return { path: '/projects' }
  }
  return true
})

export default router
