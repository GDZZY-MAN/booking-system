<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { quietLevels, spaceTypes } from '../campus'
import { onBeforeRouteUpdate, useRoute, useRouter } from 'vue-router'
import { saveDraft, takeDraft } from '../bookingDraft'
import { ApiError, api, dayOf, message, newRequestKey, timeRange, today, type Slot, type Viewer } from '../api'
import { reservationStatus, type Seat, type SeatReservation, type Venue } from '../library'
import SiteHeader from '../components/SiteHeader.vue'
import SeatMap from '../components/SeatMap.vue'
import GdouReference from '../components/GdouReference.vue'
import MobileSteps from '../components/MobileSteps.vue'
import MobileBookingBar from '../components/MobileBookingBar.vue'
import MobileBookingTime from '../components/MobileBookingTime.vue'
import { useBookingSteps } from '../mobile'

const props = defineProps<{ slug: string }>()
const route = useRoute()
const router = useRouter()
const { mobile, step, back } = useBookingSteps()
const path = '/public/libraries/' + encodeURIComponent(props.slug)
const venue = ref<Venue>()
const viewer = ref<Viewer>()
const date = ref(today())
const slots = ref<Slot[]>([])
const start = ref('')
const seats = ref<Seat[]>([])
const selected = ref(0)
const area = ref('')
const power = ref(false), windowSeat = ref(false)
const displayedSeats = computed(() => seats.value.filter(item => (!area.value || item.area === area.value)
  && (!power.value || item.powerOutlet) && (!windowSeat.value || item.nearWindow)))
const receipt = ref<SeatReservation>()
const loading = ref(true)
const loadingSlots = ref(false)
const loadingSeats = ref(false)
const submitting = ref(false)
const error = ref('')
const slotsError = ref('')
const findingDate = ref(false), nextDateMessage = ref('')
const seatsError = ref('')
const actionError = ref('')
const activeReservationError = ref(false)
let slotVersion = 0
let seatVersion = 0
let retry: { data: string; key: string } | undefined
watch(displayedSeats, rows => { if (!rows.some(seat => seat.id === selected.value && seat.available)) selected.value = 0 })

