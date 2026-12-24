<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import AppShell from '../components/AppShell.vue'
import Pager from '../components/Pager.vue'
import DeptQuotaModal from '../components/models/DeptQuotaModal.vue'
import ProviderKeyModal from '../components/models/ProviderKeyModal.vue'
import { session } from '../api'
import {
  deleteProviderKey,
  fetchDepartmentQuotas,
  fetchEnterpriseQuota,
  fetchProviderKeys,
  fetchTenantModels,
  toggleProviderKeyStatus,
} from '../api/models'
import {
  errText,
  fmtTokens,
  type DepartmentQuotaItem,
  type EnterpriseQuota,
  type ModelItem,
  type PageInfo,
  type ProviderKey,
  type ProviderOption,
} from '../console'
import { confirmDialog, toast } from '../feedback'

const tenantId = computed(() => session.user?.enterpriseId ?? '')

const keys = ref<ProviderKey[]>([])
const providers = ref<ProviderOption[]>([])
const keyPage = ref<PageInfo>({ page: 1, pageSize: 20, total: 0 })
const models = ref<ModelItem[]>([])
const modelPage = ref<PageInfo>({ page: 1, pageSize: 10, total: 0 })
const modelQuery = ref('')
const enterpriseQuota = ref<EnterpriseQuota | null>(null)
const deptQuotas = ref<DepartmentQuotaItem[]>([])
const deptQuotaPage = ref<PageInfo>({ page: 1, pageSize: 10, total: 0 })
const enterpriseUnset = computed(() => !enterpriseQuota.value || enterpriseQuota.value.tokenQuota <= 0)

const loading = ref(true)
const error = ref('')
const actionError = ref('')
const busyId = ref('')

const modalOpen = ref(false)
const editing = ref<ProviderKey | null>(null)
const quotaOpen = ref(false)
const quotaTarget = ref<DepartmentQuotaItem | null>(null)

function modelText(item: ProviderKey): string {
  if (!item.models.length || item.models.includes('*')) return '全部模型'
  return `${item.models.length} 个模型`
}

function visibleText(item: ModelItem): string {
  if (item.visible?.type === 'whitelist') {
    const count = (item.visible.departments?.length ?? 0) + (item.visible.members?.length ?? 0)
    return `仅名单内（${count}）`
  }
  return '全部成员'
}

function priceText(value?: number | null): string {
  return value == null ? '—' : String(value)
}

function quotaBarWidth(item: { tokenQuota: number; usedTokens: number }): string {
  if (item.tokenQuota <= 0) return '0%'
  return `${Math.min(100, Math.max(0, (item.usedTokens / item.tokenQuota) * 100)).toFixed(1)}%`
}

async function loadKeys(page = keyPage.value.page): Promise<void> {
  if (!tenantId.value) return
  const res = await fetchProviderKeys(tenantId.value, page, keyPage.value.pageSize)
  keys.value = res.items
  providers.value = res.availableProviders
  keyPage.value = res.page
}

async function loadEnterpriseQuota(): Promise<void> {
  if (!tenantId.value) return
  enterpriseQuota.value = await fetchEnterpriseQuota(tenantId.value)
}

async function loadDeptQuotas(page = deptQuotaPage.value.page): Promise<void> {
  if (!tenantId.value) return
  const res = await fetchDepartmentQuotas(tenantId.value, page, deptQuotaPage.value.pageSize)
  deptQuotas.value = res.items
  deptQuotaPage.value = res.page
}

async function loadModels(page = modelPage.value.page): Promise<void> {
  if (!tenantId.value) return
  const res = await fetchTenantModels(
    tenantId.value,
    page,
    modelPage.value.pageSize,
    modelQuery.value.trim() || undefined,
  )
  models.value = res.items
  modelPage.value = res.page
}

async function loadAll(): Promise<void> {
  if (!tenantId.value) {
    loading.value = false
    error.value = '当前账号没有所属企业'
    return
  }
  loading.value = true
  error.value = ''
  try {
    await Promise.all([loadEnterpriseQuota(), loadKeys(1), loadModels(1), loadDeptQuotas(1)])
  } catch (e) {
    error.value = errText(e)
  } finally {
    loading.value = false
  }
}

