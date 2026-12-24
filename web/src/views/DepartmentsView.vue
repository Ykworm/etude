<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import AppHeader from '../components/AppHeader.vue'
import Modal from '../components/Modal.vue'
import Pager from '../components/Pager.vue'
import { api, session } from '../api'
import {
  currentPeriod,
  errText,
  fmtNumber,
  newIdempotencyKey,
  roleBadgeClass,
  roleLabel,
  statusBadgeClass,
  type Department,
  type DepartmentList,
  type DepartmentQuota,
  type Member,
  type MemberList,
  type PageInfo,
  type Settings,
} from '../console'
import { confirmDialog, toast } from '../feedback'

const router = useRouter()
const tenantId = computed(() => session.user?.enterpriseId ?? '')

const settings = ref<Settings | null>(null)
const departments = ref<Department[]>([])
const selectedId = ref('')
const detail = ref<Department | null>(null)
const members = ref<Member[]>([])
const membersPage = ref<PageInfo>({ page: 1, pageSize: 10, total: 0 })
const quota = ref<DepartmentQuota | null>(null)

const pageLoading = ref(true)
const pageError = ref('')
const actionError = ref('')
const detailLoading = ref(false)
const detailError = ref('')
const membersLoading = ref(false)
const membersError = ref('')
const quotaLoading = ref(false)
const quotaError = ref('')

const quotaUnset = computed(() => !!quota.value && quota.value.tokenQuota <= 0)
const quotaPercent = computed(() => {
  const q = quota.value
  if (!q || q.tokenQuota <= 0) return 0
  return Math.min(100, Math.max(0, q.usedPercent))
})

async function loadSettings(): Promise<void> {
  if (!tenantId.value) return
  settings.value = await api<Settings>(`/api/tenants/${tenantId.value}/settings`)
}

async function loadDepartments(): Promise<void> {
  if (!tenantId.value) return
  const res = await api<DepartmentList>(`/api/tenants/${tenantId.value}/departments`)
  departments.value = res.items
}

async function loadDetail(id = selectedId.value): Promise<void> {
  if (!id || !tenantId.value) {
    detail.value = null
    members.value = []
    quota.value = null
    return
  }
  detailLoading.value = true
  detailError.value = ''
  try {
    detail.value = await api<Department>(
      `/api/tenants/${tenantId.value}/departments/${id}`,
    )
  } catch (e) {
    detail.value = null
    detailError.value = errText(e)
  } finally {
    detailLoading.value = false
  }
  await Promise.all([loadQuota(id), loadMembers(id, 1)])
}

async function loadQuota(id = selectedId.value): Promise<void> {
  if (!id || !tenantId.value) {
    quota.value = null
    quotaError.value = ''
    return
  }
  quotaLoading.value = true
  quotaError.value = ''
  try {
    quota.value = await api<DepartmentQuota>(
      `/api/tenants/${tenantId.value}/departments/${id}/quota`,
    )
  } catch (e) {
    quota.value = null
    quotaError.value = errText(e)
  } finally {
    quotaLoading.value = false
  }
}

async function loadMembers(id = selectedId.value, page = membersPage.value.page): Promise<void> {
  if (!id || !tenantId.value) {
    members.value = []
    membersPage.value = { page: 1, pageSize: 10, total: 0 }
    return
  }
  membersLoading.value = true
  membersError.value = ''
  try {
    const res = await api<MemberList>(
      `/api/tenants/${tenantId.value}/members?deptId=${encodeURIComponent(id)}&page=${page}&pageSize=${membersPage.value.pageSize}`,
    )
    members.value = res.items
    membersPage.value = res.page
  } catch (e) {
    membersError.value = errText(e)
  } finally {
    membersLoading.value = false
  }
}

function changeMembersPage(page: number): void {
  loadMembers(selectedId.value, page)
}

function selectDepartment(id: string): void {
  if (id === selectedId.value) return
  selectedId.value = id
  actionError.value = ''
  loadDetail(id)
}

async function loadAll(): Promise<void> {
  if (!tenantId.value) {
    pageLoading.value = false
    pageError.value = '当前账号没有所属企业'
    return
  }
  pageLoading.value = true
  pageError.value = ''
  try {
    await Promise.all([loadSettings(), loadDepartments()])
    if (!departments.value.some((d) => d.id === selectedId.value)) {
      selectedId.value = departments.value.length ? departments.value[0].id : ''
    }
    if (selectedId.value) {
      await loadDetail(selectedId.value)
    } else {
      detail.value = null
      members.value = []
      quota.value = null
    }
  } catch (e) {
    pageError.value = errText(e)
  } finally {
    pageLoading.value = false
  }
}

