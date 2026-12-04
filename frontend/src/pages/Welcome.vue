<script setup lang="ts">
import Brand from '../components/Brand.vue'
import MobileIntro from '../components/MobileIntro.vue'
import LumenIcon from '../components/ui/LumenIcon.vue'
import ThemePicker from '../components/ThemePicker.vue'
import LibraryScene from '../components/ui/LibraryScene.vue'
import { useRoute } from 'vue-router'
import { useMobile } from '../mobile'
const route = useRoute()
const mobile = useMobile()
</script>
<template>
  <div v-if="mobile" class="mobile-welcome mobile-only">
    <header class="mobile-welcome-header"><Brand /><RouterLink :to="{path:'/',query:route.query,hash:route.hash}" replace class="mobile-welcome-skip">进入首页<LumenIcon name="chevron" /></RouterLink></header>
    <main id="main">
      <MobileIntro title="约个座，去自习" description="图书馆、自习室座位预约，还能和朋友组队一起约" />
      <div class="welcome-mobile-actions">
        <RouterLink to="/libraries" class="button button-dark">找座位<LumenIcon name="arrow" /></RouterLink>
        <RouterLink to="/reader/study" class="button button-soft"><LumenIcon name="users" />和朋友组队</RouterLink>
        <p>可以先看场馆，确认预约时再登录。</p>
      </div>
    </main>
    <footer class="mobile-welcome-footer"><ThemePicker /></footer>
  </div>
  <div v-else class="welcome-page lumen-welcome desktop-only">
    <LibraryScene />
    <header class="welcome-header"><Brand /><div class="welcome-actions"><ThemePicker /><RouterLink :to="{path:'/',query:route.query,hash:route.hash}" replace class="welcome-skip">进入首页</RouterLink></div></header>
      <main :id="!mobile ? 'main' : undefined" class="welcome-main"><div class="welcome-inner"><div class="welcome-copy"><span class="lumen-eyebrow">时宜 · 校园学习协同预约平台</span><h1>约好学习时间<br /><span>一起找到座位</span></h1><p>邀请朋友，找到共同空闲，<br />确认时间后一起预约座位。</p><div class="welcome-task-actions"><RouterLink to="/libraries" class="welcome-enter">找座位</RouterLink><RouterLink to="/reader/study" class="welcome-enter">和朋友约时间</RouterLink></div></div></div></main>
    <footer class="welcome-footer">无需登录即可浏览，提交预约时需登录校园账号。</footer>
  </div>
</template>
<style scoped>
@media (max-width: 760px) {
  .mobile-welcome { max-width: 42rem; margin-inline: auto; }
  .mobile-welcome-skip { gap: 2px; }
  .mobile-welcome-skip svg { width: 14px; height: 14px; }
  .welcome-mobile-actions { display: grid; gap: 9px; padding: clamp(24px, 5vh, 42px) 20px 12px; }
  .welcome-mobile-actions > a { gap: 8px; min-height: 50px; }
  .welcome-mobile-actions svg { width: 18px; height: 18px; }
  .welcome-mobile-actions p { margin: 4px 0 0; color: var(--muted); text-align: center; font-size: .8rem; }
  .mobile-welcome-footer { justify-content: center; }
}
.welcome-task-actions { display: flex; flex-wrap: wrap; gap: 12px; }
.welcome-actions{display:flex;align-items:center;gap:12px}

.welcome-page{min-height:100svh;background:var(--theme-tint-14131b, var(--night-surface, #14131b));position:relative;overflow:hidden;isolation:isolate;color:var(--night-ink, white)}.welcome-page::before{content:'';position:absolute;z-index:-1;inset:0;background:radial-gradient(760px 480px at 80% 50%,var(--theme-tint-6f5cff40, var(--night-accent-surface-25, #6f5cff40)),transparent 70%),radial-gradient(500px 300px at 10% 0%,var(--night-accent-surface-9, #6ba8ff16),transparent 70%)}.welcome-header,.welcome-footer{width:min(1240px,calc(100% - 80px));margin:auto}.welcome-header{min-height:90px;display:flex;justify-content:space-between;gap:20px;align-items:center}.welcome-header :deep(.brand){color:var(--night-ink, white)}.welcome-header :deep(.brand-subtitle){color:var(--theme-tint-a5a2b8, var(--night-muted, #a5a2b8));border-color:var(--night-line-14, #ffffff24)}.welcome-skip{font-size:14px;text-decoration:none;color:var(--theme-tint-c7c3db, var(--night-ink, #c7c3db));padding:14px 0 14px 20px}.welcome-main{width:min(1140px,calc(100% - 80px));margin:auto;min-height:calc(100svh - 160px);display:grid;grid-template-columns:1fr 1fr;align-items:center;gap:50px;padding:45px 0 70px}h1{font-size:clamp(45px,5vw,68px);font-weight:750;letter-spacing:-.05em;line-height:1.25;margin:25px 0}h1>span{color:transparent;background:linear-gradient(100deg,var(--theme-tint-b4a6ff, var(--night-accent-surface, #b4a6ff)),var(--night-accent-surface, #7cc7ff) 60%,var(--night-success-surface, #69dcc6));background-clip:text}.welcome-copy>p{font-size:17px;line-height:1.9;color:var(--night-muted, #b8b6c5);margin-bottom:28px}.welcome-enter{display:inline-flex;align-items:center;justify-content:center;padding:14px 32px;min-height:50px;border-radius:10px;background:var(--night-panel, white);color:var(--theme-tint-17161d, var(--night-ink, #17161d));font-size:15px;font-weight:650;text-decoration:none}.welcome-enter:hover{background:var(--theme-tint-efecff, var(--night-panel, #efecff))}.welcome-features{display:block;margin-top:22px;font-size:12px;color:var(--theme-tint-aaa6bd, var(--night-muted, #aaa6bd));line-height:1.9}.welcome-footer{min-height:70px;padding-bottom:max(24px,env(safe-area-inset-bottom));font-size:12px;color:var(--theme-tint-9691aa, var(--night-muted, #9691aa));line-height:1.8}
@media(max-width:760px){.welcome-header,.welcome-footer{width:calc(100% - 36px)}.welcome-header{min-height:76px}.welcome-main{width:calc(100% - 44px);grid-template-columns:1fr;min-height:calc(100svh - 154px);padding:40px 0 50px;position:relative;gap:10px}.welcome-copy{position:relative;z-index:1}h1{font-size:clamp(40px,10vw,56px);margin:22px 0}.welcome-copy>p{font-size:15px}.welcome-main :deep(.lumen-moment){position:absolute;width:100px;right:-10px;top:12px}.welcome-main :deep(.moment-mascot){width:100px;height:100px}.welcome-features{font-size:11px}.welcome-footer{font-size:11px}}
</style>
