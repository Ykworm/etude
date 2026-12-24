<script setup lang="ts">
import { answerConfirm, feedbackState } from '../feedback'
</script>

<template>
  <div class="toast-host" aria-live="polite">
    <div v-for="t in feedbackState.toasts" :key="t.id" class="toast" :class="t.tone">
      {{ t.message }}
    </div>
  </div>
  <Teleport to="body">
    <div v-if="feedbackState.confirm" class="modal-overlay" @click.self="answerConfirm(false)">
      <div class="modal-card confirm-card" role="alertdialog" aria-modal="true">
        <div class="modal-head">
          <h2 class="modal-title">{{ feedbackState.confirm.title }}</h2>
          <button class="modal-close" type="button" aria-label="关闭" @click="answerConfirm(false)">×</button>
        </div>
        <div class="modal-body">
          <p v-if="feedbackState.confirm.message" class="confirm-msg">{{ feedbackState.confirm.message }}</p>
          <p v-if="feedbackState.confirm.sub" class="confirm-sub">{{ feedbackState.confirm.sub }}</p>
        </div>
        <div class="modal-foot">
          <button class="btn" type="button" @click="answerConfirm(false)">
            {{ feedbackState.confirm.cancelText || '取消' }}
          </button>
          <button
            class="btn"
            :class="feedbackState.confirm.danger ? 'btn-danger' : 'btn-primary'"
            type="button"
            @click="answerConfirm(true)"
          >
            {{ feedbackState.confirm.confirmText || '确定' }}
          </button>
        </div>
      </div>
    </div>
  </Teleport>
</template>