/* ---------- 负责人候选（本企业、未停用成员） ---------- */

const leadOptions = ref<Member[]>([])
const leadLoading = ref(false)
let leadLoaded = false

async function loadLeadOptions(): Promise<void> {
  if (leadLoaded || leadLoading.value || !tenantId.value) return
  leadLoading.value = true
  try {
    const res = await api<MemberList>(
      `/api/tenants/${tenantId.value}/members?page=1&pageSize=100`,
    )
    leadOptions.value = res.items.filter((m) => m.status !== '已停用')
    leadLoaded = true
  } catch {
    // 候选加载失败时只影响下拉选项，弹窗里会有空列表提示
  } finally {
    leadLoading.value = false
  }
}

/* ---------- 新建部门 ---------- */

const createOpen = ref(false)
const createForm = reactive({ name: '', leadMemberId: '' })
const createError = ref('')
const createSaving = ref(false)

function openCreate(): void {
  createForm.name = ''
  createForm.leadMemberId = ''
  createError.value = ''
  createOpen.value = true
  loadLeadOptions()
}

async function submitCreate(): Promise<void> {
  if (!tenantId.value || createSaving.value) return
  createError.value = ''
  if (!createForm.name.trim()) {
    createError.value = '请填写部门名称'
    return
  }
  createSaving.value = true
  try {
    const body: Record<string, unknown> = { name: createForm.name.trim() }
    if (createForm.leadMemberId) body.leadMemberId = createForm.leadMemberId
    const res = await api<Department>(`/api/tenants/${tenantId.value}/departments`, {
      method: 'POST',
      headers: { 'Idempotency-Key': newIdempotencyKey() },
      body: JSON.stringify(body),
    })
    createOpen.value = false
    toast(`已创建部门「${res.name}」`, 'success')
    await Promise.all([loadSettings(), loadDepartments()])
    selectedId.value = res.id
    await loadDetail(res.id)
  } catch (e) {
    createError.value = errText(e)
  } finally {
    createSaving.value = false
  }
}

/* ---------- 编辑部门 ---------- */

const editOpen = ref(false)
const editForm = reactive({ name: '', leadMemberId: '' })
const editError = ref('')
const editSaving = ref(false)
const editVersion = ref<number | undefined>(undefined)

function openEdit(): void {
  const d = detail.value
  if (!d) return
  editForm.name = d.name
  editForm.leadMemberId = d.leadMemberId ?? ''
  editVersion.value = typeof d.version === 'number' ? d.version : undefined
  editError.value = ''
  editOpen.value = true
  loadLeadOptions()
}

async function submitEdit(): Promise<void> {
  const d = detail.value
  if (!tenantId.value || !d || editSaving.value) return
  editError.value = ''
  if (!editForm.name.trim()) {
    editError.value = '请填写部门名称'
    return
  }
  editSaving.value = true
  try {
    const body: Record<string, unknown> = {
      name: editForm.name.trim(),
      leadMemberId: editForm.leadMemberId,
    }
    if (typeof editVersion.value === 'number') body.version = editVersion.value
    const res = await api<Department>(
      `/api/tenants/${tenantId.value}/departments/${d.id}`,
      {
        method: 'PATCH',
        headers: { 'Idempotency-Key': newIdempotencyKey() },
        body: JSON.stringify(body),
      },
    )
    editOpen.value = false
    toast(`已保存部门「${res.name}」`, 'success')
    await loadDepartments()
    await loadDetail(res.id)
  } catch (e) {
    editError.value = errText(e)
  } finally {
    editSaving.value = false
  }
}

/* ---------- 删除部门 ---------- */

async function deleteDepartment(): Promise<void> {
  const d = detail.value
  if (!d || !tenantId.value) return
  actionError.value = ''
  const ok = await confirmDialog({
    title: `删除部门「${d.name}」？`,
    message: '删除后该部门在网关 Team 上的额度配置一并移除，操作不可恢复。',
    sub: '部门下还有成员或挂靠项目时不能删除，需要先把成员调整到其他部门。',
    confirmText: '删除部门',
    danger: true,
  })
  if (!ok) return
  try {
    await api<void>(`/api/tenants/${tenantId.value}/departments/${d.id}`, {
      method: 'DELETE',
    })
    toast(`已删除部门「${d.name}」`, 'success')
    const removedId = d.id
    selectedId.value = ''
    detail.value = null
    members.value = []
    quota.value = null
    await Promise.all([loadSettings(), loadDepartments()])
    const next = departments.value.find((x) => x.id !== removedId)
    if (next) {
      selectedId.value = next.id
      await loadDetail(next.id)
    }
  } catch (e) {
    actionError.value = errText(e)
  }
}

