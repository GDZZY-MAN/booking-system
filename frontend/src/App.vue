<script setup lang="ts">
import { useRoute } from 'vue-router'
import { computed, watch } from 'vue'
import { refreshSession } from './session'
import ReaderInboxLink from './components/ReaderInboxLink.vue'

import MobileNavigation from './components/MobileNavigation.vue'
import { useMobileKeyboard } from './mobile'
import CloudTransition from './components/CloudTransition.vue'
import { cloudTransition } from './cloudNavigation'
const route = useRoute()
const keyboardOffset = useMobileKeyboard()
const hasTabs = computed(() => ['/', '/libraries', '/services', '/reader/study', '/reader'].includes(route.path))
const readerArea = computed(() => ['/', '/welcome', '/libraries', '/services'].includes(route.path) || /^\/(reader(?:\/|$)|library\/|s\/|queue\/)/.test(route.path))

watch(() => route.path, () => { void refreshSession() }, { immediate: true })
</script>

<template>
  <div class="app-shell" :class="{ 'reader-area': readerArea, 'has-mobile-tabs': hasTabs, 'keyboard-open': keyboardOffset > 140 }" :style="{ '--keyboard-offset': keyboardOffset + 'px' }" :aria-busy="cloudTransition.visible">

  <a class="skip-link" href="#main">跳到主要内容</a>
  <RouterView :key="route.path" />
  <ReaderInboxLink v-if="route.path !== '/welcome'" />
  <MobileNavigation v-if="hasTabs" />
  </div>
  <CloudTransition />
</template>
