<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import BatchSeatPlanner from '../../components/BatchSeatPlanner.vue'
import { api, dayOf, message, timeRange, today } from '../../api'
import { minutesLabel, reservationStatus, type LibrarySettings, type Seat, type SeatReservation } from '../../library'
import { useMobile } from '../../mobile'

const mobile = useMobile()
const settings = ref<LibrarySettings>({ published: false, openMinute: 480, closeMinute: 1320, slotMinutes: 120 })
const seats = ref<Seat[]>([])
const orders = ref<SeatReservation[]>([])
const edit = ref<Seat>()
const date = ref(today())
const busy = ref(false)
const loading = ref(false)
const settingsLoaded = ref(false)
const error = ref('')
const ordersError = ref('')
const notice = ref('')
const times = Array.from({ length: 49 }, (_, index) => index * 30)
const props = defineProps<{ root: string; section: 'hours' | 'seats' | 'orders'; unfinished?: boolean }>()
const unfinished = ref(!!props.unfinished)
const planning = ref(false)
const seatForm = ref<HTMLFormElement>()
const seatEditor = ref<HTMLDialogElement | HTMLDivElement>()
const searchField = ref<HTMLInputElement>()
const query = ref(''), floorFilter = ref(''), areaFilter = ref('')
const page = ref(1)
const pageSize = 24
const actualSeats = computed(() => seats.value.filter(seat => !seat.aisle))
const floors = computed(() => [...new Set(actualSeats.value.map(seat => seat.floor ?? 0))].sort((a, b) => a - b))
const areas = computed(() => [...new Set(actualSeats.value.map(seat => seat.area))].filter(Boolean))
const filteredSeats = computed(() => {
  const term = query.value.trim().toLowerCase()
  return actualSeats.value.filter(seat => (!floorFilter.value || String(seat.floor ?? 0) === floorFilter.value)
    && (!areaFilter.value || seat.area === areaFilter.value)
    && (seat.label + ' ' + seat.area).toLowerCase().includes(term))
})
const pageCount = computed(() => Math.max(1, Math.ceil(filteredSeats.value.length / pageSize)))
const visibleSeats = computed(() => filteredSeats.value.slice((page.value - 1) * pageSize, page.value * pageSize))
let returnFocus: HTMLElement | null = null
watch([query, floorFilter, areaFilter], () => { page.value = 1 })
watch(pageCount, count => { page.value = Math.min(page.value, count) })
watch(mobile, async () => {
  if (!edit.value) return
  await nextTick()
  showEditor()
})
let orderRequest = 0
const emit = defineEmits<{ saved: [] }>()
const root = props.root

async function load() {
  error.value = ''
  loading.value = true
  try {
    if (props.section === 'hours') settings.value = await api<LibrarySettings>(root)
    if (props.section === 'seats') seats.value = await api<Seat[]>(root + '/seats')
    settingsLoaded.value = true
  } catch (issue) { error.value = message(issue) }
  finally { loading.value = false }
}
async function loadOrders() {
  ordersError.value = ''
  const current = ++orderRequest
  orders.value = []
  try {
    const result = await api<SeatReservation[]>(root + (unfinished.value ? '/reservations/unfinished' : '/reservations?date=' + date.value))
    if (current === orderRequest) orders.value = result
  } catch (issue) { if (current === orderRequest) ordersError.value = message(issue) }
}
async function saveSettings() {
  busy.value = true
  error.value = ''
  notice.value = ''
  try {
    settings.value = await api<LibrarySettings>(root, 'PUT', settings.value)
    notice.value = '开放时间与预约状态已保存。'
    emit('saved')
  } catch (issue) { error.value = message(issue) }
  finally { busy.value = false }
}
async function editSeat(seat?: Seat) {
  if (busy.value) return
  returnFocus = document.activeElement as HTMLElement | null
  edit.value = seat ? { ...seat } : { id: 0, label: '', area: '', nearWindow: false, powerOutlet: false, active: true,
    floor: null, mapRow: null, mapColumn: null }
  error.value = ''
  await nextTick()
  showEditor()
  seatForm.value?.querySelector('input')?.focus()
}
function showEditor() {
  const editor = seatEditor.value
  if (editor instanceof HTMLDialogElement && !editor.open) editor.showModal()
}
async function closeEditor() {
  if (busy.value) return
  if (seatEditor.value instanceof HTMLDialogElement) seatEditor.value.close()
  edit.value = undefined
  await nextTick()
  if (returnFocus?.isConnected) returnFocus.focus({ preventScroll: true })
  else searchField.value?.focus({ preventScroll: true })
}
function outsideEditor(event: MouseEvent) {
  if (event.target !== seatEditor.value || !mobile.value) return
  const rect = seatEditor.value.getBoundingClientRect()
  if (event.clientY < rect.top || event.clientY > rect.bottom || event.clientX < rect.left || event.clientX > rect.right) closeEditor()
}
function clearFilters() {
  query.value = floorFilter.value = areaFilter.value = ''
}
function updateBatch(rows: Seat[]) {
  seats.value = rows
  emit('saved')
}
async function saveSeat() {
  if (!edit.value) return
  busy.value = true
  error.value = ''
  notice.value = ''
  try {
    const { id, ...input } = edit.value
    input.floor = input.floor || null
    input.mapRow = input.mapRow || null
    input.mapColumn = input.mapColumn || null
    await api(root + '/seats' + (id ? '/' + id : ''), id ? 'PUT' : 'POST', input)
    seats.value = await api<Seat[]>(root + '/seats')
    busy.value = false
    await closeEditor()
    notice.value = '座位已保存。'
    emit('saved')
  } catch (issue) { error.value = message(issue) }
  finally { busy.value = false }
}
async function action(row: SeatReservation, operation: 'cancel') {
  busy.value = true
  ordersError.value = ''
  notice.value = ''
  try {
    await api(root + '/reservations/' + row.id + '/' + operation, 'POST')
    await loadOrders()
    notice.value = '座位预约已取消。'
  } catch (issue) { await loadOrders(); ordersError.value = message(issue) }
  finally { busy.value = false }
}
if (props.section === 'orders') void loadOrders()
else void load()
</script>

