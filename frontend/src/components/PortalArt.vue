<script setup lang="ts">
defineProps<{ kind: 'seat' | 'shop' | 'partners' | 'calendar' }>()
</script>

<template>
  <svg class="portal-illustration" viewBox="0 0 240 180" fill="none" aria-hidden="true">
    <g v-if="kind === 'seat'" transform="translate(30 31) rotate(-13 90 60)">
      <rect width="180" height="120" rx="20" fill="currentColor" fill-opacity=".05" stroke="currentColor" stroke-opacity=".35" />
      <g v-for="row in 3" :key="row"><rect v-for="col in 3" :key="col" :x="17 + (col - 1) * 52" :y="16 + (row - 1) * 31" width="43" height="21" rx="5" :fill="row === 2 && col === 2 ? 'currentColor' : 'white'" :fill-opacity="row === 2 && col === 2 ? .35 : .17" stroke="currentColor" stroke-opacity=".4" /></g>
    </g>
    <g v-else-if="kind === 'shop'" stroke="currentColor" stroke-width="1.8" stroke-linejoin="round">
      <rect x="50" y="29" width="141" height="114" rx="20" transform="rotate(9 120 86)" stroke-opacity=".18" />
      <rect x="34" y="39" width="158" height="115" rx="20" transform="rotate(-8 113 96)" fill="white" fill-opacity=".13" stroke-opacity=".35" />
      <path d="M77 87h71v54H77zM72 87l11-24h58l12 24M98 141v-30h29v30M73 87c0 17 26 17 26 0 0 17 27 17 27 0 0 17 26 17 26 0" stroke-opacity=".6" />
    </g>
    <g v-else-if="kind === 'partners'" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
      <rect x="119" y="30" width="88" height="91" rx="13" fill="white" fill-opacity=".16" stroke-opacity=".4" />
      <path d="M119 55h88M140 22v18M187 22v18" stroke-opacity=".5" />
      <rect v-for="cell in 6" :key="cell" :x="135 + ((cell - 1) % 3) * 21" :y="69 + Math.floor((cell - 1) / 3) * 21" width="12" height="12" rx="3" fill="currentColor" fill-opacity=".17" stroke="none" />
      <circle cx="75" cy="91" r="22" fill="white" fill-opacity=".25" stroke-opacity=".65" /><circle cx="123" cy="109" r="17" fill="white" fill-opacity=".4" stroke-opacity=".65" />
      <path d="M35 155c0-51 79-51 79 0M105 139c23-13 49 2 49 27" stroke-opacity=".65" />
    </g>
    <g v-else transform="translate(30 30) rotate(-10 90 60)">
      <rect width="180" height="123" rx="17" fill="white" fill-opacity=".2" stroke="currentColor" stroke-opacity=".4" />
      <path d="M0 33h180M27 11v10M153 11v10" stroke="currentColor" stroke-opacity=".5" stroke-width="3" />
      <rect x="23" y="51" width="75" height="12" rx="4" fill="currentColor" fill-opacity=".2" /><rect x="62" y="73" width="93" height="12" rx="4" fill="currentColor" fill-opacity=".35" /><rect x="36" y="95" width="59" height="12" rx="4" fill="currentColor" fill-opacity=".2" />
    </g>
  </svg>
</template>

<style scoped>
.portal-illustration { display: block; width: 100%; height: auto; pointer-events: none; }
</style>
