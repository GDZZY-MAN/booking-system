<script setup lang="ts">
import LumenIcon from './LumenIcon.vue'
import LumenMascot from './LumenMascot.vue'
</script>
<template>
  <div class="lumen-moment" aria-hidden="true">
    <div class="moment-halo"></div>
    <div class="moment-stack"><div class="moment-layer layer-back"></div><div class="moment-layer layer-middle"></div><div class="moment-layer layer-front">
      <div class="moment-card-heading"><span class="moment-seat-icon"><LumenIcon name="seat" /></span><b>空间预约</b><span class="moment-demo">流程示意</span></div>
      <strong class="moment-word">选座</strong><div class="moment-card-detail"><span>日期与时段</span><span>楼层与位置</span></div><div class="moment-tear"></div><div class="moment-card-footer"><span>核对信息，确认预约</span><span class="moment-check"><LumenIcon name="check" /></span></div>
    </div></div>
    <span class="moment-chip moment-chip-top"><LumenIcon name="clock" />按时段预约</span><span class="moment-chip moment-chip-bottom"><LumenIcon name="calendar" />预约统一查看</span>
    <LumenMascot class="moment-mascot" />
  </div>
</template>
<style scoped>
.lumen-moment{height:330px;position:relative;display:flex;align-items:center;justify-content:center;perspective:1100px}.moment-halo{position:absolute;width:100%;height:300px;border-radius:50%;background:radial-gradient(circle,#6f5cff66,#6ba8ff20 48%,transparent 70%);filter:blur(16px)}.moment-stack{position:relative;width:286px;height:232px;transform-style:preserve-3d;transform:rotateY(-17deg) rotateX(7deg);animation:lumen-wobble 9s ease-in-out infinite}.moment-layer{position:absolute;inset:0;border-radius:24px;border:1px solid #ffffff8c;box-shadow:0 26px 70px #130f425c}.layer-back{transform:translate3d(30px,30px,-46px);background:linear-gradient(135deg,#89b1ff4d,#9b81ff1f);opacity:.6}.layer-middle{transform:translate3d(15px,15px,-23px);background:linear-gradient(135deg,#b3c5ff6b,#74d5ca2e);opacity:.8}.layer-front{padding:22px;background:linear-gradient(155deg,#fff,#efedff);color:#17161d;transform:translate3d(0,0,0)}.moment-card-heading{display:flex;gap:8px;align-items:center;font-size:13px}.moment-seat-icon{width:27px;height:27px;background:#efecff;color:#6f5cff;border-radius:8px;display:grid;place-items:center}.moment-seat-icon :deep(svg){width:17px;height:17px}.moment-demo{margin-left:auto;font-size:11px;color:#7d7a89}.moment-word{font-size:57px;line-height:1.3;letter-spacing:-.06em;display:block;margin-top:14px}.moment-card-detail,.moment-card-footer{display:flex;justify-content:space-between;align-items:center;font-size:13px}.moment-card-detail{color:#7d7a89}.moment-tear{height:1px;background:repeating-linear-gradient(90deg,#dad7e8 0 6px,transparent 6px 12px);margin:17px 0 14px}.moment-check{width:27px;height:27px;background:#6f5cff;color:white;border-radius:50%;display:grid;place-items:center}.moment-check :deep(svg){width:17px;height:17px}.moment-chip{position:absolute;z-index:4;display:flex;align-items:center;gap:7px;padding:10px 13px;font-size:12px;font-weight:600;background:#ffffffe6;border:1px solid #ffffffcc;backdrop-filter:blur(12px);border-radius:12px;color:#17161d;box-shadow:0 14px 30px #0f0c5038}.moment-chip :deep(svg){width:16px;height:16px;color:#6f5cff}.moment-chip-top{top:22px;right:0}.moment-chip-bottom{bottom:20px;left:0}.moment-mascot{position:absolute;right:-14px;bottom:-6px;width:135px;height:135px;z-index:5}@keyframes lumen-wobble{50%{transform:rotateY(-13deg) rotateX(4deg) translateY(-9px)}}
@media(max-width:1000px){.moment-stack{width:260px}.moment-chip-bottom{left:-10px}.moment-mascot{width:115px;height:115px}}
@media(max-width:760px){.lumen-moment{height:130px;perspective:none}.moment-stack,.moment-halo,.moment-chip{display:none}.moment-mascot{width:130px;height:130px;right:0;bottom:0;filter:none}}
@media(prefers-reduced-motion:reduce),(max-width:760px){.moment-stack{animation:none}.moment-chip{backdrop-filter:none}}
</style>