<template>
  <div class="workspace-stack">
      <p v-if="loading" role="status">正在加载场所配置…</p>
      <p v-if="error && (!mobile || !edit)" class="notice error" role="alert">{{ error }}</p>
      <p v-if="notice" class="notice success" role="status">{{ notice }}</p>
      <button v-if="section !== 'orders' && !settingsLoaded && !loading" class="button button-outline" @click="load">重新加载</button>
    <section v-if="section === 'hours'" class="panel"><h2>开放时间</h2>
      <form v-if="settingsLoaded" class="form-stack" @submit.prevent="saveSettings">
        <fieldset class="form-stack" :disabled="busy">
          <div class="order-filters">
            <label>每日开始时间<select v-model="settings.openMinute"><option v-for="time in times.slice(0, -1)" :key="time" :value="time">{{ minutesLabel(time) }}</option></select></label>
            <label>每日结束时间<select v-model="settings.closeMinute"><option v-for="time in times.slice(1)" :key="time" :value="time">{{ minutesLabel(time) }}</option></select></label>
          </div>
          <label>每个预约时段（分钟）<input v-model.number="settings.slotMinutes" type="number" min="30" max="240" step="30" required /></label>
          <label class="check"><input v-model="settings.published" type="checkbox" /> 开放读者预约</label>
          <small class="muted">至少添加一个可用座位后即可开放。关闭后停止新预约，已有预约继续有效。</small>
          <div><button class="button button-dark">保存开放设置</button></div>
        </fieldset>
      </form>
    </section>
    <section v-if="section === 'seats' && settingsLoaded" class="panel">
      <div class="panel-heading"><h2>座位和区域</h2><div class="actions">
        <button class="button button-dark" :disabled="busy" :aria-expanded="planning" @click="planning = !planning; edit = undefined">{{ planning ? '收起批量排座' : '批量排座' }}</button>
        <button class="button" :disabled="busy" @click="editSeat()">添加单座</button></div></div>
      <BatchSeatPlanner v-if="planning" :root="root" :seats="seats" :disabled="busy" @working="busy = $event" @updated="updateBatch" @edit="editSeat" />
      <p v-if="!seats.length && !planning" class="muted">用「批量排座」在楼层图上添加一组座位。</p>
      <section v-if="mobile && actualSeats.length && !planning" class="seat-browser" aria-labelledby="seat-browser-title">
        <h3 id="seat-browser-title">已有座位 <span>{{ actualSeats.length }}</span></h3>
        <label class="seat-search">搜索座位<input ref="searchField" v-model="query" type="search" placeholder="座位编号或区域" /></label>
        <div class="seat-browser-filters">
          <label>楼层<select v-model="floorFilter" aria-label="按楼层筛选"><option value="">全部楼层</option><option v-for="floor in floors" :key="floor" :value="String(floor)">{{ floor ? floor + ' 楼' : '未标楼层' }}</option></select></label>
          <label>区域<select v-model="areaFilter" aria-label="按区域筛选"><option value="">全部区域</option><option v-for="area in areas" :key="area" :value="area">{{ area }}</option></select></label>
        </div>
        <p class="seat-browser-count" role="status">{{ filteredSeats.length }} 个座位 · 点选编辑</p>
        <div v-if="visibleSeats.length" class="seat-browser-grid">
          <button v-for="seat in visibleSeats" :key="seat.id" type="button" :disabled="busy"
            :aria-label="'编辑 ' + seat.label + '，' + seat.area + '，' + (seat.active ? '开放' : '停用')"
            :class="{ 'seat-disabled': !seat.active }" @click="editSeat(seat)">
            <strong>{{ seat.label }}</strong><small>{{ seat.area }}</small><span>{{ seat.active ? '开放' : '停用' }}</span>
          </button>
        </div>
        <div v-else class="seat-browser-empty"><p>没有找到匹配的座位。</p><button type="button" class="text-button" @click="clearFilters">清除筛选</button></div>
        <nav v-if="pageCount > 1" class="seat-browser-pages" aria-label="座位分页">
          <button type="button" class="button button-small" :disabled="page === 1 || busy" @click="page--">上一页</button>
          <span aria-live="polite">{{ page }} / {{ pageCount }}</span>
          <button type="button" class="button button-small" :disabled="page === pageCount || busy" @click="page++">下一页</button>
        </nav>
      </section>
      <details v-else-if="!mobile && seats.length" :open="!planning"><summary>已有座位（{{ seats.filter(s => !s.aisle).length }}）</summary>
      <ul class="data-list"><li v-for="seat in seats.filter(s => !s.aisle)" :key="seat.id">
        <div><strong>{{ seat.area }} · {{ seat.label }}</strong><small>{{ seat.nearWindow ? '靠窗 · ' : '' }}{{ seat.powerOutlet ? '有插座 · ' : '' }}{{ seat.active ? '开放' : '停用' }}</small></div>
        <button class="button button-outline" :disabled="busy" @click="editSeat(seat)">编辑</button>
      </li></ul></details>
      <component :is="mobile ? 'dialog' : 'div'" v-if="edit" ref="seatEditor" :class="{ 'seat-editor-dialog': mobile }"
        aria-labelledby="seat-editor-title" @cancel.prevent="closeEditor" @click="outsideEditor">
      <form ref="seatForm" class="form-stack seat-edit" @submit.prevent="saveSeat">
        <div class="panel-heading"><h3 id="seat-editor-title">{{ edit.id ? '编辑座位 · ' + edit.label : '添加单座' }}</h3><button v-if="mobile" type="button" class="text-button" :disabled="busy" @click="closeEditor">关闭</button></div>
        <p v-if="mobile && error" class="notice error" role="alert">{{ error }}</p>
        <fieldset class="form-stack" :disabled="busy">
          <label>座位编号<input v-model.trim="edit.label" maxlength="30" required placeholder="例如 A-01" /></label>
          <label>楼层 / 区域<input v-model.trim="edit.area" maxlength="50" required placeholder="例如 二楼靠窗区" /></label>
          <div class="seat-position-fields">
            <label>楼层<input v-model.number="edit.floor" type="number" min="1" max="20" placeholder="可留空" /></label>
            <label>平面图行<input v-model.number="edit.mapRow" type="number" min="1" max="20" placeholder="1–20" /></label>
            <label>平面图列<input v-model.number="edit.mapColumn" type="number" min="1" max="12" placeholder="1–12" /></label>
          </div>
          <small class="muted">行、列同时留空时自动排布；填写后固定在对应位置，同楼层位置不可重复。</small>
          <div class="checks"><label class="check"><input v-model="edit.nearWindow" type="checkbox" /> 靠窗</label>
            <label class="check"><input v-model="edit.powerOutlet" type="checkbox" /> 有插座</label>
            <label class="check"><input v-model="edit.active" type="checkbox" /> 开放预约</label></div>
          <div class="actions"><button class="button button-dark">保存座位</button>
            <button type="button" class="button button-ghost" @click="closeEditor">关闭编辑</button></div>
        </fieldset>
      </form>
      </component>
    </section>
    <section v-if="section === 'orders'" class="panel">
      <h2>座位预约记录</h2>
      <p class="muted">预约按时段自动生效与结束，读者无需签到。管理员可查看记录或取消有效预约。</p>
      <form class="order-filters" @submit.prevent="loadOrders">
        <label>记录范围<select v-model="unfinished" @change="loadOrders"><option :value="false">按日期</option><option :value="true">所有未结束预约</option></select></label>
        <label v-if="!unfinished">查看日期<input v-model="date" type="date" required /></label>
        <button class="button button-outline" :disabled="busy">刷新预约</button></form>
      <p v-if="ordersError" class="notice error" role="alert">{{ ordersError }}</p>
      <p v-if="!orders.length && !ordersError" class="muted">{{ unfinished ? '当前没有未结束的预约。' : '当天暂无座位预约。' }}</p>
      <ul class="data-list order-list"><li v-for="row in orders" :key="row.id">
        <div><strong>{{ row.area }} · {{ row.seatLabel }}</strong><small>{{ dayOf(row.startsAt) }} · {{ timeRange(row) }} · 读者 {{ row.username }}</small></div>
        <span class="status">{{ reservationStatus[row.status] }}</span>
        <button v-if="['RESERVED', 'ACTIVE'].includes(row.status)" class="button button-outline" :disabled="busy" @click="action(row, 'cancel')">取消座位预约</button>
      </li></ul>
    </section>
  </div>
