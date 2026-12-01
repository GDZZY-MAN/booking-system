<script setup lang="ts">
import Brand from '../components/Brand.vue'
import LumenMoment from '../components/ui/LumenMoment.vue'
import { requestCloud } from '../cloudNavigation'
import { useRoute } from 'vue-router'
const route = useRoute()
</script>
<template>
  <div class="welcome-page lumen-welcome">
    <header class="welcome-header"><Brand /><RouterLink :to="{path:'/',query:route.query,hash:route.hash}" replace class="welcome-skip">直接进入</RouterLink></header>
    <main id="main" class="welcome-main"><div class="welcome-copy"><span class="lumen-eyebrow">有约 · 校园预约平台</span><h1>校园空间<br /><span>与服务预约</span></h1><p>查看场馆与服务，选择时间，<br />在“我的安排”管理预约。</p><RouterLink :to="{path:'/',query:route.query,hash:route.hash}" replace class="welcome-enter" @click.capture="requestCloud($event,'/welcome','/',true)">进入首页</RouterLink><span class="welcome-features">找座位 / 约服务 / 学习搭子 / 我的安排</span></div><LumenMoment /></main>
    <footer class="welcome-footer">无需登录即可浏览，提交预约时需登录校园账号。</footer>
  </div>
</template>
<style scoped>
.welcome-page{min-height:100svh;background:#14131b;position:relative;overflow:hidden;isolation:isolate;color:white}.welcome-page::before{content:'';position:absolute;z-index:-1;inset:0;background:radial-gradient(760px 480px at 80% 50%,#6f5cff40,transparent 70%),radial-gradient(500px 300px at 10% 0%,#6ba8ff16,transparent 70%)}.welcome-header,.welcome-footer{width:min(1240px,calc(100% - 80px));margin:auto}.welcome-header{min-height:90px;display:flex;justify-content:space-between;gap:20px;align-items:center}.welcome-header :deep(.brand){color:white}.welcome-header :deep(.brand-subtitle){color:#a5a2b8;border-color:#ffffff24}.welcome-skip{font-size:14px;text-decoration:none;color:#c7c3db;padding:14px 0 14px 20px}.welcome-main{width:min(1140px,calc(100% - 80px));margin:auto;min-height:calc(100svh - 160px);display:grid;grid-template-columns:1fr 1fr;align-items:center;gap:50px;padding:45px 0 70px}h1{font-size:clamp(45px,5vw,68px);font-weight:750;letter-spacing:-.05em;line-height:1.25;margin:25px 0}h1>span{color:transparent;background:linear-gradient(100deg,#b4a6ff,#7cc7ff 60%,#69dcc6);background-clip:text}.welcome-copy>p{font-size:17px;line-height:1.9;color:#b8b6c5;margin-bottom:28px}.welcome-enter{display:inline-flex;align-items:center;justify-content:center;padding:14px 32px;min-height:50px;border-radius:10px;background:white;color:#17161d;font-size:15px;font-weight:650;text-decoration:none}.welcome-enter:hover{background:#efecff}.welcome-features{display:block;margin-top:22px;font-size:12px;color:#aaa6bd;line-height:1.9}.welcome-footer{min-height:70px;padding-bottom:max(24px,env(safe-area-inset-bottom));font-size:12px;color:#9691aa;line-height:1.8}
@media(max-width:760px){.welcome-header,.welcome-footer{width:calc(100% - 36px)}.welcome-header{min-height:76px}.welcome-main{width:calc(100% - 44px);grid-template-columns:1fr;min-height:calc(100svh - 154px);padding:40px 0 50px;position:relative;gap:10px}.welcome-copy{position:relative;z-index:1}h1{font-size:clamp(40px,10vw,56px);margin:22px 0}.welcome-copy>p{font-size:15px}.welcome-main :deep(.lumen-moment){position:absolute;width:100px;right:-10px;top:12px}.welcome-main :deep(.moment-mascot){width:100px;height:100px}.welcome-features{font-size:11px}.welcome-footer{font-size:11px}}
</style>
