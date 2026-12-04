<script setup lang="ts">
import { computed, ref, onMounted, onUnmounted } from 'vue'
import SiteHeader from '../components/SiteHeader.vue'
import LumenIcon from '../components/ui/LumenIcon.vue'
import LibraryScene from '../components/ui/LibraryScene.vue'
import MobileHome from '../components/MobileHome.vue'
import { useMobile } from '../mobile'
import { requestCloud } from '../cloudNavigation'
import { currentTheme, themeChoices } from '../theme'
const home = ref<HTMLElement>()
const mobile = useMobile()
const nightScene = computed(() => themeChoices.find(theme => theme.id === currentTheme.value)?.heroTone === 'night')
let headerObserver: ResizeObserver | undefined
onMounted(() => {
  const header = home.value?.querySelector('header')
  if (!header) return
  const measure = () => home.value?.style.setProperty('--home-nav-height', `${header.getBoundingClientRect().height}px`)
  measure()
  headerObserver = new ResizeObserver(measure)
  headerObserver.observe(header)
})
onUnmounted(() => headerObserver?.disconnect())
const portals = [
  { to: '/reader/study', title: '一起学', copy: '拉上朋友，对齐课表，约个都有空的时间。', icon: 'users', theme: 'partners', action: '发起组队' },
  { to: '/libraries', title: '去自习', copy: '选时段、选座位，先约好再出发。', icon: 'seat', theme: 'space', action: '马上约' },
  { to: '/reader', title: '看安排', copy: '课表、预约、小组活动，都在这里。', icon: 'calendar', theme: 'agenda', action: '查看' },
]
</script>
<template>
  <div ref="home" class="lumen-home home-immersive" :class="{ 'home-immersive--night': nightScene }"><SiteHeader />
    <main id="main">
      <MobileHome v-if="mobile" /><section class="lumen-hero desktop-only" aria-labelledby="home-title"><LibraryScene /><div class="lumen-shell lumen-hero-inner"><div class="lumen-hero-copy"><span class="lumen-eyebrow">时宜 · 校园学习协同预约平台</span><h1 id="home-title">约好学习时间<br /><span>一起找到座位</span></h1><p>邀请朋友，找到共同空闲，把学习安排到一起。</p><div class="lumen-hero-actions"><RouterLink to="/reader/study" class="lumen-button lumen-button-light" @click.capture="requestCloud($event, '/', '/reader/study')"><LumenIcon name="users" />一起学</RouterLink><RouterLink to="/libraries" class="lumen-button lumen-button-glass" @click.capture="requestCloud($event, '/', '/libraries')"><LumenIcon name="seat" />去自习</RouterLink></div><p class="lumen-access-note"><LumenIcon name="check" />无需登录即可浏览，提交预约时需登录。</p></div></div></section>
      <div class="home-content lumen-shell desktop-only">
        <section class="lumen-home-section" aria-labelledby="portal-title"><div class="lumen-section-heading"><h2 id="portal-title">开始安排</h2><span class="mobile-only home-section-note">选择你的学习安排</span></div><div class="home-portals">
          <RouterLink v-for="portal in portals" :key="portal.to" :to="portal.to" class="home-portal" :class="'home-portal--'+portal.theme" @click.capture="requestCloud($event, '/', portal.to)"><div class="home-portal-heading"><span class="lumen-tile-icon"><LumenIcon :name="portal.icon" /></span><h2>{{ portal.title }}</h2><LumenIcon class="portal-chevron" name="chevron" /></div><p>{{ portal.copy }}</p>
            <span class="home-portal-action" aria-hidden="true">{{ portal.action }}<LumenIcon name="chevron" /></span>
          </RouterLink>
        </div></section>
        <footer class="home-footer"><span><b>时宜</b> 校园学习协同预约平台</span><nav aria-label="平台入口"><RouterLink to="/admin">平台管理</RouterLink></nav></footer>
      </div>
    </main>
  </div>
</template>
