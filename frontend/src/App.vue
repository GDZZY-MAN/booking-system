<script setup lang="ts">
import { useRoute } from 'vue-router'
import { computed, watch } from 'vue'
import { refreshSession } from './session'
import ReaderInboxLink from './components/ReaderInboxLink.vue'
import BackgroundShell from './components/BackgroundShell.vue'
import MobileNavigation from './components/MobileNavigation.vue'
import { useMobileKeyboard } from './mobile'
const route = useRoute()
const keyboardOffset = useMobileKeyboard()
const hasTabs = computed(() => ['/', '/libraries', '/services', '/reader'].includes(route.path))
const background = computed(() => route.meta.background ?? 'detail')
watch(() => route.path, () => { void refreshSession() }, { immediate: true })
</script>

<template>
  <div class="app-shell" :class="{ 'has-mobile-tabs': hasTabs, 'keyboard-open': keyboardOffset > 140 }" :style="{ '--keyboard-offset': keyboardOffset + 'px' }">
  <BackgroundShell :mode="background" />
  <a class="skip-link" href="#main">跳到主要内容</a>
  <RouterView :key="route.path" />
  <ReaderInboxLink />
  <MobileNavigation v-if="hasTabs" />
  </div>
</template>
