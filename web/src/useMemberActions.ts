import { computed, reactive, ref } from 'vue'
import { api, session } from './api'
import { confirmDialog, toast } from './feedback'
import {
  errText,
  newIdempotencyKey,
  type Department,
  type DepartmentList,
  type Member,
} from './console'

export interface RotateResultState {
  memberName: string
  keyName: string
  value: string
  rotatedAt: string
}

export interface MoveState {
  open: boolean
  member: Member | null
  deptId: string
  error: string
  saving: boolean
}

/** 成员行内操作 / 详情操作共用的一套逻辑：停用、启用、轮换 Key、调整部门。 */
export function useMemberActions(onChanged: () => void | Promise<void>) {
  const tenantId = computed(() => session.user?.enterpriseId ?? '')
  const busyId = ref<string | null>(null)
  const rotateResult = ref<RotateResultState | null>(null)
  const moveState = reactive<MoveState>({
    open: false,
    member: null,
    deptId: '',
    error: '',
    saving: false,
  })
  const moveDepartments = ref<Department[]>([])
  const moveLoading = ref(false)

  function idemHeaders(): Record<string, string> {
    return { 'Idempotency-Key': newIdempotencyKey() }
  }

  async function runAction(member: Member, action: string): Promise<boolean> {
    if (!tenantId.value || busyId.value) return false
    busyId.value = member.id
    try {
      await api<Member>(`/api/tenants/${tenantId.value}/members/${member.id}/${action}`, {
        method: 'POST',
        headers: idemHeaders(),
      })
      return true
    } catch (e) {
      toast(errText(e), 'error')
      return false
    } finally {
      busyId.value = null
      await onChanged()
    }
  }

  async function deactivate(member: Member): Promise<void> {
    const finishing = member.status === '停用中'
    const ok = await confirmDialog(
      finishing
        ? {
            title: `完成停用「${member.name}」？`,
            message: '这一步会删除该成员在模型网关里的虚拟 Key，删除成功后状态变为「已停用」。',
            confirmText: '删除 Key 并完成',
            danger: true,
          }
        : {
            title: `停用成员「${member.name}」？`,
            message: '停用后该成员立即无法登录，也无法再调用模型。',
            sub: '确认后状态变为「停用中」，删除虚拟 Key 成功后自动变成「已停用」。',
            confirmText: '确认停用',
            danger: true,
          },
    )
    if (!ok) return
    const success = await runAction(member, 'deactivate')
    if (success) {
      toast(finishing ? `已完成停用「${member.name}」` : `已停用「${member.name}」`, 'success')
    }
  }

  async function activate(member: Member): Promise<void> {
    const ok = await confirmDialog({
      title: `启用成员「${member.name}」？`,
      message: '启用后会重新开通虚拟 Key，该成员可再次登录并调用模型。',
      confirmText: '启用',
    })
    if (!ok) return
    const success = await runAction(member, 'activate')
    if (success) toast(`已启用「${member.name}」，虚拟 Key 重新开通`, 'success')
  }

  async function rotate(member: Member): Promise<void> {
    const ok = await confirmDialog({
      title: `轮换「${member.name}」的虚拟 Key？`,
      message: '旧 Key 立即失效，客户端会在下次登录时拿到新 Key。',
      sub: `Key 名：${member.virtualKey?.name ?? '—'}`,
      confirmText: '轮换',
    })
    if (!ok) return
    if (!tenantId.value || busyId.value) return
    busyId.value = member.id
    try {
      const res = await api<Member>(
        `/api/tenants/${tenantId.value}/members/${member.id}/rotate-key`,
        { method: 'POST', headers: idemHeaders() },
      )
      const vk = res.virtualKey
      if (vk?.value) {
        rotateResult.value = {
          memberName: res.name,
          keyName: vk.name,
          value: vk.value,
          rotatedAt: vk.rotatedAt ?? '',
        }
      }
      toast('虚拟 Key 已轮换', 'success')
    } catch (e) {
      toast(errText(e), 'error')
    } finally {
      busyId.value = null
      await onChanged()
    }
  }

  async function openMove(member: Member): Promise<void> {
    moveState.member = member
    moveState.deptId = member.deptId ?? ''
    moveState.error = ''
    moveState.saving = false
    moveState.open = true
    if (!moveDepartments.value.length && tenantId.value) {
      moveLoading.value = true
      try {
        const res = await api<DepartmentList>(`/api/tenants/${tenantId.value}/departments`)
        moveDepartments.value = res.items
      } catch (e) {
        moveState.error = errText(e)
      } finally {
        moveLoading.value = false
      }
    }
  }

  function closeMove(): void {
    moveState.open = false
    moveState.member = null
    moveState.error = ''
  }

  function setMoveDept(deptId: string): void {
    moveState.deptId = deptId
    moveState.error = ''
  }

  async function submitMove(): Promise<void> {
    const member = moveState.member
    if (!member || !tenantId.value || moveState.saving) return
    moveState.error = ''
    if (!moveState.deptId) {
      moveState.error = '请选择目标部门'
      return
    }
    if (member.deptId === moveState.deptId) {
      moveState.error = '目标部门与当前部门相同'
      return
    }
    moveState.saving = true
    try {
      const body: Record<string, unknown> = { deptId: moveState.deptId }
      if (typeof member.version === 'number') body.version = member.version
      await api<Member>(`/api/tenants/${tenantId.value}/members/${member.id}/department`, {
        method: 'POST',
        headers: idemHeaders(),
        body: JSON.stringify(body),
      })
      const target = moveDepartments.value.find((d) => d.id === moveState.deptId)
      toast(`已调整到 ${target?.name ?? '新部门'}`, 'success')
      closeMove()
      await onChanged()
    } catch (e) {
      moveState.error = errText(e)
    } finally {
      moveState.saving = false
    }
  }

  function closeRotateResult(): void {
    rotateResult.value = null
  }

  return {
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
  }
}
