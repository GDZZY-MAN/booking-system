<script setup lang="ts">
import { onBeforeUnmount, ref } from 'vue'

const surface = ref<HTMLElement>()
let frame = 0
onBeforeUnmount(() => cancelAnimationFrame(frame))
function follow(event: PointerEvent) {
  if (event.pointerType === 'touch' || matchMedia('(prefers-reduced-motion: reduce)').matches || frame) return
  const { clientX, clientY } = event
  frame = requestAnimationFrame(() => {
    frame = 0
    const el = surface.value
    if (!el) return
    const rect = el.getBoundingClientRect()
    el.style.setProperty('--spot-x', `${clientX - rect.left}px`)
    el.style.setProperty('--spot-y', `${clientY - rect.top}px`)
  })
}
</script>
<template><div ref="surface" class="bits-surface" @pointermove="follow"><slot /></div></template>
<style>
.bits-surface { position: relative; isolation: isolate; overflow: hidden; }
.bits-surface::before { content: ''; position: absolute; inset: 0; z-index: -1; pointer-events: none; opacity: 0; background: radial-gradient(380px circle at var(--spot-x, 50%) var(--spot-y, 50%), var(--night-success-surface-9, #c6f99016), transparent 70%); transition: opacity .3s; }
@media(hover: hover) { .bits-surface:hover::before { opacity: 1; } }
</style>
