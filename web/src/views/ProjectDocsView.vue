<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import AppHeader from '../components/AppHeader.vue'
import { api, ApiError, type ProjectDetail } from '../api'

const route = useRoute()
const router = useRouter()
const projectId = String(route.params.projectId)

const project = ref<ProjectDetail | null>(null)
const loading = ref(true)
const error = ref('')

async function load() {
  loading.value = true
  error.value = ''
  try {
    project.value = await api<ProjectDetail>(`/api/me/projects/${projectId}`)
  } catch (e) {
    error.value = e instanceof ApiError ? e.message : '加载失败，请稍后重试'
  } finally {
    loading.value = false
  }
}

function openDoc(id: string) {
  router.push(`/doc/${id}`)
}

function lockText(lockedBy: ProjectDetail['documents'][number]['lockedBy']) {
  if (lockedBy === 'agent') return 'Agent 写入中'
  if (lockedBy === 'member') return '成员编辑中'
  return '未锁定'
}

function lockClass(lockedBy: ProjectDetail['documents'][number]['lockedBy']) {
  if (lockedBy === 'agent') return 'badge-warn'
  if (lockedBy === 'member') return 'badge-info'
  return 'badge-muted'
}

onMounted(load)
</script>

<template>
  <div>
    <AppHeader />
    <main class="container">
      <div class="crumbs">
        <RouterLink to="/projects">我的项目</RouterLink>
        <span>/</span>
        <span>项目详情</span>
      </div>

      <div v-if="loading" class="card pad muted">加载中…</div>
      <div v-else-if="error" class="card pad error-box">
        {{ error }}
        <button class="btn btn-sm" type="button" @click="load">重试</button>
      </div>

      <template v-else-if="project">
        <div class="page-head">
          <div>
            <h1>{{ project.name }} <span class="badge badge-ok">{{ project.status }}</span></h1>
            <p class="sub">
              编号 {{ project.id }} · 负责人 {{ project.leadName ?? '—' }} · 我的角色 {{ project.myRole }} ·
              创建于 {{ project.createdAt }}
            </p>
            <p class="sub">{{ project.description }}</p>
          </div>
        </div>

        <div class="card">
          <div class="card-head">
            <h2>文档（{{ project.documents.length }}）</h2>
            <span class="muted">文档一律在线、可多人协作编辑</span>
          </div>
          <div v-if="project.documents.length === 0" class="pad muted">这个项目里还没有文档</div>
          <table v-else class="table">
            <thead>
              <tr>
                <th>文档标题</th>
                <th style="width: 110px">类型</th>
                <th style="width: 180px">更新时间</th>
                <th style="width: 130px">写锁</th>
                <th style="width: 90px">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="d in project.documents" :key="d.id" class="row-click" @click="openDoc(d.id)">
                <td>
                  <div class="cell-main">{{ d.title }}</div>
                  <div class="cell-sub">{{ d.id }}</div>
                </td>
                <td><span class="badge badge-info">在线文档</span></td>
                <td class="muted">{{ d.updatedAt }}</td>
                <td><span class="badge" :class="lockClass(d.lockedBy)">{{ lockText(d.lockedBy) }}</span></td>
                <td>
                  <button class="btn btn-sm" type="button" @click.stop="openDoc(d.id)">打开</button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </template>
    </main>
  </div>
</template>
