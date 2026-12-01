<script setup lang="ts">
import SiteHeader from '../components/SiteHeader.vue'
import LumenIcon from '../components/ui/LumenIcon.vue'
import LumenMoment from '../components/ui/LumenMoment.vue'
import { requestCloud } from '../cloudNavigation'
const portals = [
  { to:'/libraries',title:'找座位',copy:'查看图书馆、自习室和研讨间，选择时段与座位。',icon:'seat',theme:'space',action:'查看座位' },
  { to:'/services',title:'约服务',copy:'查看服务项目与价格，选择人员和可约时间。',icon:'shop',theme:'service',action:'查看服务' },
  { to:'/reader',title:'我的安排',copy:'查看座位、服务预约、排队进度和组队活动。',icon:'calendar',theme:'agenda',action:'查看安排' },
  { to:'/reader/study',title:'学习搭子',copy:'查找学习同伴，或导入课表，与朋友选择共同空闲时间。',icon:'users',theme:'partners',action:'查看学习搭子' },
]
</script>
<template>
  <div class="lumen-home"><SiteHeader />
    <main id="main">
      <section class="lumen-hero" aria-labelledby="home-title"><div class="lumen-shell lumen-hero-inner"><div class="lumen-hero-copy"><span class="lumen-eyebrow">有约 · 校园预约平台</span><h1 id="home-title">校园空间<br /><span>与服务预约</span></h1><p>选择座位与服务时间，查看预约记录。</p><div class="lumen-hero-actions"><RouterLink to="/libraries" class="lumen-button lumen-button-light" @click.capture="requestCloud($event, '/', '/libraries')"><LumenIcon name="seat" />查看座位</RouterLink><RouterLink to="/reader" class="lumen-button lumen-button-glass" @click.capture="requestCloud($event, '/', '/reader')">我的预约</RouterLink></div><p class="lumen-access-note"><LumenIcon name="check" />无需登录即可浏览，提交预约时需登录。</p></div><LumenMoment /></div></section>
      <div class="home-content lumen-shell">
        <nav class="lumen-shortcuts" aria-label="预约快捷入口"><RouterLink to="/libraries"><LumenIcon name="pin" /><span><small>预约空间</small><b>图书馆 / 自习室 / 研讨间</b></span></RouterLink><RouterLink to="/services"><LumenIcon name="shop" /><span><small>校园服务</small><b>查看项目、人员与时间</b></span></RouterLink><RouterLink to="/reader"><LumenIcon name="calendar" /><span><small>我的安排</small><b>查看预约与排队进度</b></span></RouterLink></nav>
        <section class="lumen-home-section" aria-labelledby="portal-title"><div class="lumen-section-heading"><h2 id="portal-title">预约与日程</h2><p>按需要选择入口</p></div><div class="home-portals">
          <RouterLink v-for="portal in portals" :key="portal.to" :to="portal.to" class="home-portal" :class="'home-portal--'+portal.theme" @click.capture="requestCloud($event, '/', portal.to)"><div class="home-portal-heading"><span class="lumen-tile-icon"><LumenIcon :name="portal.icon" /></span><h2>{{ portal.title }}</h2><LumenIcon class="portal-chevron" name="chevron" /></div><p>{{ portal.copy }}</p>
            <div v-if="portal.theme==='space'" class="lumen-mini-map" aria-hidden="true"><div class="mini-map-caption"><span>选择日期和时段后查看余座</span><small>布局示意</small></div><div class="mini-map-seats"><i v-for="seat in 36" :key="seat" :class="{ 'demo-picked':seat===15, 'demo-muted':[3,9,10,18,24,31].includes(seat) }"></i></div></div>
            <div v-if="portal.theme==='agenda'" class="lumen-agenda-preview" aria-hidden="true"><span><LumenIcon name="seat" />座位预约</span><span><LumenIcon name="shop" />服务与排队</span><span><LumenIcon name="users" />组队活动</span></div>
            <div v-if="portal.theme==='partners'" class="lumen-partner-art" aria-hidden="true"><span><LumenIcon name="calendar" /></span><span><LumenIcon name="users" /></span></div><span class="home-portal-action">{{ portal.action }}</span>
          </RouterLink>
        </div></section>
        <section class="lumen-help" aria-label="预约说明"><div><LumenIcon name="clock" /><p><strong>按时段预约</strong><span>先选择日期，再查看可约时段与座位。</span></p></div><div><LumenIcon name="calendar" /><p><strong>预约统一查看</strong><span>在“我的安排”查看详情、取消预约或结束使用。</span></p></div></section>
        <footer class="home-footer"><span><b>有约</b> 校园空间与服务预约</span><nav aria-label="平台入口"><RouterLink to="/register">商家入驻</RouterLink><RouterLink to="/login">商家工作台</RouterLink><RouterLink to="/admin">平台管理</RouterLink></nav></footer>
      </div>
    </main>
  </div>
</template>
