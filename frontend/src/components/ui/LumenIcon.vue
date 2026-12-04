<script setup lang="ts">
defineProps<{ name: string }>()
const paths: Record<string, string> = {
  home: 'm3 10 9-7 9 7M5 9v12h14V9M9 21v-7h6v7',
  library: 'm3 8 9-5 9 5H3Zm2 11h14M3 21h18M6 10v7m4-7v7m4-7v7m4-7v7',
  sliders: 'M3 7h10m4 0h4M3 17h4m4 0h10M13 4v6M8 14v6',
  arrow: 'M4 12h15m-6-6 6 6-6 6',
  layers: 'm3 7 9-5 9 5-9 5-9-5Zm0 5 9 5 9-5M3 17l9 5 9-5',
  seat: 'M6 11h12v7H6zM9 11V4h6v7M7 18v3m10-3v3',
  shop: 'm3 10 3-6h12l3 6H3Zm1 0v11h16V10M9 21v-7h6v7',
  calendar: 'M5 5h14a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2Zm3-2v4m8-4v4M3 11h18m-13 5h3',
  users: 'M12.5 8a3.5 3.5 0 1 1-7 0 3.5 3.5 0 0 1 7 0ZM2 21c0-4 3-6 7-6s7 2 7 6M17 5a3 3 0 0 1 0 6m1 4c3 1 4 3 4 6',
  check: 'm5 12 4 4L19 6',
  clock: 'M21 12a9 9 0 1 1-18 0 9 9 0 0 1 18 0ZM12 7v5l4 2',
  pin: 'M19 10c0 5-7 11-7 11S5 15 5 10a7 7 0 0 1 14 0Zm-4 0a3 3 0 1 1-6 0 3 3 0 0 1 6 0Z',
  chevron: 'm9 5 7 7-7 7',
}
</script>
<template><svg class="lumen-icon" viewBox="0 0 24 24" fill="none" aria-hidden="true"><path :d="paths[name] || paths.calendar" /></svg></template>
<style>.lumen-icon { width: 22px; height: 22px; flex: none; stroke: currentColor; stroke-width: 1.65; stroke-linecap: round; stroke-linejoin: round; }</style>
