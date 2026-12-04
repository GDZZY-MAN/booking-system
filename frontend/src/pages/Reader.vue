<script setup lang="ts">
import { computed, nextTick, onUnmounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ApiError, api, dayOf, message, timeOf, timeRange, today, workspaceFor, type Viewer } from '../api'
import { effectiveReservationStatus, reservationStatus, type SeatReservation } from '../library'
import type { ActivityArrangement, StudyProfile } from '../study'
import { agendaLabels, scheduleEntries, overlaps, type AgendaKind } from '../schedule'
import SiteHeader from '../components/SiteHeader.vue'
import AgendaWeek from '../components/ui/AgendaWeek.vue'
import LumenIcon from '../components/ui/LumenIcon.vue'
import { useMobile } from '../mobile'
const mobile = useMobile()
const router = useRouter(), route = useRoute()
const timetables=ref<Record<string,StudyProfile>>({}),scheduleErrors=ref<Record<string,string>>({}),scheduleLoading=ref(false)
const kind=ref<AgendaKind|'all'>('all')
const seats = ref<SeatReservation[]>([]), activities = ref<ActivityArrangement[]>([])
const profile = ref<Viewer>()
const loading = ref(true), busy = ref(false)
const error = ref(''), notice = ref('')
const period = ref(['today','week','next','all'].includes(String(route.query.period))?String(route.query.period):'today')
const now = ref(Date.now())
const expanded = ref('')
const timer = setInterval(() => { now.value = Date.now() }, 30000)
onUnmounted(() => clearInterval(timer))
const activityIds = computed(() => new Set(activities.value.map(activity => activity.id)))
const seatsByGroup = computed(() => {
  const grouped = new Map<string, SeatReservation>()
  for (const seat of seats.value) {
    if (seat.groupId && !grouped.has(seat.groupId)) grouped.set(seat.groupId, seat)
  }
  return grouped
})
const agenda = computed(() => [
  ...Object.entries(timetables.value).flatMap(([week,p])=>scheduleEntries(p,week,now.value)),
  ...seats.value.map(row => ({ ...row, status: effectiveReservationStatus(row, now.value) })).filter(row => !row.groupId || !activityIds.value.has(row.groupId)).map(row => ({ id: row.id, kind: 'seat' as const, row, startsAt: row.startsAt, endsAt: row.endsAt,
    title: row.venueName, detail: row.area + ' · ' + row.seatLabel, status: reservationStatus[row.status],
    live: ['RESERVED', 'ACTIVE'].includes(row.status) && new Date(row.endsAt).getTime() > now.value })),
  ...activities.value.map(activity => {
    const originalSeat = seatsByGroup.value.get(activity.id)
    const seat=originalSeat?{...originalSeat,status:effectiveReservationStatus(originalSeat,now.value)}:undefined
    return { id:activity.id,kind:'activity' as const,row:{...activity,seat},startsAt:activity.startsAt,endsAt:activity.endsAt,
      title:activity.title,detail:seat ? seat.venueName+' · '+seat.seatLabel+'（'+reservationStatus[seat.status]+'）' : '已约定活动时间 · 未预约座位',
      status:activity.state==='CANCELLED'?'活动已取消':Date.parse(activity.endsAt)<=now.value?'活动已结束':activity.conflict?'时间有冲突，请协商':'活动时间已确定',
      live:activity.state==='CONFIRMED' && Date.parse(activity.endsAt)>now.value }
  }),
].sort((a, b) => Date.parse(a.startsAt) - Date.parse(b.startsAt)))
const monday = computed(() => {
  const day = new Date(dayOf(new Date(now.value).toISOString()) + 'T00:00:00Z')
  day.setUTCDate(day.getUTCDate() - (day.getUTCDay() + 6) % 7)
  return day.toISOString().slice(0, 10)
})
const weekEnd = computed(() => new Date(Date.parse(monday.value + 'T00:00:00Z') + 7 * 86400000).toISOString().slice(0, 10))
const calendarWeek=computed(()=>period.value==='next'?weekEnd.value:monday.value)
const calendarEnd=computed(()=>new Date(Date.parse(calendarWeek.value+'T00:00:00Z')+7*86400000).toISOString().slice(0,10))
const visible = computed(() => agenda.value.filter(item => (kind.value==='all' || item.kind===kind.value) && (period.value === 'all'
  ? item.kind!=='course' && item.kind!=='personal'
  : period.value === 'today' ? dayOf(item.startsAt) === today() : dayOf(item.startsAt)>=calendarWeek.value && dayOf(item.startsAt)<calendarEnd.value)))
