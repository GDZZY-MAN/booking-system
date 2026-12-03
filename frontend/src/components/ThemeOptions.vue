<script setup lang="ts">
import { currentTheme, setTheme, themeChoices, type ThemeId } from '../theme'
function choose(id: ThemeId, event: MouseEvent) {
  setTheme(id)
  const menu = (event.currentTarget as HTMLElement).closest('details')
  if (menu) {
    menu.open = false
    menu.querySelector('summary')?.focus({ preventScroll: true })
  }
}
</script>
<template>
  <div class="appearance-options" role="group" aria-label="选择主题配色">
    <span class="appearance-options-label">主题配色</span>
    <button v-for="theme in themeChoices" :key="theme.id" type="button" class="appearance-choice" :aria-pressed="currentTheme === theme.id" @click="choose(theme.id, $event)">
      <span class="appearance-swatches" aria-hidden="true"><i v-for="color in theme.colors" :key="color" :style="{ backgroundColor: color }"></i></span>
      <span>{{ theme.name }}</span><span v-if="currentTheme === theme.id" class="appearance-selected" aria-hidden="true">✓</span>
    </button>
  </div>
</template>
<style scoped>
.appearance-options { min-width: 0; width: 100%; padding: 5px; }
.appearance-options-label { display: block; padding: 7px 10px; color: var(--muted); font-size: 12px; font-weight: 500; }
.appearance-choice { display: flex; align-items: center; gap: 8px; width: 100%; min-height: 44px; padding: 10px; border: 0; border-radius: 8px; background: transparent; color: var(--ink2); text-align: left; font-size: 13px; font-weight: 500; cursor: pointer; }
.appearance-choice:hover { background: var(--soft); }
.appearance-choice[aria-pressed='true'] { color: var(--accent); background: var(--soft); }
.appearance-swatches { display: flex; gap: 3px; flex: none; }
.appearance-swatches i { display: block; width: 10px; height: 10px; border-radius: 50%; border: 1px solid var(--night-line-7, #17161d12); }
.appearance-selected { margin-left: auto; font-size: 16px; }
.appearance-options:focus-within { outline: none; }
</style>
