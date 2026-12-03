<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ApiError, api, dayOf, message, timeRange } from '../api'
import { reminders, type Chat, type ContactSeat } from '../social'
import SeatMap from '../components/SeatMap.vue'
import SiteHeader from '../components/SiteHeader.vue'
import { currentReservation, type SeatReservation } from '../library'
const props = defineProps<{ slug: string }>()
const router = useRouter()
const seats = ref<ContactSeat[]>([])
const view = ref<'readers' | 'map'>('readers')
const search = ref('')
const selected = ref('')
const pendingSeat = ref(0)
const kind = ref<keyof typeof reminders>('VOICE')
const error = ref('')
const notice = ref('')
const loading = ref(false)
const busy = ref(false)
const reservation = ref<SeatReservation>()
const sentChat = ref('')
function invitationLabel(seat: ContactSeat) {
  if (!seat.chatId) return '邀请聊天'
  return seat.chatStatus === 'PENDING' ? '等待接受' : seat.chatStatus === 'ACCEPTED' ? '进入聊天' : '查看记录'
}
function overlapsReservation(seat: ContactSeat) {
  const mine = reservation.value
  return !!(mine && seat.available && seat.reservationId && seat.startsAt && seat.endsAt
    && Date.parse(seat.startsAt) < Date.parse(mine.endsAt) && Date.parse(seat.endsAt) > Date.parse(mine.startsAt)
    && Date.parse(seat.endsAt) > Date.now())
}
const eligibleSeats = computed(() => seats.value.filter(overlapsReservation))
const target = computed(() => eligibleSeats.value.find(seat => seat.reservationId === selected.value))
const periodLabel = (seat: ContactSeat) => seat.startsAt && seat.endsAt ? dayOf(seat.startsAt) + ' · ' + timeRange({ startsAt: seat.startsAt, endsAt: seat.endsAt }) : '预约时间'
function overlapLabel(seat: ContactSeat) {
  const mine = reservation.value
  if (!mine || !seat.startsAt || !seat.endsAt) return ''
  return '共同在馆：' + timeRange({
    startsAt: new Date(Math.max(Date.parse(mine.startsAt), Date.parse(seat.startsAt))).toISOString(),
    endsAt: new Date(Math.min(Date.parse(mine.endsAt), Date.parse(seat.endsAt))).toISOString(),
  })
}
const mapSeats = computed(() => {
  const physical = new Map<number, ContactSeat>()
  for (const seat of seats.value) {
    if (!physical.has(seat.id)) physical.set(seat.id, { ...seat, available: false, reservationId: null,
      nickname: null, chatEnabled: false, remindersEnabled: false, startsAt: null, endsAt: null, chatId: null, chatStatus: null })
    if (overlapsReservation(seat)) physical.set(seat.id, seat)
  }
  return [...physical.values()]
})
const pendingReaders = computed(() => eligibleSeats.value.filter(seat => seat.id === pendingSeat.value))
const selectedSeat = computed(() => target.value?.id ?? pendingSeat.value)
function choose(seat: ContactSeat) {
  if (!overlapsReservation(seat)) return
  pendingSeat.value = seat.id
  selected.value = seat.reservationId ?? ''
}
function chooseMapSeat(id: number) {
  const readers = eligibleSeats.value.filter(seat => seat.id === id)
  pendingSeat.value = readers.length ? id : 0
  selected.value = readers.length === 1 ? readers[0]!.reservationId ?? '' : ''
}
watch(eligibleSeats, rows => {
  if (!rows.some(seat => seat.reservationId === selected.value)) selected.value = ''
  if (!rows.some(seat => seat.id === pendingSeat.value)) pendingSeat.value = 0
})
const contacts = computed(() => eligibleSeats.value.filter(seat => seat.chatEnabled))
const filtered = computed(() => {
  const query = search.value.trim().toLocaleLowerCase()
  return contacts.value.filter(seat => [seat.nickname || '同馆读者', seat.label, seat.area, seat.floor ? seat.floor + 'F' : '']
    .join(' ').toLocaleLowerCase().includes(query))
})
const path = computed(() => '/reader/social/venues/' + encodeURIComponent(props.slug))
function onTabKey(event: KeyboardEvent) {
  if (busy.value || !['ArrowLeft', 'ArrowRight', 'Home', 'End'].includes(event.key)) return
  event.preventDefault()
  view.value = event.key === 'Home' ? 'readers' : event.key === 'End' ? 'map' : view.value === 'readers' ? 'map' : 'readers'
  document.getElementById(view.value === 'readers' ? 'contact-readers-tab' : 'contact-map-tab')?.focus()
}
let loadVersion = 0
async function load() {
  const version = ++loadVersion, slug = props.slug
  loading.value = true
  error.value = ''
  selected.value = ''
  pendingSeat.value = 0
  notice.value = ''
  sentChat.value = ''
  reservation.value = undefined
  seats.value = []
  try {
    const [rows, reservations] = await Promise.all([
      api<ContactSeat[]>(path.value + '/seats'), api<SeatReservation[]>('/reader/reservations'),
    ])
    if (version !== loadVersion) return
    seats.value = rows
    reservation.value = currentReservation(reservations.filter(row => row.slug === slug))
  }
  catch (issue) {
    if (version !== loadVersion) return
    seats.value = []
    if (issue instanceof ApiError && issue.status === 401) {
      error.value = '请先使用读者账号登录，并预约本场所座位。'
    } else error.value = message(issue)
  } finally { if (version === loadVersion) loading.value = false }
}
async function send(invite: boolean, recipient = target.value) {
  if (!recipient || !overlapsReservation(recipient) || busy.value) return
  if (invite && recipient.chatId) {
    await router.push({ path: '/reader/messages', query: { chat: recipient.chatId } })
    return
  }
  if ((invite && !recipient.chatEnabled) || (!invite && !recipient.remindersEnabled)) return
  choose(recipient)
  busy.value = true
  error.value = ''
  notice.value = ''
  try {
    if (invite) {
      const chat = await api<Chat>(path.value + '/invitations', 'POST', { seatId: recipient.id, reservationId: recipient.reservationId })
      recipient.chatId = chat.id
      recipient.chatStatus = chat.status
      sentChat.value = chat.id
      notice.value = chat.status === 'PENDING' ? '邀请已发送，等待对方接受。你可以继续选择其他读者。' : '已有会话，可以进入聊天。'
    } else {
      const result = await api<{ message: string }>(path.value + '/reminders', 'POST', { seatId: recipient.id, kind: kind.value, reservationId: recipient.reservationId })
      notice.value = result.message
    }
  } catch (issue) {
    const text = message(issue)
    if (issue instanceof ApiError && ['RESERVATION_NOT_OVERLAPPING', 'READER_CHANGED', 'RESERVATION_REQUIRED', 'CHAT_DISABLED'].includes(issue.code)) {
      await load()
    }
    error.value = text
  } finally { busy.value = false }
}
watch(() => props.slug, () => { sentChat.value = ''; notice.value = ''; void load() }, { immediate: true })
</script>
<template>
  <SiteHeader show-home />
  <main id="main" class="content-width page-space">
    <div class="panel-heading library-heading"><h1>馆内交流</h1><button class="text-button" :disabled="busy || loading" @click="load">刷新预约座位</button></div>
    <section v-if="reservation" class="notice" aria-label="本次聊天所属场馆"><strong>{{ reservation.venueName }}</strong><p>我的预约：{{ dayOf(reservation.startsAt) }} · {{ timeRange(reservation) }} · {{ reservation.seatLabel }}</p><small>仅显示与你本次预约时间有交集的同馆读者，可提前发送邀请。</small></section>
    <div class="actions"><RouterLink class="button button-small" to="/reader/messages">消息与聊天</RouterLink><RouterLink class="button button-small" :to="'/library/' + encodeURIComponent(slug)">返回场馆</RouterLink></div>
    <p class="muted">对方接受邀请后才能聊天。已有会话可在“消息与聊天”中查看。</p>
    <p v-if="error" class="notice error" role="alert">{{ error }} <RouterLink to="/reader">查看预约状态</RouterLink></p>
    <p v-if="notice" class="notice success" role="status">{{ notice }} <RouterLink v-if="sentChat" :to="{ path: '/reader/messages', query: { chat: sentChat } }">查看会话</RouterLink></p>
    <p v-if="loading" role="status">正在查询当前有效预约座位…</p>
    <div v-else-if="seats.length" class="library-layout">
      <section class="panel contact-browser">
        <div class="contact-tabs" role="tablist" aria-label="选择聊天对象的方式" @keydown="onTabKey">
          <button id="contact-readers-tab" class="button button-small" type="button" role="tab" :aria-selected="view === 'readers'" aria-controls="contact-readers"
            :tabindex="view === 'readers' ? 0 : -1" :disabled="busy" @click="view = 'readers'">读者列表 <span>{{ contacts.length }}</span></button>
          <button id="contact-map-tab" class="button button-small" type="button" role="tab" :aria-selected="view === 'map'" aria-controls="contact-map"
            :tabindex="view === 'map' ? 0 : -1" :disabled="busy" @click="view = 'map'">座位图选人</button>
        </div>
        <div v-if="view === 'readers'" id="contact-readers" role="tabpanel" aria-labelledby="contact-readers-tab" tabindex="0">
          <h2>可联系读者</h2>
          <p class="muted">预约时间有交集且允许聊天的读者会出现在这里。可在“消息与聊天”中设置邀请偏好。</p>
          <label v-if="contacts.length">查找读者<input v-model="search" type="search" placeholder="搜索昵称、座位或区域" /></label>
          <p v-if="!contacts.length" class="notice">暂时没有预约时间与你重叠的可联系读者。</p>
          <p v-else-if="!filtered.length" class="notice">没有找到匹配的读者，请试试其他昵称或座位。</p>
          <ul v-else class="contact-list">
            <li v-for="seat in filtered" :key="seat.reservationId || seat.id" class="contact-card" :class="{ selected: selected === seat.reservationId }">
              <button type="button" class="contact-person" :aria-pressed="selected === seat.reservationId" :disabled="busy"
                :aria-label="'选择 ' + (seat.nickname || '同馆读者') + '，' + seat.label" @click="choose(seat)">
                <span class="contact-avatar" aria-hidden="true">{{ Array.from(seat.nickname || '同馆读者')[0] }}</span>
                <span class="contact-identity"><strong>{{ seat.nickname || '同馆读者' }}</strong>
                  <small>{{ seat.floor ? seat.floor + 'F · ' : '' }}{{ seat.area }} · {{ seat.label }}</small>
                  <small>{{ periodLabel(seat) }}</small><small class="contact-overlap">{{ overlapLabel(seat) }}</small></span>
              </button>
              <button type="button" class="button button-outline" :disabled="busy"
                :aria-label="invitationLabel(seat) + '：' + (seat.nickname || '同馆读者') + '（' + seat.label + '）'" @click="send(true, seat)">{{ invitationLabel(seat) }}</button>
            </li>
          </ul>
        </div>
        <div v-else id="contact-map" role="tabpanel" aria-labelledby="contact-map-tab" tabindex="0">
          <h2>座位图选人</h2>
          <p class="muted">只标出与你本次预约时间有交集的读者。同一座位有多位读者时，需先选择具体对象。</p>
          <SeatMap purpose="contact" :seats="mapSeats" :selected="selectedSeat" :disabled="busy" @select="chooseMapSeat" />
        </div>
      </section>
      <aside class="panel form-stack">
        <h2>{{ target ? target.nickname || '同馆读者' : pendingReaders.length > 1 ? '选择该座位的读者' : '先选择聊天对象' }}</h2>
        <template v-if="target">
          <p class="notice success" role="status">已选择 {{ target.floor ? target.floor + 'F · ' : '' }}{{ target.area }} · {{ target.label }}</p>
          <p class="muted">{{ periodLabel(target) }}</p><p class="contact-overlap">{{ overlapLabel(target) }}</p>
          <p class="muted">对方接受邀请后即可聊天；也可以拒绝或稍后处理。</p>
          <button class="button button-dark" :disabled="busy || (!target.chatId && !target.chatEnabled)" @click="send(true)">{{ target.chatId ? invitationLabel(target) : target.chatEnabled ? '发送聊天邀请' : '暂不接收聊天邀请' }}</button>
          <details class="compact-details"><summary>发送礼貌提醒</summary>
          <label>礼貌提醒<select v-model="kind" :disabled="busy || !target.remindersEnabled"><option value="VOICE">请降低交谈声音</option><option value="HEADPHONES">请佩戴耳机</option><option value="ITEMS">请轻放物品</option></select></label>
          <p class="notice">{{ reminders[kind] }}</p>
          <p v-if="!target.remindersEnabled" class="muted">双方进入预约时段后可发送安静提醒；聊天邀请现在就能发送。</p>
          <button class="button button-outline" :disabled="busy || !target.remindersEnabled" @click="send(false)">确认发送匿名提醒</button>
          </details>
        </template>
        <div v-else-if="pendingReaders.length > 1" class="seat-reader-options" role="group" aria-label="选择该座位的读者">
          <p class="muted">{{ pendingReaders[0]?.label }} 在你的预约期间先后有 {{ pendingReaders.length }} 位读者，请选择要联系的人。</p>
          <button v-for="seat in pendingReaders" :key="seat.reservationId!" type="button" class="seat-reader-option" :disabled="busy" @click="choose(seat)">
            <strong>{{ seat.nickname || '同馆读者' }}</strong><span>{{ periodLabel(seat) }}</span><span>{{ overlapLabel(seat) }}</span>
            <small v-if="!seat.chatEnabled">暂不接收聊天邀请</small>
          </button>
        </div>
        <p v-else class="muted">点击列表中的读者，或切换座位图选择座位。首次聊天需要对方接受邀请。</p>
      </aside>
    </div>
    <section v-else-if="!loading && !error" class="panel"><h2>暂时没有可联系的读者</h2><p class="muted">暂时没有预约时间与你重叠的可联系读者。</p></section>
  </main>
</template>

<style scoped>
.contact-overlap { color: var(--muted); font-size: 13px; line-height: 1.6; }
.seat-reader-options { display: grid; gap: 12px; min-width: 0; }
.seat-reader-option { display: grid; gap: 7px; padding: 13px; border: 1px solid var(--line); border-radius: 9px; background: var(--field); color: var(--ink); text-align: left; cursor: pointer; font: inherit; }
.seat-reader-option span, .seat-reader-option small { color: var(--muted); font-size: 13px; line-height: 1.5; }
.seat-reader-option:focus-visible { outline: 2px solid var(--accent); outline-offset: 3px; }
</style>
