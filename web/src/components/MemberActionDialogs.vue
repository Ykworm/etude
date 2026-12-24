<script setup lang="ts">
import { computed } from 'vue'
import Modal from './Modal.vue'
import { copyText, type Department } from '../console'
import { toast } from '../feedback'
import type { MoveState, RotateResultState } from '../useMemberActions'

const props = defineProps<{
  rotateResult: RotateResultState | null
  moveState: MoveState
  moveDepartments: Department[]
  moveLoading: boolean
}>()

const emit = defineEmits<{
  (e: 'closeRotate'): void
  (e: 'closeMove'): void
  (e: 'submitMove'): void
  (e: 'updateDeptId', value: string): void
}>()

const moveTitle = computed(() =>
  props.moveState.member ? `调整「${props.moveState.member.name}」的部门` : '调整部门',
)

async function copyValue(): Promise<void> {
  if (!props.rotateResult) return
  if (await copyText(props.rotateResult.value)) {
    toast('新 Key 已复制到剪贴板', 'success')
  } else {
    toast('复制失败，请手动选中复制', 'warning')
  }
}

function onDeptChange(event: Event): void {
  emit('updateDeptId', (event.target as HTMLSelectElement).value)
}
</script>

<template>
  <Modal :open="!!rotateResult" title="虚拟 Key 已轮换" width="560px" @close="emit('closeRotate')">
    <template v-if="rotateResult">
      <div class="banner warn">
        新 Key 明文只显示这一次，请立即复制并交给成员；关闭后无法再次查看，遗失只能在列表里再次「轮换 Key」。
      </div>
      <div class="field">
        <span>成员</span>
        <div class="static-value">{{ rotateResult.memberName }}</div>
      </div>
      <div class="field">
        <span>Key 名</span>
        <div class="static-value mono">{{ rotateResult.keyName }}</div>
      </div>
      <div class="field">
        <span>新 Key 明文</span>
        <div class="secret-row">
          <code class="secret-code">{{ rotateResult.value }}</code>
          <button class="btn btn-sm" type="button" @click="copyValue">复制</button>
        </div>
      </div>
      <p class="sub">轮换时间：{{ rotateResult.rotatedAt || '—' }}</p>
    </template>
    <template #footer>
      <button class="btn btn-primary" type="button" @click="emit('closeRotate')">我已保存</button>
    </template>
  </Modal>

  <Modal :open="moveState.open" :title="moveTitle" width="460px" @close="emit('closeMove')">
    <template v-if="moveState.member">
      <div class="field">
        <span>当前部门</span>
        <div class="static-value">{{ moveState.member.deptName || '未分配部门' }}</div>
      </div>
      <label class="field">
        <span>调整为 <b class="req">*</b></span>
        <select
          class="select"
          :value="moveState.deptId"
          :disabled="moveLoading"
          @change="onDeptChange"
        >
          <option value="" disabled>请选择目标部门</option>
          <option v-for="d in moveDepartments" :key="d.id" :value="d.id">{{ d.name }}</option>
        </select>
      </label>
      <p class="form-hint">调整部门会同步更新成员在网关里的 Team 归属，额度按新部门计算。</p>
      <p v-if="moveLoading" class="sub">部门列表加载中…</p>
      <p v-if="moveState.error" class="form-error">{{ moveState.error }}</p>
    </template>
    <template #footer>
      <button class="btn" type="button" @click="emit('closeMove')">取消</button>
      <button
        class="btn btn-primary"
        type="button"
        :disabled="moveState.saving || moveLoading"
        @click="emit('submitMove')"
      >
        {{ moveState.saving ? '保存中…' : '保存' }}
      </button>
    </template>
  </Modal>
</template>
