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
  { to:'/libraries',title:'找座位',copy:'查看图书馆、自习室和研讨间，选择时段与座位。',icon:'seat',theme:'space',action:'查看座位' },
  { to:'/services',title:'约服务',copy:'查看服务项目与价格，选择人员和可约时间。',icon:'shop',theme:'service',action:'查看服务' },
  { to:'/reader',title:'我的安排',copy:'查看座位、服务预约、排队进度和组队活动。',icon:'calendar',theme:'agenda',action:'查看安排' },
  { to:'/reader/study',title:'学习搭子',copy:'找学习同伴，查看共同空闲时间。',icon:'users',theme:'partners',action:'查找同伴' },
]
</script>
<template>
  <div ref="home" class="lumen-home home-immersive" :class="{ 'home-immersive--night': nightScene }"><SiteHeader />
    <main id="main">
      <MobileHome v-if="mobile" /><section class="lumen-hero desktop-only" aria-labelledby="home-title"><LibraryScene /><div class="lumen-shell lumen-hero-inner"><div class="lumen-hero-copy"><span class="lumen-eyebrow">时宜 · 校园预约平台</span><h1 id="home-title">校园空间<br /><span>与服务预约</span></h1><p>选择座位与服务时间，查看预约记录。</p><div class="lumen-hero-actions"><RouterLink to="/libraries" class="lumen-button lumen-button-light" @click.capture="requestCloud($event, '/', '/libraries')"><LumenIcon name="seat" />查看座位</RouterLink><RouterLink to="/reader" class="lumen-button lumen-button-glass" @click.capture="requestCloud($event, '/', '/reader')">我的预约</RouterLink></div><p class="lumen-access-note"><LumenIcon name="check" />无需登录即可浏览，提交预约时需登录。</p></div></div></section>
      <div class="home-content lumen-shell desktop-only">
        <section class="lumen-home-section" aria-labelledby="portal-title"><div class="lumen-section-heading"><h2 id="portal-title">校园预约</h2><span class="mobile-only home-section-note">选择你需要的服务</span></div><div class="home-portals">
          <RouterLink v-for="portal in portals" :key="portal.to" :to="portal.to" class="home-portal" :class="'home-portal--'+portal.theme" @click.capture="requestCloud($event, '/', portal.to)"><div class="home-portal-heading"><span class="lumen-tile-icon"><LumenIcon :name="portal.icon" /></span><h2>{{ portal.title }}</h2><LumenIcon class="portal-chevron" name="chevron" /></div><p>{{ portal.copy }}</p>
            <span class="home-portal-action" aria-hidden="true">{{ portal.action }}<LumenIcon name="chevron" /></span>
          </RouterLink>
        </div></section>
        <footer class="home-footer"><span><b>时宜</b> 校园空间与服务预约</span><nav aria-label="平台入口"><RouterLink to="/register">商家入驻</RouterLink><RouterLink to="/login">商家工作台</RouterLink><RouterLink to="/admin">平台管理</RouterLink></nav></footer>
      </div>
    </main>
  </div>
</template>
