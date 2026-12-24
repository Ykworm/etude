<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import AppHeader from '../components/AppHeader.vue'
import Modal from '../components/Modal.vue'
import Pager from '../components/Pager.vue'
import { api, session } from '../api'
import {
  errText,
  newIdempotencyKey,
  roleBadgeClass,
  roleLabel,
  statusBadgeClass,
  type AdminList,
  type Deputy,
  type Member,
  type MemberList,
  type PageInfo,
} from '../console'
import { confirmDialog, toast } from '../feedback'

const tenantId = computed(() => session.user?.enterpriseId ?? '')
const isOwner = computed(() => session.user?.role === 'owner')

const data = ref<AdminList | null>(null)
const pageInfo = ref<PageInfo>({ page: 1, pageSize: 10, total: 0 })
const loading = ref(true)
const error = ref('')

async function load(page = pageInfo.value.page): Promise<void> {
  if (!tenantId.value) {
    loading.value = false
    error.value = '当前账号没有所属企业'
    return
  }
  loading.value = true
  error.value = ''
  try {
    const res = await api<AdminList>(
      `/api/tenants/${tenantId.value}/admins?page=${page}&pageSize=10`,
    )
    data.value = res
    pageInfo.value = res.deputies.page
  } catch (e) {
    error.value = errText(e)
  } finally {
    loading.value = false
  }
}

/* ---------- 任命副管理员 ---------- */

const appointOpen = ref(false)
const candidates = ref<Member[]>([])
const candidateLoading = ref(false)
const candidateError = ref('')
const appointMemberId = ref('')
const appointError = ref('')
const appointSaving = ref(false)

async function openAppoint(): Promise<void> {
  if (!tenantId.value || !isOwner.value) return
  appointOpen.value = true
  appointMemberId.value = ''
  appointError.value = ''
  candidates.value = []
  candidateError.value = ''
  candidateLoading.value = true
  try {
    const res = await api<MemberList>(
      `/api/tenants/${tenantId.value}/members?role=member&status=${encodeURIComponent('正常')}&page=1&pageSize=100`,
    )
    candidates.value = res.items
  } catch (e) {
    candidateError.value = errText(e)
  } finally {
    candidateLoading.value = false
  }
}

async function submitAppoint(): Promise<void> {
  if (!tenantId.value || appointSaving.value) return
  appointError.value = ''
  if (!appointMemberId.value) {
    appointError.value = '请选择要任命的成员'
    return
  }
  appointSaving.value = true
  try {
    const res = await api<Member>(`/api/tenants/${tenantId.value}/admins`, {
      method: 'POST',
      headers: { 'Idempotency-Key': newIdempotencyKey() },
      body: JSON.stringify({ memberId: appointMemberId.value }),
    })
    appointOpen.value = false
    toast(`已任命「${res.name}」为副管理员`, 'success')
    await load(1)
  } catch (e) {
    appointError.value = errText(e)
  } finally {
    appointSaving.value = false
  }
}

/* ---------- 撤销副管理员 ---------- */

async function revoke(deputy: Deputy): Promise<void> {
  if (!tenantId.value || !isOwner.value) return
  const ok = await confirmDialog({
    title: `撤销「${deputy.name}」的副管理员？`,
    message: '撤销后该成员变回普通成员，立即无法进入企业控制台；账号和虚拟 Key 不受影响。',
    confirmText: '撤销任命',
    danger: true,
  })
  if (!ok) return
  try {
    await api<void>(`/api/tenants/${tenantId.value}/admins/${deputy.id}`, {
      method: 'DELETE',
    })
    toast(`已撤销「${deputy.name}」的副管理员`, 'success')
    const current = pageInfo.value.page
    await load(current)
    if (data.value && data.value.deputies.items.length === 0 && pageInfo.value.page > 1) {
      await load(pageInfo.value.page - 1)
    }
  } catch (e) {
    toast(errText(e), 'error')
  }
}

function changePage(page: number): void {
  load(page)
}

onMounted(() => load(1))
</script>

