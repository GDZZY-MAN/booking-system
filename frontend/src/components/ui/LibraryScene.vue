<script setup lang="ts">
import { computed } from 'vue'
import { useMobile } from '../../mobile'
import { currentTheme, themeChoices } from '../../theme'

const mobile = useMobile()
const scene = computed(() => themeChoices.find(theme => theme.id === currentTheme.value)!.heroTone)
</script>

<template>
  <div v-if="!mobile" class="library-scene" aria-hidden="true">
    <img :src="`/images/reading-room-${scene}.webp`" alt="" width="1536" height="1024"
      fetchpriority="high" decoding="async" draggable="false" />
  </div>
</template>

<style scoped>
.library-scene { position: absolute; inset: 0 0 0 max(32%,calc((100% - 1240px)/2 + 400px)); z-index: 0; overflow: hidden; pointer-events: none; user-select: none; }
.library-scene img { display: block; width: 100%; height: 100%; object-fit: cover; object-position: right 60%; mask-image: linear-gradient(to right,transparent,#000 24%),linear-gradient(to bottom,#000 78%,transparent); mask-composite: intersect; }
@media(max-width:760px) {
  .library-scene { position: relative; inset: auto; order: 1; width: 100%; height: 210px; flex: none; }
  .library-scene img { object-position: center 65%; mask-image: linear-gradient(to bottom,transparent,#000 12%,#000 78%,transparent); mask-composite: add; }
}
</style>
