<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import AppShell from '../components/AppShell.vue'
import Modal from '../components/Modal.vue'
import Pager from '../components/Pager.vue'
import { api, session } from '../api'
import {
  errText,
  newIdempotencyKey,
  type ModelItem,
  type ModelList,
  type PageInfo,
  type ProviderKey,
  type ProviderKeyList,
  type ProviderModelDiscover,
  type ProviderOption,
} from '../console'
import { confirmDialog, toast } from '../feedback'

const tenantId = computed(() => session.user?.enterpriseId ?? '')
const selectedProvider = computed(
  () => providers.value.find((item) => item.provider === form.provider) ?? null,
)
const baseUrlLocked = computed(() => Boolean(selectedProvider.value?.baseUrlLocked))

const keys = ref<ProviderKey[]>([])
const providers = ref<ProviderOption[]>([])
const keyPage = ref<PageInfo>({ page: 1, pageSize: 20, total: 0 })
const models = ref<ModelItem[]>([])
const modelPage = ref<PageInfo>({ page: 1, pageSize: 10, total: 0 })
const modelQuery = ref('')

const loading = ref(true)
const error = ref('')
const actionError = ref('')
const busyId = ref('')

const modalOpen = ref(false)
const editing = ref<ProviderKey | null>(null)
const saving = ref(false)
const formError = ref('')
const form = reactive({
  provider: 'deepseek',
  name: '',
  value: '',
  baseUrl: '',
  enabled: true,
})
const discoveredModels = ref<string[]>([])
const selectedModels = ref<string[]>([])
const discovering = ref(false)
const discoverError = ref('')
let discoverSeq = 0
let discoverTimer = 0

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

async function loadKeys(page = keyPage.value.page): Promise<void> {
  if (!tenantId.value) return
  const res = await api<ProviderKeyList>(
    `/api/tenants/${tenantId.value}/provider-keys?page=${page}&pageSize=${keyPage.value.pageSize}`,
  )
  keys.value = res.items
  providers.value = res.availableProviders
  keyPage.value = res.page
}

async function loadModels(page = modelPage.value.page): Promise<void> {
  if (!tenantId.value) return
  const q = modelQuery.value.trim()
  const query = new URLSearchParams({
    page: String(page),
    pageSize: String(modelPage.value.pageSize),
  })
  if (q) query.set('q', q)
  const res = await api<ModelList>(`/api/tenants/${tenantId.value}/models?${query.toString()}`)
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
    await Promise.all([loadKeys(1), loadModels(1)])
  } catch (e) {
    error.value = errText(e)
  } finally {
    loading.value = false
  }
}

function openCreate(): void {
  editing.value = null
  form.provider = providers.value[0]?.provider ?? 'deepseek'
  form.name = ''
  form.value = ''
  form.baseUrl = providers.value[0]?.baseUrlLocked ? (providers.value[0]?.baseUrl ?? '') : ''
  form.enabled = true
  formError.value = ''
  resetDiscoveredModels()
  modalOpen.value = true
}

function openEdit(item: ProviderKey): void {
  editing.value = item
  form.provider = item.provider
  form.name = item.name
  form.value = ''
  form.baseUrl = item.baseUrl
  form.enabled = item.enabled
  formError.value = ''
  resetDiscoveredModels()
  modalOpen.value = true
}

function onProviderChange(): void {
  const current = providers.value.find((item) => item.provider === form.provider)
  form.baseUrl = current?.baseUrlLocked ? (current.baseUrl ?? '') : ''
  resetDiscoveredModels()
}

function resetDiscoveredModels(): void {
  discoveredModels.value = []
  selectedModels.value = []
  discoverError.value = ''
}

function formReadyToDiscover(): boolean {
  if (!modalOpen.value || !form.name.trim()) return false
  const value = form.value.trim()
  if (editing.value) return value.length === 0 || value.length >= 8
  return value.length >= 8
}

