<script setup lang="ts">
import { currentTheme } from '../theme'
defineProps<{ title: string; description: string }>()
</script>

<template>
  <section class="intro" aria-labelledby="intro-title">
    <div class="intro-photo"><img :src="currentTheme === 'night-purple' ? '/images/reading-room-night.webp' : '/images/reading-room-day.webp'" alt="" width="1024" height="680" fetchpriority="high" /></div>
    <h1 id="intro-title">{{ title }}</h1>
    <p>{{ description }}</p>
  </section>
</template>

<style scoped>
.intro { margin: 6px 20px 0; }
.intro-photo { height: clamp(132px, 27svh, 255px); overflow: hidden; border-radius: 22px; background: var(--surface); }
.intro img { width: 100%; height: 100%; display: block; object-fit: cover; object-position: 56% 57%; }
.intro h1 { margin: 22px 0 6px; font-size: clamp(1.8rem, 7vw, 2.3rem); letter-spacing: -.045em; line-height: 1.25; }
.intro p { margin: 0; font-size: .94rem; line-height: 1.6; color: var(--muted); }
</style>