const chosenSeat = computed(() => seats.value.find(row => row.id === selected.value))
const chosenSlot = computed(() => slots.value.find(slot => slot.startsAt === start.value))
onBeforeRouteUpdate(to => {
  if (mobile.value && to.query.bookingStep === 'seats' && !loading.value && !chosenSlot.value) return false
})
function chooseDate(value: string) {
  date.value = value
  void loadSlots()
}
function chooseTime(value: string) {
  start.value = value
  void loadSeats()
}
function login() {
  saveDraft({ path: route.path, date: date.value, startsAt: start.value, seatId: selected.value, venueName: venue.value?.name, seatLabel: chosenSeat.value?.label, endsAt: chosenSlot.value?.endsAt })
  void router.push({ path: '/reader/login', query: { next: route.path } })
}
async function load() {
  loading.value = true
  error.value = ''
  try {
    venue.value = await api<Venue>(path)
    const draft = takeDraft(route.path)
    if (draft && draft.date >= today() && draft.date <= today(6)) date.value = draft.date
    await loadSlots()
    if (draft) {
      if (slots.value.some(row => row.startsAt === draft.startsAt)) {
        start.value = draft.startsAt
        await loadSeats()
        step.value = 2
        if (seats.value.some(row => row.id === draft.seatId && row.available)) selected.value = draft.seatId!
      }
      if ((draft.startsAt && !chosenSlot.value) || (draft.seatId && !selected.value)) {
        actionError.value = '原选择已不可用，请重新选择时段或座位。'
      }
    }
  }
  catch (issue) { error.value = message(issue) }
  finally {
    if (mobile.value && step.value === 1 && route.query.bookingStep === 'seats') {
      const query = { ...route.query }
      delete query.bookingStep
      await router.replace({ path: route.path, query, hash: route.hash })
    }
    loading.value = false
  }
}
async function findNextDate() {
  if (findingDate.value) return
  const version = ++slotVersion
  findingDate.value = true
  nextDateMessage.value = ''
  try {
    for (let offset = 0; offset < 7; offset++) {
      const candidate = today(offset)
      if (candidate <= date.value) continue
      const result = await api<Slot[]>(path + '/slots?date=' + candidate)
      if (version !== slotVersion) return
      if (result.length) {
        date.value = candidate
        slots.value = result
        start.value = ''
        selected.value = 0
        seats.value = []
        return
      }
    }
    nextDateMessage.value = '未来 7 天内暂无后续可约时段，请稍后再查看。'
  } catch (issue) {
    if (version === slotVersion) nextDateMessage.value = message(issue)
  } finally { findingDate.value = false }
}
async function loadSlots() {
  nextDateMessage.value = ''
  actionError.value = ''; activeReservationError.value = false
  step.value = 1
  const version = ++slotVersion
  ++seatVersion
  start.value = ''
  slots.value = []
  seats.value = []
  selected.value = 0
  loadingSeats.value = false
  loadingSlots.value = true
  slotsError.value = ''
  seatsError.value = ''
  if (!date.value || date.value < today() || date.value > today(6)) {
    loadingSlots.value = false
    slotsError.value = '请选择未来 7 天内的预约日期。'
    return
  }
  try {
    const result = await api<Slot[]>(path + '/slots?date=' + date.value)
    if (version === slotVersion) slots.value = result
  } catch (issue) { if (version === slotVersion) slotsError.value = message(issue) }
  finally { if (version === slotVersion) loadingSlots.value = false }
}
async function loadSeats() {
  const version = ++seatVersion
  seats.value = []
  selected.value = 0
  seatsError.value = ''
  area.value = ''
  if (!start.value) return
  loadingSeats.value = true
  try {
    const result = await api<Seat[]>(path + '/seats?startsAt=' + encodeURIComponent(start.value))
    if (version === seatVersion) seats.value = result
  } catch (issue) { if (version === seatVersion) seatsError.value = message(issue) }
  finally { if (version === seatVersion) loadingSeats.value = false }
}
async function submit() {
  if (!selected.value || submitting.value) return
  if (viewer.value?.role !== 'READER') { login(); return }
  submitting.value = true
  actionError.value = ''; activeReservationError.value = false
  const input = { seatId: selected.value, startsAt: start.value }
  const data = JSON.stringify(input)
  try {
    if (retry?.data !== data) retry = { data, key: newRequestKey() }
    receipt.value = await api<SeatReservation>('/reader/libraries/' + props.slug + '/reservations', 'POST', {
      ...input, requestKey: retry.key,
    })
  } catch (issue) {
    if (issue instanceof ApiError && issue.status === 401) { login(); return }
    if (issue instanceof ApiError && issue.code === 'SLOT_UNAVAILABLE') await loadSeats()
    activeReservationError.value = issue instanceof ApiError && issue.code === 'ACTIVE_RESERVATION_EXISTS'
    actionError.value = message(issue)
  } finally { submitting.value = false }
}
void api<Viewer>('/auth/me').then(me => { viewer.value = me }).catch(() => {})
void load()
</script>

