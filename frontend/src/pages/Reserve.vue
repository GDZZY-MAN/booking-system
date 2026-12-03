<script setup lang="ts">
import { computed, ref } from 'vue'
import { ApiError, api, dayOf, message, newRequestKey, priceLabel, timeOf, timeRange, today, type PublicShop, type Receipt, type Slot, type Viewer } from '../api'
import { useRoute, useRouter } from 'vue-router'
import { saveDraft, takeDraft } from '../bookingDraft'
const route = useRoute()
const router = useRouter()
import { serviceTypeLabel, type ServiceReview } from '../campus'
import SiteHeader from '../components/SiteHeader.vue'
import { defaultBrand, type ShopBrand } from '../branding'
import AppointmentWait from '../components/AppointmentWait.vue'
import QueueJoin from '../components/QueueJoin.vue'
import BookingNote from '../components/BookingNote.vue'
import MobileSteps from '../components/MobileSteps.vue'
import MobileBookingBar from '../components/MobileBookingBar.vue'
import { useBookingSteps } from '../mobile'
const { step, back } = useBookingSteps()

const props = defineProps<{ slug: string }>()
const bookingMode=ref(route.query.kind==='queue'?'queue':'appointment')
const path = '/public/' + encodeURIComponent(props.slug)
const shop = ref<PublicShop>()
const brand = ref<ShopBrand>(defaultBrand)
const staff = ref<{ id: number; name: string }[]>([])
const slots = ref<Slot[]>([])
const serviceId = ref(0)
const employeeId = ref(0)
const date = ref(today())
const startsAt = ref('')
const name = ref('')
const contact = ref('')
const receipt = ref<Receipt>()
const viewer = ref<Viewer>()
const reviews = ref<ServiceReview[]>([])
const reviewsError = ref('')
const pageError = ref('')
const staffError = ref('')
const slotsError = ref('')
const submitError = ref('')
const loadingPage = ref(false)
const loadingStaff = ref(false)
const loadingSlots = ref(false)
const submitting = ref(false)
const service = computed(() => shop.value?.services.find(item => item.id === serviceId.value))
const selectedSlot = computed(() => slots.value.find(slot => slot.startsAt === startsAt.value))
const slotGroups = computed(() => [
  { label: '上午', from: 0, through: 12 },
  { label: '下午', from: 12, through: 18 },
  { label: '晚上', from: 18, through: 24 },
].map(group => ({ ...group, slots: slots.value.filter(slot => {
  const hour = Number(timeOf(slot.startsAt).slice(0, 2))
  return hour >= group.from && hour < group.through
}) })).filter(group => group.slots.length))
const selectedDuration = computed(() => selectedSlot.value
  ? Math.round((Date.parse(selectedSlot.value.endsAt) - Date.parse(selectedSlot.value.startsAt)) / 60000) : 0)
const selectedPerson = computed(() => staff.value.find(person => person.id === employeeId.value))
let staffRequest = 0
let slotsRequest = 0
let lastRequest: { input: string; key: string } | undefined

async function loadShop() {
  loadingPage.value = true
  pageError.value = ''
  try {
    shop.value = await api<PublicShop>(path)
    void api<ShopBrand>(path + '/branding')
      .then(value => { brand.value = value })
      .catch(() => { brand.value = defaultBrand })
  }
  catch (issue) { shop.value = undefined; pageError.value = message(issue) }
  finally { loadingPage.value = false }
}

async function loadStaff() {
  step.value = 1
  const request = ++staffRequest
  ++slotsRequest
  employeeId.value = 0
  staff.value = []
  startsAt.value = ''
  slots.value = []
  staffError.value = ''
  slotsError.value = ''
  submitError.value = ''
  loadingSlots.value = false
  loadingStaff.value = true
  try {
    const result = await api<typeof staff.value>(path + '/employees?serviceId=' + serviceId.value)
    if (request === staffRequest) staff.value = result
  } catch (issue) {
    if (request === staffRequest) staffError.value = message(issue)
  } finally {
    if (request === staffRequest) loadingStaff.value = false
  }
}