function openCreate(): void {
  editing.value = null
  modalOpen.value = true
}

function openEdit(item: ProviderKey): void {
  editing.value = item
  modalOpen.value = true
}

async function onKeySaved(isEdit: boolean): Promise<void> {
  modalOpen.value = false
  await Promise.all([loadKeys(isEdit ? keyPage.value.page : 1), loadModels(1)])
}

async function toggleKey(item: ProviderKey): Promise<void> {
  if (!tenantId.value || busyId.value) return
  const next = !item.enabled
  const ok = await confirmDialog({
    title: next ? `启用密钥「${item.name}」？` : `停用密钥「${item.name}」？`,
    message: next
      ? '启用后，本企业成员可以重新用这把密钥调用对应模型。'
      : '停用后，本企业成员立即不能再用这把密钥调用模型。',
    confirmText: next ? '启用' : '停用',
    danger: !next,
  })
  if (!ok) return
  busyId.value = item.id
  actionError.value = ''
  try {
    await toggleProviderKeyStatus(tenantId.value, item.id, next, item.version)
    toast(next ? '密钥已启用' : '密钥已停用', 'success')
    await Promise.all([loadKeys(keyPage.value.page), loadModels(modelPage.value.page)])
  } catch (e) {
    actionError.value = errText(e)
  } finally {
    busyId.value = ''
  }
}

async function removeKey(item: ProviderKey): Promise<void> {
  if (!tenantId.value || busyId.value) return
  const ok = await confirmDialog({
    title: `删除密钥「${item.name}」？`,
    message: '删除后网关不再保存这把 Key，本企业成员立即不能再用它调用模型。',
    confirmText: '删除',
    danger: true,
  })
  if (!ok) return
  busyId.value = item.id
  actionError.value = ''
  try {
    await deleteProviderKey(tenantId.value, item.id)
    toast('密钥已删除', 'success')
    await Promise.all([loadKeys(1), loadModels(1)])
  } catch (e) {
    actionError.value = errText(e)
  } finally {
    busyId.value = ''
  }
}

function openQuota(item: DepartmentQuotaItem): void {
  quotaTarget.value = item
  quotaOpen.value = true
}

async function onQuotaSaved(): Promise<void> {
  quotaOpen.value = false
  await Promise.all([loadEnterpriseQuota(), loadDeptQuotas(deptQuotaPage.value.page)])
}

onMounted(loadAll)
</script>

