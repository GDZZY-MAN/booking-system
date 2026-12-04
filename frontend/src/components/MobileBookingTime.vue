<script setup lang="ts">
import { timeRange, today, type Slot } from '../api'

defineProps<{ date: string; start: string; slots: Slot[]; loading: boolean; error: string; findingDate?: boolean; nextDateMessage?: string }>()
defineEmits<{ dateChange: [date: string]; slotChange: [start: string]; retry: []; nextDate: [] }>()
const weekday = new Intl.DateTimeFormat('zh-CN', { weekday: 'short', timeZone: 'Asia/Shanghai' })
function days() {
  return Array.from({ length: 7 }, (_, offset) => {
    const iso = today(offset)
    const label = offset === 0 ? '今天' : offset === 1 ? '明天' : weekday.format(new Date(iso + 'T12:00:00+08:00'))
    return { iso, label, number: Number(iso.slice(-2)) }
  })
}
</script>

<template>
  <div class="booking-calendar">
    <fieldset>
      <legend>预约日期 <small>{{ date }}</small></legend>
      <div class="date-options">
        <button v-for="day in days()" :key="day.iso" type="button" :aria-pressed="date === day.iso"
          :aria-label="day.label + '，' + day.iso" @click="date !== day.iso && $emit('dateChange', day.iso)">
          <span>{{ day.label }}</span><strong>{{ day.number }}</strong>
        </button>
      </div>
    </fieldset>
    <fieldset :aria-busy="loading">
      <legend>预约时段 <small>北京时间</small></legend>
      <p v-if="loading" role="status">正在加载时段…</p>
      <p v-else-if="error" class="notice error" role="alert">{{ error }} <button type="button" class="text-button" @click="$emit('retry')">重试</button></p>
      <div v-else-if="!slots.length" class="notice"><p role="status">当天暂无可约时段，请换一天。</p><button v-if="date < today(6)" type="button" class="text-button" :disabled="findingDate" @click="$emit('nextDate')">{{ findingDate ? '正在查找…' : '查看下一个可约日期' }}</button><p v-if="nextDateMessage" role="status">{{ nextDateMessage }}</p></div>
      <div v-else class="time-options">
        <button v-for="slot in slots" :key="slot.startsAt" type="button" :aria-pressed="start === slot.startsAt"
          @click="start !== slot.startsAt && $emit('slotChange', slot.startsAt)">{{ timeRange(slot) }}</button>
      </div>
    </fieldset>
  </div>
</template>

<style scoped>
.booking-calendar { display: grid; gap: 20px; container: booking-calendar / inline-size; min-width: 0; }
.booking-calendar fieldset { min-width: 0; margin: 0; padding: 0; border: 0; }
.booking-calendar legend { width: 100%; margin-bottom: 9px; padding: 0; color: var(--ink); font-size: 1rem; font-weight: 670; }
.booking-calendar small { margin-inline-start: 5px; color: var(--muted); font-size: .77rem; font-weight: 450; font-variant-numeric: tabular-nums; }
.date-options, .time-options { display: grid; gap: 4px; }
.date-options { grid-template-columns: repeat(4, minmax(44px,1fr)); }
@container booking-calendar (min-width: 20.8rem) { .date-options { grid-template-columns: repeat(7, minmax(44px,1fr)); } }
.time-options { grid-template-columns: repeat(auto-fit,minmax(min(100%, 8.2rem),1fr)); gap: 8px; }
.booking-calendar button:not(.text-button) { min-height: 48px; padding: 6px 2px; border: 1px solid var(--line); border-radius: 12px; background: var(--white); color: var(--ink); font: inherit; font-variant-numeric: tabular-nums; cursor: pointer; }
.date-options button { display: grid; place-content: center; gap: 2px; }
.date-options span { font-size: .74rem; }
.date-options strong { font-size: 1.08rem; }
.booking-calendar button[aria-pressed=true] { border-color: var(--selected-border); background: var(--action-soft-bg); color: var(--action-soft-fg); box-shadow: inset 0 0 0 1px var(--selected-border); font-weight: 650; }
.booking-calendar p { margin: 0; }
</style>
