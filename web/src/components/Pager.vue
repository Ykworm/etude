<script setup lang="ts">
import { computed } from 'vue'
import type { PageInfo } from '../console'

const props = defineProps<{ page: PageInfo }>()
const emit = defineEmits<{ (e: 'change', page: number): void }>()

const totalPages = computed(() => Math.max(1, Math.ceil(props.page.total / props.page.pageSize)))
</script>

<template>
  <div class="pager">
    <span class="muted small">共 {{ page.total }} 条</span>
    <div class="pager-btns">
      <button class="btn btn-sm" type="button" :disabled="page.page <= 1" @click="emit('change', page.page - 1)">
        上一页
      </button>
      <span class="small">第 {{ page.page }} / {{ totalPages }} 页</span>
      <button
        class="btn btn-sm"
        type="button"
        :disabled="page.page >= totalPages"
        @click="emit('change', page.page + 1)"
      >
        下一页
      </button>
    </div>
  </div>
</template>
