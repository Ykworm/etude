<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import AppHeader from '../components/AppHeader.vue'
import Modal from '../components/Modal.vue'
import Pager from '../components/Pager.vue'
import { api, session } from '../api'
import {
  errText,
  resultBadgeClass,
  syncSourceLabel,
  type LoginMethod,
  type LoginMethodList,
  type PageInfo,
  type SyncConfig,
  type SyncConfigList,
  type SyncLog,
  type SyncLogList,
} from '../console'
import { toast } from '../feedback'

const tenantId = computed(() => session.user?.enterpriseId ?? '')

const loginMethods = ref<LoginMethod[]>([])
const enabledCount = ref(0)
const syncConfigs = ref<SyncConfig[]>([])
const logs = ref<SyncLog[]>([])
const logPage = ref<PageInfo>({ page: 1, pageSize: 10, total: 0 })
const logFilters = reactive({ q: '', source: '', result: '' })

const loading = ref(true)
const error = ref('')
const sectionError = ref('')
const togglingLogin = ref<string | null>(null)
const togglingSync = ref<string | null>(null)
const runningMethod = ref<string | null>(null)

const rangeOptions = ['全部部门', '研发部、市场部', '仅研发部', '仅产品部', '仅市场部']
const cronOptions = ['每天 02:00', '每天 08:00', '每 6 小时', '手动']

const hasLogFilters = computed(
  () => !!(logFilters.q.trim() || logFilters.source || logFilters.result),
)

async function loadLoginMethods(): Promise<void> {
  if (!tenantId.value) return
  const res = await api<LoginMethodList>(
    `/api/tenants/${tenantId.value}/login-methods`,
  )
  loginMethods.value = res.items
  enabledCount.value = res.enabledCount
}

async function loadSyncConfigs(): Promise<void> {
  if (!tenantId.value) return
  const res = await api<SyncConfigList>(`/api/tenants/${tenantId.value}/sync-config`)
  syncConfigs.value = res.items
}

async function loadLogs(page = logPage.value.page): Promise<void> {
  if (!tenantId.value) return
  const params = new URLSearchParams()
  params.set('page', String(page))
  params.set('pageSize', String(logPage.value.pageSize))
  if (logFilters.q.trim()) params.set('q', logFilters.q.trim())
  if (logFilters.source) params.set('source', logFilters.source)
  if (logFilters.result) params.set('result', logFilters.result)
  const res = await api<SyncLogList>(
    `/api/tenants/${tenantId.value}/sync-logs?${params.toString()}`,
  )
  logs.value = res.items
  logPage.value = res.page
}

async function loadLogsSafe(page = logPage.value.page): Promise<void> {
  try {
    await loadLogs(page)
  } catch (e) {
    toast(errText(e), 'error')
  }
}

function applyLogFilters(): void {
  loadLogsSafe(1)
}

function resetLogFilters(): void {
  logFilters.q = ''
  logFilters.source = ''
  logFilters.result = ''
  applyLogFilters()
}

function changeLogPage(page: number): void {
  loadLogsSafe(page)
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
    await Promise.all([loadLoginMethods(), loadSyncConfigs(), loadLogs(1)])
  } catch (e) {
    error.value = errText(e)
  } finally {
    loading.value = false
  }
}

async function toggleLogin(method: LoginMethod): Promise<void> {
  if (!tenantId.value || togglingLogin.value) return
  const next = !method.enabled
  togglingLogin.value = method.id
  sectionError.value = ''
  try {
    await api<LoginMethod>(
      `/api/tenants/${tenantId.value}/login-methods/${method.id}`,
      {
        method: 'PATCH',
        body: JSON.stringify({ enabled: next, version: method.version }),
      },
    )
    toast(`${method.name}已${next ? '开启' : '关闭'}`, 'success')
  } catch (e) {
    const msg = errText(e)
    sectionError.value = msg
    toast(msg, 'error')
  } finally {
    togglingLogin.value = null
    try {
      await loadLoginMethods()
    } catch {
      // 忽略刷新失败
    }
  }
}

async function toggleSync(config: SyncConfig): Promise<void> {
  if (!tenantId.value || togglingSync.value) return
  const next = !config.enabled
  togglingSync.value = config.methodId
  sectionError.value = ''
  try {
    await api<SyncConfig>(`/api/tenants/${tenantId.value}/sync-config`, {
      method: 'PATCH',
      body: JSON.stringify({
        methodId: config.methodId,
        enabled: next,
        version: config.version,
      }),
    })
    toast(`${config.name}自动同步已${next ? '开启' : '关闭'}`, 'success')
  } catch (e) {
    const msg = errText(e)
    sectionError.value = msg
    toast(msg, 'error')
  } finally {
    togglingSync.value = null
    try {
      await Promise.all([loadSyncConfigs(), loadLoginMethods()])
    } catch {
      // 忽略刷新失败
    }
  }
}

