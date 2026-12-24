<script setup lang="ts">
import FeedbackHost from './components/FeedbackHost.vue'
</script>

<template>
  <RouterView :key="$route.fullPath" />
  <FeedbackHost />
</template>