/* ---------- 部门额度 ---------- */

const quotaOpen = ref(false)
const quotaForm = reactive({ tokenQuota: '', period: '' })
const quotaFormError = ref('')
const quotaSaving = ref(false)

function openQuota(): void {
  const d = detail.value
  if (!d) return
  quotaForm.tokenQuota =
    quota.value && quota.value.tokenQuota > 0 ? String(quota.value.tokenQuota) : ''
  quotaForm.period = quota.value?.period || currentPeriod()
  quotaFormError.value = ''
  quotaOpen.value = true
}

async function submitQuota(): Promise<void> {
  const d = detail.value
  if (!tenantId.value || !d || quotaSaving.value) return
  quotaFormError.value = ''
  const raw = quotaForm.tokenQuota.trim()
  const value = Number(raw)
  if (!raw || !Number.isFinite(value) || !Number.isInteger(value) || value < 0) {
    quotaFormError.value = '请输入不小于 0 的整数令牌额度'
    return
  }
  if (quota.value && value < quota.value.usedTokens) {
    quotaFormError.value = `额度不能低于本期已用（${fmtNumber(quota.value.usedTokens)} 令牌）`
    return
  }
  const period = quotaForm.period.trim()
  if (!/^\d{4}-(0[1-9]|1[0-2])$/.test(period)) {
    quotaFormError.value = '额度周期格式应为 YYYY-MM'
    return
  }
  quotaSaving.value = true
  try {
    const quotaId = quota.value?.id || d.id
    const body: Record<string, unknown> = { tokenQuota: value, period }
    if (typeof d.version === 'number') body.version = d.version
    const res = await api<DepartmentQuota>(
      `/api/tenants/${tenantId.value}/department-quotas/${encodeURIComponent(quotaId)}`,
      { method: 'PATCH', body: JSON.stringify(body) },
    )
    quota.value = res
    quotaError.value = ''
    quotaOpen.value = false
    toast('部门额度已保存', 'success')
  } catch (e) {
    quotaFormError.value = errText(e)
  } finally {
    quotaSaving.value = false
  }
}

onMounted(loadAll)
</script>