watch(period,()=>{if(period.value==='all' && ['course','personal'].includes(kind.value))kind.value='all'})
const conflicting=computed(()=>{
 const entries=agenda.value.filter(item=>!['已取消','活动已取消'].includes(item.status))
 return new Set(entries.filter(a=>entries.some(b=>a!==b && overlaps(a,b))).map(item=>item.kind+item.id))
})
const groups = computed(() => {
  const days = new Map<string, typeof visible.value>()
  for (const item of visible.value) {
    const day = dayOf(item.startsAt)
    const entries = days.get(day)
    if (entries) entries.push(item)
    else days.set(day, [item])
  }
  return [...days].map(([day, items]) => ({
    day,
    items,
    conflict: items.some(item => conflicting.value.has(item.kind + item.id)),
  }))
})
const next = computed(() => agenda.value.find(item => item.live && (kind.value==='all'||item.kind===kind.value)))
async function showNext() {
  const item = next.value
  if (!item) return
  if (!visible.value.includes(item)) period.value = dayOf(item.startsAt)>=monday.value && dayOf(item.startsAt)<weekEnd.value?'week':dayOf(item.startsAt)>=weekEnd.value && dayOf(item.startsAt)<new Date(Date.parse(weekEnd.value+'T00:00:00Z')+7*86400000).toISOString().slice(0,10)?'next':'all'
  await nextTick()
  await focusArrangement('arrangement-' + item.kind + item.id)
}
let seatRefreshVersion=0
let scheduleVersion=0
onUnmounted(()=>{scheduleVersion++})
async function loadSchedules(){
 const version=++scheduleVersion;scheduleLoading.value=true
 const weeks=[monday.value,weekEnd.value],results=await Promise.allSettled(weeks.map(week=>api<StudyProfile>('/reader/study/profile?week='+week)))
 if(version!==scheduleVersion)return
 const profiles:Record<string,StudyProfile>={},errors:Record<string,string>={}
 results.forEach((r,i)=>{const week=weeks[i]!;if(r.status==='fulfilled')profiles[week]=r.value;else errors[week]=(i===0?'本周':'下周')+'课表暂时无法加载：'+message(r.reason)})
 timetables.value=profiles;scheduleErrors.value=errors;scheduleLoading.value=false
}
watch(monday,()=>void loadSchedules())
onUnmounted(()=>{seatRefreshVersion++})
async function load() {
  seatRefreshVersion++
  loading.value = true; error.value = ''; now.value = Date.now()
  try {
    const me = await api<Viewer>('/auth/me')
    if (me.role !== 'READER') { await router.replace(workspaceFor(me.role)); return }
    profile.value = me
    const [space, activity] = await Promise.allSettled([
      api<SeatReservation[]>('/reader/reservations'),
      api<ActivityArrangement[]>('/reader/study/arrangements'),
      loadSchedules(),
    ])
    if (space.status === 'fulfilled') seats.value = space.value
    else { seats.value = []; error.value = '座位安排未能加载：' + message(space.reason) }
    if (activity.status === 'fulfilled') activities.value = activity.value
    else { activities.value = []; error.value += ' 活动安排未能加载：' + message(activity.reason) }
  } catch (issue) {
    if (issue instanceof ApiError && issue.status === 401) await router.replace('/reader/login')
    else error.value = message(issue)
  } finally { loading.value = false }
}
async function perform(path: string, body?: unknown) {
  if (busy.value) return
  const reservationId = path.split('/').at(-2)
  const reservation = seats.value.find(row => String(row.id) === reservationId)
  const detail = reservation ? reservation.venueName + ' · ' + reservation.area + ' · ' + reservation.seatLabel
    + '\n' + dayOf(reservation.startsAt) + ' ' + timeRange(reservation) + '\n' : ''
  const prompt = path.endsWith('/finish') ? '确认结束使用？确认后立即释放座位。' : '确认取消这笔预约？确认后座位将释放。'
  if (!window.confirm(detail + prompt + '\n此操作只影响你自己的座位。')) return
  busy.value = true; error.value = ''; notice.value = ''
  try {
    await api(path, 'POST', body); await load()
    notice.value = path.endsWith('/finish') ? '座位已释放。' : '预约已取消。'
  } catch (issue) { error.value = message(issue) }
  finally { busy.value = false }
}
function refreshReservations() {
  if (document.hidden || busy.value || loading.value) return
  const version = ++seatRefreshVersion
  void api<SeatReservation[]>('/reader/reservations').then(rows => {
    if (version !== seatRefreshVersion || busy.value || loading.value) return
    seats.value = rows
    now.value = Date.now()
  }).catch(() => {})
}
const refreshTimer = setInterval(refreshReservations, 15000)
document.addEventListener('visibilitychange', refreshReservations)
onUnmounted(() => {
  clearInterval(refreshTimer)
  document.removeEventListener('visibilitychange', refreshReservations)
})
async function focusArrangement(id: string) {
  if (mobile.value) expanded.value = id
  await nextTick()
  const element = document.getElementById(id)
  element?.focus({ preventScroll: true })
  element?.scrollIntoView({ behavior: matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth', block: 'center' })
}
void load()
</script>
<template>
  <SiteHeader />
  <main id="main" class="content-width page-space agenda-page">
    <template v-if="mobile">
      <div class="agenda-mobile-heading"><h1>我的安排</h1></div>
      <RouterLink class="agenda-timetable-entry" :to="{ path: '/reader/timetable', query: { returnTo: '/reader' } }">
        <span class="agenda-timetable-icon"><LumenIcon name="calendar" /></span>
        <span><strong>我的课表</strong><small>查看课程 · 导入课表</small></span>
        <LumenIcon name="chevron" />
      </RouterLink>
    </template>
    <div v-else class="panel-heading"><h1>我的安排</h1>
      <div class="actions"><RouterLink class="button button-small" to="/reader/timetable">我的课表</RouterLink><RouterLink class="button button-small" to="/reader/study">学习组队</RouterLink><button class="text-button" :disabled="busy || loading" @click="load">刷新安排</button></div></div>
    <p v-if="profile && !mobile" class="muted">课程、私人安排、座位预约与组队活动，统一按北京时间显示。</p>
    <p v-if="loading" role="status">正在加载安排…</p>
    <p v-if="error" class="notice error" role="alert">{{ error }}</p>
    <p v-if="notice" class="notice success" role="status">{{ notice }}</p><div v-if="Object.keys(scheduleErrors).length" class="notice" role="status"><p v-for="(text,week) in scheduleErrors" :key="week">{{ text }}</p><button class="text-button" :disabled="scheduleLoading" @click="loadSchedules">重试加载课表</button></div>
    <section v-if="!mobile && next" class="agenda-next" aria-label="下一项安排">
      <div><span>{{ Date.parse(next.startsAt) <= now ? '正在进行' : '接下来' }} · {{ agendaLabels[next.kind] }}</span>
        <h2>{{ next.title }}</h2><p>{{ next.detail }}</p><strong>{{ dayOf(next.startsAt) }} · {{ timeRange(next) }}</strong></div>
      <div><p>{{ next.kind === 'seat' ? '按预约时间使用，到馆前即可联系同馆读者。' : next.kind === 'activity' ? '按约定时间参加，具体地点请与小组成员确认。' : next.kind==='course'?'按课表时间上课；如有调整，请更新课表。':'给自己的安排留好时间。' }}</p>
        <button class="button button-small" @click="showNext">查看这项安排</button></div>
    </section>
    <div class="agenda-periods" role="group" aria-label="日程范围"><button v-for="tab in [{ id: 'today', label: '今天' }, { id: 'week', label: '本周' }, { id: 'next', label: '下周' }, { id: 'all', label: '预约记录' }]" :key="tab.id" class="button button-small" :aria-pressed="period === tab.id" @click="period = tab.id">{{ tab.label }}</button></div>
    <div v-if="mobile" class="agenda-mobile-filter">
      <label>安排类型<select v-model="kind"><option value="all">全部</option><template v-for="(label, key) in agendaLabels" :key="key"><option v-if="period !== 'all' || (key !== 'course' && key !== 'personal')" :value="key">{{ label }}</option></template></select></label>
      <button type="button" class="text-button" :disabled="busy || loading" @click="load">刷新安排</button>
    </div>
    <div v-else class="agenda-type-filters" role="group" aria-label="安排类型"><button type="button" :aria-pressed="kind==='all'" @click="kind='all'">全部</button><button v-for="(label,key) in agendaLabels" v-show="period!=='all' || !['course','personal'].includes(key)" :key="key" type="button" :aria-pressed="kind===key" @click="kind=key">{{ label }}</button></div><p v-if="!mobile && (period==='week'||period==='next')" class="muted">{{ period==='next'?'下周':'本周' }}从周一开始，包含已保存的课程与私人安排；点击日历卡片查看下方详情。</p><p v-if="!mobile && period==='all'" class="muted">这里保留预约和组队活动记录，课程与私人安排请在今天、本周或下周查看。</p>
    <AgendaWeek v-if="(period === 'week'||period==='next') && visible.length" :items="visible" :week-start="calendarWeek" @select="focusArrangement" />
    <section v-if="!visible.length && !loading" class="panel agenda-empty"><h2>{{ period === 'all' ? '暂无预约记录' : '这段时间没有安排' }}</h2><p class="muted">可以添加课程、预约座位，或邀请朋友一起自习。</p><div class="actions"><RouterLink class="button button-dark" to="/libraries">找座位</RouterLink><RouterLink class="button button-outline" to="/reader/study">学习组队</RouterLink></div></section>
    <section v-for="{ day, items, conflict } in groups" :key="day" class="agenda-day" :aria-label="day + ' 的安排'"><h2>{{ day }} <small v-if="day === today()">今天</small><span v-if="mobile && period !== 'all' && conflict" class="agenda-day-conflict">时间重叠</span></h2>
      <div :class="{ 'agenda-mobile-list': mobile }">
      <article v-for="item in items" :key="item.kind + item.id" :id="'arrangement-' + item.kind + item.id" tabindex="-1" class="panel agenda-item" :class="{ 'agenda-live': item.live, 'agenda-item-mobile': mobile }">
        <button v-if="mobile" class="agenda-row" type="button"
          :aria-expanded="expanded === 'arrangement-' + item.kind + item.id"
          :aria-controls="'arrangement-details-' + item.kind + item.id"
          @click="expanded = expanded === 'arrangement-' + item.kind + item.id ? '' : 'arrangement-' + item.kind + item.id">
          <span class="agenda-row-time"><strong>{{ timeOf(item.startsAt) }}</strong><small>{{ timeOf(item.endsAt) }}</small></span>
          <span class="agenda-row-copy"><strong class="agenda-row-title">{{ item.title }}</strong>
            <span class="agenda-row-meta"><span>{{ agendaLabels[item.kind] }}</span><span :class="{ 'is-current': item.live && Date.parse(item.startsAt) <= now }">{{ item.status }}</span></span>
          </span>
          <LumenIcon name="chevron" />
        </button>
        <template v-else>
        <div class="agenda-time"><strong>{{ timeRange(item) }}</strong><span>{{ agendaLabels[item.kind] }}</span></div>
        <div class="agenda-description"><h3>{{ item.title }}</h3><p>{{ item.detail }}</p><span class="status" :class="{ live: item.live }">{{ item.status }}</span><p v-if="period!=='all' && conflicting.has(item.kind+item.id)" class="agenda-overlap">时间与其他安排重叠，请自行核对。</p>

        </div>
        </template>
        <div :id="mobile ? 'arrangement-details-' + item.kind + item.id : undefined"
          v-show="!mobile || expanded === 'arrangement-' + item.kind + item.id" class="actions agenda-actions">
          <div v-if="mobile" class="agenda-row-details">
            <p>{{ item.detail }}</p>
            <p v-if="period !== 'all' && conflicting.has(item.kind + item.id)" class="agenda-overlap">时间与其他安排重叠，请自行核对。</p>
          </div>
          <RouterLink v-if="item.kind==='course'||item.kind==='personal'" class="button button-outline" :to="{path:'/reader/timetable',query:{week:item.week,entry:String(item.index),returnTo:'/reader'}}">编辑这项安排</RouterLink>
          <template v-if="item.kind === 'seat'">
            <button v-if="item.row.status === 'RESERVED' && Date.parse(item.startsAt) > now" class="button button-outline" :disabled="busy" @click="perform('/reader/reservations/' + item.id + '/cancel')">取消预约</button>
            <button v-if="item.row.status === 'ACTIVE'" class="button button-outline" :disabled="busy" @click="perform('/reader/reservations/' + item.id + '/finish')">结束使用</button>
            <RouterLink v-if="item.live" class="button button-dark" :to="'/library/' + item.row.slug + '/social'">馆内交流</RouterLink>
            <RouterLink v-if="item.row.groupId" class="button button-outline" :to="'/reader/groups/'+item.row.groupId">查看预约小组</RouterLink>
          </template>
          <template v-if="item.kind === 'activity'">
            <RouterLink class="button button-dark" :to="'/reader/groups/'+item.id">查看活动小组</RouterLink>
            <template v-if="item.row.seat">
              <button v-if="item.row.seat.status==='RESERVED' && Date.parse(item.row.seat.startsAt)>now" class="button button-outline" :disabled="busy" @click="perform('/reader/reservations/'+item.row.seat.id+'/cancel')">取消我的座位</button>
              <button v-if="item.row.seat.status==='ACTIVE'" class="button button-outline" :disabled="busy" @click="perform('/reader/reservations/'+item.row.seat.id+'/finish')">结束使用座位</button>
              <RouterLink v-if="['RESERVED','ACTIVE'].includes(item.row.seat.status) && Date.parse(item.row.seat.endsAt)>now" class="button button-outline" :to="'/library/'+item.row.seat.slug+'/social'">馆内交流</RouterLink>
            </template>
          </template>
        </div>
      </article>
      </div>
    </section>
  </main>
</template>

<style scoped>
.agenda-type-filters{display:flex;flex-wrap:wrap;gap:8px;margin:16px 0}.agenda-type-filters button{border:1px solid var(--line);border-radius:999px;background:var(--white);color:var(--muted);padding:9px 15px;font:inherit;font-size:13px;cursor:pointer;min-height:42px}.agenda-type-filters button[aria-pressed=true]{background:var(--soft);color:var(--accent);border-color:var(--accent)}.agenda-overlap{font-size:12px;color:var(--note-accent,var(--muted))}.agenda-type-filters button:focus-visible{outline:3px solid var(--focus);outline-offset:2px}


@media (max-width: 760px) {
  .agenda-timetable-entry {
    display: flex;
    align-items: center;
    gap: 12px;
    min-height: 72px;
    margin-bottom: 16px;
    padding: 12px 14px;
    border: 1px solid var(--selected-border);
    border-radius: 16px;
    background: var(--action-soft-bg);
    color: var(--action-soft-fg);
    text-decoration: none;
  }
  .agenda-timetable-icon {
    display: grid;
    place-items: center;
    flex: none;
    width: 40px;
    height: 40px;
    border-radius: 12px;
    background: var(--white);
  }
  .agenda-timetable-entry > span:nth-child(2) { display: grid; gap: 3px; }
  .agenda-timetable-entry strong { font-size: 1.06rem; font-weight: 650; }
  .agenda-timetable-entry small { font-size: .8rem; }
  .agenda-timetable-entry > svg { width: 16px; height: 16px; margin-inline-start: auto; }
  .agenda-timetable-entry:active { opacity: .8; }
  .agenda-mobile-list { border: 1px solid var(--line); border-radius: 16px; background: var(--white); }
  .agenda-page .agenda-mobile-list .agenda-item-mobile {
    display: block;
    padding: 0;
    margin: 0;
    border: 0;
    border-radius: 15px;
    background: transparent;
    box-shadow: none;
  }
  .agenda-page .agenda-mobile-list .agenda-item-mobile + .agenda-item-mobile { border-top: 1px solid var(--line); border-radius: 0; }
  .agenda-row {
    display: grid;
    grid-template-columns: 56px minmax(0, 1fr) 14px;
    align-items: start;
    gap: 12px;
    width: 100%;
    min-height: 88px;
    padding: 15px 14px;
    border: 0;
    border-radius: 15px;
    background: transparent;
    color: var(--ink);
    text-align: start;
    font: inherit;
    cursor: pointer;
  }
  .agenda-row:active { background: var(--surface); }
  .agenda-row-time { display: grid; gap: 2px; font-variant-numeric: tabular-nums; }
  .agenda-row-time strong { font-size: 1rem; line-height: 1.4; font-weight: 650; }
  .agenda-row-time small { color: var(--muted); font-size: .8rem; line-height: 1.5; }
  .agenda-row-copy { display: grid; gap: 6px; min-width: 0; }
  .agenda-row-title { display: -webkit-box; -webkit-box-orient: vertical; -webkit-line-clamp: 2; overflow: hidden; overflow-wrap: anywhere; font-size: .97rem; font-weight: 600; line-height: 1.45; }
  .agenda-row[aria-expanded=true] .agenda-row-title { display: block; }
  .agenda-row-meta { display: flex; flex-wrap: wrap; gap: 2px 10px; color: var(--muted); font-size: .74rem; line-height: 1.6; }
  .agenda-row-meta .is-current { color: var(--success); font-weight: 600; }
  .agenda-page .agenda-day > h2 { display: flex; align-items: baseline; flex-wrap: wrap; gap: 4px 8px; }
  .agenda-page .agenda-day > h2 small { margin-left: 0; }
  .agenda-day-conflict { margin-inline-start: auto; color: var(--red); font-size: .75rem; font-weight: 500; }
  .agenda-row > svg { width: 14px; height: 14px; margin-top: 5px; color: var(--muted); }
  .agenda-row[aria-expanded=true] > svg { transform: rotate(90deg); }
  .agenda-page .agenda-item-mobile .agenda-actions { justify-content: flex-start; gap: 8px; max-width: none; margin: 0; padding: 0 14px 14px 82px; }
  .agenda-row-details { flex-basis: 100%; min-width: 0; color: var(--muted); font-size: .8rem; line-height: 1.6; }
  .agenda-row-details p { margin: 0 0 5px; }
  .agenda-row-details .agenda-overlap { color: var(--red); font-size: inherit; }
}
</style>
