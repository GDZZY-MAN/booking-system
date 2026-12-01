<script setup lang="ts">
import { useRoute } from 'vue-router'
const route = useRoute()
const items = [
  { to: '/', label: '首页', path: 'M3 10 12 3l9 7M5 9v12h5v-7h4v7h5V9' },
  { to: '/libraries', label: '找座位', path: 'M5 13h14v6H5zM7 13V4h10v9M7 19v3m10-3v3M9 8h6' },
  { to: '/services', label: '约服务', path: 'M3 9h18l-3-6H6L3 9Zm2 0v12h14V9M9 21v-7h6v7' },
  { to: '/reader/study', label: '学习搭子', path: 'M9 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8Zm8 1a3 3 0 1 0 0-6M2 21v-2a7 7 0 0 1 14 0v2m2-7a6 6 0 0 1 4 6v1' },
  { to: '/reader', label: '我的安排', path: 'M4 5h16v16H4zM8 2v6m8-6v6M4 10h16m-12 5 3 3 5-5' },
]
</script>
<template>
  <nav class="mobile-bottom-nav" aria-label="手机主导航">
    <RouterLink v-for="item in items" :key="item.to" :to="item.to" :aria-current="route.path === item.to ? 'page' : undefined">
      <svg viewBox="0 0 24 24" fill="none" aria-hidden="true"><path :d="item.path" /></svg>
      <span>{{ item.label }}</span>
    </RouterLink>
  </nav>
</template>
