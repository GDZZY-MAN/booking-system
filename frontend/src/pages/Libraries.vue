<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import { onBeforeRouteLeave, useRoute } from 'vue-router'
import { api, message } from '../api'
import type { Venue } from '../library'
import SiteHeader from '../components/SiteHeader.vue'
import MobileVenueList from '../components/MobileVenueList.vue'
import MobileVenueSearch from '../components/MobileVenueSearch.vue'
import MobileVenueFilters from '../components/MobileVenueFilters.vue'
import { spaceTypes, quietLevels } from '../campus'
import { minutesLabel } from '../library'
import { useMobile } from '../mobile'
const mobile = useMobile()
const route = useRoute()
const venues = ref<Venue[]>([])
const loading = ref(true)
const error = ref('')
const savedFilters = (() => { try { return JSON.parse(sessionStorage.getItem('shiyi.venue-filters') || '{}') || {} } catch { return {} } })()
const kind = ref(savedFilters.kind || ''), query = ref(typeof route.query.q === 'string' ? route.query.q : savedFilters.query || '')
const power = ref(savedFilters.power === true), windowSeat = ref(savedFilters.windowSeat === true)
watch([kind, query, power, windowSeat], () => {
  try { sessionStorage.setItem('shiyi.venue-filters', JSON.stringify({ kind: kind.value, query: query.value, power: power.value, windowSeat: windowSeat.value })) } catch {}
}, { flush: 'sync' })
const resultsHeading = ref<HTMLElement>()
onBeforeRouteLeave(to => {
  if (!to.path.startsWith('/library/')) return
  try { sessionStorage.setItem('shiyi.venue-scroll', String(window.scrollY)) } catch {}
})
const filtered = computed(() => {
  const keyword = query.value.trim().toLowerCase()
  return venues.value.filter(venue => (!kind.value || venue.spaceType === kind.value)
  && (!power.value || venue.powerCount > 0) && (!windowSeat.value || venue.windowCount > 0)
  && [venue.name, venue.description, venue.address, spaceTypes[venue.spaceType]].join(' ').toLowerCase().includes(keyword))
})
function clearFilters() {
  query.value = kind.value = ''
  power.value = windowSeat.value = false
}
async function load() {
  loading.value = true
  error.value = ''
  try { venues.value = await api<Venue[]>('/public/libraries') }
  catch (issue) { error.value = message(issue) }
  finally {
    loading.value = false
    await nextTick()
    let position = 0
    try {
      position = Number(sessionStorage.getItem('shiyi.venue-scroll')) || 0
      sessionStorage.removeItem('shiyi.venue-scroll')
    } catch {}
    if (position > 0) requestAnimationFrame(() => window.scrollTo({ top: position, behavior: 'instant' }))
  }
}
void load()
</script>
<template>
  <SiteHeader show-home />
  <main id="main" class="content-width page-space directory-page">
    <template v-if="mobile">
      <h1 class="directory-title">找座位</h1>
      <div class="directory-tools">
        <MobileVenueSearch v-model="query" @search="resultsHeading?.focus()" />
        <MobileVenueFilters v-model:kind="kind" v-model:power="power" v-model:window-seat="windowSeat" />
      </div>
      <div class="directory-count">
        <h2 ref="resultsHeading" tabindex="-1">{{ kind ? spaceTypes[kind as keyof typeof spaceTypes] : '全部场馆' }}</h2>
        <span v-if="!loading && !error" role="status">{{ filtered.length }} 处空间</span>
      </div>
      <p v-if="loading" role="status">正在查找场馆…</p>
      <div v-else-if="error" class="notice error" role="alert">{{ error }} <button class="text-button" @click="load">重试</button></div>
      <MobileVenueList v-else-if="filtered.length" :venues="filtered" facilities />
      <div v-else class="panel directory-empty" role="status">
        <h2>{{ venues.length ? '没有符合条件的场馆' : '暂无开放预约的场馆' }}</h2>
        <button v-if="venues.length" class="text-button" @click="clearFilters">清除搜索和筛选</button>
        <RouterLink v-else to="/admin/login">平台管理员登录</RouterLink>
      </div>
    </template>
    <template v-else>
    <div class="campus-page-heading"><p class="campus-eyebrow">空间预约</p><h1>找座位</h1><p class="muted">查看场馆设施与开放时间，进入场馆后选择时段和座位。</p></div>
    <div class="discovery-filters panel"><label class="directory-search">查找空间<input v-model="query" type="search" placeholder="搜索空间名称、介绍或地点" /></label>
      <details class="directory-more" :open="!mobile"><summary class="mobile-only directory-filter-toggle">筛选空间 <span>{{ [!!kind, power, windowSeat].filter(Boolean).length || '不限' }} · 展开⌄</span></summary><div class="directory-extra">
      <label>空间类型<select v-model="kind"><option value="">全部空间</option><option v-for="(label, key) in spaceTypes" :key="key" :value="key">{{ label }}</option></select></label>
      <div class="discovery-preferences"><label class="check"><input v-model="power" type="checkbox" /> 场馆有插座</label><label class="check"><input v-model="windowSeat" type="checkbox" /> 场馆有靠窗座位</label></div>
      </div></details></div>
    <p v-if="!loading && !error && venues.length" class="muted" role="status">找到 {{ filtered.length }} / {{ venues.length }} 处空间。这里筛选场馆设施，未勾选表示不限。进入场馆选择时段后，可筛选具体座位。</p>
    <p v-if="loading" role="status">正在查找开放的场所…</p>
    <p v-else-if="error" class="notice error" role="alert">{{ error }} <button class="text-button" @click="load">重试</button></p>
    <div v-else-if="!venues.length" class="panel"><h2>暂无开放预约的空间</h2>
      <p class="muted">场馆发布后会显示在这里。</p><RouterLink to="/admin/login">平台管理员登录</RouterLink></div>
    <div v-else-if="!filtered.length" class="panel"><h2>暂未找到符合偏好的空间</h2><p class="muted">试试其他空间类型，或取消部分筛选条件。</p><button class="text-button" @click="clearFilters">清除搜索和筛选</button></div>
    <div v-else class="venue-grid">
      <RouterLink v-for="venue in filtered" :key="venue.slug" :to="'/library/' + venue.slug" class="panel venue-card discovery-card">
        <img :src="venue.cover || '/space-default.svg'" class="venue-cover" loading="lazy" alt="" />
        <span class="discovery-category">{{ spaceTypes[venue.spaceType] }} · 开放预约</span><h2>{{ venue.name }}</h2><p class="muted preserve-lines">{{ venue.description }}</p>
        <p class="discovery-location">{{ venue.address || '地点由管理员补充' }}</p>
        <div class="discovery-facts"><span>{{ quietLevels[venue.quietLevel] }}</span><span>{{ venue.floors ? venue.floors + ' 楼' : '楼层待补充' }}</span><span>{{ venue.seatCount }} 座（场馆总数）</span><span>插座 {{ venue.powerCount }} · 靠窗 {{ venue.windowCount }}</span></div>
        <p>{{ minutesLabel(venue.openMinute) }}–{{ minutesLabel(venue.closeMinute) }} · 每时段 {{ venue.slotMinutes }} 分钟</p>
        <span class="button button-dark">选择时段与座位</span>
      </RouterLink>
    </div>
    </template>
  </main>
</template>

<style scoped>
@media (max-width: 760px) {
  .directory-title { margin: 0 0 14px; color: var(--ink); letter-spacing: -.045em; }
  .directory-tools { display: grid; grid-template-columns: minmax(0,1fr) auto; gap: 8px; }
  .directory-count { display: flex; align-items: baseline; justify-content: space-between; gap: 8px; margin: 24px 0 12px; }
  .directory-count h2 { margin: 0; font-size: 1.15rem; }
  .directory-count span { font-size: .82rem; color: var(--muted); }
  .directory-empty { text-align: center; }
  .directory-empty a { display: inline-flex; align-items: center; min-height: 44px; }
}
</style>
