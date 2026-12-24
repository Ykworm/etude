<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import AppHeader from '../components/AppHeader.vue'
import { api, ApiError, type ProjectsResponse } from '../api'

const router = useRouter()
const data = ref<ProjectsResponse | null>(null)
const loading = ref(true)
const error = ref('')

async function load() {
  loading.value = true
  error.value = ''
  try {
    data.value = await api<ProjectsResponse>('/api/me/projects')
  } catch (e) {
    error.value = e instanceof ApiError ? e.message : '加载失败，请稍后重试'
  } finally {
    loading.value = false
  }
}

function openProject(id: string) {
  router.push(`/projects/${id}`)
}

onMounted(load)
</script>

<template>
  <div>
    <AppHeader />
    <main class="container">
      <div class="page-head">
        <div>
          <h1>我的项目</h1>
          <p class="sub">只显示你参加的线上项目（负责人 / 成员 / 只读）</p>
        </div>
      </div>

      <div v-if="loading" class="card pad muted">加载中…</div>
      <div v-else-if="error" class="card pad error-box">
        {{ error }}
        <button class="btn btn-sm" type="button" @click="load">重试</button>
      </div>

      <template v-else-if="data">
        <div class="stats-row">
          <div class="stat-card">
            <span class="stat-num">{{ data.summary.total }}</span>
            <span class="stat-label">参加的项目</span>
          </div>
          <div class="stat-card">
            <span class="stat-num">{{ data.summary.leadCount }}</span>
            <span class="stat-label">我负责的</span>
          </div>
          <div class="stat-card">
            <span class="stat-num">{{ data.summary.memberCount }}</span>
            <span class="stat-label">我参与的</span>
          </div>
          <div class="stat-card">
            <span class="stat-num">{{ data.summary.readonlyCount }}</span>
            <span class="stat-label">只读的</span>
          </div>
        </div>

        <div class="card">
          <div v-if="data.items.length === 0" class="pad muted">还没有参加任何项目</div>
          <table v-else class="table">
            <thead>
              <tr>
                <th>项目名称</th>
                <th style="width: 90px">我的角色</th>
                <th style="width: 110px">负责人</th>
                <th style="width: 80px">文档数</th>
                <th style="width: 90px">状态</th>
                <th style="width: 120px">创建时间</th>
                <th style="width: 80px">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="p in data.items" :key="p.id" class="row-click" @click="openProject(p.id)">
                <td>
                  <div class="cell-main">{{ p.name }}</div>
                  <div class="cell-sub">{{ p.description || '—' }}</div>
                </td>
                <td>
                  <span class="badge" :class="p.myRole === '只读' ? 'badge-muted' : 'badge-info'">
                    {{ p.myRole }}
                  </span>
                </td>
                <td>{{ p.leadName ?? '—' }}</td>
                <td>{{ p.docCount }} 份</td>
                <td><span class="badge badge-ok">{{ p.status }}</span></td>
                <td class="muted">{{ p.createdAt }}</td>
                <td>
                  <button class="btn btn-sm" type="button" @click.stop="openProject(p.id)">进入</button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </template>
    </main>
  </div>
</template>
