<script setup lang="ts">
import LibraryScene from './ui/LibraryScene.vue'
defineProps<{ title: string; description: string; variant?: 'welcome' }>()
</script>

<template>
  <section class="mobile-intro" :class="{ 'mobile-intro--welcome': variant === 'welcome' }">
    <div class="mobile-intro-scene"><LibraryScene /><span>给专注，留一个位置。</span></div>
    <div class="mobile-intro-copy"><h1><slot name="title">{{ title }}</slot></h1><p>{{ description }}</p></div>
  </section>
</template>

<style scoped>
.mobile-intro { margin: 8px 16px 0; }
.mobile-intro-scene { position: relative; overflow: hidden; border-radius: 18px; height: 156px; background: var(--hero-bg); isolation: isolate; }
.mobile-intro-scene :deep(.library-scene) { position: absolute; inset: 0; width: 100%; height: 100%; margin: 0; }
.mobile-intro-scene :deep(img) { object-fit: cover; object-position: center 62%; mask-image: none; }
.mobile-intro-scene::after { content: ''; position: absolute; inset: 50% 0 0; background: linear-gradient(transparent, #10151d99); pointer-events: none; }
.mobile-intro-scene > span { position: absolute; z-index: 1; bottom: 14px; left: 16px; color: #fff; font-size: 16px; font-weight: 600; }
.mobile-intro-copy { padding-block: 18px 0; }
.mobile-intro-copy h1 { margin: 0; font-size: 24px; font-weight: 700; line-height: 1.35; letter-spacing: -.03em; color: var(--ink); }
.mobile-intro-copy p { margin: 8px 0 0; font-size: 14px; line-height: 1.65; color: var(--muted); }
.mobile-intro--welcome .mobile-intro-scene { height: clamp(168px, 28svh, 232px); }
.mobile-intro--welcome .mobile-intro-copy { padding-top: 24px; }
.mobile-intro--welcome .mobile-intro-copy h1 { max-width: 9em; font-size: 30px; }
</style>
