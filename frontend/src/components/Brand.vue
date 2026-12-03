<script setup lang="ts">
import { computed } from 'vue'
import { session } from '../session'
import { workspaceFor } from '../api'
const business = computed(() => session.value && session.value.role !== 'READER')
const destination = computed(() => business.value ? workspaceFor(session.value!.role) : '/')
</script>
<template>
  <RouterLink class="brand" :to="destination" :aria-label="business ? '返回工作台' : '时宜首页'">
    <img class="brand-mark" src="/brand/shiyi-symbol.svg" alt="" width="36" height="36" />
    <span class="brand-name">时宜</span>
    <small class="brand-subtitle">校园空间与服务预约</small>
  </RouterLink>
</template>
<style scoped>
.brand { color: var(--night-ink, #17191c); gap: 10px; }
.brand-mark { display: block; width: 36px; height: 36px; object-fit: contain; flex: none; }
.brand-name { font-weight: 600; letter-spacing: .06em; }
.brand-subtitle { font-size: 12px; font-weight: 400; color: var(--muted); border-left: 1px solid var(--line); padding-left: 14px; margin-left: 3px; letter-spacing: 0; }
@media(max-width:1150px) { .brand-subtitle { display: none; } }
@media(max-width:760px) { .brand { gap: 7px; } .brand-mark { width: 32px; height: 32px; } }
</style>