<template>
  <div>
    <AppHeader />
    <main class="container">
      <div class="page-head">
        <div>
          <h1>管理员</h1>
          <p class="sub">
            主管理员每企业一名，由平台指定；主管理员可任命或撤销副管理员，副管理员可管理控制台但不能任免管理员。
          </p>
        </div>
      </div>

      <div v-if="loading" class="card pad muted">加载中…</div>
      <div v-else-if="error" class="card pad error-box">
        {{ error }}
        <button class="btn btn-sm" type="button" @click="load(1)">重试</button>
      </div>
      <template v-else-if="data">
        <div class="card admin-owner-card">
          <div class="card-head">
            <h2>主管理员</h2>
            <span class="badge badge-primary">平台指定 · 唯一</span>
          </div>
          <div class="admin-owner-body">
            <div class="avatar avatar-lg">{{ data.owner.name.charAt(0) }}</div>
            <div class="admin-owner-main">
              <div class="detail-name">
                {{ data.owner.name }}
                <span :class="statusBadgeClass(data.owner.status)">{{ data.owner.status }}</span>
              </div>
              <div class="small muted">
                <span class="mono">{{ data.owner.account }}</span>
                · {{ data.owner.email || '—' }}
                · {{ data.owner.deptName || '未分配部门' }}
              </div>
              <div class="small faint">
                最近登录：{{ data.owner.lastLoginAt || '从未登录' }} · 成员编号
                <span class="mono">{{ data.owner.id }}</span>
              </div>
            </div>
          </div>
        </div>

        <div class="card">
          <div class="card-head">
            <div class="card-head-title">
              <h2>副管理员（{{ data.deputies.page.total }} 人）</h2>
              <span class="small faint">
                本企业共 {{ data.memberCount }} 人，其中可任命为副管理员的普通成员
                {{ data.appointableCount }} 人
              </span>
            </div>
            <div class="card-actions">
              <button
                v-if="isOwner"
                class="btn btn-primary btn-sm"
                type="button"
                @click="openAppoint"
              >
                任命副管理员
              </button>
              <span v-else class="small faint">任命与撤销仅主管理员可操作</span>
            </div>
          </div>
          <div v-if="!data.deputies.items.length" class="pad muted">还没有副管理员</div>
          <template v-else>
            <div class="table-wrap">
              <table class="table">
                <thead>
                  <tr>
                    <th>姓名</th>
                    <th>账号</th>
                    <th>部门</th>
                    <th>状态</th>
                    <th>最近登录</th>
                    <th>任命时间</th>
                    <th v-if="isOwner" class="th-right">操作</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="d in data.deputies.items" :key="d.id">
                    <td>
                      <div class="cell-user">
                        <div class="avatar" :class="{ gray: d.status !== '正常' }">
                          {{ d.name.charAt(0) }}
                        </div>
                        <div>
                          <div class="cell-main">{{ d.name }}</div>
                          <div class="cell-sub">{{ d.email || '—' }}</div>
                        </div>
                      </div>
                    </td>
                    <td><span class="mono">{{ d.account }}</span></td>
                    <td class="nowrap">{{ d.deptName || '未分配' }}</td>
                    <td class="nowrap"><span :class="statusBadgeClass(d.status)">{{ d.status }}</span></td>
                    <td class="muted small nowrap">{{ d.lastLoginAt || '从未登录' }}</td>
                    <td class="muted small nowrap">{{ d.appointedAt || '—' }}</td>
                    <td v-if="isOwner" class="td-right">
                      <button class="link-btn danger" type="button" @click="revoke(d)">撤销</button>
                    </td>
                  </tr>
                </tbody>
              </table>
            </div>
            <Pager :page="data.deputies.page" @change="changePage" />
          </template>
        </div>
      </template>

      <div class="card role-card">
        <div class="card-head">
          <h2>角色权限说明</h2>
        </div>
        <div class="table-wrap">
          <table class="table">
            <thead>
              <tr>
                <th style="width: 130px">角色</th>
                <th>可以做什么</th>
                <th>不能做什么</th>
              </tr>
            </thead>
            <tbody>
              <tr>
                <td><span :class="roleBadgeClass('owner')">{{ roleLabel('owner') }}</span></td>
                <td>管理全部成员、部门、额度、登录方式、企业设置；任命与撤销副管理员</td>
                <td>不能停用自己；企业状态与主管理员由平台维护</td>
              </tr>
              <tr>
                <td><span :class="roleBadgeClass('deputy')">{{ roleLabel('deputy') }}</span></td>
                <td>进入企业控制台，管理成员、部门、额度、登录方式与企业设置</td>
                <td>不能任命或撤销管理员</td>
              </tr>
              <tr>
                <td><span :class="roleBadgeClass('member')">{{ roleLabel('member') }}</span></td>
                <td>登录客户端，参加项目协作，使用自己的虚拟 Key 调用模型</td>
                <td>不能进入企业控制台</td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
    </main>

    <Modal :open="appointOpen" title="任命副管理员" width="480px" @close="appointOpen = false">
      <p v-if="candidateLoading" class="sub">候选成员加载中…</p>
      <p v-else-if="candidateError" class="form-error">{{ candidateError }}</p>
      <p v-else-if="!candidates.length" class="sub">
        没有可任命的成员：只有状态正常的普通成员可以被任命为副管理员。
      </p>
      <template v-else>
        <label class="field">
          <span>选择成员 <b class="req">*</b></span>
          <select v-model="appointMemberId" class="select">
            <option value="" disabled>请选择要任命的成员</option>
            <option v-for="m in candidates" :key="m.id" :value="m.id">
              {{ m.name }}（{{ m.account }}）{{ m.deptName ? ` · ${m.deptName}` : '' }}
            </option>
          </select>
        </label>
        <p class="form-hint">任命后该成员成为副管理员，可进入企业控制台管理成员与设置，但不能任命或撤销管理员。</p>
      </template>
      <p v-if="appointError" class="form-error">{{ appointError }}</p>
      <template #footer>
        <button class="btn" type="button" @click="appointOpen = false">取消</button>
        <button
          class="btn btn-primary"
          type="button"
          :disabled="appointSaving || !candidates.length"
          @click="submitAppoint"
        >
          {{ appointSaving ? '任命中…' : '任命' }}
        </button>
      </template>
    </Modal>
  </div>
</template>
