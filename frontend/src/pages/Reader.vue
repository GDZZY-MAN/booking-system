<script setup lang="ts">
import { computed, nextTick, onUnmounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ApiError, api, dayOf, message, timeRange, today, workspaceFor, type Viewer } from '../api'
import { effectiveReservationStatus, reservationStatus, type SeatReservation } from '../library'
import type { ServiceBooking } from '../campus'
import QueueTicketCard from '../components/QueueTicketCard.vue'
import {serviceStates,type QueueTicket,type ServiceProgress} from '../merchant'
import type { ActivityArrangement, StudyProfile } from '../study'
import { agendaLabels, scheduleEntries, overlaps, type AgendaKind } from '../schedule'
import SiteHeader from '../components/SiteHeader.vue'
import AgendaWeek from '../components/ui/AgendaWeek.vue'
const router = useRouter(), route = useRoute()
const timetables=ref<Record<string,StudyProfile>>({}),scheduleErrors=ref<Record<string,string>>({}),scheduleLoading=ref(false)
const kind=ref<AgendaKind|'all'>('all')
const seats = ref<SeatReservation[]>([]), services = ref<ServiceBooking[]>([]), activities = ref<ActivityArrangement[]>([])
const queueTickets=ref<QueueTicket[]>([]),serviceProgress=ref<ServiceProgress[]>([])
const progressById=computed(()=>new Map(serviceProgress.value.map(p=>[p.bookingId,p])))
const profile = ref<Viewer>()
const loading = ref(true), busy = ref(false)
const error = ref(''), notice = ref('')
const period = ref(['today','week','next','all'].includes(String(route.query.period))?String(route.query.period):'today')
const detailId = ref('')
watch(period, () => { detailId.value = '' })
const now = ref(Date.now())
const timer = setInterval(() => { now.value = Date.now() }, 30000)
onUnmounted(() => clearInterval(timer))
const reviewId = ref(''), rating = ref(5), reviewBody = ref('')
const agenda = computed(() => [
  ...Object.entries(timetables.value).flatMap(([week,p])=>scheduleEntries(p,week,now.value)),
  ...seats.value.map(row => ({ ...row, status: effectiveReservationStatus(row, now.value) })).filter(row => !row.groupId || !activities.value.some(a=>a.id===row.groupId)).map(row => ({ id: row.id, kind: 'seat' as const, row, startsAt: row.startsAt, endsAt: row.endsAt,
    title: row.venueName, detail: row.area + ' · ' + row.seatLabel, status: reservationStatus[row.status],
    live: ['RESERVED', 'ACTIVE'].includes(row.status) && new Date(row.endsAt).getTime() > now.value })),
  ...services.value.map(original => {
    const point=progressById.value.get(original.id),row={...original,serviceState:point?.serviceState??original.serviceState}
    return { id: row.id, kind: 'service' as const, row, startsAt: row.startsAt, endsAt: row.endsAt,
      title: row.serviceName, detail: row.venueName + ' · ' + row.employeeName,
      status: row.status==='CANCELLED'?'已取消':point?.unknown?'服务超时，待更新':row.serviceState!=='LEGACY'?serviceStates[row.serviceState]:Date.parse(row.endsAt)<=now.value?'已结束':Date.parse(row.startsAt)<=now.value?'服务时段内':'已预约',
      live: row.status==='CONFIRMED' && !['COMPLETED','NO_SHOW'].includes(row.serviceState) && (row.serviceState!=='LEGACY'||Date.parse(row.endsAt)>now.value) }
  }),
  ...activities.value.map(activity => {
    const originalSeat=seats.value.find(s=>s.groupId===activity.id)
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
const groups = computed(() => [...new Set(visible.value.map(item => dayOf(item.startsAt)))])
const next = computed(() => agenda.value.find(item => item.live && (kind.value==='all'||item.kind===kind.value)))
async function showNext() {
  const item = next.value
  if (!item) return
  if (!visible.value.includes(item)) period.value = dayOf(item.startsAt)>=monday.value && dayOf(item.startsAt)<weekEnd.value?'week':dayOf(item.startsAt)>=weekEnd.value && dayOf(item.startsAt)<new Date(Date.parse(weekEnd.value+'T00:00:00Z')+7*86400000).toISOString().slice(0,10)?'next':'all'
  await nextTick()
  document.getElementById('arrangement-' + item.kind + item.id)?.focus()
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
    const [space, service, activity,queues,progress] = await Promise.allSettled([
      api<SeatReservation[]>('/reader/reservations'), api<ServiceBooking[]>('/reader/service-bookings'), api<ActivityArrangement[]>('/reader/study/arrangements'),api<QueueTicket[]>('/reader/queues'),api<ServiceProgress[]>('/reader/service-progress'),loadSchedules(),
    ])
    if (space.status === 'fulfilled') seats.value = space.value
    else { seats.value = []; error.value = '座位安排未能加载：' + message(space.reason) }
    if (service.status === 'fulfilled') services.value = service.value
    else { services.value = []; error.value += ' 服务安排未能加载：' + message(service.reason) }
    if (activity.status === 'fulfilled') activities.value=activity.value
    else { activities.value=[];error.value+=' 活动安排未能加载：'+message(activity.reason) }
    if(queues.status==='fulfilled')queueTickets.value=queues.value;else error.value+=' 排队进度暂时无法更新。'
    if(progress.status==='fulfilled')serviceProgress.value=progress.value;else error.value+=' 服务进度暂时无法更新。'
    if (!services.value.some(row => row.id === detailId.value)) detailId.value = ''
  } catch (issue) {
    if (issue instanceof ApiError && issue.status === 401) await router.replace('/reader/login')
    else error.value = message(issue)
  } finally { loading.value = false }
}
async function perform(path: string, body?: unknown) {
  if (busy.value) return
  busy.value = true; error.value = ''; notice.value = ''
  try {
    await api(path, 'POST', body); await load(); reviewId.value = ''
    notice.value = path.endsWith('/review') ? '评价已发布，感谢分享使用体验。' : path.endsWith('/finish') ? '座位已释放。' : '预约已取消。'
  } catch (issue) { error.value = message(issue) }
  finally { busy.value = false }
}
function refreshProgress(){if(!document.hidden&&!busy.value&&!loading.value){const version=++seatRefreshVersion;void api<SeatReservation[]>('/reader/reservations').then(rows=>{if(version===seatRefreshVersion&&!busy.value&&!loading.value){seats.value=rows;now.value=Date.now()}}).catch(()=>{});void api<QueueTicket[]>('/reader/queues').then(rows=>{queueTickets.value=rows}).catch(()=>{});void api<ServiceProgress[]>('/reader/service-progress').then(rows=>{serviceProgress.value=rows}).catch(()=>{});void api<ServiceBooking[]>('/reader/service-bookings').then(rows=>{services.value=rows}).catch(()=>{})}}
const progressTimer=setInterval(refreshProgress,15000);document.addEventListener('visibilitychange',refreshProgress);onUnmounted(()=>{clearInterval(progressTimer);document.removeEventListener('visibilitychange',refreshProgress)})
async function cancelQueue(id:string){if(!confirm('确认取消排队？'))return;await perform('/reader/queues/'+id+'/cancel')}
function focusArrangement(id: string) {
  const element = document.getElementById(id)
  element?.focus({ preventScroll: true })
  element?.scrollIntoView({ behavior: matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth', block: 'center' })
}
void load()
</script>
<template>
  <SiteHeader />
  <main id="main" class="content-width page-space agenda-page">
    <div class="panel-heading"><h1>我的安排</h1>
      <div class="actions"><RouterLink class="button button-small" to="/reader/timetable">我的课表</RouterLink><RouterLink class="button button-small" to="/reader/study">学习搭子与我的组队</RouterLink><button class="text-button" :disabled="busy || loading" @click="load">刷新安排</button></div></div>
    <p v-if="profile" class="muted">课程、私人安排、座位预约、服务与组队活动，统一按北京时间显示。</p>
    <p v-if="loading" role="status">正在加载安排…</p>
    <p v-if="error" class="notice error" role="alert">{{ error }}</p>
    <p v-if="notice" class="notice success" role="status">{{ notice }}</p><div v-if="Object.keys(scheduleErrors).length" class="notice" role="status"><p v-for="(text,week) in scheduleErrors" :key="week">{{ text }}</p><button class="text-button" :disabled="scheduleLoading" @click="loadSchedules">重试加载课表</button></div>
    <section v-if="queueTickets.length" class="form-stack"><h2>我的服务排队</h2><QueueTicketCard v-for="q in queueTickets.filter(q=>['WAITING','CALLED','IN_SERVICE'].includes(q.state))" :key="q.id" :ticket="q" can-cancel :busy="busy" @cancel="cancelQueue" /><details v-if="queueTickets.some(q=>!['WAITING','CALLED','IN_SERVICE'].includes(q.state))"><summary>已结束的排队记录</summary><QueueTicketCard v-for="q in queueTickets.filter(q=>!['WAITING','CALLED','IN_SERVICE'].includes(q.state))" :key="q.id" :ticket="q" /></details></section>
    <section v-if="next" class="agenda-next" aria-label="下一项安排">
      <div><span>{{ Date.parse(next.startsAt) <= now ? '正在进行' : '接下来' }} · {{ agendaLabels[next.kind] }}</span>
        <h2>{{ next.title }}</h2><p>{{ next.detail }}</p><strong>{{ dayOf(next.startsAt) }} · {{ timeRange(next) }}</strong></div>
      <div><p>{{ next.kind === 'seat' ? '按预约时间使用，到馆前即可联系同馆读者。' : next.kind === 'activity' ? '按约定时间参加，具体地点请与小组成员确认。' : next.kind==='course'?'按课表时间上课；如有调整，请更新课表。':next.kind==='personal'?'给自己的安排留好时间。':'请按约定时间到达服务地点。' }}</p>
        <button class="button button-small" @click="showNext">查看这项安排</button></div>
    </section>
    <div class="agenda-periods" role="group" aria-label="日程范围"><button v-for="tab in [{ id: 'today', label: '今天' }, { id: 'week', label: '本周' }, { id: 'next', label: '下周' }, { id: 'all', label: '预约记录' }]" :key="tab.id" class="button button-small" :aria-pressed="period === tab.id" @click="period = tab.id">{{ tab.label }}</button></div>
    <div class="agenda-type-filters" role="group" aria-label="安排类型"><button type="button" :aria-pressed="kind==='all'" @click="kind='all'">全部</button><button v-for="(label,key) in agendaLabels" v-show="period!=='all' || !['course','personal'].includes(key)" :key="key" type="button" :aria-pressed="kind===key" @click="kind=key">{{ label }}</button></div><p v-if="period==='week'||period==='next'" class="muted">{{ period==='next'?'下周':'本周' }}从周一开始，包含已保存的课程与私人安排；点击日历卡片查看下方详情。</p><p v-if="period==='all'" class="muted">这里保留预约和组队活动记录，课程与私人安排请在今天、本周或下周查看。</p>
    <AgendaWeek v-if="(period === 'week'||period==='next') && visible.length" :items="visible" :week-start="calendarWeek" @select="focusArrangement" />
    <section v-if="!visible.length && !loading" class="panel agenda-empty"><h2>{{ period === 'all' ? '暂无预约记录' : '这段时间没有安排' }}</h2><p class="muted">可以前往“我的课表”添加课程，或查看座位与校园服务。</p><div class="actions"><RouterLink class="button button-dark" to="/libraries">找座位</RouterLink><RouterLink class="button button-outline" to="/services">约服务</RouterLink></div></section>
    <section v-for="day in groups" :key="day" class="agenda-day" :aria-label="day + ' 的安排'"><h2>{{ day }} <small v-if="day === today()">今天</small></h2>
      <article v-for="item in visible.filter(row => dayOf(row.startsAt) === day)" :key="item.kind + item.id" :id="'arrangement-' + item.kind + item.id" tabindex="-1" class="panel agenda-item" :class="{ 'agenda-live': item.live }">
        <div class="agenda-time"><strong>{{ timeRange(item) }}</strong><span>{{ agendaLabels[item.kind] }}</span></div>
        <div class="agenda-description"><h3>{{ item.title }}</h3><p>{{ item.detail }}</p><span class="status" :class="{ live: item.live }">{{ item.status }}</span><p v-if="period!=='all' && conflicting.has(item.kind+item.id)" class="agenda-overlap">时间与其他安排重叠，请自行核对。</p>
          <p v-if="item.kind === 'service' && item.row.address" class="muted">{{ item.row.address }}</p>
          <template v-if="item.kind==='service' && progressById.has(item.id)"><p v-if="progressById.get(item.id)!.unknown" class="notice">服务超时，预计时间待商家更新。</p><p v-else-if="progressById.get(item.id)!.estimatedStartAt && !['COMPLETED','NO_SHOW'].includes(progressById.get(item.id)!.serviceState)" class="muted">前面 {{ progressById.get(item.id)!.aheadCount }} 笔待接待预约 · 预计 {{ timeRange({startsAt:progressById.get(item.id)!.estimatedStartAt!,endsAt:progressById.get(item.id)!.estimatedEndAt!}) }}{{ progressById.get(item.id)!.delayed?' · 有延误，原预约时间保留':'' }}</p><p v-if="progressById.get(item.id)!.serviceState==='COMPLETED'" class="muted">服务已完成</p></template>
          <p v-if="item.kind === 'service' && item.row.rating" class="muted">已评价 · {{ item.row.rating }} 星</p>
        </div>
        <div class="actions agenda-actions"><RouterLink v-if="item.kind==='course'||item.kind==='personal'" class="button button-outline" :to="{path:'/reader/timetable',query:{week:item.week,entry:String(item.index),returnTo:'/reader'}}">编辑这项安排</RouterLink>
          <template v-if="item.kind === 'seat'">
            <button v-if="item.row.status === 'RESERVED' && Date.parse(item.startsAt) > now" class="button button-outline" :disabled="busy" @click="perform('/reader/reservations/' + item.id + '/cancel')">取消预约</button>
            <button v-if="item.row.status === 'ACTIVE'" class="button button-outline" :disabled="busy" @click="perform('/reader/reservations/' + item.id + '/finish')">结束使用</button>
            <RouterLink v-if="item.live" class="button button-dark" :to="'/library/' + item.row.slug + '/social'">馆内交流</RouterLink>
            <RouterLink v-if="item.row.groupId" class="button button-outline" :to="'/reader/groups/'+item.row.groupId">查看预约小组</RouterLink>
          </template>
          <template v-else-if="item.kind === 'service'">
            <button v-if="item.live && ['WAITING','LEGACY'].includes(progressById.get(item.id)?.serviceState??item.row.serviceState) && Date.parse(item.startsAt) > now" class="button button-outline" :disabled="busy" @click="perform('/reader/service-bookings/' + item.id + '/cancel')">取消预约</button>
            <button v-if="item.row.status === 'CONFIRMED' && (progressById.get(item.id)?.serviceState==='COMPLETED'||item.row.serviceState==='COMPLETED'||item.row.serviceState==='LEGACY'&&Date.parse(item.endsAt)<=now) && !item.row.rating" class="button button-outline" @click="reviewId = item.id; reviewBody = ''; rating = 5">评价服务</button>
            <button type="button" class="button button-ghost" :id="'booking-details-toggle-' + item.id"
              :aria-expanded="detailId === item.id" :aria-controls="'booking-details-' + item.id"
              @click="detailId = detailId === item.id ? '' : item.id">{{ detailId === item.id ? '收起详情' : '预约详情' }}</button>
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
        <section v-if="item.kind === 'service'" v-show="detailId === item.id" :id="'booking-details-' + item.id"
          class="agenda-booking-details" :aria-labelledby="'booking-details-toggle-' + item.id">
          <h4>本次预约</h4>
          <dl class="receipt-details">
            <div><dt>预约服务</dt><dd>{{ item.row.serviceName }}</dd></div>
            <div><dt>服务店铺</dt><dd>{{ item.row.venueName }}</dd></div>
            <div><dt>服务员工</dt><dd>{{ item.row.employeeName }}</dd></div>
            <div><dt>预约时间</dt><dd>{{ dayOf(item.startsAt) }} · {{ timeRange(item) }}（北京时间）</dd></div>
            <div><dt>服务地点</dt><dd>{{ item.row.address || '地点由商家补充' }}</dd></div>
            <div><dt>预约状态</dt><dd>{{ item.status }}</dd></div>
            <div><dt>预约编号</dt><dd class="order-id">{{ item.id }}</dd></div>
          </dl>
          <RouterLink class="button button-small" :to="'/s/' + item.row.slug">前往店铺</RouterLink>
        </section>
        <form v-if="reviewId === item.id && item.kind === 'service'" class="form-stack agenda-review" @submit.prevent="perform('/reader/service-bookings/' + item.id + '/review', { rating, body: reviewBody })">
          <label>评分<select v-model.number="rating"><option v-for="star in [5, 4, 3, 2, 1]" :key="star" :value="star">{{ star }} 星</option></select></label>
          <label>评价内容<textarea v-model.trim="reviewBody" required maxlength="500" rows="3" placeholder="分享你的真实使用体验。评价会公开展示，请勿填写手机号等个人信息。"></textarea></label>
          <div class="actions"><button class="button button-dark" :disabled="busy">发布评价</button><button type="button" class="button button-ghost" @click="reviewId = ''">暂不评价</button></div>
        </form>
      </article>
    </section>
  </main>
</template>

<style scoped>
.agenda-type-filters{display:flex;flex-wrap:wrap;gap:8px;margin:16px 0}.agenda-type-filters button{border:1px solid var(--line);border-radius:999px;background:var(--white);color:var(--muted);padding:7px 13px;font:inherit;font-size:13px;cursor:pointer;min-height:36px}.agenda-type-filters button[aria-pressed=true]{background:var(--soft);color:var(--accent);border-color:var(--accent)}.agenda-overlap{font-size:12px;color:var(--note-accent,var(--muted))}.agenda-type-filters button:focus-visible{outline:3px solid var(--focus);outline-offset:2px}

.agenda-booking-details { grid-column: 1 / -1; border-top: 1px solid var(--line); padding-top: 18px; font-size: 14px; }
.agenda-booking-details h4 { margin: 0 0 12px; }
.agenda-booking-details dl { margin: 0 0 16px; }
</style>