async function loadSlots() {
  const request = ++slotsRequest
  startsAt.value = ''
  slots.value = []
  slotsError.value = ''
  if (!employeeId.value || !date.value || date.value < today() || date.value > today(29)) {
    loadingSlots.value = false
    if (employeeId.value) slotsError.value = '请选择未来 30 天内的预约日期。'
    return
  }
  loadingSlots.value = true
  try {
    const params = new URLSearchParams({
      serviceId: String(serviceId.value), employeeId: String(employeeId.value), date: date.value,
    })
    const result = await api<Slot[]>(path + '/slots?' + params)
    if (request === slotsRequest) slots.value = result
  } catch (issue) {
    if (request === slotsRequest) slotsError.value = message(issue)
  } finally {
    if (request === slotsRequest) loadingSlots.value = false
  }
}

function login() {
  saveDraft({ path: route.path, date: date.value, startsAt: startsAt.value, serviceId: serviceId.value, employeeId: employeeId.value })
  void router.push({ path: '/reader/login', query: { next: route.path+(bookingMode.value==='queue'?'?kind=queue':'') } })
}
async function restoreSelection() {
  await loadShop()
  if (!shop.value) return
  const draft = takeDraft(route.path)
  if (!draft) return
  if (shop.value.services.some(item => item.id === draft.serviceId)) {
    serviceId.value = draft.serviceId!
    await loadStaff()
    if (draft.date >= today() && draft.date <= today(29) && staff.value.some(person => person.id === draft.employeeId)) {
      date.value = draft.date
      employeeId.value = draft.employeeId!
      await loadSlots()
      if (slots.value.some(slot => slot.startsAt === draft.startsAt)) startsAt.value = draft.startsAt
    }
    step.value = 2
  }
  if (draft.startsAt && !startsAt.value) submitError.value = '原时段已不可预约，请重新选择。'
}
async function submit() {
  if (submitting.value) return
  if (viewer.value?.role !== 'READER') { login(); return }
  if (!startsAt.value) return
  submitting.value = true
  submitError.value = ''
  const data = {
    serviceId: serviceId.value, employeeId: employeeId.value, startsAt: startsAt.value,
    customerName: name.value, contact: contact.value,
  }
  try {
    const input = JSON.stringify(data)
    if (lastRequest?.input !== input) lastRequest = { input, key: newRequestKey() }
    receipt.value = await api<Receipt>(path + '/bookings', 'POST', { ...data, requestKey: lastRequest.key })
  } catch (issue) {
    if (issue instanceof ApiError && issue.status === 401) { login(); return }
    if (issue instanceof ApiError && [404, 409].includes(issue.status)) {
      await loadSlots()
      if (slotsError.value && issue.status === 404) {
        await loadShop()
        if (shop.value?.services.some(item => item.id === serviceId.value)) await loadStaff()
        else serviceId.value = 0
      }
    }
    submitError.value = message(issue)
  } finally { submitting.value = false }
}

function bookAgain() {
  step.value = 1
  receipt.value = undefined
  lastRequest = undefined
  name.value = ''
  contact.value = ''
  void loadSlots()
}

void restoreSelection()
void api<Viewer>('/auth/me').then(me => { viewer.value = me }).catch(() => {})
void api<ServiceReview[]>(path + '/reviews').then(rows => { reviews.value = rows }).catch(issue => { reviewsError.value = message(issue) })
</script>

