<script setup lang="ts">
import { computed, onBeforeUnmount, ref } from 'vue'
import { spaceTypes } from '../campus'
import LumenIcon from './ui/LumenIcon.vue'

const kind = defineModel<string>('kind', { required: true })
const power = defineModel<boolean>('power', { required: true })
const windowSeat = defineModel<boolean>('windowSeat', { required: true })
const count = computed(() => [kind.value, power.value, windowSeat.value].filter(Boolean).length)
const draftKind = ref('')
const draftPower = ref(false)
const draftWindow = ref(false)
const sheet = ref<HTMLDialogElement>()
const trigger = ref<HTMLButtonElement>()
const expanded = ref(false)
let frame = 0
let offset = 0
let velocity = 0
let drag: { id: number; origin: number; y: number; time: number } | undefined

function move(y: number) {
  offset = Math.max(0, y)
  if (sheet.value) sheet.value.style.transform = 'translateY(' + offset + 'px)'
}
function settle(closing: boolean) {
  const element = sheet.value
  if (!element?.open) return
  cancelAnimationFrame(frame)
  const target = closing ? element.offsetHeight + 2 : 0
  const finish = () => {
    move(target)
    velocity = 0
    if (closing) element.close()
  }
  if (matchMedia('(prefers-reduced-motion: reduce)').matches) { finish(); return }

  // Critically damped spring, continuing from the finger's last position and velocity.
  const start = performance.now()
  const distance = offset - target
  const slope = velocity + 23 * distance
  function animate(time: number) {
    const t = (time - start) / 1000
    const decay = Math.exp(-23 * t)
    const remaining = (distance + slope * t) * decay
    velocity = (slope - 23 * (distance + slope * t)) * decay
    move(target + remaining)
    if (Math.abs(remaining) < .5 && Math.abs(velocity) < 10) finish()
    else frame = requestAnimationFrame(animate)
  }
  frame = requestAnimationFrame(animate)
}
function open() {
  const element = sheet.value
  if (!element || element.open) return
  draftKind.value = kind.value
  draftPower.value = power.value
  draftWindow.value = windowSeat.value
  element.showModal()
  expanded.value = true
  velocity = 0
  move(element.offsetHeight)
  settle(false)
}
function apply() {
  kind.value = draftKind.value
  power.value = draftPower.value
  windowSeat.value = draftWindow.value
  settle(true)
}
function reset() {
  draftKind.value = ''
  draftPower.value = draftWindow.value = false
}
function closed() {
  cancelAnimationFrame(frame)
  drag = undefined
  expanded.value = false
  trigger.value?.focus({ preventScroll: true })
}
function startDrag(event: PointerEvent) {
  if (!event.isPrimary || event.button !== 0 || (event.target as Element).closest('button')) return
  cancelAnimationFrame(frame)
  drag = { id: event.pointerId, origin: event.clientY - offset, y: event.clientY, time: event.timeStamp }
  velocity = 0
  const handle = event.currentTarget as HTMLElement
  handle.setPointerCapture(event.pointerId)
}
function updateDrag(event: PointerEvent) {
  if (event.pointerId !== drag?.id) return
  const elapsed = event.timeStamp - drag.time
  if (elapsed > 0) velocity = (event.clientY - drag.y) * 1000 / elapsed
  move(event.clientY - drag.origin)
  drag.y = event.clientY
  drag.time = event.timeStamp
}
function endDrag(event: PointerEvent) {
  if (!drag || event.pointerId !== drag.id) return
  if (event.timeStamp - drag.time > 80) velocity = 0
  const dismiss = event.type === 'pointerup' && offset > 8 &&
    offset + Math.max(0, velocity) * .18 > (sheet.value?.offsetHeight ?? 0) * .35
  drag = undefined
  settle(dismiss)
}
function outside(event: MouseEvent) {
  const element = sheet.value
  if (!element || event.target !== element) return
  const rect = element.getBoundingClientRect()
  if (event.clientY < rect.top || event.clientX < rect.left || event.clientX > rect.right) settle(true)
}
onBeforeUnmount(() => { cancelAnimationFrame(frame); sheet.value?.close() })
</script>