</template>

<style scoped>
.seat-edit h3 { margin: 0; }
@media (max-width: 760px) {
  .seat-browser { margin-top: 20px; }
  .seat-browser h3 { display: flex; gap: 8px; align-items: baseline; margin: 0 0 12px; font-size: 1rem; }
  .seat-browser h3 span { color: var(--muted); font-size: .85rem; font-weight: 400; }
  .seat-browser label { display: grid; gap: 5px; min-width: 0; font-size: .8rem; }
  .seat-search { margin-bottom: 10px; }
  .seat-browser-filters { display: grid; grid-template-columns: repeat(2,minmax(0,1fr)); gap: 8px; }
  .seat-browser-count { margin: 12px 0 8px; color: var(--muted); font-size: .8rem; }
  .seat-browser-grid { display: grid; grid-template-columns: repeat(3,minmax(0,1fr)); gap: 7px; }
  .seat-browser-grid button { display: grid; align-content: center; justify-items: center; gap: 3px; min-height: 80px; min-width: 0; padding: 8px 4px; border: 1px solid var(--line); border-radius: 11px; background: var(--white); color: var(--ink); font: inherit; cursor: pointer; }
  .seat-browser-grid button:active { background: var(--action-soft-bg); border-color: var(--selected-border); }
  .seat-browser-grid strong { max-width: 100%; font-size: .88rem; overflow-wrap: anywhere; }
  .seat-browser-grid small { max-width: 100%; color: var(--muted); font-size: .72rem; overflow-wrap: anywhere; }
  .seat-browser-grid span { color: var(--success); font-size: .72rem; }
  .seat-browser-grid .seat-disabled { background: var(--surface); }
  .seat-browser-grid .seat-disabled span { color: var(--muted); }
  .seat-browser-pages { display: flex; align-items: center; justify-content: space-between; gap: 8px; margin-top: 12px; }
  .seat-browser-pages span { color: var(--muted); font-size: .8rem; font-variant-numeric: tabular-nums; }
  .seat-browser-empty { padding: 16px 0; text-align: center; color: var(--muted); }
  .seat-editor-dialog { position: fixed; inset: auto 0 0; width: min(100%,42rem); max-width: 100%; max-height: 92dvh; margin: 0 auto; padding: 18px 20px max(20px,env(safe-area-inset-bottom)); overflow-y: auto; overscroll-behavior: contain; box-sizing: border-box; border: 1px solid var(--line); border-bottom: 0; border-radius: 22px 22px 0 0; background: var(--white); color: var(--ink); }
  .seat-editor-dialog::backdrop { background: rgb(15 17 25 / .36); }
  .seat-editor-dialog .seat-edit { margin: 0; padding: 0; border: 0; }
  .seat-editor-dialog .panel-heading { margin: 0; }
  .seat-editor-dialog .seat-position-fields { grid-template-columns: repeat(2,minmax(0,1fr)); }
  .seat-editor-dialog .actions > button { flex: 1; }
  :global(html:has(.seat-editor-dialog[open])) { overflow: hidden; }
}
@media (min-width: 360px) and (max-width: 760px) {
  .seat-browser-grid { grid-template-columns: repeat(4,minmax(0,1fr)); }
}
</style>