const configModal = reactive({
  open: false,
  methodId: '',
  name: '',
  range: '',
  cron: '',
  version: 0,
  error: '',
  saving: false,
})

function openConfig(config: SyncConfig): void {
  configModal.open = true
  configModal.methodId = config.methodId
  configModal.name = config.name
  configModal.range = config.range
  configModal.cron = config.cron
  configModal.version = config.version
  configModal.error = ''
  configModal.saving = false
}

async function submitConfig(): Promise<void> {
  if (!tenantId.value || configModal.saving) return
  configModal.error = ''
  if (!configModal.range || !configModal.cron) {
    configModal.error = '请选择同步范围和同步频率'
    return
  }
  configModal.saving = true
  try {
    await api<SyncConfig>(`/api/tenants/${tenantId.value}/sync-config`, {
      method: 'PATCH',
      body: JSON.stringify({
        methodId: configModal.methodId,
        range: configModal.range,
        cron: configModal.cron,
        version: configModal.version,
      }),
    })
    const name = configModal.name
    configModal.open = false
    toast(`${name}同步配置已保存`, 'success')
    await Promise.all([loadSyncConfigs(), loadLoginMethods()])
  } catch (e) {
    configModal.error = errText(e)
  } finally {
    configModal.saving = false
  }
}

async function runSync(config: SyncConfig): Promise<void> {
  if (!tenantId.value || runningMethod.value) return
  runningMethod.value = config.methodId
  sectionError.value = ''
  try {
    const res = await api<SyncLog>(
      `/api/tenants/${tenantId.value}/sync-config/run`,
      {
        method: 'POST',
        body: JSON.stringify({ methodId: config.methodId }),
      },
    )
    toast(`同步完成：${res.message || res.result}`, 'success')
  } catch (e) {
    const msg = errText(e)
    sectionError.value = msg
    toast(msg, 'error')
  } finally {
    runningMethod.value = null
    try {
      await Promise.all([loadSyncConfigs(), loadLoginMethods(), loadLogs(1)])
    } catch {
      // 忽略刷新失败
    }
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
          <h1>登录与同步</h1>
          <p class="sub">管理登录方式、组织架构同步配置与同步记录。</p>
        </div>
      </div>

      <div v-if="sectionError" class="banner error action-banner">
        <span>{{ sectionError }}</span>
        <button class="link-btn" type="button" @click="sectionError = ''">关闭</button>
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
              <h2>登录方式</h2>
              <span class="small faint">已开启 {{ enabledCount }} / {{ loginMethods.length }} 种</span>
            </div>
          </div>
          <div v-for="m in loginMethods" :key="m.id" class="setting-row">
            <div class="setting-row-main">
              <div class="cell-main">
                {{ m.name }}
                <span v-if="m.id === 'password'" class="badge badge-muted">IAM 自带</span>
              </div>
              <div class="cell-sub">{{ m.description }}</div>
              <div v-if="m.sync" class="sync-summary">
                组织架构同步：{{ m.sync.enabled ? '已开启' : '已关闭' }} · {{ m.sync.range }} ·
                {{ m.sync.cron }}
                <span v-if="m.sync.lastSyncAt"> · 最近同步 {{ m.sync.lastSyncAt }}</span>
              </div>
            </div>
            <button
              class="switch"
              :class="{ on: m.enabled }"
              type="button"
              role="switch"
              :aria-checked="m.enabled"
              :aria-label="`${m.enabled ? '关闭' : '开启'}${m.name}`"
              :disabled="togglingLogin === m.id"
              @click="toggleLogin(m)"
            >
              <span class="switch-dot"></span>
            </button>
          </div>
          <div class="card-foot-hint">
            至少保留一种登录方式；关闭后成员不能再用这种方式登录，已登录的会话不受影响。
          </div>
        </div>

        <div class="card section-card">
          <div class="card-head">
            <div class="card-head-title">
              <h2>组织架构同步</h2>
              <span class="small faint">自动同步开关与登录方式开关相互独立，关闭后仍可手动触发</span>
            </div>
          </div>
          <div class="sync-grid">
            <div v-for="c in syncConfigs" :key="c.methodId" class="sync-card">
              <div class="sync-card-head">
                <div>
                  <div class="cell-main">{{ c.name }}</div>
                  <div class="cell-sub">自动同步组织架构与成员</div>
                </div>
                <button
                  class="switch"
                  :class="{ on: c.enabled }"
                  type="button"
                  role="switch"
                  :aria-checked="c.enabled"
                  :aria-label="`${c.enabled ? '关闭' : '开启'}${c.name}自动同步`"
                  :disabled="togglingSync === c.methodId"
                  @click="toggleSync(c)"
                >
                  <span class="switch-dot"></span>
                </button>
              </div>
              <div class="kv"><span>同步范围</span><b>{{ c.range }}</b></div>
              <div class="kv"><span>同步频率</span><b>{{ c.cron }}</b></div>
              <div class="kv">
                <span>最近同步</span><b>{{ c.lastSyncAt || '从未同步' }}</b>
              </div>
              <div class="sync-card-foot">
                <button class="btn btn-sm" type="button" @click="openConfig(c)">配置</button>
                <button
                  class="btn btn-sm btn-primary"
                  type="button"
                  :disabled="runningMethod === c.methodId"
                  @click="runSync(c)"
                >
                  {{ runningMethod === c.methodId ? '同步中…' : '立即同步' }}
                </button>
              </div>
            </div>
          </div>
        </div>

        <div class="card section-card">
          <div class="card-head">
            <div class="card-head-title">
              <h2>同步记录</h2>
              <span class="small faint">定时同步、手动同步与批量导入都会留下记录</span>
            </div>
          </div>
          <div class="log-toolbar">
            <div class="toolbar-search">
              <input
                v-model="logFilters.q"
                class="input input-sm"
                type="text"
                placeholder="搜索说明 / 编号"
                @keyup.enter="applyLogFilters"
              />
              <button class="btn btn-sm" type="button" @click="applyLogFilters">搜索</button>
            </div>
            <select v-model="logFilters.source" class="select input-sm" @change="applyLogFilters">
              <option value="">全部来源</option>
              <option value="wecom">企业微信</option>
              <option value="feishu">飞书</option>
              <option value="manual">手动导入</option>
            </select>
            <select v-model="logFilters.result" class="select input-sm" @change="applyLogFilters">
              <option value="">全部结果</option>
              <option value="成功">成功</option>
              <option value="部分失败">部分失败</option>
            </select>
            <button
              v-if="hasLogFilters"
              class="btn btn-sm btn-ghost"
              type="button"
              @click="resetLogFilters"
            >
              重置
            </button>
          </div>
          <div v-if="!logs.length" class="pad muted">没有符合条件的同步记录</div>
          <template v-else>
            <div class="table-wrap">
              <table class="table">
                <thead>
                  <tr>
                    <th>编号</th>
                    <th>来源</th>
                    <th>时间</th>
                    <th>结果</th>
                    <th>新增</th>
                    <th>更新</th>
                    <th>停用</th>
                    <th>说明</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="log in logs" :key="log.id">
                    <td><span class="mono">{{ log.id }}</span></td>
                    <td>{{ syncSourceLabel(log.source) }}</td>
                    <td class="muted small">{{ log.time }}</td>
                    <td><span :class="resultBadgeClass(log.result)">{{ log.result }}</span></td>
                    <td>{{ log.added }}</td>
                    <td>{{ log.updated }}</td>
                    <td>{{ log.disabled }}</td>
                    <td>{{ log.message || '—' }}</td>
                  </tr>
                </tbody>
              </table>
            </div>
            <Pager :page="logPage" @change="changeLogPage" />
          </template>
        </div>
      </template>
    </main>

    <Modal
      :open="configModal.open"
      :title="`配置「${configModal.name}」组织架构同步`"
      width="480px"
      @close="configModal.open = false"
    >
      <label class="field">
        <span>同步范围 <b class="req">*</b></span>
        <select v-model="configModal.range" class="select">
          <option v-for="r in rangeOptions" :key="r" :value="r">{{ r }}</option>
        </select>
      </label>
      <label class="field">
        <span>同步频率 <b class="req">*</b></span>
        <select v-model="configModal.cron" class="select">
          <option v-for="c in cronOptions" :key="c" :value="c">{{ c }}</option>
        </select>
      </label>
      <p class="form-hint">
        同步范围只决定拉取哪些部门，部门内成员会一并同步；字段映射固定为「成员编号、账号、姓名、部门、邮箱」。保存只影响后续同步，不会立即触发同步。
      </p>
      <p v-if="configModal.error" class="form-error">{{ configModal.error }}</p>
      <template #footer>
        <button class="btn" type="button" @click="configModal.open = false">取消</button>
        <button
          class="btn btn-primary"
          type="button"
          :disabled="configModal.saving"
          @click="submitConfig"
        >
          {{ configModal.saving ? '保存中…' : '保存' }}
        </button>
      </template>
    </Modal>
  </div>
</template>
