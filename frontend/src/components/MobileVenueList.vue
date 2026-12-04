<script setup lang="ts">
import { quietLevels, spaceTypes } from '../campus'
import { minutesLabel, type Venue } from '../library'
import LumenIcon from './ui/LumenIcon.vue'
defineProps<{ venues: Venue[]; facilities?: boolean }>()
</script>

<template>
  <ul class="venue-list" aria-label="预约场馆列表">
    <li v-for="venue in venues" :key="venue.slug">
      <RouterLink :to="'/library/' + venue.slug" class="venue-row" :aria-label="'预约座位，' + venue.name">
        <img v-if="venue.cover" :src="venue.cover" alt="" loading="lazy" width="58" height="64" />
        <span v-else class="venue-symbol"><LumenIcon :name="venue.spaceType === 'DISCUSSION' ? 'users' : venue.spaceType === 'STUDY' ? 'seat' : 'library'" /></span>
        <span class="venue-copy">
          <strong>{{ venue.name }}</strong>
          <span>{{ venue.address || spaceTypes[venue.spaceType] }} · 共 {{ venue.seatCount }} 座</span>
          <span class="venue-hours"><LumenIcon name="clock" />{{ minutesLabel(venue.openMinute) }}–{{ minutesLabel(venue.closeMinute) }}</span>
          <small v-if="facilities">{{ [quietLevels[venue.quietLevel], venue.powerCount > 0 && '有插座', venue.windowCount > 0 && '有靠窗座位'].filter(Boolean).join(' · ') }}</small>
        </span>
        <LumenIcon class="venue-chevron" name="chevron" />
      </RouterLink>
    </li>
  </ul>
</template>

<style scoped>
.venue-list { margin: 0; padding: 0; list-style: none; border: 1px solid var(--line); border-radius: 18px; background: var(--white); }
.venue-list li { margin: 0; padding: 0; }
.venue-list li + li { border-top: 1px solid var(--line); }
.venue-row { display: grid; grid-template-columns: auto minmax(0, 1fr) auto; gap: 13px; align-items: center; padding: 16px 14px; border-radius: 17px; color: var(--ink); text-decoration: none; }
.venue-row:active { background: var(--surface); }
.venue-row > img, .venue-symbol { width: 52px; height: 60px; object-fit: cover; border-radius: 12px; }
.venue-symbol { display: grid; place-items: center; background: var(--action-soft-bg); color: var(--action-soft-fg); }
.venue-symbol svg { width: 26px; height: 26px; }
.venue-copy { display: grid; gap: 4px; overflow-wrap: anywhere; }
.venue-copy strong { color: var(--ink); font-size: 1.04rem; line-height: 1.35; font-weight: 680; }
.venue-copy > :is(span,small) { color: var(--muted); font-size: .8rem; line-height: 1.5; }
.venue-hours { display: inline-flex; align-items: center; gap: 4px; font-variant-numeric: tabular-nums; }
.venue-hours svg { width: 13px; height: 13px; }
.venue-chevron { width: 15px; height: 15px; color: var(--muted); }
</style>