<template>
  <SiteHeader :reader-login="login" :before-back="receipt ? undefined : back" />
  <div class="content-width page-breadcrumb"><RouterLink to="/services">所有校园服务</RouterLink></div>
  <main id="main" class="reserve-layout content-width store-theme booking-page service-booking-page" :data-theme="brand.theme" :data-step="step" :class="{ 'booking-complete': receipt }">
    <aside v-if="shop" class="panel service-introduction">
      <img v-if="brand.cover" :src="brand.cover" class="service-cover booking-first-step" alt="" />
      <div class="service-name"><img v-if="brand.logo" :src="brand.logo" class="directory-logo" alt="" />
        <div><p v-if="shop.discovery" class="section-label">{{ serviceTypeLabel(shop.discovery) }}</p><h1>{{ shop.name }}</h1></div></div>
      <p v-if="shop.description" class="preserve-lines muted desktop-only">{{ shop.description }}</p>
      <p class="service-address">{{ shop.discovery?.address || brand.address || '地点由服务商补充，请预约前确认。' }}</p>
      <small class="muted desktop-only">所有时间均为北京时间</small>
      <details v-if="brand.businessNote" class="compact-details desktop-only"><summary>营业说明</summary><p class="preserve-lines">{{ brand.businessNote }}</p></details>
      <details class="mobile-only compact-details mobile-store-details"><summary>店铺介绍与营业说明</summary><p v-if="shop.description" class="preserve-lines">{{ shop.description }}</p><p class="muted">所有时间均为北京时间</p><p v-if="brand.businessNote" class="preserve-lines">{{ brand.businessNote }}</p></details>
    </aside>
    <MobileSteps v-if="shop && !receipt && !pageError && !loadingPage && bookingMode === 'appointment'" :step="step" :labels="['选择服务', '时间与确认']" :ready="!!service && !!staff.length && !loadingStaff" @change="step = $event" />
    <section v-if="loadingPage || pageError" class="panel reserve-panel">
      <p v-if="loadingPage" role="status">正在加载店铺…</p>
      <template v-else><h1>预约页面暂不可用</h1><p class="muted" role="alert">{{ pageError }}</p>
        <button class="button button-outline" @click="loadShop">重新加载</button></template>
    </section>
    <section v-else-if="receipt" class="panel reserve-panel receipt" aria-live="polite">
      <span class="receipt-icon" aria-hidden="true">{{ receipt.status === 'CONFIRMED' ? '✓' : '–' }}</span>
      <h2>{{ receipt.status === 'CONFIRMED' ? '预约已确认' : '预约已取消' }}</h2>
      <dl class="receipt-details">
        <div><dt>预约服务</dt><dd>{{ receipt.serviceName }}</dd></div>
        <div><dt>服务员工</dt><dd>{{ receipt.employeeName }}</dd></div>
        <div><dt>预约时间</dt><dd>{{ dayOf(receipt.startsAt) }} · {{ timeRange(receipt) }}</dd></div>
        <div><dt>预约编号</dt><dd class="order-id">{{ receipt.id }}</dd></div>
      </dl>
      <p class="notice success">这次服务已加入“我的安排”。</p>
      <div class="actions"><RouterLink class="button button-dark" to="/reader">查看我的安排</RouterLink>
        <button class="button button-outline" @click="bookAgain">返回店铺</button></div>
    </section>
    <section v-else-if="shop" class="panel reserve-panel">
      <h2 class="desktop-only">选择预约时间</h2>
      <div v-if="bookingMode === 'appointment'" class="mobile-only mobile-service-heading"><h2>{{ step === 1 ? '选择服务' : '时间与确认' }}</h2><p v-if="step === 1">查看时长与价格</p></div>

      <p v-if="viewer?.role === 'READER'" class="notice success">本次预约将保存到 {{ viewer.username }} 的“我的安排”。</p>
      <p v-else class="muted">可以先选择服务与时间，提交预约时需登录。</p>

      <div class="desktop-only"><BookingNote :note="brand.bookingNote" /></div>
      <p v-if="!shop.services.length" class="notice">店铺暂时没有上架服务，可以稍后回来看看。</p>
      <div class="actions" role="group" aria-label="服务预约方式"><button type="button" class="button button-small" :aria-pressed="bookingMode==='appointment'" @click="bookingMode='appointment'">预约时段</button><button type="button" class="button button-small" :aria-pressed="bookingMode==='queue'" @click="bookingMode='queue'">当天排队</button></div>
      <section v-if="bookingMode==='queue'&&shop.services.length" class="form-stack"><h2>当天取号排队</h2><label>排队服务项目<select v-model="serviceId" aria-label="排队服务项目" @change="loadStaff"><option :value="0" disabled>请选择服务</option><option v-for="s in shop.services" :key="s.id" :value="s.id">{{ s.name }} · {{ s.durationMinutes }}分钟 · {{ priceLabel(s) }}</option></select></label><QueueJoin v-if="serviceId" :slug="slug" :service-id="serviceId" :staff="staff" :viewer="viewer" @login="login" /></section>
      <form v-if="bookingMode==='appointment'&&shop.services.length" id="service-booking-form" class="form-stack" @submit.prevent="submit">
        <fieldset class="form-stack reserve-fields" :disabled="submitting">
          <div class="booking-first-step">
          <label class="desktop-only">服务
            <select v-model="serviceId" aria-label="服务" required @change="loadStaff">
              <option :value="0" disabled>请选择服务</option>
              <option v-for="item in shop.services" :key="item.id" :value="item.id">{{ item.name }} · {{ item.durationMinutes }} 分钟 · {{ priceLabel(item) }}</option>
            </select>
          </label>
          <fieldset class="mobile-only service-options"><legend class="sr-only">选择服务</legend>
            <label v-for="item in shop.services" :key="item.id" class="service-option">
              <input v-model="serviceId" type="radio" name="service" :value="item.id" @change="loadStaff" />
              <span class="service-option-copy"><strong>{{ item.name }}</strong><small>{{ item.durationMinutes }} 分钟</small></span>
              <strong class="service-option-price">{{ priceLabel(item) }}</strong>
            </label>
          </fieldset>
          <p v-if="service && loadingStaff" class="mobile-only muted" role="status">正在查找可预约员工…</p>
          <p v-else-if="service && staffError" class="mobile-only notice error" role="alert">{{ staffError }} <button class="text-button" type="button" @click="loadStaff">重试</button></p>
          <p v-else-if="service && !staff.length" class="mobile-only notice">这项服务暂时没有可预约员工，请选择其他服务。</p>
          </div>
          <div class="form-stack booking-second-step">
          <div v-if="service" class="mobile-only booking-time-summary"><p><strong>{{ service.name }}</strong><br />{{ service.durationMinutes }} 分钟 · {{ priceLabel(service) }}</p><button type="button" class="text-button" @click="step = 1">更换服务</button></div>
          <template v-if="service">
            <p v-if="loadingStaff" class="muted" role="status">正在查找可预约员工…</p>
            <div v-else-if="staffError" class="notice error" role="alert">{{ staffError }} <button type="button" class="text-button" @click="loadStaff">重试</button></div>
            <p v-else-if="!staff.length" class="notice">这项服务暂时没有可预约员工。</p>
            <label v-else>员工
              <select v-model="employeeId" aria-label="员工" required @change="loadSlots">
                <option :value="0" disabled>请选择员工</option>
                <option v-for="person in staff" :key="person.id" :value="person.id">{{ person.name }}</option>
              </select>
            </label>
          </template>
          <template v-if="employeeId">
            <label>日期<input v-model="date" type="date" required :min="today()" :max="today(29)" @change="loadSlots" /></label>
            <p v-if="loadingSlots" class="muted" role="status">正在查询空档…</p>
            <div v-else-if="slotsError" class="notice error" role="alert">{{ slotsError }} <button type="button" class="text-button" @click="loadSlots">重试</button></div>
            <p v-else-if="!slots.length" class="notice">当天没有可预约时段，试试其他日期或员工。</p>
            <fieldset v-else class="slot-field service-start-times">
              <legend>选择开始时间</legend>
              <p class="start-times-note muted">每次服务 {{ service?.durationMinutes }} 分钟，选中后可查看结束时间。</p>
              <div v-for="group in slotGroups" :key="group.label" class="start-time-group">
                <h3>{{ group.label }}</h3>
                <div class="slots">
                  <label v-for="slot in group.slots" :key="slot.startsAt" class="slot" :class="{ selected: startsAt === slot.startsAt }">
                    <input v-model="startsAt" type="radio" name="slot" :value="slot.startsAt" :aria-label="timeRange(slot)" />
                    <span>{{ timeOf(slot.startsAt) }}</span>
                  </label>
                </div>
              </div>
              <p v-if="selectedSlot" class="selected-time-detail" aria-live="polite">{{ timeRange(selectedSlot) }} · 共 {{ selectedDuration }} 分钟</p>
            </fieldset>
          </template>
          <div v-if="startsAt && viewer?.role === 'READER'" class="form-stack guest-fields">
            <label>称呼<input v-model.trim="name" required maxlength="60" autocomplete="name" placeholder="怎么称呼你" /></label>
            <label>联系方式<input v-model.trim="contact" required maxlength="80" placeholder="手机号或微信号" /></label>
            <small class="muted">称呼与联系方式会提供给店主和负责本次服务的员工。</small>
          </div>
          </div>
        </fieldset>
        <p v-if="submitError" class="notice error desktop-only" role="alert">{{ submitError }}</p>
        <AppointmentWait v-if="bookingMode==='appointment'&&selectedSlot&&employeeId" :slug="slug" :employee-id="employeeId" :starts-at="selectedSlot.startsAt" />
        <p v-if="service && selectedSlot && selectedPerson" class="booking-summary booking-second-step">{{ service.name }} · {{ priceLabel(service) }} · {{ selectedPerson.name }}<br />{{ date }} · {{ timeRange(selectedSlot) }} · 共 {{ selectedDuration }} 分钟</p>
        <button v-if="viewer?.role === 'READER'" type="submit" class="button button-dark desktop-only" :disabled="!startsAt || submitting">{{ submitting ? '正在确认…' : '确认预约' }}</button>
      </form>
      <button v-if="bookingMode==='appointment' && viewer?.role !== 'READER'" type="button" class="button button-dark desktop-only" @click="login">{{ startsAt ? '登录后继续预约' : '校园账号登录' }}</button>
      <details v-if="brand.bookingNote" class="mobile-only compact-details booking-about"><summary>预约须知</summary><p class="preserve-lines">{{ brand.bookingNote }}</p></details>
    </section>
    <MobileBookingBar v-if="bookingMode==='appointment' && shop?.services.length && !receipt" :title="service ? service.name + ' · ' + priceLabel(service) : '请选择服务项目'"
      :detail="selectedSlot && selectedPerson ? date + ' · ' + timeRange(selectedSlot) + ' · 共' + selectedDuration + '分钟 · ' + selectedPerson.name : step === 1 ? '查看时长与价格，选择适合你的服务' : '请选择人员、日期和可约时段'"
      :label="step === 1 ? '下一步' : viewer?.role === 'READER' ? '确认预约' : '登录后预约'"
      :disabled="step === 1 ? !service || !staff.length || loadingStaff : !startsAt || loadingSlots"
      :busy="submitting" :error="submitError" :form="step === 2 && viewer?.role === 'READER' ? 'service-booking-form' : undefined"
      @action="step === 1 ? step = 2 : login()" />
  </main>
  <section v-if="shop" class="content-width service-reviews">
    <p v-if="reviewsError" class="notice error" role="alert">评价暂时无法加载：{{ reviewsError }}</p>
    <p v-else-if="!reviews.length" class="muted">暂无评价 · 完成服务后可在“我的安排”评价。</p>
    <details v-else class="compact-details"><summary>使用者评价（{{ reviews.length }}）</summary>
    <p class="muted">来自已完成服务的预约用户。</p>
    <article v-for="(review, index) in reviews" :key="index" class="social-notice"><strong>{{ review.rating }} 星 · {{ review.serviceName }}</strong><p class="preserve-lines">{{ review.body }}</p><small class="muted">已预约用户 · {{ dayOf(review.createdAt) }}</small></article>
    </details>
  </section>
  <footer class="store-credit">由 <RouterLink to="/">时宜</RouterLink> 提供预约服务</footer>
</template>

<style scoped>
.service-start-times { min-width: 0; }
.start-times-note { margin: 2px 0 18px; font-size: 13px; line-height: 1.6; }
.start-time-group + .start-time-group { margin-top: 18px; }
.start-time-group h3 { margin: 0 0 9px; color: var(--muted); font-size: 13px; font-weight: 400; }
.service-start-times .slots { grid-template-columns: repeat(auto-fill, minmax(86px, 1fr)); gap: 8px; }
.service-start-times .slot { position: relative; min-height: 44px; border-radius: 7px; font-size: 15px; font-weight: 400; box-shadow: none; }
.service-start-times .slot input { position: absolute; width: 1px; height: 1px; padding: 0; margin: 0; opacity: 0; }
.service-start-times .slot:has(input:focus-visible) { outline: 2px solid var(--accent); outline-offset: 3px; }
.selected-time-detail { margin: 16px 0 0; padding-top: 12px; border-top: 1px solid var(--line); color: var(--ink); font-size: 14px; }
@media(max-width:760px) {
  .service-start-times .slots { grid-template-columns: repeat(3, minmax(0, 1fr)); }
}
</style>
