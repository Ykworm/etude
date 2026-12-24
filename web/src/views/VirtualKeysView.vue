<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import AppShell from '../components/AppShell.vue'
import Pager from '../components/Pager.vue'
import { api, session } from '../api'
import {
  copyText,
  errText,
  statusBadgeClass,
  type PageInfo,
  type VirtualKeyItem,
  type VirtualKeyList,
} from '../console'
import { toast } from '../feedback'

const tenantId = computed(() => session.user?.enterpriseId ?? '')
const q = ref('')
const appliedQ = ref('')
const items = ref<VirtualKeyItem[]>([])
const pageInfo = ref<PageInfo>({ page: 1, pageSize: 20, total: 0 })
const loading = ref(true)
const error = ref('')
const copyingId = ref('')

async function load(page = pageInfo.value.page): Promise<void> {
  if (!tenantId.value) {
    loading.value = false
    error.value = '当前账号没有所属企业'
    return
  }
  loading.value = true
  error.value = ''
  try {
    const params = new URLSearchParams({
      page: String(page),
      pageSize: String(pageInfo.value.pageSize),
    })
    if (appliedQ.value) params.set('q', appliedQ.value)
    const res = await api<VirtualKeyList>(
      `/api/tenants/${tenantId.value}/virtual-keys?${params.toString()}`,
    )
    items.value = res.items
    pageInfo.value = res.page
  } catch (e) {
    error.value = errText(e)
  } finally {
    loading.value = false
  }
}

function applySearch(): void {
  appliedQ.value = q.value.trim()
  void load(1)
}

async function copyKey(row: VirtualKeyItem): Promise<void> {
  if (!row.value || copyingId.value) return
  copyingId.value = row.memberId
  try {
    const ok = await copyText(row.value)
    toast(ok ? `已复制「${row.memberName}」的虚拟 Key` : '复制失败，请手动选择后复制', ok ? 'success' : 'warning')
  } finally {
    copyingId.value = ''
  }
}

onMounted(() => {
  void load(1)
})
</script>

<template>
  <AppShell>
    <main class="container">
      <div class="page-head">
        <div>
          <h1>虚拟 Key</h1>
          <p class="sub">查看本企业成员的虚拟 Key，复制后交给对应成员。明文从模型网关现读，网站不保存。</p>
        </div>
      </div>

      <div class="toolbar">
        <div class="toolbar-search">
          <input
            v-model="q"
            class="input input-sm"
            type="text"
            placeholder="搜索姓名 / 账号 / Key 名"
            @keyup.enter="applySearch"
          />
          <button class="btn btn-sm" type="button" @click="applySearch">搜索</button>
        </div>
      </div>

      <div v-if="loading" class="card pad muted">加载中…</div>
      <div v-else-if="error" class="card pad error-box">
        {{ error }}
        <button class="btn btn-sm" type="button" @click="load()">重试</button>
      </div>
      <div v-else class="card">
        <div v-if="!items.length" class="pad muted">没有匹配的虚拟 Key</div>
        <div v-else class="table-wrap">
          <table class="table">
            <thead>
              <tr>
                <th>成员</th>
                <th>账号</th>
                <th>部门</th>
                <th>Key 名</th>
                <th>状态</th>
                <th>虚拟 Key</th>
                <th class="th-right">操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="row in items" :key="row.memberId">
                <td>{{ row.memberName }}</td>
                <td><span class="mono">{{ row.account }}</span></td>
                <td>{{ row.deptName || '未分配部门' }}</td>
                <td><span class="mono">{{ row.name || '—' }}</span></td>
                <td><span :class="statusBadgeClass(row.status)">{{ row.status }}</span></td>
                <td>
                  <code v-if="row.value" class="secret-code vk-value">{{ row.value }}</code>
                  <span v-else class="muted">—</span>
                </td>
                <td class="th-right">
                  <button
                    class="btn btn-sm"
                    type="button"
                    :disabled="!row.value || copyingId === row.memberId"
                    @click="copyKey(row)"
                  >
                    复制
                  </button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <Pager :page="pageInfo" @change="load" />
      </div>
    </main>
  </AppShell>
</template>
