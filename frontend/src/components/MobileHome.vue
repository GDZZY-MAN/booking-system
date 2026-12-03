<script setup lang="ts">
import { computed, nextTick, reactive, ref } from 'vue'
import { api, message, yuan } from '../api'
import { quietLevels, serviceTypeLabel, spaceTypes, type ServiceListing } from '../campus'
import type { Venue } from '../library'
import { currentTheme, themeChoices } from '../theme'
import { requestCloud } from '../cloudNavigation'
import LumenIcon from './ui/LumenIcon.vue'

type Kind = 'space' | 'service'
const active = ref<Kind>('space')
const query = ref('')
const results = ref<HTMLElement>()
const spaces = ref<Venue[]>([])
const services = ref<ServiceListing[]>([])
const state = reactive({ space: { loading: true, error: '' }, service: { loading: true, error: '' } })
const term = computed(() => query.value.trim().toLowerCase())
const searching = computed(() => !!term.value)
const sections = computed<Kind[]>(() => searching.value ? ['space', 'service'] : [active.value])
const scene = computed(() => themeChoices.find(theme => theme.id === currentTheme.value)!.heroTone)
const matchedSpaces = computed(() => spaces.value.filter(item =>
  [item.name, item.description, item.address, spaceTypes[item.spaceType]].join(' ').toLowerCase().includes(term.value)))
const matchedServices = computed(() => services.value.filter(item =>
  [item.name, item.description, item.address, serviceTypeLabel(item)].join(' ').toLowerCase().includes(term.value)))
