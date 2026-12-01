import { nextTick, reactive, readonly } from 'vue'
import { START_LOCATION, type Router, type RouteLocationNormalized } from 'vue-router'

const storageKey = 'youyue.home-entered'
let visited = false
export function hasEnteredHome() {
  try { return visited || sessionStorage.getItem(storageKey) === 'yes' } catch { return visited }
}
function rememberHome() {
  visited = true
  try { sessionStorage.setItem(storageKey, 'yes') } catch { /* Session memory remains available. */ }
}

const state = reactive({ visible: false, phase: 'rest' as 'rest' | 'closed' | 'opening', long: false })
export const cloudTransition = readonly(state)
let generation = 0
let closeTimer: ReturnType<typeof setTimeout> | undefined
let openTimer: ReturnType<typeof setTimeout> | undefined
let resolveClose: ((completed: boolean) => void) | undefined
let intent: { from: string; to: string; long: boolean } | undefined
const owners = new WeakMap<object, number>()

/** Mark only an explicit entry action; ordinary links and mobile tabs stay instant. */
export function requestCloud(event: MouseEvent, from: string, to: string, long = false) {
  if (event.defaultPrevented || event.button !== 0 || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return
  intent = { from, to, long }
}

function stop(token?: number) {
  if (token !== undefined && token !== generation) return
  generation++
  clearTimeout(closeTimer)
  clearTimeout(openTimer)
  resolveClose?.(false)
  resolveClose = undefined
  state.visible = false
  state.phase = 'rest'
}

function reducedMotion() {
  return document.hidden || window.matchMedia('(prefers-reduced-motion: reduce)').matches
}

async function closeCloud(long: boolean, token: number) {
  state.long = long
  state.phase = 'rest'
  state.visible = true
  await nextTick()
  // Paint the small billows below the viewport before they rise and expand.
  await new Promise<void>(resolve => requestAnimationFrame(() => requestAnimationFrame(() => resolve())))
  if (token !== generation) return false
  state.phase = 'closed'
  return new Promise<boolean>(resolve => {
    resolveClose = resolve
    closeTimer = setTimeout(() => {
      resolveClose = undefined
      resolve(token === generation)
    // Include the final stagger and a short opaque hold before committing the route.
    }, long ? 620 : 300)
  })
}

async function openCloud(token: number) {
  await nextTick()
  if (token !== generation) return
  state.phase = 'opening'
  openTimer = setTimeout(() => {
    if (token !== generation) return
    stop(token)
    const title = document.querySelector<HTMLElement>('#main h1')
    if (title && document.activeElement === document.body) {
      title.setAttribute('tabindex', '-1')
      title.focus({ preventScroll: true })
    }
  }, state.long ? 780 : 410)
}

export function installCloudNavigation(router: Router) {
  router.beforeEach((to, from) => {
    stop()
    if (from === START_LOCATION && to.path === '/' && !hasEnteredHome()) {
      intent = undefined
      return { path: '/welcome', query: to.query, hash: to.hash, replace: true }
    }
    if (intent && (intent.from !== from.path || intent.to !== to.path)) intent = undefined
  })
  // Runs after leave guards and lazy components resolve: never hide a confirmation dialog.
  router.beforeResolve(async (to, from) => {
    const requested = intent
    intent = undefined
    if (!requested || requested.from !== from.path || requested.to !== to.path || reducedMotion()) return
    const token = generation
    owners.set(to, token)
    if (!await closeCloud(requested.long, token)) return false
  })
  router.afterEach((to, _from, failure) => {
    const token = owners.get(to)
    if (!failure && to.path === '/') rememberHome()
    if (token === undefined) return
    if (failure) stop(token)
    else void openCloud(token)
  })
  router.onError((_error: unknown, to: RouteLocationNormalized) => {
    intent = undefined
    const token = owners.get(to)
    if (token !== undefined) stop(token)
  })
  window.matchMedia('(prefers-reduced-motion: reduce)').addEventListener('change', event => {
    if (!event.matches || !state.visible) return
    // Let an already approved navigation commit without waiting for the animation.
    clearTimeout(closeTimer)
    resolveClose?.(true)
    resolveClose = undefined
    state.visible = false
  })
}