async function discoverModels(): Promise<void> {
  if (!tenantId.value || !formReadyToDiscover()) return
  const seq = ++discoverSeq
  discovering.value = true
  discoverError.value = ''
  try {
    const body: Record<string, unknown> = {
      provider: form.provider,
      baseUrl: baseUrlLocked.value ? (selectedProvider.value?.baseUrl ?? '') : form.baseUrl.trim(),
    }
    const value = form.value.trim()
    if (value) body.value = value
    else if (editing.value) body.keyId = editing.value.id
    const res = await api<ProviderModelDiscover>(
      `/api/tenants/${tenantId.value}/provider-keys/discover-models`,
      { method: 'POST', body: JSON.stringify(body) },
    )
    if (seq !== discoverSeq) return
    discoveredModels.value = res.models
    const previous = editing.value && !value ? editing.value.models : []
    if (previous.length && !previous.includes('*')) {
      selectedModels.value = res.models.filter((name) => previous.includes(name))
      if (!selectedModels.value.length) selectedModels.value = [...res.models]
    } else {
      selectedModels.value = [...res.models]
    }
  } catch (e) {
    if (seq !== discoverSeq) return
    discoveredModels.value = []
    selectedModels.value = []
    discoverError.value = errText(e)
  } finally {
    if (seq === discoverSeq) discovering.value = false
  }
}

function scheduleDiscover(): void {
  window.clearTimeout(discoverTimer)
  if (!formReadyToDiscover()) {
    resetDiscoveredModels()
    discovering.value = false
    return
  }
  discoverTimer = window.setTimeout(() => {
    void discoverModels()
  }, 400)
}

function toggleModel(name: string, checked: boolean): void {
  if (checked) {
    if (!selectedModels.value.includes(name)) selectedModels.value = [...selectedModels.value, name]
    return
  }
  selectedModels.value = selectedModels.value.filter((item) => item !== name)
}

async function saveKey(): Promise<void> {
  if (!tenantId.value || saving.value) return
  formError.value = ''
  const name = form.name.trim()
  const value = form.value.trim()
  if (!name) {
    formError.value = '请填写密钥名称'
    return
  }
  if (!editing.value && value.length < 8) {
    formError.value = '请填写至少 8 个字符的 API Key'
    return
  }
  if (editing.value && value && value.length < 8) {
    formError.value = '新的 API Key 至少 8 个字符'
    return
  }
  if (discovering.value) {
    formError.value = '正在读取可用模型，请稍候'
    return
  }
  if (!selectedModels.value.length) {
    formError.value = discoverError.value || '请先填写完整信息，等可用模型读出来后再保存'
    return
  }
  saving.value = true
  try {
    if (editing.value) {
      const body: Record<string, unknown> = {
        name,
        baseUrl: baseUrlLocked.value ? (selectedProvider.value?.baseUrl ?? '') : form.baseUrl.trim(),
        models: selectedModels.value,
        enabled: form.enabled,
        version: editing.value.version,
      }
      if (value) body.value = value
      await api<ProviderKey>(
        `/api/tenants/${tenantId.value}/provider-keys/${encodeURIComponent(editing.value.id)}`,
        { method: 'PUT', body: JSON.stringify(body) },
      )
      toast('密钥已保存，并同步到本企业虚拟 Key', 'success')
    } else {
      await api<ProviderKey>(`/api/tenants/${tenantId.value}/provider-keys`, {
        method: 'POST',
        headers: { 'Idempotency-Key': newIdempotencyKey() },
        body: JSON.stringify({
          provider: form.provider,
          name,
          value,
          baseUrl: baseUrlLocked.value ? (selectedProvider.value?.baseUrl ?? '') : form.baseUrl.trim(),
          models: selectedModels.value,
          enabled: form.enabled,
        }),
      })
      toast('密钥已添加，本企业可用模型已更新', 'success')
    }
    modalOpen.value = false
    await Promise.all([loadKeys(keyPage.value.page), loadModels(1)])
  } catch (e) {
    formError.value = errText(e)
  } finally {
    saving.value = false
  }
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
    await api<ProviderKey>(
      `/api/tenants/${tenantId.value}/provider-keys/${encodeURIComponent(item.id)}/status`,
      { method: 'PATCH', body: JSON.stringify({ enabled: next, version: item.version }) },
    )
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
    await api(`/api/tenants/${tenantId.value}/provider-keys/${encodeURIComponent(item.id)}`, {
      method: 'DELETE',
    })
    toast('密钥已删除', 'success')
    await Promise.all([loadKeys(1), loadModels(1)])
  } catch (e) {
    actionError.value = errText(e)
  } finally {
    busyId.value = ''
  }
}

