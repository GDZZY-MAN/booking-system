<script setup lang="ts">
import { useId } from 'vue'
const id = useId().replaceAll(':', '')
</script>
<template>
  <svg class="lumen-mascot" viewBox="0 0 180 180" fill="none" aria-hidden="true">
    <defs><linearGradient :id="id + '-body'" x2="0" y2="1"><stop stop-color="#fff" /><stop offset="1" stop-color="var(--theme-tint-e6eaff, #e6eaff)" /></linearGradient><linearGradient :id="id + '-face'" x2="1" y2="1"><stop stop-color="var(--theme-tint-9a8cff, #9a8cff)" /><stop offset="1" stop-color="var(--theme-tint-5948e8, #5948e8)" /></linearGradient><linearGradient :id="id + '-antenna'"><stop stop-color="#8ce0ff" /><stop offset="1" stop-color="var(--theme-tint-5f7bff, #5f7bff)" /></linearGradient></defs>
    <ellipse cx="90" cy="161" rx="44" ry="7" fill="var(--theme-tint-6f5cff, #6f5cff)" opacity=".18" />
    <path d="M90 33v17" stroke="var(--theme-tint-7561ff, #7561ff)" stroke-width="4" stroke-linecap="round" /><circle cx="90" cy="28" r="8" :fill="`url(#${id}-antenna)`" />
    <rect x="29" y="88" width="19" height="38" rx="9" :fill="`url(#${id}-body)`" transform="rotate(-20 39 107)" /><rect x="132" y="88" width="19" height="38" rx="9" :fill="`url(#${id}-body)`" transform="rotate(20 142 107)" />
    <rect x="43" y="47" width="94" height="94" rx="35" :fill="`url(#${id}-body)`" stroke="white" stroke-width="2" /><rect x="55" y="66" width="70" height="44" rx="21" :fill="`url(#${id}-face)`" /><ellipse cx="76" cy="87" rx="5" ry="7" fill="white" /><ellipse cx="104" cy="87" rx="5" ry="7" fill="white" /><path d="M82 98q8 9 16 0" stroke="white" stroke-width="3" stroke-linecap="round" />
    <rect x="66" y="135" width="18" height="17" rx="8" fill="var(--theme-tint-d9dfff, #d9dfff)" /><rect x="96" y="135" width="18" height="17" rx="8" fill="var(--theme-tint-d9dfff, #d9dfff)" />
    <g transform="translate(116 32) rotate(8)"><rect width="40" height="30" rx="9" fill="white" stroke="var(--theme-tint-e3e0ff, #e3e0ff)" stroke-width="1.5" /><path d="m11 15 5 5 12-12" stroke="#2fb98a" stroke-width="3.4" stroke-linecap="round" stroke-linejoin="round" /></g>
  </svg>
</template>
<style>.lumen-mascot { display: block; flex: none; filter: drop-shadow(0 14px 22px var(--theme-tint-483bb426, #483bb426)); }</style>
