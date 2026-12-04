<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute } from 'vue-router'
import { useMobileBarHeight } from '../mobile'
import LumenIcon from './ui/LumenIcon.vue'
const route = useRoute()
const navigation = ref<HTMLElement>()
useMobileBarHeight(navigation, '--mobile-tabs-height')
const active = computed(() => {
  if (route.path === '/') return '/'
  if (route.path === '/libraries' || route.path.startsWith('/library/')) return '/libraries'
  if (route.path === '/reader/timetable' && route.query.returnTo === '/reader') return '/reader'
  if (route.path === '/reader/study' || route.path === '/reader/timetable' || /^\/reader\/(groups|recruitments)\//.test(route.path)) return '/reader/study'
  return '/reader'
})
const items = [
  { to: '/', label: '首页', icon: 'home' },
  { to: '/libraries', label: '找座位', icon: 'seat' },
  { to: '/reader/study', label: '学习组队', icon: 'users' },
  { to: '/reader', label: '我的安排', icon: 'calendar' },
]
</script>

<template>
  <nav ref="navigation" class="mobile-bottom-nav campus-tabs" aria-label="手机主导航">
    <RouterLink v-for="item in items" :key="item.to" v-slot="{ href, navigate }" :to="item.to" custom>
      <a :href="href" :aria-current="route.path === item.to ? 'page' : active === item.to ? 'location' : undefined" @click="navigate">
        <span><LumenIcon :name="item.icon" /></span>{{ item.label }}
      </a>
    </RouterLink>
  </nav>
</template>

<style scoped>
@media (max-width: 760px) {
  .campus-tabs { grid-template-columns: repeat(4,minmax(0,1fr)); }
  .campus-tabs a { -webkit-tap-highlight-color: transparent; line-height: 1.25; }
  .campus-tabs a > span { display: grid; place-items: center; width: 44px; height: 25px; border-radius: 10px; }
  .campus-tabs a[aria-current] > span { background: var(--action-soft-bg); }
  .campus-tabs a[aria-current] svg { stroke-width: 2; }
  .campus-tabs a:active > span { background: var(--surface); }
}
</style>
