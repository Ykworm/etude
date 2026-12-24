<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import AppHeader from '../components/AppHeader.vue'
import Modal from '../components/Modal.vue'
import Pager from '../components/Pager.vue'
import MemberDetailPanel from '../components/MemberDetailPanel.vue'
import MemberActionDialogs from '../components/MemberActionDialogs.vue'
import { api, session } from '../api'
import {
  copyText,
  errText,
  importMembers,
  newIdempotencyKey,
  roleBadgeClass,
  roleLabel,
  statusBadgeClass,
  type Department,
  type DepartmentList,
  type ImportResult,
  type Member,
  type MemberList,
  type MemberProject,
  type MemberProjectList,
  type PageInfo,
} from '../console'
import { toast } from '../feedback'
import { useMemberActions } from '../useMemberActions'

const router = useRouter()
const tenantId = computed(() => session.user?.enterpriseId ?? '')

const items = ref<Member[]>([])
const pageInfo = ref<PageInfo>({ page: 1, pageSize: 10, total: 0 })
const departments = ref<Department[]>([])
const loading = ref(true)
const error = ref('')
const filters = reactive({ q: '', deptId: '', status: '', role: '' })

const hasFilters = computed(
  () => !!(filters.q.trim() || filters.deptId || filters.status || filters.role),
)

let loadSeq = 0

async function loadDepartments(): Promise<void> {
  if (!tenantId.value) return
  try {
    const res = await api<DepartmentList>(`/api/tenants/${tenantId.value}/departments`)
    departments.value = res.items
  } catch {
    // 部门筛选下拉加载失败不阻塞成员列表
  }
}

async function loadMembers(page = pageInfo.value.page): Promise<void> {
  if (!tenantId.value) {
    loading.value = false
    error.value = '当前账号没有所属企业'
    return
  }
  const seq = ++loadSeq
  loading.value = true
  error.value = ''
  try {
    const params = new URLSearchParams()
    params.set('page', String(page))
    params.set('pageSize', String(pageInfo.value.pageSize))
    if (filters.q.trim()) params.set('q', filters.q.trim())
    if (filters.deptId) params.set('deptId', filters.deptId)
    if (filters.status) params.set('status', filters.status)
    if (filters.role) params.set('role', filters.role)
    const res = await api<MemberList>(
      `/api/tenants/${tenantId.value}/members?${params.toString()}`,
    )
    if (seq !== loadSeq) return
    items.value = res.items
    pageInfo.value = res.page
  } catch (e) {
    if (seq !== loadSeq) return
    error.value = errText(e)
  } finally {
    if (seq === loadSeq) loading.value = false
  }
}

function applyFilters(): void {
  loadMembers(1)
}

function resetFilters(): void {
  filters.q = ''
  filters.deptId = ''
  filters.status = ''
  filters.role = ''
  loadMembers(1)
}

/* ---------- 详情抽屉 ---------- */

const drawerOpen = ref(false)
const drawerId = ref('')
const drawerMember = ref<Member | null>(null)
const drawerProjects = ref<MemberProject[]>([])
const drawerProjectsTotal = ref(0)
const drawerLoading = ref(false)
const drawerError = ref('')

async function loadDrawer(memberId: string): Promise<void> {
  if (!tenantId.value) return
  drawerLoading.value = true
  drawerError.value = ''
  try {
    const [m, p] = await Promise.all([
      api<Member>(`/api/tenants/${tenantId.value}/members/${memberId}`),
      api<MemberProjectList>(`/api/tenants/${tenantId.value}/members/${memberId}/projects`),
    ])
    drawerMember.value = m
    drawerProjects.value = p.items
    drawerProjectsTotal.value = p.page.total
  } catch (e) {
    drawerMember.value = null
    drawerError.value = errText(e)
  } finally {
    drawerLoading.value = false
  }
}

function openDrawer(member: Member): void {
  drawerOpen.value = true
  drawerId.value = member.id
  drawerMember.value = null
  drawerProjects.value = []
  drawerProjectsTotal.value = 0
  loadDrawer(member.id)
}

function closeDrawer(): void {
  drawerOpen.value = false
  drawerId.value = ''
  drawerMember.value = null
  drawerError.value = ''
}

