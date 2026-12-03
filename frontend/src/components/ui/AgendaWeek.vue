<script setup lang="ts">
import { computed } from 'vue'
import { dayOf, timeRange } from '../../api'
import { courseTone, weekDates, type AgendaKind } from '../../schedule'
import { currentWeek } from '../../study'
type Item = { id: string; kind: AgendaKind; title: string; detail: string; startsAt: string; endsAt: string }
const props = defineProps<{ items: Item[]; weekStart: string }>()
const emit = defineEmits<{ select: [id: string] }>()
const weekdays = ['周一','周二','周三','周四','周五','周六','周日']
const days = computed(() => weekDates(props.weekStart).map((date,index) => {
  const midnight = Date.parse(date + 'T00:00:00+08:00')
  const entries = props.items.filter(item => Date.parse(item.startsAt) < midnight + 86400000 && Date.parse(item.endsAt) > midnight).map(item => ({ item, start: Math.max(0, (Date.parse(item.startsAt)-midnight)/60000), end: Math.min(1440,(Date.parse(item.endsAt)-midnight)/60000), lane:0, lanes:1 })).sort((a,b)=>a.start-b.start || a.end-b.end)
  let cluster: typeof entries = [], until = 0
  function finish() {
    const ends: number[] = []
    for (const entry of cluster) {
      const free = ends.findIndex(end => end <= entry.start)
      entry.lane = free < 0 ? ends.length : free
      ends[entry.lane] = entry.end
    }
    for (const entry of cluster) entry.lanes = Math.max(1, ends.length)
    cluster = []
  }
  for (const entry of entries) { if (cluster.length && entry.start >= until) { finish(); until=0 }; cluster.push(entry); until=Math.max(until,entry.end) }
  finish()
  return { label: weekdays[index], date, entries, today:date===dayOf(new Date().toISOString()) }
}))
const range = computed(() => {
  const entries=days.value.flatMap(day=>day.entries)
  return { start: Math.floor(Math.min(480,...entries.map(e=>e.start))/60)*60, end: Math.ceil(Math.max(1200,...entries.map(e=>e.end))/60)*60 }
})
const height = computed(() => (range.value.end-range.value.start)*.7)
const ticks = computed(() => Array.from({length:(range.value.end-range.value.start)/60+1},(_,i)=>range.value.start+i*60))
const timeLabel = (minute:number) => String(Math.floor(minute/60)).padStart(2,'0')+':00'
</script>
<template>
  <section class="lumen-week desktop-only notebook" aria-label="一周安排时间图">
    <div class="lumen-week-caption"><h2>{{ weekStart===currentWeek()?'本周日程':'下周日程' }}</h2><p>点击安排查看详情；所有时间均为北京时间。</p></div>
    <div class="lumen-week-scroll"><div class="lumen-week-grid" :style="{ '--week-height':height+'px' }">
      <div class="week-axis-heading">时间</div>
      <div v-for="day in days" :key="day.date" class="week-day-heading" :class="{ 'week-today':day.today }"><b>{{ day.label }}</b><span>{{ day.date.slice(5).replace('-',' / ') }}</span></div>
      <div class="week-time-axis"><time v-for="tick in ticks" :key="tick" :style="{top:(tick-range.start)*.7+'px'}">{{ timeLabel(tick) }}</time></div>
      <div v-for="day in days" :key="day.date+'-events'" class="week-day-column" :class="{ 'week-today':day.today }">
        <button v-for="entry in day.entries" :key="entry.item.kind+entry.item.id" type="button" class="week-event" :class="['week-event-'+entry.item.kind,{'note-course':['course','personal'].includes(entry.item.kind),'is-personal':entry.item.kind==='personal','week-event-roomy':entry.end-entry.start>=90,'week-event-tiny':entry.end-entry.start<45}]" :data-tone="courseTone(entry.item.title)" :style="{top:(entry.start-range.start)*.7+'px',height:Math.max(18,(entry.end-entry.start)*.7)+'px',left:'calc('+entry.lane/entry.lanes*100+'% + 4px)',width:'calc('+100/entry.lanes+'% - 8px)'}" :title="entry.item.title+' · '+timeRange(entry.item)+(entry.lanes>1?' · 时间重叠':'')" :aria-label="entry.item.title+' '+timeRange(entry.item)+'，查看详情'" @click="emit('select','arrangement-'+entry.item.kind+entry.item.id)"><strong>{{ entry.item.title }}</strong><small v-if="entry.end-entry.start>=60">{{ timeRange(entry.item) }}</small></button>
      </div>
    </div></div>
    <div class="week-category-legend"><span><i class="legend-course"></i>课程</span><span><i class="legend-personal"></i>私人安排</span><span><i class="legend-seat"></i>座位预约</span><span><i class="legend-service"></i>服务预约</span><span><i class="legend-activity"></i>组队活动</span></div>
  </section>
