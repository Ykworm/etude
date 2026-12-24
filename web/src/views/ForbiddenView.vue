<script setup lang="ts">
import AppHeader from '../components/AppHeader.vue'
</script>

<template>
  <div>
    <AppHeader />
    <main class="container">
      <div class="card pad forbidden-card">
        <div class="forbidden-icon">!</div>
        <h1>无权限访问企业控制台</h1>
        <p class="sub">成员与组织、登录与同步、企业设置仅主管理员和副管理员可用。</p>
        <RouterLink class="btn btn-primary" to="/projects">返回我的项目</RouterLink>
      </div>
    </main>
  </div>
</template>