function openStandalone(): void {
  const id = drawerMember.value?.id
  if (!id) return
  closeDrawer()
  router.push(`/console/members/${id}`)
}

async function refreshAfterAction(): Promise<void> {
  await loadMembers()
  await loadDepartments()
  if (drawerOpen.value && drawerMember.value) {
    await loadDrawer(drawerMember.value.id)
  }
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

/* ---------- 添加成员（A-03） ---------- */

const addOpen = ref(false)
const addTab = ref<'manual' | 'import'>('manual')
const addForm = reactive({ name: '', account: '', email: '', deptId: '' })
const addError = ref('')
const addSaving = ref(false)
const created = ref<Member | null>(null)

const importFile = ref<File | null>(null)
const importError = ref('')
const importSaving = ref(false)
const importResult = ref<ImportResult | null>(null)
const fileInput = ref<HTMLInputElement | null>(null)

function openAdd(): void {
  addOpen.value = true
  addTab.value = 'manual'
  addForm.name = ''
  addForm.account = ''
  addForm.email = ''
  addForm.deptId = ''
  addError.value = ''
  created.value = null
  importFile.value = null
  importError.value = ''
  importResult.value = null
}

function closeAdd(): void {
  if (addSaving.value || importSaving.value) return
  addOpen.value = false
}

async function submitAdd(): Promise<void> {
  if (!tenantId.value || addSaving.value) return
  addError.value = ''
  if (!addForm.name.trim() || !addForm.account.trim()) {
    addError.value = '请填写姓名和账号'
    return
  }
  addSaving.value = true
  try {
    const body: Record<string, unknown> = {
      name: addForm.name.trim(),
      account: addForm.account.trim(),
    }
    if (addForm.email.trim()) body.email = addForm.email.trim()
    if (addForm.deptId) body.deptId = addForm.deptId
    const res = await api<Member>(`/api/tenants/${tenantId.value}/members`, {
      method: 'POST',
      headers: { 'Idempotency-Key': newIdempotencyKey() },
      body: JSON.stringify(body),
    })
    created.value = res
    toast(`已添加成员「${res.name}」`, 'success')
    await Promise.all([loadMembers(1), loadDepartments()])
  } catch (e) {
    addError.value = errText(e)
  } finally {
    addSaving.value = false
  }
}

async function copyCreatedKey(): Promise<void> {
  const value = created.value?.virtualKey?.value
  if (!value) return
  if (await copyText(value)) {
    toast('虚拟 Key 已复制到剪贴板', 'success')
  } else {
    toast('复制失败，请手动选中复制', 'warning')
  }
}

function downloadTemplate(): void {
  const csv =
    '\uFEFF姓名,账号,部门,邮箱\r\n' +
    '王慕白,wang.mubai,研发部,wang.mubai@xingyun.example\r\n' +
    '李一诺,li.yinuo,市场部,li.yinuo@xingyun.example\r\n'
  const blob = new Blob([csv], { type: 'text/csv;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = '成员导入模板.csv'
  document.body.appendChild(link)
  link.click()
  link.remove()
  URL.revokeObjectURL(url)
}

function chooseFile(): void {
  fileInput.value?.click()
}

function onFileChange(event: Event): void {
  const input = event.target as HTMLInputElement
  importFile.value = input.files && input.files[0] ? input.files[0] : null
  importResult.value = null
  importError.value = ''
  input.value = ''
}

async function submitImport(): Promise<void> {
  if (!tenantId.value || !importFile.value || importSaving.value) return
  importError.value = ''
  importSaving.value = true
  try {
    const res = await importMembers(tenantId.value, importFile.value)
    importResult.value = res
    toast(
      `导入完成：新增 ${res.added}，失败 ${res.failed}`,
      res.failed > 0 ? 'warning' : 'success',
    )
    await Promise.all([loadMembers(1), loadDepartments()])
  } catch (e) {
    importError.value = errText(e)
  } finally {
    importSaving.value = false
  }
}

function deptNameOf(deptId?: string | null): string {
  if (!deptId) return '未分配部门'
  return departments.value.find((d) => d.id === deptId)?.name ?? deptId
}

async function loadInitial(): Promise<void> {
  await Promise.all([loadDepartments(), loadMembers(1)])
}

onMounted(loadInitial)
</script>

<template>
  <div>
    <AppHeader />
    <main class="container">
      <div class="page-head">
        <div>
          <h1>成员</h1>
          <p class="sub">管理企业成员：添加、停用、调整部门、轮换虚拟 Key。</p>
        </div>
        <div class="page-actions">
          <button class="btn btn-primary" type="button" @click="openAdd">添加成员</button>
        </div>
      </div>

      <div class="toolbar">
        <div class="toolbar-search">
          <input
            v-model="filters.q"
            class="input input-sm"
            type="text"
            placeholder="搜索姓名 / 账号"
            @keyup.enter="applyFilters"
          />
          <button class="btn btn-sm" type="button" @click="applyFilters">搜索</button>
        </div>
        <select v-model="filters.deptId" class="select input-sm" @change="applyFilters">
          <option value="">全部部门</option>
          <option v-for="d in departments" :key="d.id" :value="d.id">
            {{ d.name }}（{{ d.memberCount }}）
          </option>
        </select>
        <select v-model="filters.status" class="select input-sm" @change="applyFilters">
          <option value="">全部状态</option>
          <option value="正常">正常</option>
          <option value="停用中">停用中</option>
          <option value="已停用">已停用</option>
        </select>
        <select v-model="filters.role" class="select input-sm" @change="applyFilters">
          <option value="">全部角色</option>
          <option value="owner">主管理员</option>
          <option value="deputy">副管理员</option>
          <option value="member">成员</option>
        </select>
        <button v-if="hasFilters" class="btn btn-sm btn-ghost" type="button" @click="resetFilters">
          重置
        </button>
      </div>

      <div v-if="loading" class="card pad muted">加载中…</div>
      <div v-else-if="error" class="card pad error-box">
        {{ error }}
        <button class="btn btn-sm" type="button" @click="loadMembers(pageInfo.page)">重试</button>
      </div>
      <div v-else class="card">
        <div v-if="!items.length" class="pad muted">没有符合条件的成员</div>
        <template v-else>
          <div class="table-wrap">
            <table class="table">
              <thead>
                <tr>
                  <th>姓名</th>
                  <th>账号</th>
                  <th>部门</th>
                  <th>角色</th>
                  <th>虚拟 Key</th>
                  <th>最近登录</th>
                  <th>状态</th>
                  <th class="th-right">操作</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="m in items" :key="m.id" class="row-click" @click="openDrawer(m)">
                  <td>
                    <div class="cell-user">
                      <div class="avatar" :class="{ gray: m.status !== '正常' }">
                        {{ m.name.charAt(0) }}
                      </div>
                      <div>
                        <div class="cell-main">
                          {{ m.name }}
                          <span v-if="m.role === 'owner'" class="badge badge-primary owner-tag">
                            主管理员
                          </span>
                        </div>
                        <div class="cell-sub">{{ m.email || '—' }}</div>
                      </div>
                    </div>
                  </td>
                  <td><span class="mono nowrap">{{ m.account }}</span></td>
                  <td class="nowrap">{{ m.deptName || '未分配' }}</td>
                  <td>
                    <span :class="roleBadgeClass(m.role)">{{ roleLabel(m.role) }}</span>
                  </td>
                  <td>
                    <span :class="statusBadgeClass(m.virtualKey?.status || '已停用')">
                      {{ m.virtualKey?.status || '已停用' }}
                    </span>
                  </td>
                  <td class="muted small nowrap">{{ m.lastLoginAt || '从未登录' }}</td>
                  <td class="nowrap">
                    <span :class="statusBadgeClass(m.status)">{{ m.status }}</span>
                  </td>
                  <td>
                    <span class="ops-wrap">
                      <button
                        v-if="m.status === '正常' && m.role !== 'owner'"
                        class="link-btn danger"
                        type="button"
                        :disabled="busyId === m.id"
                        @click.stop="deactivate(m)"
                      >
                        停用
                      </button>
                      <button
                        v-else-if="m.status === '停用中'"
                        class="link-btn"
                        type="button"
                        title="停用流程的最后一步：删除虚拟 Key"
                        :disabled="busyId === m.id"
                        @click.stop="deactivate(m)"
                      >
                        完成停用
                      </button>
                      <button
                        v-if="m.status !== '正常'"
                        class="link-btn"
                        type="button"
                        :disabled="busyId === m.id"
                        @click.stop="activate(m)"
                      >
                        启用
                      </button>
                      <button
                        v-if="m.virtualKey && m.virtualKey.status !== '已停用'"
                        class="link-btn"
                        type="button"
                        :disabled="busyId === m.id"
                        @click.stop="rotate(m)"
                      >
                        轮换 Key
                      </button>
                      <button
                        v-if="m.role !== 'owner'"
                        class="link-btn"
                        type="button"
                        :disabled="busyId === m.id"
                        @click.stop="openMove(m)"
                      >
                        调整部门
                      </button>
                      <button class="link-btn" type="button" @click.stop="openDrawer(m)">
                        详情
                      </button>
                    </span>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
          <Pager :page="pageInfo" @change="(p) => loadMembers(p)" />
        </template>
      </div>
    </main>

    <!-- 成员详情抽屉（A-04 同一套内容与操作口径） -->
    <Teleport to="body">
      <div v-if="drawerOpen" class="drawer-overlay" @click.self="closeDrawer">
        <aside class="drawer-panel" role="dialog" aria-modal="true" aria-label="成员详情">
          <div class="drawer-head">
            <h2>成员详情</h2>
            <button class="modal-close" type="button" aria-label="关闭" @click="closeDrawer">×</button>
          </div>
          <div class="drawer-body">
            <div v-if="drawerLoading" class="muted">加载中…</div>
            <div v-else-if="drawerError" class="error-box">
              {{ drawerError }}
              <button class="btn btn-sm" type="button" @click="loadDrawer(drawerId)">重试</button>
            </div>
            <template v-else-if="drawerMember">
              <MemberDetailPanel
                :member="drawerMember"
                :projects="drawerProjects"
                :projects-total="drawerProjectsTotal"
                :busy="busyId === drawerMember.id"
                @deactivate="deactivate(drawerMember)"
                @activate="activate(drawerMember)"
                @rotate="rotate(drawerMember)"
                @move="openMove(drawerMember)"
              >
                <template #extra>
                  <button class="btn btn-sm" type="button" @click="openStandalone">
                    在独立页打开
                  </button>
                </template>
              </MemberDetailPanel>
            </template>
          </div>
        </aside>
      </div>
    </Teleport>

    <!-- 添加成员（A-03） -->
    <Modal :open="addOpen" title="添加成员" width="620px" @close="closeAdd">
      <div v-if="created" class="created-panel">
        <div class="banner info">
          成员「{{ created.name }}」已添加。请把下面的一次性虚拟 Key 明文交给成员。
        </div>
        <div class="field">
          <span>账号</span>
          <div class="static-value mono">{{ created.account }}</div>
        </div>
        <div class="field">
          <span>部门</span>
          <div class="static-value">{{ created.deptName || '未分配部门' }}</div>
        </div>
        <div v-if="created.virtualKey?.value" class="field">
          <span>虚拟 Key 明文（只显示这一次）</span>
          <div class="secret-row">
            <code class="secret-code">{{ created.virtualKey.value }}</code>
            <button class="btn btn-sm" type="button" @click="copyCreatedKey">复制</button>
          </div>
        </div>
        <div class="banner warn">
          关闭后将无法再次查看该明文；如遗失，可在成员列表点「轮换 Key」重新生成。
        </div>
      </div>
      <template v-else>
        <div class="tabs">
          <button
            class="tab"
            :class="{ active: addTab === 'manual' }"
            type="button"
            @click="addTab = 'manual'"
          >
            手动添加
          </button>
          <button
            class="tab"
            :class="{ active: addTab === 'import' }"
            type="button"
            @click="addTab = 'import'"
          >
            批量导入
          </button>
        </div>

        <template v-if="addTab === 'manual'">
          <div class="form-grid">
            <label class="field">
              <span>姓名 <b class="req">*</b></span>
              <input v-model="addForm.name" class="input" maxlength="100" placeholder="例如 王慕白" />
            </label>
            <label class="field">
              <span>账号 <b class="req">*</b></span>
              <input
                v-model="addForm.account"
                class="input"
                maxlength="64"
                placeholder="字母开头，如 wang.mubai"
              />
            </label>
            <label class="field">
              <span>邮箱</span>
              <input
                v-model="addForm.email"
                class="input"
                maxlength="160"
                placeholder="选填，如 wang.mubai@xingyun.example"
              />
            </label>
            <label class="field">
              <span>部门</span>
              <select v-model="addForm.deptId" class="select">
                <option value="">暂不归部门</option>
                <option v-for="d in departments" :key="d.id" :value="d.id">{{ d.name }}</option>
              </select>
            </label>
          </div>
          <p class="form-hint">
            新成员角色固定为「普通成员」，默认登录密码为 <code>tako1234</code>；保存后自动开通虚拟 Key。
          </p>
          <p v-if="addError" class="form-error">{{ addError }}</p>
        </template>

        <template v-else>
          <div class="import-steps">
            <div class="import-row">
              <div>
                <div class="cell-main">1. 下载导入模板</div>
                <div class="cell-sub">
                  表头固定为「姓名、账号、部门、邮箱」四列，支持 .xlsx / .csv，文件不超过 5 MB
                </div>
              </div>
              <button class="btn btn-sm" type="button" @click="downloadTemplate">下载导入模板</button>
            </div>
            <div class="import-row">
              <div>
                <div class="cell-main">2. 上传填好的表格</div>
                <div class="cell-sub">{{ importFile ? importFile.name : '选择文件后点击「开始导入」' }}</div>
              </div>
              <div>
                <input
                  ref="fileInput"
                  class="image-file-input"
                  type="file"
                  accept=".csv,.xlsx"
                  @change="onFileChange"
                />
                <button class="btn btn-sm" type="button" @click="chooseFile">
                  {{ importFile ? '重新选择' : '选择文件' }}
                </button>
              </div>
            </div>
          </div>
          <p class="form-hint">逐行校验并开通虚拟 Key，单行失败不影响其他行；部门按本企业部门名称匹配。</p>
          <p v-if="importError" class="form-error">{{ importError }}</p>

          <div v-if="importResult" class="import-result">
            <div class="banner" :class="importResult.failed > 0 ? 'warn' : 'info'">
              共 {{ importResult.total }} 行：新增 {{ importResult.added }}，更新
              {{ importResult.updated }}，失败 {{ importResult.failed }}
            </div>
            <div v-if="importResult.items.length" class="table-wrap">
              <table class="table">
                <thead>
                  <tr>
                    <th>行</th>
                    <th>姓名</th>
                    <th>账号</th>
                    <th>部门</th>
                    <th>状态</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="it in importResult.items" :key="`ok-${it.row}-${it.account}`">
                    <td>{{ it.row }}</td>
                    <td>{{ it.name }}</td>
                    <td class="mono">{{ it.account }}</td>
                    <td>{{ deptNameOf(it.deptId) }}</td>
                    <td><span class="badge badge-ok">{{ it.status }}</span></td>
                  </tr>
                </tbody>
              </table>
            </div>
            <div v-if="importResult.failedItems.length" class="table-wrap">
              <table class="table">
                <thead>
                  <tr>
                    <th>行</th>
                    <th>姓名</th>
                    <th>账号</th>
                    <th>失败原因</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="it in importResult.failedItems" :key="`fail-${it.row}-${it.account}`">
                    <td>{{ it.row }}</td>
                    <td>{{ it.name || '—' }}</td>
                    <td class="mono">{{ it.account || '—' }}</td>
                    <td class="fail-reason">{{ it.reason }}（{{ it.code }}）</td>
                  </tr>
                </tbody>
              </table>
            </div>
          </div>
        </template>
      </template>

      <template #footer>
        <template v-if="created">
          <button class="btn" type="button" @click="openAdd">继续添加</button>
          <button class="btn btn-primary" type="button" @click="closeAdd">完成</button>
        </template>
        <template v-else-if="addTab === 'manual'">
          <button class="btn" type="button" @click="closeAdd">取消</button>
          <button class="btn btn-primary" type="button" :disabled="addSaving" @click="submitAdd">
            {{ addSaving ? '保存中…' : '保存' }}
          </button>
        </template>
        <template v-else>
          <button class="btn" type="button" @click="closeAdd">取消</button>
          <button
            class="btn btn-primary"
            type="button"
            :disabled="!importFile || importSaving"
            @click="submitImport"
          >
            {{ importSaving ? '导入中…' : '开始导入' }}
          </button>
        </template>
      </template>
    </Modal>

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
  </div>
</template>
