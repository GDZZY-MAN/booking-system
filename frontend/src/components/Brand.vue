<script setup lang="ts">
import LumenIcon from './ui/LumenIcon.vue'
</script>
<template>
  <RouterLink class="brand" to="/" aria-label="有约首页"><span class="brand-mark"><LumenIcon name="layers" /></span><span>有约<span class="brand-period">.</span></span><small class="brand-subtitle">校园空间与服务预约</small></RouterLink>
</template>
<style scoped>
.brand-mark{display:grid;place-items:center;width:36px;height:36px;border-radius:11px;background:linear-gradient(145deg,#9a8cff,#6f5cff);color:white;box-shadow:0 6px 14px #6f5cff24;flex:none}.brand-mark :deep(svg){width:22px;height:22px}.brand-subtitle{font-size:12px;font-weight:400;color:var(--muted);border-left:1px solid var(--line);padding-left:14px;margin-left:3px;letter-spacing:0}
@media(max-width:1150px){.brand-subtitle{display:none}}@media(max-width:760px){.brand-mark{width:32px;height:32px}.brand-mark :deep(svg){width:19px;height:19px}}
</style>
