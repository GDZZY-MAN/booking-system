<script setup lang="ts">
import Brand from '../components/Brand.vue'
import MobileIntro from '../components/MobileIntro.vue'
import LumenIcon from '../components/ui/LumenIcon.vue'
import ThemePicker from '../components/ThemePicker.vue'
import LibraryScene from '../components/ui/LibraryScene.vue'
import { requestCloud } from '../cloudNavigation'
import { useRoute } from 'vue-router'
import { useMobile } from '../mobile'
const route = useRoute()
const mobile = useMobile()
</script>
<template>
  <div class="mobile-welcome mobile-only">
    <header class="mobile-welcome-header"><Brand /><RouterLink :to="{path:'/',query:route.query,hash:route.hash}" replace class="mobile-welcome-skip">直接进入</RouterLink></header>
    <main :id="mobile ? 'main' : undefined">
      <MobileIntro variant="welcome" title="校园生活，一站安排。" description="从一张座位到一项服务，让每一次预约，都清楚又轻松。">
        <template #title>校园生活，<br />一站安排。</template>
      </MobileIntro>
      <ul class="mobile-welcome-features" aria-label="平台功能">
        <li><LumenIcon name="seat" /><span>空间与服务预约</span></li>
        <li><LumenIcon name="calendar" /><span>课表与日程管理</span></li>
        <li><LumenIcon name="users" /><span>学习同伴与组队</span></li>
      </ul>
      <div class="mobile-welcome-entry"><RouterLink :to="{path:'/',query:route.query,hash:route.hash}" replace class="button button-dark" @click.capture="requestCloud($event,'/welcome','/',true)">开始使用</RouterLink><p>无需登录即可浏览，提交预约时需登录。</p></div>
    </main>
    <footer class="mobile-welcome-footer"><span>时宜，让时间刚刚好</span><ThemePicker /></footer>
  </div>
  <div class="welcome-page lumen-welcome desktop-only">
    <LibraryScene />
    <header class="welcome-header"><Brand /><div class="welcome-actions"><ThemePicker /><RouterLink :to="{path:'/',query:route.query,hash:route.hash}" replace class="welcome-skip">直接进入</RouterLink></div></header>
    <main :id="!mobile ? 'main' : undefined" class="welcome-main"><div class="welcome-inner"><div class="welcome-copy"><span class="lumen-eyebrow">时宜 · 校园预约平台</span><h1>校园空间<br /><span>与服务预约</span></h1><p>查看场馆与服务，选择时间，<br />在“我的安排”管理预约。</p><RouterLink :to="{path:'/',query:route.query,hash:route.hash}" replace class="welcome-enter" @click.capture="requestCloud($event,'/welcome','/',true)">进入首页</RouterLink><span class="welcome-features">找座位 / 约服务 / 学习搭子 / 我的安排</span></div></div></main>
    <footer class="welcome-footer">无需登录即可浏览，提交预约时需登录校园账号。</footer>
  </div>
</template>
<style scoped>
.welcome-actions{display:flex;align-items:center;gap:12px}

.welcome-page{min-height:100svh;background:var(--theme-tint-14131b, var(--night-surface, #14131b));position:relative;overflow:hidden;isolation:isolate;color:var(--night-ink, white)}.welcome-page::before{content:'';position:absolute;z-index:-1;inset:0;background:radial-gradient(760px 480px at 80% 50%,var(--theme-tint-6f5cff40, var(--night-accent-surface-25, #6f5cff40)),transparent 70%),radial-gradient(500px 300px at 10% 0%,var(--night-accent-surface-9, #6ba8ff16),transparent 70%)}.welcome-header,.welcome-footer{width:min(1240px,calc(100% - 80px));margin:auto}.welcome-header{min-height:90px;display:flex;justify-content:space-between;gap:20px;align-items:center}.welcome-header :deep(.brand){color:var(--night-ink, white)}.welcome-header :deep(.brand-subtitle){color:var(--theme-tint-a5a2b8, var(--night-muted, #a5a2b8));border-color:var(--night-line-14, #ffffff24)}.welcome-skip{font-size:14px;text-decoration:none;color:var(--theme-tint-c7c3db, var(--night-ink, #c7c3db));padding:14px 0 14px 20px}.welcome-main{width:min(1140px,calc(100% - 80px));margin:auto;min-height:calc(100svh - 160px);display:grid;grid-template-columns:1fr 1fr;align-items:center;gap:50px;padding:45px 0 70px}h1{font-size:clamp(45px,5vw,68px);font-weight:750;letter-spacing:-.05em;line-height:1.25;margin:25px 0}h1>span{color:transparent;background:linear-gradient(100deg,var(--theme-tint-b4a6ff, var(--night-accent-surface, #b4a6ff)),var(--night-accent-surface, #7cc7ff) 60%,var(--night-success-surface, #69dcc6));background-clip:text}.welcome-copy>p{font-size:17px;line-height:1.9;color:var(--night-muted, #b8b6c5);margin-bottom:28px}.welcome-enter{display:inline-flex;align-items:center;justify-content:center;padding:14px 32px;min-height:50px;border-radius:10px;background:var(--night-panel, white);color:var(--theme-tint-17161d, var(--night-ink, #17161d));font-size:15px;font-weight:650;text-decoration:none}.welcome-enter:hover{background:var(--theme-tint-efecff, var(--night-panel, #efecff))}.welcome-features{display:block;margin-top:22px;font-size:12px;color:var(--theme-tint-aaa6bd, var(--night-muted, #aaa6bd));line-height:1.9}.welcome-footer{min-height:70px;padding-bottom:max(24px,env(safe-area-inset-bottom));font-size:12px;color:var(--theme-tint-9691aa, var(--night-muted, #9691aa));line-height:1.8}
@media(max-width:760px){.welcome-header,.welcome-footer{width:calc(100% - 36px)}.welcome-header{min-height:76px}.welcome-main{width:calc(100% - 44px);grid-template-columns:1fr;min-height:calc(100svh - 154px);padding:40px 0 50px;position:relative;gap:10px}.welcome-copy{position:relative;z-index:1}h1{font-size:clamp(40px,10vw,56px);margin:22px 0}.welcome-copy>p{font-size:15px}.welcome-main :deep(.lumen-moment){position:absolute;width:100px;right:-10px;top:12px}.welcome-main :deep(.moment-mascot){width:100px;height:100px}.welcome-features{font-size:11px}.welcome-footer{font-size:11px}}
</style>
