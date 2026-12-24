<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import AppHeader from '../components/AppHeader.vue'
import MemberDetailPanel from '../components/MemberDetailPanel.vue'
import MemberActionDialogs from '../components/MemberActionDialogs.vue'
import { api, session } from '../api'
import {
  errText,
  type Member,
  type MemberList,
  type MemberProject,
  type MemberProjectList,
} from '../console'
import { useMemberActions } from '../useMemberActions'

const route = useRoute()
const router = useRouter()
const tenantId = computed(() => session.user?.enterpriseId ?? '')
const memberId = computed(() => String(route.params.memberId ?? ''))

const member = ref<Member | null>(null)
const projects = ref<MemberProject[]>([])
const projectsTotal = ref(0)
const loading = ref(true)
const error = ref('')
const switcher = ref<Member[]>([])

async function loadSwitcher(): Promise<void> {
  if (!tenantId.value) return
  try {
    const res = await api<MemberList>(
      `/api/tenants/${tenantId.value}/members?page=1&pageSize=100`,
    )
    switcher.value = res.items
  } catch {
    // 切换下拉加载失败不影响当前详情
  }
}

async function load(): Promise<void> {
  if (!tenantId.value || !memberId.value) {
    loading.value = false
    error.value = '成员编号缺失'
    return
  }
  loading.value = true
  error.value = ''
  try {
    const [m, p] = await Promise.all([
      api<Member>(`/api/tenants/${tenantId.value}/members/${memberId.value}`),
      api<MemberProjectList>(
        `/api/tenants/${tenantId.value}/members/${memberId.value}/projects`,
      ),
    ])
    member.value = m
    projects.value = p.items
    projectsTotal.value = p.page.total
  } catch (e) {
    member.value = null
    error.value = errText(e)
  } finally {
    loading.value = false
  }
}

async function refreshAfterAction(): Promise<void> {
  await Promise.all([load(), loadSwitcher()])
}

const {
  busyId,
  rotateResult,
  moveState,
  moveDepartments,
  moveLoading,
  deactivate,
  activate,
  rotate,
  openMove,
  closeMove,
  setMoveDept,
  submitMove,
  closeRotateResult,
} = useMemberActions(refreshAfterAction)

function switchMember(event: Event): void {
  const id = (event.target as HTMLSelectElement).value
  if (id && id !== memberId.value) {
    router.push(`/console/members/${id}`)
  }
}

onMounted(() => {
  Promise.all([load(), loadSwitcher()])
})
</script>

<template>
  <div>
    <AppHeader />
    <main class="container">
      <div class="page-head">
        <div>
          <div class="crumbs">
            <RouterLink to="/console/members">成员</RouterLink>
            <span>/</span>
            <span>成员详情</span>
          </div>
          <h1>成员详情</h1>
          <p class="sub">查看成员基本信息、虚拟 Key、近 30 天用量与所属项目</p>
        </div>
        <div class="page-actions">
          <select
            class="select input-sm switch-select"
            :value="memberId"
            aria-label="切换成员"
            @change="switchMember"
          >
            <option value="" disabled>切换成员…</option>
            <option v-for="m in switcher" :key="m.id" :value="m.id">
              {{ m.name }}（{{ m.account }}）
            </option>
          </select>
          <RouterLink class="btn btn-sm" to="/console/members">返回成员列表</RouterLink>
        </div>
      </div>

      <div v-if="loading" class="card pad muted">加载中…</div>
      <div v-else-if="error" class="card pad error-box">
        {{ error }}
        <button class="btn btn-sm" type="button" @click="load">重试</button>
      </div>
      <div v-else-if="member" class="card pad detail-card">
        <MemberDetailPanel
          :member="member"
          :projects="projects"
          :projects-total="projectsTotal"
          :busy="busyId === member.id"
          @deactivate="deactivate(member)"
          @activate="activate(member)"
          @rotate="rotate(member)"
          @move="openMove(member)"
        />
      </div>

      <MemberActionDialogs
        :rotate-result="rotateResult"
        :move-state="moveState"
        :move-departments="moveDepartments"
        :move-loading="moveLoading"
        @close-rotate="closeRotateResult"
        @close-move="closeMove"
        @submit-move="submitMove"
        @update-dept-id="setMoveDept"
      />
    </main>
  </div>
</template>
