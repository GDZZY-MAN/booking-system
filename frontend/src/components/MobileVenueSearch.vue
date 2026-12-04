<script setup lang="ts">
import { ref } from 'vue'
const query = defineModel<string>({ required: true })
defineEmits<{ search: [] }>()
const input = ref<HTMLInputElement>()
function clear() {
  query.value = ''
  input.value?.focus()
}
</script>

<template>
  <form class="venue-search" role="search" @submit.prevent="$emit('search')">
    <button type="submit" aria-label="搜索场馆">
      <svg viewBox="0 0 24 24" fill="none" aria-hidden="true"><circle cx="10.5" cy="10.5" r="6.75"/><path d="m16 16 4.5 4.5"/></svg>
    </button>
    <input ref="input" v-model="query" aria-label="搜索预约场馆" type="search" maxlength="120" enterkeyhint="search" placeholder="找图书馆、自习室、研讨间" />
    <button v-if="query" type="button" aria-label="清空搜索" @click="clear">
      <svg viewBox="0 0 24 24" fill="none" aria-hidden="true"><circle cx="12" cy="12" r="8.5"/><path d="m9 9 6 6m0-6-6 6"/></svg>
    </button>
  </form>
</template>

<style scoped>
.venue-search { display: flex; align-items: center; min-width: 0; margin: 0; border: 1px solid var(--line); border-radius: 14px; background: var(--field); }
.venue-search:focus-within { outline: 2px solid var(--focus); outline-offset: 1px; }
.venue-search button { display: grid; place-items: center; flex: none; width: 44px; height: 46px; padding: 0; border: 0; border-radius: 12px; background: transparent; color: var(--muted); cursor: pointer; }
.venue-search svg { width: 20px; height: 20px; stroke: currentColor; stroke-width: 1.8; stroke-linecap: round; }
.venue-search input[type=search] { flex: 1; width: 0; min-width: 0; min-height: 46px; padding: 0 6px 0 0; border: 0; box-shadow: none; outline: none; background: transparent; color: var(--ink); font: inherit; font-size: 1rem; }
.venue-search input::placeholder { color: var(--muted); opacity: 1; }
.venue-search input::-webkit-search-cancel-button { display: none; }
</style>
