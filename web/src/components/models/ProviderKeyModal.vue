<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import Modal from '../Modal.vue'
import {
  createProviderKey,
  discoverProviderModels,
  updateProviderKey,
} from '../../api/models'
import { errText, type ProviderKey, type ProviderOption } from '../../console'
import { toast } from '../../feedback'

const props = defineProps<{
  open: boolean
  tenantId: string
  editing: ProviderKey | null
  providers: ProviderOption[]
}>()

const emit = defineEmits<{
  close: []
  saved: [isEdit: boolean]
}>()

const saving = ref(false)
const formError = ref('')
const discoveredModels = ref<string[]>([])
const selectedModels = ref<string[]>([])
const discovering = ref(false)
const discoverError = ref('')
let discoverSeq = 0
let discoverTimer = 0

const form = reactive({
  provider: 'deepseek',
  name: '',
  value: '',
  baseUrl: '',
  enabled: true,
})

const selectedProvider = computed(
  () => props.providers.find((item) => item.provider === form.provider) ?? null,
)
const baseUrlLocked = computed(() => Boolean(selectedProvider.value?.baseUrlLocked))

function resetDiscoveredModels(): void {
  discoveredModels.value = []
  selectedModels.value = []
  discoverError.value = ''
}

watch(
  () => [props.open, props.editing?.id] as const,
  ([isOpen]) => {
    if (!isOpen) return
    formError.value = ''
    resetDiscoveredModels()
    if (props.editing) {
      form.provider = props.editing.provider
      form.name = props.editing.name
      form.value = ''
      form.baseUrl = props.editing.baseUrl
      form.enabled = props.editing.enabled
    } else {
      const first = props.providers[0]
      form.provider = first?.provider ?? 'deepseek'
      form.name = ''
      form.value = ''
      form.baseUrl = first?.baseUrlLocked ? (first.baseUrl ?? '') : ''
      form.enabled = true
    }
  },
)

function onProviderChange(): void {
  const current = props.providers.find((item) => item.provider === form.provider)
  form.baseUrl = current?.baseUrlLocked ? (current.baseUrl ?? '') : ''
  resetDiscoveredModels()
}

function formReadyToDiscover(): boolean {
  if (!props.open || !form.name.trim()) return false
  const value = form.value.trim()
  if (props.editing) return value.length === 0 || value.length >= 8
  return value.length >= 8
}

async function discoverModels(): Promise<void> {
  if (!props.tenantId || !formReadyToDiscover()) return
  const seq = ++discoverSeq
  discovering.value = true
  discoverError.value = ''
  try {
    const value = form.value.trim()
    const res = await discoverProviderModels(props.tenantId, {
      provider: form.provider,
      baseUrl: baseUrlLocked.value ? (selectedProvider.value?.baseUrl ?? '') : form.baseUrl.trim(),
      ...(value ? { value } : props.editing ? { keyId: props.editing.id } : {}),
    })
    if (seq !== discoverSeq) return
    discoveredModels.value = res.models
    const previous = props.editing && !value ? props.editing.models : []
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

watch(
  () => [props.open, form.provider, form.name, form.value, form.baseUrl, props.editing?.id],
  () => {
    window.clearTimeout(discoverTimer)
    if (!formReadyToDiscover()) {
      resetDiscoveredModels()
      discovering.value = false
      return
    }
    discoverTimer = window.setTimeout(() => {
      void discoverModels()
    }, 400)
  },
)

function toggleModel(name: string, checked: boolean): void {
  if (checked) {
    if (!selectedModels.value.includes(name)) selectedModels.value = [...selectedModels.value, name]
    return
  }
  selectedModels.value = selectedModels.value.filter((item) => item !== name)
}

async function saveKey(): Promise<void> {
  if (!props.tenantId || saving.value) return
  formError.value = ''
  const name = form.name.trim()
  const value = form.value.trim()
  if (!name) {
    formError.value = '请填写密钥名称'
    return
  }
  if (!props.editing && value.length < 8) {
    formError.value = '请填写至少 8 个字符的 API Key'
    return
  }
  if (props.editing && value && value.length < 8) {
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
    const baseUrl = baseUrlLocked.value ? (selectedProvider.value?.baseUrl ?? '') : form.baseUrl.trim()
    if (props.editing) {
      await updateProviderKey(props.tenantId, props.editing.id, {
        name,
        baseUrl,
        models: selectedModels.value,
        enabled: form.enabled,
        version: props.editing.version,
        ...(value ? { value } : {}),
      })
      toast('密钥已保存，并同步到本企业虚拟 Key', 'success')
      emit('saved', true)
    } else {
      await createProviderKey(props.tenantId, {
        provider: form.provider,
        name,
        value,
        baseUrl,
        models: selectedModels.value,
        enabled: form.enabled,
      })
      toast('密钥已添加，本企业可用模型已更新', 'success')
      emit('saved', false)
    }
  } catch (e) {
    formError.value = errText(e)
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <Modal
    :open="open"
    :title="editing ? `编辑密钥「${editing.name}」` : '添加供应商密钥'"
    width="600px"
    @close="emit('close')"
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
      <button class="btn" type="button" @click="emit('close')">取消</button>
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
</template>