<template>
  <SiteHeader :reader-login="login" :before-back="receipt ? undefined : back" />
  <main id="main" class="content-width page-space booking-page" :data-step="step" :class="{ 'booking-complete': receipt }">
    <div class="page-breadcrumb"><RouterLink to="/libraries">全部空间</RouterLink></div>
    <p v-if="loading" role="status">正在加载场馆…</p>
    <p v-else-if="error" class="notice error" role="alert">{{ error }} <button class="text-button" @click="load">重试</button></p>
    <template v-else-if="venue">
      <img v-if="venue.cover" class="venue-cover detail-cover" :class="{ 'booking-first-step': !receipt }" :src="venue.cover" alt="" />
      <div class="library-heading"><p class="section-label">{{ spaceTypes[venue.spaceType] }} · {{ quietLevels[venue.quietLevel] }}</p><h1>{{ venue.name }}</h1><p class="preserve-lines muted desktop-only">{{ venue.description }}</p></div>
      <div class="discovery-facts" :class="{ 'booking-first-step': !receipt }"><span>{{ venue.address || '地点由管理员补充' }}</span><span>{{ venue.floors ? venue.floors + ' 楼' : '楼层待补充' }}</span></div>
      <details class="mobile-only compact-details booking-about booking-first-step"><summary>空间介绍</summary><p class="preserve-lines">{{ venue.description || '请按预约时段使用座位。' }}</p></details>
      <GdouReference v-if="slug === 'gdou-huguang-demo'" />
      <section v-if="receipt" class="panel narrow">
        <span class="receipt-icon" aria-hidden="true">✓</span>
        <h2>{{ reservationStatus[receipt.status] }}</h2><p>{{ receipt.area }} · {{ receipt.seatLabel }}</p>
        <p>{{ dayOf(receipt.startsAt) }} · {{ timeRange(receipt) }}（北京时间）</p>
        <p v-if="receipt.status === 'RESERVED'">预约成功，按预约时段使用座位即可，无需签到。</p>
        <div class="actions"><RouterLink class="button button-dark" to="/reader">查看我的安排</RouterLink>
          <RouterLink v-if="receipt.status === 'RESERVED' || receipt.status === 'ACTIVE'" class="button" :to="'/library/' + slug + '/social'">联系同馆读者</RouterLink></div>
      </section>
      <div v-else class="library-layout">
        <section class="panel">
          <h2 class="desktop-only">选择时间和座位</h2>
          <MobileSteps :step="step" :labels="['日期与时段', '选座与确认']" :ready="!!chosenSlot && !loadingSlots && !loadingSeats" @change="step = $event" />
          <fieldset class="form-stack" :disabled="submitting">
            <div class="form-stack booking-first-step">
            <MobileBookingTime v-if="mobile" :date="date" :start="start" :slots="slots" :loading="loadingSlots" :error="slotsError"
               :finding-date="findingDate" :next-date-message="nextDateMessage" @next-date="findNextDate"
              @date-change="chooseDate" @slot-change="chooseTime" @retry="loadSlots" />
            <template v-else>
            <label>预约日期<input v-model="date" type="date" required :min="today()" :max="today(6)" @change="loadSlots" /></label>
            <p v-if="loadingSlots" role="status">正在加载时段…</p>
            <p v-else-if="slotsError" class="notice error" role="alert">{{ slotsError }} <button class="text-button" @click="loadSlots">重试</button></p>
            <div v-else-if="!slots.length" class="notice"><p>当天暂无可约时段，请换一天。</p><button v-if="date < today(6)" type="button" class="text-button" :disabled="findingDate" @click="findNextDate">{{ findingDate ? '正在查找…' : '查看下一个可约日期' }}</button><p v-if="nextDateMessage" role="status">{{ nextDateMessage }}</p></div>
            <label v-else>预约时段（北京时间）
              <select v-model="start" @change="loadSeats"><option value="" disabled>请选择时段</option>
                <option v-for="slot in slots" :key="slot.startsAt" :value="slot.startsAt">{{ timeRange(slot) }}</option></select>
            </label>
            </template>
            </div>
            <div class="mobile-only booking-time-summary booking-second-step">
              <p>{{ date }}<br /><strong v-if="chosenSlot">{{ timeRange(chosenSlot) }} · 北京时间</strong></p>
              <button class="text-button" type="button" @click="step = 1">更改时间</button>
            </div>
            <div class="form-stack booking-second-step">
            <p v-if="loadingSeats" role="status">正在查询座位…</p>
            <p v-else-if="seatsError" class="notice error" role="alert">{{ seatsError }} <button class="text-button" @click="loadSeats">重试</button></p>
            <template v-else-if="start && !loadingSeats">
              <p v-if="!seats.length" class="notice">暂时没有开放的座位。</p>
              <template v-else>
                <details class="seat-filters" :open="!mobile"><summary class="mobile-only directory-filter-toggle">筛选座位 <span>{{ [area, power && '有插座', windowSeat && '靠窗'].filter(Boolean).join(' · ') || '全部座位' }}⌄</span></summary><div class="form-stack directory-extra">
                <label>区域<select v-model="area"><option value="">全部区域</option>
                  <option v-for="zone in [...new Set(seats.map(seat => seat.area))]" :key="zone">{{ zone }}</option></select></label>
                <div class="discovery-preferences"><label class="check"><input v-model="power" type="checkbox" /> 只看有插座</label><label class="check"><input v-model="windowSeat" type="checkbox" /> 只看靠窗</label></div>
                </div></details>
                <p v-if="!displayedSeats.length" class="notice">这个时段没有符合偏好的座位，试试取消筛选。</p>
                <SeatMap v-if="seats.length" :seats="seats" :visible-ids="displayedSeats.map(seat => seat.id)" :selected="selected"
                  :disabled="submitting" @select="selected = $event" />
              </template>
            </template>
            </div>
          </fieldset>
        </section>
        <aside class="panel library-summary-panel">
          <h2>预约摘要</h2>
          <p class="muted">北京时间 · 按预约时段使用，无需签到。开始前可取消，使用中可提前结束。</p>
          <details class="compact-details"><summary>预约规则与场所须知</summary>
            <p v-if="venue.rules" class="preserve-lines">{{ venue.rules }}</p>
            <ul class="library-rules"><li>每人同时只保留 1 个预约，可提前 7 天选座。</li>
              <li>时段结束后自动释放座位，请及时带走个人物品。</li></ul></details>
          <section v-if="chosenSeat && chosenSlot" class="booking-summary" aria-live="polite"><h3>确认预约信息</h3>
            <strong>{{ venue.name }} · {{ chosenSeat.label }}</strong><p>{{ chosenSeat.area }} · {{ date }} · {{ timeRange(chosenSlot) }}</p>
          </section>
          <p v-if="actionError" class="notice error desktop-only" role="alert">{{ actionError }} <RouterLink v-if="activeReservationError" to="/reader">查看我的安排</RouterLink></p>
          <div class="desktop-only desktop-booking-action" v-if="viewer?.role === 'READER'">
            <p>读者 {{ viewer.username }}</p><button class="button button-dark" :disabled="!selected || submitting" @click="submit">{{ submitting ? '正在预约…' : '确认预约' }}</button>
          </div>
          <div class="desktop-only desktop-booking-action" v-else>
            <p class="muted">登录校园账号后可以预约座位。</p>
            <button type="button" class="button button-dark" @click="login">{{ selected ? '登录后确认预约' : '校园账号登录' }}</button>
          </div>
        </aside>
      </div>
      <MobileBookingBar v-if="!receipt" :title="step === 1 ? chosenSlot ? date : '先选择预约时间' : chosenSeat ? chosenSeat.label + ' · ' + chosenSeat.area : '请选择一个可预约座位'"
        :detail="chosenSlot ? date + ' · ' + timeRange(chosenSlot) + '（北京时间）' : '选择日期和时段后继续选座'"
        :label="step === 1 ? '下一步 · 选座' : viewer?.role === 'READER' ? '确认预约' : '登录后预约'"
        :disabled="step === 1 ? !chosenSlot || loadingSlots || loadingSeats : !selected || loadingSeats"
        :busy="submitting" :error="actionError" @action="step === 1 ? step = 2 : submit()" />
    </template>
  </main>
</template>
