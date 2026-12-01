<script setup lang="ts">
import { cloudTransition } from '../cloudNavigation'

// Uneven positions and staggered movement make separate billows, rather than curtains.
const clouds = [
  { x: 14, y: 8, rise: -13, driftX: -67, driftY: -73, turn: -12 },
  { x: 82, y: 16, rise: 18, driftX: 76, driftY: -57, turn: 9 },
  { x: 45, y: 42, rise: -8, driftX: -29, driftY: -112, turn: -5 },
  { x: 8, y: 77, rise: -22, driftX: -95, driftY: 27, turn: 11 },
  { x: 91, y: 80, rise: 25, driftX: 99, driftY: 24, turn: -9 },
  { x: 48, y: 112, rise: 9, driftX: 24, driftY: 102, turn: 6 },
]
</script>

<template>
  <Teleport to="body">
    <div v-if="cloudTransition.visible" class="cloud-transition" :class="[cloudTransition.phase, { 'cloud-long': cloudTransition.long }]" role="status" aria-live="polite">
      <span class="sr-only">正在打开页面</span>
      <img v-for="(cloud, index) in clouds" :key="index" class="cloud-billow" src="/images/transition-cloud.svg" alt="" aria-hidden="true" draggable="false"
        :style="{ '--x': cloud.x, '--y': cloud.y, '--rise': cloud.rise, '--drift-x': cloud.driftX, '--drift-y': cloud.driftY, '--turn': cloud.turn, '--i': index }" />
    </div>
  </Teleport>
</template>

<style scoped>
.cloud-transition { position: fixed; inset: 0; z-index: 1000; overflow: hidden; pointer-events: auto; --rise-time: 210ms; --scatter-time: 350ms; --stagger: 8ms; --fade-delay: 45ms; }
.cloud-long { --rise-time: 420ms; --scatter-time: 660ms; --stagger: 18ms; --fade-delay: 100ms; }
.cloud-billow { position: absolute; left: calc(var(--x) * 1vw - 48vmax); top: calc(var(--y) * 1vh - 32vmax); width: 96vmax; height: 64vmax; max-width: none; opacity: 0; transform: translate3d(calc(var(--rise) * 1vw), 125vh, 0) scale(.18) rotate(calc(var(--turn) * 1deg)); will-change: transform, opacity; transition: transform var(--rise-time) cubic-bezier(.2, .65, .25, 1), opacity 100ms linear; transition-delay: calc(var(--i) * var(--stagger)); }
.closed .cloud-billow { opacity: 1; transform: translate3d(0, 0, 0) scale(1) rotate(0deg); }
.opening .cloud-billow { opacity: 0; transform: translate3d(calc(var(--drift-x) * 1vw), calc(var(--drift-y) * 1vh), 0) scale(1.12) rotate(calc(var(--turn) * 1deg)); transition: transform var(--scatter-time) cubic-bezier(.45, 0, .6, 1), opacity calc(var(--scatter-time) - var(--fade-delay)) ease-in; transition-delay: calc(var(--i) * var(--stagger)), calc(var(--fade-delay) + var(--i) * var(--stagger)); }
@media (max-width: 760px) { .cloud-transition { --stagger: 6ms; } .cloud-long { --stagger: 14ms; } }
@media (prefers-reduced-motion: reduce) { .cloud-transition { display: none; } }
</style>
