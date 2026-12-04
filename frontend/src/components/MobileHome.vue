<script setup lang="ts">
import { computed, nextTick, ref } from 'vue'
import { api, message } from '../api'
import { spaceTypes } from '../campus'
import type { Venue } from '../library'
import { currentTheme } from '../theme'
import LumenIcon from './ui/LumenIcon.vue'
import MobileVenueList from './MobileVenueList.vue'
import MobileVenueSearch from './MobileVenueSearch.vue'

const query = ref('')
const results = ref<HTMLElement>()
const spaces = ref<Venue[]>([])
const loading = ref(true)
const error = ref('')
const term = computed(() => query.value.trim().toLowerCase())
const matchedSpaces = computed(() => spaces.value.filter(item =>
  [item.name, item.description, item.address, spaceTypes[item.spaceType]].join(' ').toLowerCase().includes(term.value)))
const directory = computed(() => ({ path: '/libraries', query: term.value ? { q: query.value.trim() } : {} }))

async function load() {
  loading.value = true
  error.value = ''
  try { spaces.value = await api<Venue[]>('/public/libraries') }
  catch (issue) { error.value = message(issue) }
  finally { loading.value = false }
}
async function search() {
  await nextTick()
  results.value?.focus({ preventScroll: true })
  results.value?.scrollIntoView({ block: 'nearest', behavior: matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth' })
}
void load()
</script>

<template>
  <div class="reservation-home">
    <header class="home-intro">
      <h1>约个座，去自习</h1>
      <p>图书馆、自习室座位预约，还能和朋友组队一起约</p>
    </header>
    <MobileVenueSearch v-model="query" @search="search" />

    <RouterLink v-if="!term" class="home-booking" to="/libraries">
      <span class="home-booking-copy"><strong>预约座位</strong><span>选择场馆和时段 <LumenIcon name="arrow" /></span></span>
      <img :src="currentTheme === 'night-purple' ? '/images/reading-room-night.webp' : '/images/reading-room-day.webp'" alt="" width="300" height="180" fetchpriority="high" />
    </RouterLink>

    <nav class="home-shortcuts" aria-label="学习与安排">
      <RouterLink :to="{ path: '/reader/timetable', query: { returnTo: '/reader' } }"><LumenIcon name="calendar" /><strong>我的课表</strong></RouterLink>
      <RouterLink to="/reader"><LumenIcon name="seat" /><strong>我的安排</strong></RouterLink>
      <RouterLink to="/reader/study"><LumenIcon name="users" /><strong>学习组队</strong></RouterLink>
    </nav>

    <section ref="results" class="home-catalog" tabindex="-1" aria-labelledby="catalog-title">
      <div class="section-heading">
        <h2 id="catalog-title">{{ term ? '搜索结果' : '校园空间' }}</h2>
        <RouterLink :to="directory">查看全部<LumenIcon name="chevron" /></RouterLink>
      </div>
      <p v-if="loading" class="catalog-state" role="status">正在加载场馆…</p>
      <div v-else-if="error" class="catalog-state"><p role="alert">{{ error }}</p><button class="button" @click="load">重新加载</button></div>
      <MobileVenueList v-else-if="matchedSpaces.length" :venues="matchedSpaces.slice(0, 6)" />
      <div v-else class="catalog-state" role="status"><p>{{ term ? '没有找到匹配的场馆' : '暂无开放预约的场馆' }}</p><button v-if="term" class="text-button" @click="query = ''">清空搜索</button></div>
    </section>

    <footer class="home-tools"><RouterLink to="/admin">平台管理</RouterLink><RouterLink to="/welcome">重看介绍</RouterLink></footer>
  </div>
</template>

<style scoped>
.reservation-home { display: grid; gap: 14px; max-width: 42rem; margin: auto; padding: 14px max(16px, env(safe-area-inset-right)) 12px max(16px, env(safe-area-inset-left)); color: var(--ink); }
.home-intro { padding-block: 4px 2px; }
.home-intro h1 { margin: 0; color: var(--ink); font-size: clamp(1.75rem, 6.6vw, 2.15rem); line-height: 1.25; letter-spacing: -.045em; font-weight: 730; }
.home-intro p { margin: 7px 0 0; color: var(--muted); font-size: .875rem; line-height: 1.6; }
.home-booking { position: relative; isolation: isolate; display: flex; align-items: center; min-height: 96px; overflow: hidden; padding: 16px 18px; border-radius: 18px; background: var(--booking-banner); color: #fff; text-decoration: none; }
.home-booking img { position: absolute; z-index: -1; inset: 0 0 0 auto; width: 59%; height: 100%; object-fit: cover; object-position: 65% 60%; mask-image: linear-gradient(to right, transparent, black 26%); }
.home-booking-copy { display: grid; gap: 6px; max-width: 50%; }
.home-booking-copy strong { font-size: 1.24rem; font-weight: 670; }
.home-booking-copy > span { display: inline-flex; gap: 6px; align-items: center; font-size: .8rem; line-height: 1.45; }
.home-booking-copy svg { width: 16px; height: 16px; }
.home-booking:active { opacity: .88; }
.home-catalog { min-width: 0; scroll-margin-top: 16px; }
.section-heading { display: flex; justify-content: space-between; align-items: center; gap: 8px; margin-bottom: 3px; }
.section-heading h2 { margin: 0; font-size: 1.25rem; line-height: 1.35; letter-spacing: -.025em; }
.section-heading a { display: inline-flex; min-height: 44px; align-items: center; gap: 2px; color: var(--action-soft-fg); font-size: .84rem; text-decoration: none; }
.section-heading svg { width: 14px; height: 14px; }
.catalog-state { display: grid; justify-items: center; gap: 8px; margin: 0; padding: 18px; border-radius: 16px; background: var(--white); color: var(--muted); text-align: center; }
.catalog-state p { margin: 0; }
.home-shortcuts { display: grid; grid-template-columns: repeat(3, minmax(0,1fr)); gap: 4px; padding: 6px 4px; border: 1px solid var(--line); border-radius: 16px; background: var(--white); }
.home-shortcuts a { display: grid; justify-items: center; align-content: center; gap: 5px; min-height: 60px; padding: 6px 4px; border-radius: 11px; color: var(--ink); text-decoration: none; }
.home-shortcuts a:active { background: var(--surface); }
.home-shortcuts svg { width: 22px; height: 22px; color: var(--action-soft-fg); }
.home-shortcuts strong { font-size: .87rem; font-weight: 600; line-height: 1.4; }
.home-tools a { color: var(--muted); font-size: .75rem; }
.home-tools { display: flex; justify-content: center; gap: 8px; }
.home-tools a { display: inline-flex; align-items: center; min-height: 44px; padding-inline: 8px; text-decoration: none; }
</style>