<template>
  <div>
    <AppHeader />
    <main class="container">
      <div class="page-head">
        <div>
          <h1>部门</h1>
          <p class="sub">管理企业部门与部门月度额度；改名、新建、删除会同步到模型网关的 Team。</p>
        </div>
        <div class="page-actions">
          <button class="btn btn-primary" type="button" @click="openCreate">新建部门</button>
        </div>
      </div>

      <div v-if="pageError" class="banner error">
        {{ pageError }}
        <button class="btn btn-sm" type="button" @click="loadAll">重试</button>
      </div>
      <div v-if="actionError" class="banner error action-banner">
        <span>{{ actionError }}</span>
        <button class="link-btn" type="button" @click="actionError = ''">关闭</button>
      </div>

      <div v-if="pageLoading" class="card pad muted">加载中…</div>
      <div v-else class="dept-layout">
        <aside class="card dept-tree">
          <div class="dept-root">
            <div class="avatar">{{ (settings?.mark || settings?.name || '企').charAt(0) }}</div>
            <div>
              <div class="cell-main">{{ settings?.name || '本企业' }}</div>
              <div class="cell-sub">全部成员 {{ settings?.memberCount ?? 0 }} 人</div>
            </div>
          </div>
          <div v-if="!departments.length" class="pad muted small">还没有部门</div>
          <button
            v-for="d in departments"
            :key="d.id"
            class="dept-node"
            :class="{ active: d.id === selectedId }"
            type="button"
            @click="selectDepartment(d.id)"
          >
            <span class="dept-node-name">{{ d.name }}</span>
            <span class="dept-count">{{ d.memberCount }}</span>
          </button>
        </aside>

        <section class="dept-main">
          <div v-if="!selectedId" class="card pad muted">
            请选择左侧部门，或点「新建部门」创建一个部门。
          </div>
          <template v-else>
            <div v-if="detailLoading" class="card pad muted">加载中…</div>
            <div v-else-if="detailError" class="card pad error-box">
              {{ detailError }}
              <button class="btn btn-sm" type="button" @click="loadDetail(selectedId)">重试</button>
            </div>
            <template v-else-if="detail">
              <div class="card dept-card">
                <div class="card-head">
                  <div>
                    <h2>{{ detail.name }}</h2>
                    <span class="mono faint small">{{ detail.id }}</span>
                  </div>
                  <div class="card-actions">
                    <button class="btn btn-sm" type="button" @click="openEdit">编辑</button>
                    <button class="btn btn-sm btn-danger-plain" type="button" @click="deleteDepartment">
                      删除
                    </button>
                  </div>
                </div>
                <div class="dept-info-grid">
                  <div>
                    <div class="desc-label">部门负责人</div>
                    <div class="desc-value">
                      {{
                        detail.leadName
                          ? `${detail.leadName}（${roleLabel(detail.leadRole)}）`
                          : '未指定'
                      }}
                    </div>
                  </div>
                  <div>
                    <div class="desc-label">成员人数</div>
                    <div class="desc-value">{{ detail.memberCount }} 人</div>
                  </div>
                  <div>
                    <div class="desc-label">建立时间</div>
                    <div class="desc-value">{{ detail.createdAt || '—' }}</div>
                  </div>
                  <div>
                    <div class="desc-label">部门编号</div>
                    <div class="desc-value mono">{{ detail.id }}</div>
                  </div>
                </div>
              </div>

              <div class="card">
                <div class="card-head">
                  <h2>部门成员（{{ membersPage.total }}）</h2>
                </div>
                <div v-if="membersLoading" class="pad muted">加载中…</div>
                <div v-else-if="membersError" class="pad error-box">
                  {{ membersError }}
                  <button class="btn btn-sm" type="button" @click="loadMembers(selectedId, membersPage.page)">
                    重试
                  </button>
                </div>
                <div v-else-if="!members.length" class="pad muted">这个部门还没有成员</div>
                <template v-else>
                  <div class="table-wrap">
                    <table class="table">
                      <thead>
                        <tr>
                          <th>姓名</th>
                          <th>账号</th>
                          <th>角色</th>
                          <th>状态</th>
                          <th>最近登录</th>
                        </tr>
                      </thead>
                      <tbody>
                        <tr
                          v-for="m in members"
                          :key="m.id"
                          class="row-click"
                          @click="router.push(`/console/members/${m.id}`)"
                        >
                          <td>
                            <div class="cell-user">
                              <div class="avatar" :class="{ gray: m.status !== '正常' }">
                                {{ m.name.charAt(0) }}
                              </div>
                              <div>
                                <div class="cell-main">{{ m.name }}</div>
                                <div class="cell-sub">{{ m.email || '—' }}</div>
                              </div>
                            </div>
                          </td>
                          <td><span class="mono">{{ m.account }}</span></td>
                          <td>
                            <span :class="roleBadgeClass(m.role)">{{ roleLabel(m.role) }}</span>
                          </td>
                          <td>
                            <span :class="statusBadgeClass(m.status)">{{ m.status }}</span>
                          </td>
                          <td class="muted small nowrap">{{ m.lastLoginAt || '从未登录' }}</td>
                        </tr>
                      </tbody>
                    </table>
                  </div>
                  <Pager :page="membersPage" @change="changeMembersPage" />
                </template>
              </div>

              <div class="card">
                <div class="card-head">
                  <h2>部门额度</h2>
                  <button
                    v-if="quota && quota.tokenQuota > 0"
                    class="btn btn-sm"
                    type="button"
                    @click="openQuota"
                  >
                    调整额度
                  </button>
                </div>
                <div v-if="quotaLoading" class="pad muted">加载中…</div>
                <div v-else-if="quotaError" class="pad error-box">
                  {{ quotaError }}
                  <button class="btn btn-sm" type="button" @click="loadQuota(selectedId)">重试</button>
                </div>
                <div v-else-if="!quota || quotaUnset" class="pad quota-empty">
                  <div class="cell-main">这个部门还没有设置月度额度</div>
                  <p class="sub">部门额度本体保存在模型网关的 Team 上，按自然月重置。</p>
                  <button class="btn btn-primary btn-sm" type="button" @click="openQuota">
                    设置额度
                  </button>
                </div>
                <div v-else class="pad">
                  <div class="quota-nums">
                    <div>
                      <div class="desc-label">本期已用</div>
                      <div class="quota-num">
                        {{ fmtNumber(quota.usedTokens) }}<span class="unit">令牌</span>
                      </div>
                    </div>
                    <div>
                      <div class="desc-label">月度总额度</div>
                      <div class="quota-num">
                        {{ fmtNumber(quota.tokenQuota) }}<span class="unit">令牌</span>
                      </div>
                    </div>
                    <div>
                      <div class="desc-label">剩余</div>
                      <div class="quota-num">
                        {{ fmtNumber(quota.remainingTokens) }}<span class="unit">令牌</span>
                      </div>
                    </div>
                  </div>
                  <div class="progress">
                    <div
                      class="progress-fill"
                      :class="{ high: quotaPercent >= 85 }"
                      :style="{ width: `${quotaPercent}%` }"
                    ></div>
                  </div>
                  <div class="quota-meta">
                    <span>周期：<b>{{ quota.period }}</b></span>
                    <span>额度编号：<b class="mono">{{ quota.id }}</b></span>
                    <span>已用 {{ quota.usedPercent.toFixed(1) }}%</span>
                  </div>
                </div>
              </div>
            </template>
          </template>
        </section>
      </div>
    </main>

    <!-- 新建部门 -->
    <Modal :open="createOpen" title="新建部门" width="480px" @close="createOpen = false">
      <label class="field">
        <span>部门名称 <b class="req">*</b></span>
        <input
          v-model="createForm.name"
          class="input"
          maxlength="30"
          placeholder="例如 运营部（不超过 30 字符）"
        />
      </label>
      <label class="field">
        <span>部门负责人</span>
        <select v-model="createForm.leadMemberId" class="select" :disabled="leadLoading">
          <option value="">暂不指定</option>
          <option v-for="m in leadOptions" :key="m.id" :value="m.id">
            {{ m.name }}（{{ m.account }}）{{ m.status !== '正常' ? ` · ${m.status}` : '' }}
          </option>
        </select>
      </label>
      <p class="form-hint">负责人只用于展示和提醒，不改变成员在企业里的角色；留空表示暂不指定。</p>
      <p v-if="createError" class="form-error">{{ createError }}</p>
      <template #footer>
        <button class="btn" type="button" @click="createOpen = false">取消</button>
        <button class="btn btn-primary" type="button" :disabled="createSaving" @click="submitCreate">
          {{ createSaving ? '创建中…' : '创建部门' }}
        </button>
      </template>
    </Modal>

    <!-- 编辑部门 -->
    <Modal
      :open="editOpen"
      :title="detail ? `编辑部门「${detail.name}」` : '编辑部门'"
      width="480px"
      @close="editOpen = false"
    >
      <label class="field">
        <span>部门名称 <b class="req">*</b></span>
        <input v-model="editForm.name" class="input" maxlength="30" placeholder="部门名称" />
      </label>
      <label class="field">
        <span>部门负责人</span>
        <select v-model="editForm.leadMemberId" class="select" :disabled="leadLoading">
          <option value="">暂不指定（清空负责人）</option>
          <option v-for="m in leadOptions" :key="m.id" :value="m.id">
            {{ m.name }}（{{ m.account }}）{{ m.status !== '正常' ? ` · ${m.status}` : '' }}
          </option>
        </select>
      </label>
      <p class="form-hint">保存后会把新的部门名称同步到模型网关的 Team。</p>
      <p v-if="editError" class="form-error">{{ editError }}</p>
      <template #footer>
        <button class="btn" type="button" @click="editOpen = false">取消</button>
        <button class="btn btn-primary" type="button" :disabled="editSaving" @click="submitEdit">
          {{ editSaving ? '保存中…' : '保存' }}
        </button>
      </template>
    </Modal>

    <!-- 设置 / 调整部门额度 -->
    <Modal
      :open="quotaOpen"
      :title="quota && quota.tokenQuota > 0 ? '调整部门额度' : '设置部门额度'"
      width="460px"
      @close="quotaOpen = false"
    >
      <label class="field">
        <span>月度令牌额度 <b class="req">*</b></span>
        <input
          v-model="quotaForm.tokenQuota"
          class="input"
          type="number"
          min="0"
          step="1"
          placeholder="例如 60000000"
        />
      </label>
      <label class="field">
        <span>额度周期 <b class="req">*</b></span>
        <input v-model="quotaForm.period" class="input" maxlength="7" placeholder="YYYY-MM" />
      </label>
      <p class="form-hint">
        额度不能低于本期已用{{
          quota ? `（${fmtNumber(quota.usedTokens)} 令牌）` : ''
        }}；只写入模型网关的 Team 额度，不在本地保存副本。
      </p>
      <p v-if="quotaFormError" class="form-error">{{ quotaFormError }}</p>
      <template #footer>
        <button class="btn" type="button" @click="quotaOpen = false">取消</button>
        <button class="btn btn-primary" type="button" :disabled="quotaSaving" @click="submitQuota">
          {{ quotaSaving ? '保存中…' : '保存' }}
        </button>
      </template>
    </Modal>
  </div>
</template>