<template>
  <AppShell>
    <main class="container">
      <div class="page-head">
        <div>
          <h1>模型</h1>
          <p class="sub">查看企业月度额度，配置本企业供应商密钥，并把额度分配给部门。真 Key 只存模型网关，页面只显示掩码。</p>
        </div>
      </div>

      <div v-if="actionError" class="banner error action-banner">
        <span>{{ actionError }}</span>
        <button class="link-btn" type="button" @click="actionError = ''">关闭</button>
      </div>

      <div v-if="loading" class="card pad muted">加载中…</div>
      <div v-else-if="error" class="card pad error-box">
        {{ error }}
        <button class="btn btn-sm" type="button" @click="loadAll">重试</button>
      </div>
      <template v-else>
        <div class="card section-card">
          <div class="card-head">
            <div class="card-head-title">
              <h2>企业月度额度</h2>
              <span v-if="enterpriseUnset" class="small faint">平台运营还没有为这家企业设置总额度上限</span>
              <span v-else class="small faint">
                企业总额度上限由平台运营在平台后台设置（周期 {{ enterpriseQuota?.period }}）
              </span>
            </div>
            <span v-if="!enterpriseUnset" class="badge badge-info">上限由平台设定</span>
          </div>
          <div v-if="enterpriseUnset" class="pad quota-empty">
            <div>暂未设置企业额度</div>
            <p class="small faint">企业总额度上限由平台运营在平台后台的企业详情里设置。</p>
          </div>
          <div v-else-if="enterpriseQuota" class="pad">
            <div class="quota-nums cols-4">
              <div>
                <div class="small faint">企业总额度上限</div>
                <div class="quota-num">{{ fmtTokens(enterpriseQuota.tokenQuota) }}<span class="unit"> 令牌</span></div>
              </div>
              <div>
                <div class="small faint">本月已用</div>
                <div class="quota-num">{{ fmtTokens(enterpriseQuota.usedTokens) }}<span class="unit"> 令牌</span></div>
              </div>
              <div>
                <div class="small faint">已分配（部门）</div>
                <div class="quota-num">{{ fmtTokens(enterpriseQuota.allocatedTokens) }}<span class="unit"> 令牌</span></div>
              </div>
              <div>
                <div class="small faint">未分配</div>
                <div class="quota-num" :class="{ over: enterpriseQuota.unallocatedTokens < 0 }">
                  {{ fmtTokens(enterpriseQuota.unallocatedTokens) }}<span class="unit"> 令牌</span>
                </div>
              </div>
            </div>
            <div class="prog-row">
              <div class="progress">
                <div
                  class="progress-fill"
                  :class="{ over: enterpriseQuota.usagePercent >= 90, high: enterpriseQuota.usagePercent >= 85 }"
                  :style="{ width: quotaBarWidth(enterpriseQuota) }"
                />
              </div>
              <span class="small muted">已用 {{ enterpriseQuota.usagePercent.toFixed(1) }}%</span>
            </div>
            <div class="quota-meta" style="margin-top: 10px">
              <span>部门额度合计 <b>{{ fmtTokens(enterpriseQuota.departmentQuotaTotal) }}</b></span>
              <span>额度编号 <b class="mono">{{ enterpriseQuota.id }}</b></span>
            </div>
          </div>
        </div>

        <div class="card section-card">
          <div class="card-head">
            <div class="card-head-title">
              <h2>供应商与密钥</h2>
              <span class="small faint">密钥只绑定给本企业成员的虚拟 Key</span>
            </div>
            <button class="btn btn-primary" type="button" @click="openCreate">添加密钥</button>
          </div>
          <div v-if="!keys.length" class="pad muted">
            还没有配置模型密钥。点右上角「添加密钥」录入本企业的供应商 API Key。
          </div>
          <div v-else class="table-wrap">
            <table class="table">
              <thead>
                <tr>
                  <th>供应商</th>
                  <th>名称</th>
                  <th>密钥</th>
                  <th>接口地址</th>
                  <th>可用模型</th>
                  <th>状态</th>
                  <th>操作</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="item in keys" :key="item.id">
                  <td>
                    <div class="cell-main">{{ item.providerName }}</div>
                    <div class="cell-sub mono">{{ item.provider }}</div>
                  </td>
                  <td>
                    <div class="cell-main">{{ item.name }}</div>
                    <div class="cell-sub mono">{{ item.id }}</div>
                  </td>
                  <td><span class="mono">{{ item.maskedValue }}</span></td>
                  <td>
                    <span v-if="item.baseUrl" class="mono small">{{ item.baseUrl }}</span>
                    <span v-else class="muted">官方默认</span>
                  </td>
                  <td>{{ modelText(item) }}</td>
                  <td>
                    <span v-if="item.status === '网关中不存在'" class="badge badge-warn">网关中不存在</span>
                    <span v-else-if="item.status === '删除中'" class="badge badge-warn">删除中</span>
                    <span v-else-if="item.enabled" class="badge badge-ok">启用中</span>
                    <span v-else class="badge badge-muted">已停用</span>
                  </td>
                  <td>
                    <span class="ops-wrap">
                      <button
                        class="link-btn"
                        type="button"
                        :disabled="busyId === item.id || item.status !== '正常'"
                        @click="openEdit(item)"
                      >
                        编辑
                      </button>
                      <button
                        class="link-btn"
                        type="button"
                        :disabled="busyId === item.id || item.status !== '正常'"
                        @click="toggleKey(item)"
                      >
                        {{ item.enabled ? '停用' : '启用' }}
                      </button>
                      <button
                        class="link-btn danger"
                        type="button"
                        :disabled="busyId === item.id"
                        @click="removeKey(item)"
                      >
                        删除
                      </button>
                    </span>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
          <Pager v-if="keyPage.total > keyPage.pageSize" :page="keyPage" @change="loadKeys" />
        </div>

        <div class="card section-card">
          <div class="card-head">
            <div class="card-head-title">
              <h2>模型列表</h2>
              <span class="small faint">只列出本企业启用密钥覆盖的模型</span>
            </div>
            <div class="toolbar-search">
              <input
                v-model="modelQuery"
                class="input input-sm"
                type="text"
                placeholder="搜索模型名称"
                @keyup.enter="loadModels(1)"
              />
              <button class="btn btn-sm" type="button" @click="loadModels(1)">搜索</button>
            </div>
          </div>
          <div v-if="!models.length" class="pad muted">当前没有可用模型。先添加并启用供应商密钥。</div>
          <div v-else class="table-wrap">
            <table class="table">
              <thead>
                <tr>
                  <th>厂商</th>
                  <th>模型</th>
                  <th>上下文</th>
                  <th>输入单价</th>
                  <th>输出单价</th>
                  <th>可见范围</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="item in models" :key="`${item.vendorId}/${item.id}`">
                  <td>{{ item.vendorName }}</td>
                  <td class="mono">{{ item.name }}</td>
                  <td>{{ item.contextLen == null ? '—' : `${item.contextLen} 万` }}</td>
                  <td>{{ priceText(item.priceIn) }}</td>
                  <td>{{ priceText(item.priceOut) }}</td>
                  <td>{{ visibleText(item) }}</td>
                </tr>
              </tbody>
            </table>
          </div>
          <Pager v-if="modelPage.total > modelPage.pageSize" :page="modelPage" @change="loadModels" />
        </div>

        <div class="card section-card">
          <div class="card-head">
            <div class="card-head-title">
              <h2>部门额度</h2>
              <span class="small faint">部门月度额度只写模型网关，网站不存副本</span>
            </div>
          </div>
          <div v-if="!deptQuotas.length" class="pad muted">当前企业还没有部门数据。</div>
          <div v-else class="table-wrap">
            <table class="table">
              <thead>
                <tr>
                  <th>部门</th>
                  <th>本月已用</th>
                  <th>月度额度</th>
                  <th>使用进度</th>
                  <th>操作</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="item in deptQuotas" :key="item.id">
                  <td>
                    <div class="cell-main">{{ item.deptName }}</div>
                    <div class="cell-sub mono">{{ item.id }}</div>
                  </td>
                  <td>{{ fmtTokens(item.usedTokens) }} 令牌</td>
                  <td>{{ item.tokenQuota > 0 ? `${fmtTokens(item.tokenQuota)} 令牌` : '未设置' }}</td>
                  <td>
                    <div class="prog-row">
                      <div class="progress">
                        <div
                          class="progress-fill"
                          :class="{ over: item.usedTokens > item.tokenQuota && item.tokenQuota > 0 }"
                          :style="{ width: quotaBarWidth(item) }"
                        />
                      </div>
                      <span class="small muted">{{ item.tokenQuota > 0 ? `${item.usagePercent.toFixed(1)}%` : '—' }}</span>
                    </div>
                  </td>
                  <td>
                    <button class="link-btn" type="button" @click="openQuota(item)">调整额度</button>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
          <Pager
            v-if="deptQuotaPage.total > deptQuotaPage.pageSize"
            :page="deptQuotaPage"
            @change="loadDeptQuotas"
          />
        </div>
      </template>
    </main>

    <ProviderKeyModal
      :open="modalOpen"
      :tenant-id="tenantId"
      :editing="editing"
      :providers="providers"
      @close="modalOpen = false"
      @saved="onKeySaved"
    />

    <DeptQuotaModal
      :open="quotaOpen"
      :tenant-id="tenantId"
      :target="quotaTarget"
      :enterprise-quota="enterpriseQuota"
      :enterprise-unset="enterpriseUnset"
      @close="quotaOpen = false"
      @saved="onQuotaSaved"
    />
  </AppShell>
</template>
