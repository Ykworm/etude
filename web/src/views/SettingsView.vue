<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import AppHeader from '../components/AppHeader.vue'
import { api, session } from '../api'
import { errText, type Settings } from '../console'
import { toast } from '../feedback'

const tenantId = computed(() => session.user?.enterpriseId ?? '')

const settings = ref<Settings | null>(null)
const loading = ref(true)
const error = ref('')
const saving = ref(false)
const saveError = ref('')
const form = reactive({ name: '', mark: '' })

const dirty = computed(() => {
  const s = settings.value
  if (!s) return false
  return form.name.trim() !== s.name || form.mark.trim() !== s.mark
})

const markPreview = computed(() => {
  const mark = form.mark.trim()
  if (mark) return mark.slice(0, 1)
  return form.name.trim().charAt(0) || '企'
})

function syncForm(source: Settings): void {
  form.name = source.name
  form.mark = source.mark
}

async function load(): Promise<void> {
  if (!tenantId.value) {
    loading.value = false
    error.value = '当前账号没有所属企业'
    return
  }
  loading.value = true
  error.value = ''
  try {
    const res = await api<Settings>(`/api/tenants/${tenantId.value}/settings`)
    settings.value = res
    syncForm(res)
  } catch (e) {
    error.value = errText(e)
  } finally {
    loading.value = false
  }
}

function resetForm(): void {
  if (settings.value) syncForm(settings.value)
  saveError.value = ''
}

async function save(): Promise<void> {
  if (!tenantId.value || !settings.value || saving.value) return
  saveError.value = ''
  const name = form.name.trim()
  const mark = form.mark.trim()
  if (!name) {
    saveError.value = '请填写企业名称'
    return
  }
  if (name.length > 80) {
    saveError.value = '企业名称不能超过 80 个字符'
    return
  }
  if (!mark || mark.length > 4) {
    saveError.value = '企业标识需要 1～4 个字符'
    return
  }
  saving.value = true
  try {
    const res = await api<Settings>(`/api/tenants/${tenantId.value}/settings`, {
      method: 'PATCH',
      body: JSON.stringify({ name, mark, version: settings.value.version }),
    })
    settings.value = res
    syncForm(res)
    toast('企业设置已保存', 'success')
  } catch (e) {
    saveError.value = errText(e)
  } finally {
    saving.value = false
  }
}

onMounted(load)
</script>

<template>
  <div>
    <AppHeader />
    <main class="container">
      <div class="page-head">
        <div>
          <h1>企业设置</h1>
          <p class="sub">维护企业名称与标识；企业名称会同步到模型网关的 Customer 名称。</p>
        </div>
      </div>

      <div v-if="loading" class="card pad muted">加载中…</div>
      <div v-else-if="error" class="card pad error-box">
        {{ error }}
        <button class="btn btn-sm" type="button" @click="load">重试</button>
      </div>
      <template v-else-if="settings">
        <div class="card tenant-banner">
          <div class="brand-mark large">{{ markPreview }}</div>
          <div class="tenant-banner-main">
            <h1>{{ form.name.trim() || settings.name }}</h1>
            <p class="sub">
              企业编号 <span class="mono">{{ settings.id }}</span> · 创建于
              {{ settings.createdAt || '—' }}
            </p>
          </div>
          <span class="badge badge-ok">{{ settings.status }}</span>
        </div>

        <div class="card pad section-card">
          <div class="card-head card-head-flush">
            <div class="card-head-title">
              <h2>企业信息</h2>
              <span class="small faint">可修改的名称与标识</span>
            </div>
          </div>
          <div class="form-grid">
            <label class="field">
              <span>企业名称 <b class="req">*</b></span>
              <input v-model="form.name" class="input" maxlength="80" placeholder="不超过 80 字符" />
            </label>
            <label class="field">
              <span>企业标识 <b class="req">*</b></span>
              <input v-model="form.mark" class="input" maxlength="4" placeholder="1～4 个字符" />
            </label>
          </div>
          <p class="form-hint">
            企业标识显示在企业头像上，默认取企业名称首字；企业名称显示在顶栏、登录页等位置。
          </p>
          <p v-if="saveError" class="form-error">{{ saveError }}</p>
          <div class="form-actions">
            <button class="btn" type="button" :disabled="!dirty || saving" @click="resetForm">
              重置
            </button>
            <button
              class="btn btn-primary"
              type="button"
              :disabled="!dirty || saving"
              @click="save"
            >
              {{ saving ? '保存中…' : '保存' }}
            </button>
          </div>
        </div>

        <div class="card pad section-card">
          <div class="card-head card-head-flush">
            <div class="card-head-title">
              <h2>基础信息（只读）</h2>
              <span class="small faint">由平台维护，企业控制台只读</span>
            </div>
          </div>
          <div class="desc-list desc-list-wide">
            <div class="desc-label">企业编号</div>
            <div class="desc-value mono">{{ settings.id }}</div>
            <div class="desc-label">企业状态</div>
            <div class="desc-value">
              <span class="badge badge-ok">{{ settings.status }}</span>
            </div>
            <div class="desc-label">主管理员</div>
            <div class="desc-value">{{ settings.ownerName || '—' }}</div>
            <div class="desc-label">管理员账号</div>
            <div class="desc-value mono">{{ settings.adminAccount || '—' }}</div>
            <div class="desc-label">创建时间</div>
            <div class="desc-value">{{ settings.createdAt || '—' }}</div>
            <div class="desc-label">成员数</div>
            <div class="desc-value">{{ settings.memberCount }} 人</div>
            <div class="desc-label">部门数</div>
            <div class="desc-value">{{ settings.departmentCount }} 个</div>
            <div class="desc-label">项目数</div>
            <div class="desc-value">{{ settings.projectCount }} 个</div>
          </div>
        </div>
      </template>
    </main>
  </div>
</template>