</template>
<style scoped>
.lumen-week{background:var(--night-panel,white);border:1px solid var(--line);border-radius:20px;padding:22px;margin:0 0 30px}
.lumen-week-caption{display:flex;flex-wrap:wrap;justify-content:space-between;gap:12px;align-items:center;margin-bottom:20px}.lumen-week-caption h2{font-size:19px;margin:0}.lumen-week-caption p{font-size:12px;color:var(--muted);margin:0}
.lumen-week-scroll{overflow:auto;border:1px solid var(--line);border-radius:12px;padding-bottom:12px}.lumen-week-grid{display:grid;grid-template-columns:58px repeat(7,minmax(0,1fr));min-width:740px}
.week-axis-heading,.week-day-heading{background:var(--night-panel,#fafaf8);border-bottom:1px solid var(--line);text-align:center;padding:12px 3px;font-size:12px;color:var(--muted)}.week-day-heading{display:flex;flex-direction:column;gap:5px}.week-day-heading b{font-weight:600}.week-day-heading span{font-size:11px;color:var(--faint)}.week-day-heading.week-today{background:var(--violetSoft);color:var(--violet)}
.week-time-axis{position:relative;height:var(--week-height)}.week-time-axis time{position:absolute;right:8px;font-size:10px;color:var(--faint);transform:translateY(-50%)}.week-time-axis time:first-child{transform:translateY(2px)}.week-day-column{height:var(--week-height);border-left:1px solid var(--line);position:relative;background:repeating-linear-gradient(transparent 0,transparent 41px,var(--line) 41px,var(--line) 42px)}.week-day-column.week-today{background-color:var(--theme-tint-6f5cff05,var(--night-accent-surface-2,#6f5cff05))}
.week-event{box-sizing:border-box;position:absolute;min-height:0;min-width:0;margin:0;text-align:left;display:flex;flex-direction:column;align-items:stretch;gap:3px;padding:4px 6px;border:1px solid var(--line);border-radius:8px;overflow:hidden;font:inherit;line-height:1.3;cursor:pointer}
.week-event strong{flex-shrink:0;margin:0;font-size:12px;font-weight:600;line-height:15px;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}.week-event small{flex-shrink:0;font-size:10px;line-height:13px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}.week-event-roomy strong{white-space:normal;overflow-wrap:anywhere;display:-webkit-box;-webkit-line-clamp:2;-webkit-box-orient:vertical}.week-event-tiny{padding:1px 3px;gap:0}.week-event-tiny strong{font-size:10px;line-height:14px}
.week-event.note-course{border:1px solid color-mix(in srgb,var(--note-color) 30%,var(--note-grid));border-radius:8px}.week-event.note-course.is-personal{border-style:dashed}
.week-event-seat{background:var(--violetSoft);border-color:var(--theme-tint-d9d1ff,var(--night-accent,#d9d1ff));color:var(--theme-tint-4b3ca8,var(--night-accent,#4b3ca8))}.week-event-service{background:var(--night-accent-surface,#e3eeff);border-color:var(--night-accent,#c9dcff);color:var(--night-accent,#315ca8)}.week-event-activity{background:var(--mintSoft);border-color:var(--night-success,#bfe5d6);color:var(--night-success,#1c7757)}
.week-category-legend{display:flex;flex-wrap:wrap;gap:20px;font-size:12px;color:var(--muted);margin-top:17px}.week-category-legend>span{display:flex;gap:7px;align-items:center}.week-category-legend i{width:12px;height:12px;border:1px solid var(--line);border-radius:3px}.legend-course{background:var(--night-panel,#e8ded0);border-color:var(--night-line,#b99770)!important}.legend-personal{background:var(--surface);border-style:dashed!important}.legend-seat{background:var(--violetSoft);border-color:var(--theme-tint-d9d1ff,var(--night-accent,#d9d1ff))!important}.legend-service{background:var(--night-accent-surface,#e3eeff);border-color:var(--night-accent,#c9dcff)!important}.legend-activity{background:var(--mintSoft);border-color:var(--night-success,#bfe5d6)!important}
</style>