watch(
  () => [modalOpen.value, form.provider, form.name, form.value, form.baseUrl, editing.value?.id],
  () => scheduleDiscover(),
)

onMounted(loadAll)
</script>

<template>
  <AppShell>
    <main class="container">
      <div class="page-head">
        <div>
          <h1>模型</h1>
          <p class="sub">配置本企业的供应商密钥。真 Key 只存模型网关，页面只显示掩码。</p>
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
      </template>
    </main>

    <Modal
      :open="modalOpen"
      :title="editing ? `编辑密钥「${editing.name}」` : '添加供应商密钥'"
      width="600px"
      @close="modalOpen = false"
    >
      <label class="field">
        <span>供应商 <b class="req">*</b></span>
        <select v-model="form.provider" class="select" :disabled="!!editing" @change="onProviderChange">
          <option v-for="item in providers" :key="item.provider" :value="item.provider">
            {{ item.name }}（{{ item.provider }}）
          </option>
        </select>
      </label>
      <p class="form-hint">
        {{ editing ? '供应商创建后不可改，需要换供应商请删除后新建。' : '从网站供应商目录里选择。' }}
      </p>
      <label class="field">
        <span>密钥名称 <b class="req">*</b></span>
        <input v-model="form.name" class="input" maxlength="64" placeholder="例如：研发主账号 Key" />
      </label>
      <label class="field">
        <span>API Key <b v-if="!editing" class="req">*</b></span>
        <input
          v-model="form.value"
          class="input mono"
          type="password"
          autocomplete="new-password"
          :placeholder="
            editing
              ? '留空则不更换原 Key'
              : selectedProvider?.keyHint || '粘贴供应商真实 API Key，仅本次提交'
          "
        />
      </label>
      <p class="form-hint">
        {{
          editing
            ? `只有填入新值时才会更换密钥；当前掩码 ${editing.maskedValue}。`
            : '真 Key 直接写入模型网关，网站不保存明文；保存后接口只返回掩码。'
        }}
      </p>
      <label class="field">
        <span>{{ baseUrlLocked ? '接口地址' : '接口地址（可选）' }}</span>
        <input
          v-model="form.baseUrl"
          class="input mono"
          maxlength="255"
          :readonly="baseUrlLocked"
          :placeholder="baseUrlLocked ? '' : '留空使用供应商官方默认地址'"
        />
      </label>
      <p class="form-hint">
        {{
          baseUrlLocked
            ? '这个地址由网站供应商目录固定，保存密钥时由服务端写入网关。'
            : '接口地址是供应商级配置。留空走官方默认；自定义地址不能和已有地址冲突。'
        }}
      </p>
      <div class="field">
        <span>可用模型</span>
        <p v-if="discovering" class="form-hint">正在读取这把 Key 能用的模型…</p>
        <p v-else-if="discoverError" class="form-error">{{ discoverError }}</p>
        <p v-else-if="!discoveredModels.length" class="form-hint">
          {{
            editing
              ? '打开后会用已保存的 Key 读出可用模型；换了新 Key 后再读一次。'
              : '填完供应商、名称和 API Key 后，会自动读出可用模型。'
          }}
        </p>
        <div v-else class="model-picks">
          <label v-for="name in discoveredModels" :key="name" class="model-pick">
            <input
              type="checkbox"
              :checked="selectedModels.includes(name)"
              @change="toggleModel(name, ($event.target as HTMLInputElement).checked)"
            />
            <span class="mono">{{ name }}</span>
          </label>
        </div>
      </div>
      <label class="field">
        <span>
          <input v-model="form.enabled" type="checkbox" />
          启用这把密钥
        </span>
      </label>
      <p v-if="formError" class="form-error">{{ formError }}</p>
      <template #footer>
        <button class="btn" type="button" @click="modalOpen = false">取消</button>
        <button
          class="btn btn-primary"
          type="button"
          :disabled="saving || discovering || !selectedModels.length"
          @click="saveKey"
        >
          {{ saving ? '保存中…' : '保存' }}
        </button>
      </template>
    </Modal>
  </AppShell>
</template>
