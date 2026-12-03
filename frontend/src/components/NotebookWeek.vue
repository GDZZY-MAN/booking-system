<script setup lang="ts">
import { computed } from 'vue'
import { weekdays, minuteText, type Busy } from '../study'
import { courseTone, weekDates } from '../schedule'
import { layoutDay, timelineRange } from '../timeline'
const props = defineProps<{ rows: Busy[]; week: string }>()
const emit = defineEmits<{ select: [index: number] }>()
const items = computed(() => props.rows.map((row, id) => ({ ...row, id, personal:row.kind==='PERSONAL' })))
const range = computed(() => timelineRange(items.value))
const days = computed(() => weekDates(props.week).map((date, i) => ({ date, label: weekdays[i], entries: layoutDay(items.value, i + 1) })))
const today = new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Shanghai' }).format(new Date())
const scale = .85
function cardState(entry:ReturnType<typeof layoutDay>[number]){return {'is-personal':entry.item.personal,'is-overlap':entry.lanes>1,'is-compact':entry.item.endMinute!-entry.item.startMinute!<50,'is-short-overlap':entry.lanes>1 && entry.item.endMinute!-entry.item.startMinute!<90}}
</script>
<template>
  <div class="notebook-week-scroll" tabindex="0" role="region" aria-label="按实际时间排列的周课表，可横向滚动">
    <div class="notebook-week-grid" :style="{ '--notebook-height': (range.end-range.start)*scale+'px', '--notebook-hour':60*scale+'px' }">
      <div class="notebook-axis-head">时间</div>
      <div v-for="day in days" :key="day.date" class="notebook-day-head" :class="{ 'is-today':day.date===today }"><b>{{ day.label }}</b><span>{{ day.date.slice(5).replace('-', ' / ') }}</span></div>
      <div class="notebook-axis"><time v-for="tick in range.ticks" :key="tick" :style="{top:(tick-range.start)*scale+'px'}">{{ minuteText(tick) }}</time></div>
      <div v-for="day in days" :key="day.date+'-column'" class="notebook-day-column" :class="{'is-today':day.date===today}">
        <button v-for="entry in day.entries" :key="entry.item.id" type="button" class="note-course course-card" :class="cardState(entry)" :data-tone="courseTone(entry.item.label)" :style="{top:(entry.item.startMinute!-range.start)*scale+'px',height:Math.max(2,(entry.item.endMinute!-entry.item.startMinute!)*scale-2)+'px',left:`calc(${entry.lane/entry.lanes*100}% + 4px)`,width:`calc(${100/entry.lanes}% - 8px)`}" :aria-label="day.label+' '+entry.item.label+' '+minuteText(entry.item.startMinute!)+'–'+minuteText(entry.item.endMinute!)+(entry.lanes>1?'，时间重叠':'')+'，编辑'" :title="entry.item.label+' '+minuteText(entry.item.startMinute!)+'–'+minuteText(entry.item.endMinute!)" @click="emit('select',entry.item.id)"><small>{{ entry.item.personal?'私人安排':entry.lanes>1?'课程 · 时间重叠':'课程' }}</small><strong>{{ entry.item.label }}</strong><time>{{ minuteText(entry.item.startMinute!) }}–{{ minuteText(entry.item.endMinute!) }}</time></button>
      </div>
    </div>
  </div>
</template>
