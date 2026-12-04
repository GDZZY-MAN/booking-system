<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { placeFloorSeats, type Seat } from '../library'
import { useMobile } from '../mobile'

const props = defineProps<{ seats: Seat[]; selected: number; disabled?: boolean; purpose?: 'contact'; visibleIds?: number[] }>()
const emit = defineEmits<{ select: [id: number] }>()
const floor = ref(0)
const zoom = ref(1)
const mobile = useMobile()
const view = ref<'map' | 'list'>(mobile.value && props.purpose !== 'contact' ? 'list' : 'map')
const floors = computed(() => [...new Set(props.seats.map(seat => seat.floor ?? 0))].sort((a, b) => a - b))
watch(floors, values => {
  if (!values.includes(floor.value)) floor.value = values[0] ?? 0
}, { immediate: true })
watch(() => props.selected, id => {
  const seat = props.seats.find(item => item.id === id)
  if (seat) floor.value = seat.floor ?? 0
}, { immediate: true })
watch(floor, value => {
  const seat = props.seats.find(item => item.id === props.selected)
  if (!seat || (seat.floor ?? 0) !== value) emit('select', 0)
  zoom.value = 1
})
const visible = computed(() => props.seats.filter(seat => (seat.floor ?? 0) === floor.value))
const placed = computed(() => placeFloorSeats(visible.value))
const matching = computed(() => props.visibleIds ? new Set(props.visibleIds) : undefined)
const shown = computed(() => placed.value.filter(item => !matching.value || matching.value.has(item.seat.id)))
const columns = computed(() => Math.max(4, ...placed.value.map(item => item.column)))
const rows = computed(() => Math.max(3, ...placed.value.map(item => item.row)))
const selectedSeat = computed(() => props.seats.find(seat => seat.id === props.selected))
</script>

<template>
  <section class="seat-map" :data-view="view" aria-label="座位选择">
    <div v-if="purpose !== 'contact'" class="mobile-only seat-view-switch" role="group" aria-label="座位查看方式">
      <button type="button" class="button button-small" :aria-pressed="view === 'map'" @click="view = 'map'">座位图</button>
      <button type="button" class="button button-small" :aria-pressed="view === 'list'" @click="view = 'list'">座位列表</button>
    </div>
    <div class="map-toolbar">
      <div class="map-floors" role="group" aria-label="选择楼层">
        <button v-for="level in floors" :key="level" type="button" class="button"
          :class="floor === level ? 'button-dark' : 'button-outline'" :aria-pressed="floor === level"
          :disabled="disabled" @click="floor = level">{{ level ? level + 'F' : '未标楼层' }}</button>
      </div>
      <div class="actions map-zoom"><button type="button" class="button button-outline" :disabled="zoom <= 0.8" aria-label="缩小平面图" @click="zoom = Math.max(0.8, zoom - 0.2)">−</button>
        <button type="button" class="button button-outline" @click="zoom = 1">重置</button>
        <button type="button" class="button button-outline" :disabled="zoom >= 1.8" aria-label="放大平面图" @click="zoom = Math.min(1.8, zoom + 0.2)">＋</button></div>
    </div>
    <p v-if="!shown.length" class="notice" role="status">本层没有符合筛选条件的座位，试试切换楼层或取消筛选。</p>
    <div class="map-diagram">
    <p class="map-note">座位位置由场馆设置；通道、入口及窗边装饰仅为示意。</p>
    <div class="map-legend"><span><i class="map-key available"></i>{{ purpose === 'contact' ? '可联系预约读者' : '可预约' }}</span><span><i class="map-key selected"></i>已选择</span><span><i class="map-key occupied"></i>{{ purpose === 'contact' ? '暂不可联系' : '已预约' }}</span></div>
    <p class="map-mobile-hint">{{ purpose === 'contact' ? '左右滑动查看整层座位，点击可联系的座位选择读者。' : '左右滑动查看整层座位，点击可预约座位进行选择。' }}</p>
    <div class="map-scroll" tabindex="0" aria-label="座位图，可上下左右滚动">
      <div class="map-building" :style="{ '--map-width': Math.max(540, columns * 92 * zoom + 100) + 'px', '--map-mobile-width': columns * 60 * zoom + (columns - 1) * 8 + 24 + 'px', '--map-desktop-row-height': 82 * zoom + 'px', '--map-mobile-row-height': 60 * zoom + 'px' }">
        <div class="map-window">阅 读 空 间 · 示 意 平 面</div>
        <div class="map-room-label">{{ floor ? floor + 'F' : '座位区' }} · {{ visible.length }} 个座位</div>
        <div class="map-seat-layout" :style="{ gridTemplateColumns: 'repeat(' + columns + ', 1fr)', gridTemplateRows: 'repeat(' + rows + ', minmax(var(--map-row-height), auto))' }">
          <button v-for="item in shown" :key="item.seat.id" type="button" class="map-seat"
            :class="{ chosen: selected === item.seat.id, occupied: !item.seat.available }"
            :style="{ gridRow: item.row, gridColumn: item.column }" :aria-pressed="selected === item.seat.id"
            :disabled="disabled || !item.seat.available"
            :aria-label="item.seat.label + '，' + item.seat.area + (purpose === 'contact' ? item.seat.available ? '，可联系' : '，暂不可联系' : item.seat.available ? '，可预约' : '，已预约')"
            @click="emit('select', item.seat.id)">
            <span v-if="!item.seat.available" class="map-seat-state">{{ purpose === 'contact' ? '暂不可联系' : '已预约' }}</span>
            <span class="map-chair" aria-hidden="true"></span><strong>{{ item.seat.label }}</strong>
            <small>{{ item.seat.powerOutlet ? '插座' : '' }}{{ item.seat.powerOutlet && item.seat.nearWindow ? ' · ' : '' }}{{ item.seat.nearWindow ? '靠窗' : '' }}</small>
          </button>
        </div>
        <div class="map-entrance">通道 · 入口示意</div>
      </div>
    </div>
    </div>
    <div v-if="purpose !== 'contact'" class="mobile-only seat-list" aria-label="本层座位列表">
      <button v-for="item in shown" :key="item.seat.id" class="seat-list-item" type="button"
        :aria-pressed="selected === item.seat.id" :disabled="disabled || !item.seat.available"
        :aria-label="item.seat.label + '，' + item.seat.area + (item.seat.available ? '，可预约' : '，已预约')"
        @click="emit('select', item.seat.id)">
        <strong>{{ item.seat.label }}</strong><small>{{ item.seat.area }} · {{ item.seat.powerOutlet ? '有插座' : '无插座' }} · {{ item.seat.nearWindow ? '靠窗' : '非靠窗' }}</small>
        <span>{{ !item.seat.available ? '已预约' : selected === item.seat.id ? '已选择' : '可预约' }}</span>
      </button>
    </div>
    <p v-if="selectedSeat" class="notice success" role="status">已选 {{ selectedSeat.floor ? selectedSeat.floor + 'F · ' : '' }}{{ selectedSeat.area }} · {{ selectedSeat.label }}</p>
  </section>
</template>
