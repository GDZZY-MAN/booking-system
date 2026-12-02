import { shallowRef } from 'vue'

export const themeChoices = [
  { id: 'purple', heroTone: 'night', name: '原版深紫', colors: ['#17161D', '#6F5CFF', '#EFECFF'] },
  { id: 'terra', heroTone: 'day', name: '陶橙', colors: ['#BE5138', '#FDF0EB', '#FAFAF9'] },
  { id: 'indigo', heroTone: 'day', name: '靛蓝', colors: ['#4263D3', '#EDF2FF', '#F7F9FC'] },
  { id: 'butter', heroTone: 'day', name: '黄油黄＋石墨灰', colors: ['#33332F', '#F2D365', '#FFF7D8'] },
  { id: 'warm-purple', heroTone: 'day', name: '暖白紫', colors: ['#7453D5', '#F1EDFA', '#FAFAF8'] },
  { id: 'night-purple', heroTone: 'night', name: '夜景紫', colors: ['#17161F', '#B9A3FF', '#332B47'] },
] as const
export type ThemeId = typeof themeChoices[number]['id']
export const THEME_STORAGE_KEY = 'campus-booking.theme'
export const currentTheme = shallowRef<ThemeId>('purple')
export function isTheme(value: unknown): value is ThemeId {
  return themeChoices.some(theme => theme.id === value)
}
function applyTheme(value: unknown) {
  currentTheme.value = isTheme(value) ? value : 'purple'
  document.documentElement.dataset.theme = currentTheme.value
}
export function setTheme(value: ThemeId) {
  if (!isTheme(value)) return
  applyTheme(value)
  try { localStorage.setItem(THEME_STORAGE_KEY, value) } catch { /* Switching still works when storage is unavailable. */ }
}
function storageChanged(event: StorageEvent) {
  try { if (event.storageArea && event.storageArea !== localStorage) return } catch { return }
  if (event.key === THEME_STORAGE_KEY || event.key === null) applyTheme(event.newValue)
}
let initialized = false
export function initializeTheme() {
  if (initialized) return
  initialized = true
  let value: unknown
  try { value = localStorage.getItem(THEME_STORAGE_KEY) } catch { /* Use the original theme. */ }
  applyTheme(value)
  window.addEventListener('storage', storageChanged)
}
if (import.meta.hot) import.meta.hot.dispose(() => window.removeEventListener('storage', storageChanged))