<template>
  <button ref="trigger" class="filter-trigger" type="button" aria-haspopup="dialog" :aria-expanded="expanded" @click="open">
    <LumenIcon name="sliders" />筛选<span v-if="count">({{ count }})</span>
  </button>
  <dialog ref="sheet" class="venue-sheet" aria-labelledby="venue-filter-title" @click="outside" @cancel.prevent="settle(true)" @close="closed">
    <header class="sheet-header" @pointerdown="startDrag" @pointermove="updateDrag" @pointerup="endDrag" @pointercancel="endDrag">
      <span class="sheet-grip" aria-hidden="true"></span>
      <h2 id="venue-filter-title" tabindex="-1" autofocus>筛选场馆</h2>
      <button type="button" aria-label="关闭筛选" @click="settle(true)">×</button>
    </header>
    <div class="sheet-content">
      <fieldset><legend>空间类型</legend>
        <div class="type-options">
          <button type="button" :aria-pressed="draftKind === ''" @click="draftKind = ''">全部</button>
          <button v-for="(label, key) in spaceTypes" :key="key" type="button" :aria-pressed="draftKind === key" @click="draftKind = key">{{ label }}</button>
        </div>
      </fieldset>
      <fieldset><legend>场馆设施</legend>
        <label><span>有插座</span><input v-model="draftPower" type="checkbox" /></label>
        <label><span>有靠窗座位</span><input v-model="draftWindow" type="checkbox" /></label>
      </fieldset>
    </div>
    <footer><button type="button" class="button button-soft" @click="reset">重置</button><button type="button" class="button button-dark" @click="apply">应用筛选</button></footer>
  </dialog>
</template>

<style scoped>
.filter-trigger { display: inline-flex; align-items: center; justify-content: center; gap: 5px; min-width: 44px; min-height: 46px; padding: 0 12px; border: 1px solid var(--line); border-radius: 14px; background: var(--white); color: var(--ink); font: inherit; font-weight: 600; cursor: pointer; }
.filter-trigger svg { width: 18px; height: 18px; }
.filter-trigger span { color: var(--action-soft-fg); font-size: .78rem; }
.venue-sheet { position: fixed; inset: auto 0 0; width: min(100%, 42rem); max-width: 100%; max-height: calc(100dvh - max(16px, env(safe-area-inset-top))); margin: 0 auto; padding: 0; box-sizing: border-box; overflow: auto; overscroll-behavior: contain; border: 1px solid var(--line); border-bottom: 0; border-radius: 24px 24px 0 0; background: var(--white); color: var(--ink); }
.venue-sheet::backdrop { background: rgb(15 17 25 / .36); }
:global(html:has(.venue-sheet[open])) { overflow: hidden; }
.sheet-header { position: relative; display: flex; align-items: center; justify-content: space-between; gap: 8px; padding: 18px 14px 4px 20px; touch-action: none; user-select: none; }
.sheet-header h2 { margin: 0; font-size: 1.3rem; letter-spacing: -.03em; }
.sheet-grip { position: absolute; top: 7px; left: calc(50% - 17px); width: 34px; height: 4px; border-radius: 5px; background: var(--line2); }
.sheet-header button { width: 44px; min-height: 44px; padding: 0; border: 0; border-radius: 50%; background: transparent; color: var(--muted); font-size: 1.55rem; cursor: pointer; }
.sheet-content { display: grid; gap: 22px; padding: 8px 20px 20px; }
.sheet-content fieldset { min-width: 0; margin: 0; padding: 0; border: 0; }
.sheet-content legend { margin-bottom: 8px; padding: 0; font-size: .88rem; font-weight: 650; }
.type-options { display: grid; grid-template-columns: repeat(4,minmax(0,1fr)); gap: 5px; }
.type-options button { min-height: 44px; padding: 5px; border: 1px solid var(--line); border-radius: 10px; background: var(--white); color: var(--ink2); font: inherit; font-size: .86rem; cursor: pointer; }
.type-options button[aria-pressed=true] { background: var(--action-soft-bg); color: var(--action-soft-fg); border-color: var(--selected-border); font-weight: 650; }
.sheet-content label { display: flex; align-items: center; justify-content: space-between; min-height: 48px; border-bottom: 1px solid var(--line); font-size: .97rem; cursor: pointer; }
.sheet-content input[type=checkbox] { width: 20px; height: 20px; accent-color: var(--accent); }
.venue-sheet footer { display: grid; grid-template-columns: 1fr 2fr; gap: 10px; padding: 10px 20px max(14px, env(safe-area-inset-bottom)); border-top: 1px solid var(--line); background: var(--white); }
</style>
