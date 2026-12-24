<script setup lang="ts">
import { reactive, ref, watch } from 'vue'
import Modal from '../Modal.vue'
import { patchDepartmentQuota } from '../../api/models'
import {
  currentPeriod,
  errText,
  fmtTokens,
  type DepartmentQuotaItem,
  type EnterpriseQuota,
} from '../../console'
import { toast } from '../../feedback'

const props = defineProps<{
  open: boolean
  tenantId: string
  target: DepartmentQuotaItem | null
  enterpriseQuota: EnterpriseQuota | null
  enterpriseUnset: boolean
}>()

const emit = defineEmits<{
  close: []
  saved: []
}>()

const saving = ref(false)
const formError = ref('')
const form = reactive({ wan: '' })

watch(
  () => [props.open, props.target?.id] as const,
  ([isOpen]) => {
    if (!isOpen || !props.target) return
    form.wan = props.target.tokenQuota > 0 ? String(Math.round(props.target.tokenQuota / 10000)) : ''
    formError.value = ''
  },
)

async function saveDeptQuota(): Promise<void> {
  if (!props.tenantId || !props.target || saving.value) return
  formError.value = ''
  const raw = form.wan.trim()
  if (!/^[1-9][0-9]*$/.test(raw)) {
    formError.value = '请输入大于 0 的整数万令牌额度'
    return
  }
  const wan = Number.parseInt(raw, 10)
  const tokenQuota = wan * 10000
  const target = props.target
  if (tokenQuota < target.usedTokens) {
    formError.value = `额度不能低于本月已用（${fmtTokens(target.usedTokens)} 令牌）`
    return
  }
  if (!props.enterpriseUnset && props.enterpriseQuota) {
    const allocatedOthers = props.enterpriseQuota.departmentQuotaTotal - target.tokenQuota
    const remainForDept = props.enterpriseQuota.tokenQuota - allocatedOthers
    if (tokenQuota > remainForDept) {
      formError.value = `超出企业总额度：扣除其他部门后，最多还能分配 ${fmtTokens(Math.max(0, remainForDept))} 令牌`
      return
    }
  }
  saving.value = true
  try {
    await patchDepartmentQuota(
      props.tenantId,
      target.id,
      tokenQuota,
      target.period || currentPeriod(),
      target.version,
    )
    toast(`已将「${target.deptName}」月度额度调整为 ${wan} 万令牌`, 'success')
    emit('saved')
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
    :title="target ? `调整「${target.deptName}」的月度额度` : '调整部门额度'"
    width="460px"
    @close="emit('close')"
  >
    <label class="field">
      <span>月度令牌额度（万） <b class="req">*</b></span>
      <input v-model="form.wan" class="input" inputmode="numeric" placeholder="例如：6000" />
    </label>
    <p class="form-hint">
      周期 {{ target?.period || currentPeriod() }}；本月已用
      {{ target ? fmtTokens(target.usedTokens) : '0' }} 令牌，额度不能低于本月已用。
    </p>
    <p v-if="formError" class="form-error">{{ formError }}</p>
    <template #footer>
      <button class="btn" type="button" @click="emit('close')">取消</button>
      <button class="btn btn-primary" type="button" :disabled="saving" @click="saveDeptQuota">
        {{ saving ? '保存中…' : '保存' }}
      </button>
    </template>
  </Modal>
</template>
