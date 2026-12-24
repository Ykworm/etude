import { reactive } from 'vue'

export type ToastTone = 'success' | 'error' | 'warning' | 'info'

export interface ToastItem {
  id: number
  message: string
  tone: ToastTone
}

export interface ConfirmOptions {
  title: string
  message?: string
  sub?: string
  confirmText?: string
  cancelText?: string
  danger?: boolean
}

interface ConfirmState extends ConfirmOptions {
  resolve: (ok: boolean) => void
}

export const feedbackState = reactive<{
  toasts: ToastItem[]
  confirm: ConfirmState | null
}>({
  toasts: [],
  confirm: null,
})

let toastSeq = 0

export function toast(message: string, tone: ToastTone = 'success'): void {
  const id = ++toastSeq
  feedbackState.toasts.push({ id, message, tone })
  window.setTimeout(() => {
    const idx = feedbackState.toasts.findIndex((t) => t.id === id)
    if (idx >= 0) feedbackState.toasts.splice(idx, 1)
  }, 3200)
}

export function confirmDialog(options: ConfirmOptions): Promise<boolean> {
  // 同一时间只保留一个确认框：新弹窗先把旧的按取消结掉，避免 Promise 永远悬空
  if (feedbackState.confirm) {
    feedbackState.confirm.resolve(false)
  }
  return new Promise<boolean>((resolve) => {
    feedbackState.confirm = { ...options, resolve }
  })
}

export function answerConfirm(ok: boolean): void {
  const current = feedbackState.confirm
  if (!current) return
  feedbackState.confirm = null
  current.resolve(ok)
}