const matches = computed(() => ({ space: matchedSpaces.value.length, service: matchedServices.value.length }))
function directory(kind: Kind) {
  return { path: kind === 'space' ? '/libraries' : '/services', query: searching.value ? { q: query.value.trim() } : {} }
}
async function load(kind: Kind) {
  state[kind].loading = true
  state[kind].error = ''
  try {
    if (kind === 'space') spaces.value = await api<Venue[]>('/public/libraries')
    else services.value = await api<ServiceListing[]>('/public/campus/services')
  } catch (issue) { state[kind].error = message(issue) }
  finally { state[kind].loading = false }
}
async function search() {
  await nextTick()
  results.value?.focus({ preventScroll: true })
  results.value?.scrollIntoView({ block: 'nearest', behavior: matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth' })
}
void load('space')
void load('service')
</script>

<template>
  <div class="mobile-home">
    <form class="mobile-home-search" role="search" @submit.prevent="search">
      <svg viewBox="0 0 24 24" fill="none" aria-hidden="true"><circle cx="10.5" cy="10.5" r="7" /><path d="m16 16 5 5" /></svg>
      <input v-model="query" type="search" aria-label="搜索空间、服务与店铺" placeholder="找空间、服务与店铺" maxlength="120" enterkeyhint="search" />
      <button v-if="query" type="button" class="mobile-search-clear" aria-label="清空搜索" @click="query = ''">×</button>
      <button type="submit">搜索</button>
    </form>
    <section class="mobile-home-banner" aria-labelledby="mobile-home-title">
      <img :src="`/images/reading-room-${scene}.webp`" alt="" width="1536" height="1024" fetchpriority="high" decoding="async" />
      <div><h1 id="mobile-home-title">把校园时间，<br />安排得刚刚好。</h1><p>空间、服务与日程，一处安排。</p></div>
    </section>
    <nav class="mobile-home-matrix" aria-label="校园预约入口">
      <div class="mobile-home-primary">
        <RouterLink to="/libraries" class="mobile-primary-space" @click.capture="requestCloud($event, '/', '/libraries')"><span><strong>找座位</strong><small>校园自习空间</small></span><LumenIcon name="seat" /></RouterLink>
        <RouterLink to="/services" class="mobile-primary-service" @click.capture="requestCloud($event, '/', '/services')"><span><strong>约服务</strong><small>查看项目与时间</small></span><LumenIcon name="shop" /></RouterLink>
      </div>
      <div class="mobile-home-secondary">
        <RouterLink to="/reader/study" @click.capture="requestCloud($event, '/', '/reader/study')"><LumenIcon name="users" /><span>学习搭子</span><LumenIcon name="chevron" /></RouterLink>
        <RouterLink to="/reader" @click.capture="requestCloud($event, '/', '/reader')"><LumenIcon name="calendar" /><span>我的安排</span><LumenIcon name="chevron" /></RouterLink>
      </div>
    </nav>
    <section ref="results" class="mobile-home-catalog" tabindex="-1" aria-labelledby="mobile-catalog-title">
      <div class="mobile-catalog-heading"><h2 id="mobile-catalog-title">{{ searching ? '搜索结果' : '校园预约' }}</h2><RouterLink v-if="!searching" :to="directory(active)">查看全部<LumenIcon name="chevron" /></RouterLink><span v-else class="muted">空间与服务</span></div>
      <div v-if="!searching" class="mobile-catalog-switch" role="group" aria-label="校园预约分类">
        <button type="button" :aria-pressed="active === 'space'" @click="active = 'space'">空间</button><button type="button" :aria-pressed="active === 'service'" @click="active = 'service'">服务</button>
      </div>
      <div class="mobile-catalog-results" aria-live="polite">
        <section v-for="kind in sections" :key="kind" class="mobile-catalog-section" :aria-label="kind === 'space' ? '空间列表' : '服务列表'">
          <div v-if="searching" class="mobile-result-heading"><h3>{{ kind === 'space' ? '空间' : '服务' }}<small v-if="!state[kind].loading && !state[kind].error">{{ matches[kind] }} 项</small></h3><RouterLink :to="directory(kind)">查看全部{{ kind === 'space' ? '空间' : '服务' }}</RouterLink></div>
          <p v-if="state[kind].loading" class="mobile-catalog-state" role="status">正在查找{{ kind === 'space' ? '空间' : '服务' }}…</p>
          <div v-else-if="state[kind].error" class="mobile-catalog-state"><p role="alert">{{ kind === 'space' ? '空间' : '服务' }}暂时无法加载：{{ state[kind].error }}</p><button class="button button-small" type="button" @click="load(kind)">重新加载</button></div>
          <p v-else-if="!matches[kind]" class="mobile-catalog-state">{{ searching ? '没有找到匹配的' : '暂无开放预约的' }}{{ kind === 'space' ? '空间' : '服务' }}。{{ searching ? '试试其他关键词。' : '可以稍后再来看看。' }}</p>
          <template v-else-if="kind === 'space'">
            <RouterLink v-for="item in matchedSpaces.slice(0, 3)" :key="item.slug" :to="'/library/' + item.slug" class="mobile-catalog-item">
              <img v-if="item.cover" class="mobile-listing-cover" :src="item.cover" alt="" loading="lazy" /><span v-else class="mobile-listing-icon"><LumenIcon name="seat" /></span>
              <span class="mobile-listing-copy"><strong>{{ item.name }}</strong><small>{{ item.address || '地点由管理员补充' }}</small><span class="mobile-listing-facts"><span>{{ quietLevels[item.quietLevel] }}</span><span>{{ spaceTypes[item.spaceType] }}</span></span></span><LumenIcon name="chevron" />
            </RouterLink>
          </template>
          <template v-else>
            <RouterLink v-for="item in matchedServices.slice(0, 3)" :key="item.slug" :to="'/s/' + item.slug" class="mobile-catalog-item">
              <img v-if="item.cover || item.logo" class="mobile-listing-cover" :src="item.cover || item.logo" alt="" loading="lazy" /><span v-else class="mobile-listing-icon"><LumenIcon name="shop" /></span>
              <span class="mobile-listing-copy"><strong>{{ item.name }}</strong><small>{{ serviceTypeLabel(item) }} · {{ item.address || '地点由服务商补充' }}</small><span v-if="item.minPriceCents != null" class="mobile-listing-price">{{ yuan(item.minPriceCents) }}<small> 起</small></span><small v-else>{{ item.hasFree ? '含免费项目' : '价格咨询' }}</small></span><LumenIcon name="chevron" />
            </RouterLink>
          </template>
        </section>
      </div>
    </section>
    <div class="mobile-home-tip"><strong>先浏览，选好再预约</strong><p>无需登录即可查看，提交预约时需登录。</p></div>
    <footer class="mobile-home-footer"><RouterLink to="/register">商家入驻</RouterLink><RouterLink to="/login">商家工作台</RouterLink><RouterLink to="/admin">平台管理</RouterLink><RouterLink to="/welcome">重看介绍</RouterLink></footer>
  </div>
</template>

<style scoped>
.mobile-home { margin: 0 16px; padding-bottom: 12px; }
.mobile-home-search { display: flex; align-items: center; gap: 8px; min-height: 46px; padding-left: 12px; margin: 12px 0; background: var(--white); border: 1px solid var(--line2); border-radius: 12px; }
.mobile-home-search > svg { width: 18px; height: 18px; flex: none; stroke: var(--muted); stroke-width: 1.7; }
.mobile-home-search input[type="search"] { flex: 1; width: 0; min-width: 0; min-height: 44px; padding: 10px 0; border: 0; background: transparent; font-size: 16px; border-radius: 0; }
.mobile-home-search input::-webkit-search-cancel-button { display: none; }
.mobile-home-search button { align-self: stretch; min-height: 44px; padding: 10px 12px; border: 0; background: transparent; color: var(--action-soft-fg); font-size: 14px; flex: none; }
.mobile-home-search .mobile-search-clear { padding-inline: 9px; font-size: 22px; color: var(--muted); }
.mobile-home-banner { position: relative; overflow: hidden; min-height: 112px; border-radius: 14px; background: var(--surface); margin-bottom: 14px; isolation: isolate; }
.mobile-home-banner > img { position: absolute; inset: 0 0 0 auto; width: 72%; height: 100%; object-fit: cover; object-position: center 60%; }
.mobile-home-banner::after { content: ''; position: absolute; inset: 0; background: linear-gradient(90deg, var(--surface) 20%, color-mix(in srgb, var(--surface) 94%, transparent) 43%, color-mix(in srgb, var(--surface) 25%, transparent) 68%, transparent); }
.mobile-home-banner > div { position: relative; z-index: 1; padding: 17px 16px; }
.mobile-home .mobile-home-banner h1 { font-size: 22px; line-height: 1.3; margin: 0; color: var(--ink); }
.mobile-home-banner p { font-size: 12px; line-height: 1.6; margin: 8px 0 0; color: var(--muted); }
.mobile-home-matrix { background: var(--white); padding: 8px 8px 0; border: 1px solid var(--line); border-radius: 16px; margin-bottom: 20px; }
.mobile-home-primary { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 8px; }
.mobile-home-primary > a { display: flex; align-items: center; justify-content: space-between; gap: 8px; min-height: 94px; padding: 17px 13px; border-radius: 12px; text-decoration: none; min-width: 0; }
.mobile-primary-space { background: var(--soft); color: var(--action-soft-fg); }
.mobile-primary-service { background: color-mix(in srgb, var(--soft) 48%, var(--surface)); color: var(--ink2); }
.mobile-home-primary > a > span { display: grid; gap: 9px; min-width: 0; }
.mobile-home-primary strong { font-size: 21px; line-height: 1.3; white-space: nowrap; }
.mobile-home-primary small { font-size: 12px; line-height: 1.5; }
.mobile-home-primary svg { width: 26px; height: 26px; }
.mobile-home-secondary { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; padding: 8px 4px; }
.mobile-home-secondary a { display: flex; align-items: center; gap: 7px; min-height: 44px; font-size: 14px; text-decoration: none; min-width: 0; }
.mobile-home-secondary span { flex: 1; }
.mobile-home-secondary svg:first-child { width: 19px; height: 19px; color: var(--action-soft-fg); }
.mobile-home-secondary svg:last-child { width: 13px; height: 13px; color: var(--muted); }
.mobile-catalog-heading, .mobile-result-heading { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-bottom: 12px; }
.mobile-catalog-heading h2 { margin: 0; font-size: 18px; font-weight: 650; }
.mobile-catalog-heading > a { display: flex; align-items: center; gap: 2px; }
.mobile-catalog-heading > a, .mobile-catalog-heading > span, .mobile-result-heading > a { font-size: 12px; color: var(--muted); min-height: 44px; align-content: center; text-decoration: none; }
.mobile-catalog-heading svg { width: 13px; height: 13px; }
.mobile-catalog-switch { display: flex; gap: 10px; margin-bottom: 12px; }
.mobile-catalog-switch button { min-height: 44px; padding: 9px 15px; font-size: 13px; border: 1px solid var(--line); border-radius: 9px; background: var(--white); color: var(--muted); }
.mobile-catalog-switch button[aria-pressed="true"] { color: var(--action-soft-fg); background: var(--soft); border-color: var(--selected-border); font-weight: 650; }
.mobile-catalog-section { display: grid; gap: 10px; min-width: 0; }
.mobile-catalog-section + .mobile-catalog-section { margin-top: 20px; }
.mobile-result-heading { margin-bottom: 0; }
.mobile-result-heading h3 { margin: 0; font-size: 16px; }
.mobile-result-heading small { font-size: 12px; font-weight: 400; margin-left: 8px; color: var(--muted); }
.mobile-catalog-item { display: flex; align-items: center; gap: 14px; min-height: 108px; border: 1px solid var(--line); border-radius: 14px; padding: 16px 14px; text-decoration: none; background: var(--white); }
.mobile-listing-icon, .mobile-listing-cover { width: 64px; height: 68px; flex: none; border-radius: 12px; object-fit: cover; }
.mobile-listing-icon { display: grid; place-items: center; color: var(--action-soft-fg); background: var(--soft); }
.mobile-listing-icon svg { width: 30px; height: 30px; }
.mobile-listing-copy { flex: 1; min-width: 0; display: grid; gap: 6px; overflow-wrap: anywhere; }
.mobile-listing-copy > strong { font-size: 18px; line-height: 1.4; }
.mobile-listing-copy small { font-size: 13px; line-height: 1.5; color: var(--muted); }
.mobile-listing-facts { display: flex; flex-wrap: wrap; gap: 6px; }
.mobile-listing-facts > span { font-size: 12px; line-height: 1.5; color: var(--muted); background: var(--paper); padding: 2px 7px; border-radius: 5px; }
.mobile-listing-price { font-size: 20px; color: var(--action-soft-fg); font-weight: 650; }
.mobile-listing-price small { font-size: 12px; font-weight: 400; }
.mobile-catalog-item > svg { width: 15px; height: 15px; color: var(--muted); }
.mobile-catalog-state { background: var(--white); border: 1px solid var(--line); border-radius: 14px; padding: 20px 16px; color: var(--muted); font-size: 14px; line-height: 1.65; margin: 0; overflow-wrap: anywhere; }
.mobile-catalog-state p { margin-bottom: 12px; }
.mobile-home-tip { margin-top: 18px; padding-top: 14px; border-top: 1px solid var(--line); }
.mobile-home-tip strong { font-size: 14px; font-weight: 600; }
.mobile-home-tip p { font-size: 12px; line-height: 1.7; color: var(--muted); margin: 6px 0 0; }
.mobile-home-footer { display: flex; gap: 4px 18px; flex-wrap: wrap; margin-top: 16px; }
.mobile-home-footer a { min-height: 44px; display: flex; align-items: center; color: var(--muted); font-size: 12px; }
@media (max-width: 359px) {
  .mobile-home-primary > a { padding-inline: 10px; gap: 4px; }
  .mobile-home-primary svg { width: 21px; height: 21px; }
  .mobile-home-primary strong { font-size: 19px; }
}
</style>
