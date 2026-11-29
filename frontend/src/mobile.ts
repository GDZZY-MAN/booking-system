import { onMounted, onUnmounted, ref } from 'vue'

export function useMobile() {
  const mobile = ref(window.matchMedia('(max-width: 760px)').matches)
  const media = window.matchMedia('(max-width: 760px)')
  const update = () => { mobile.value = media.matches }
  onMounted(() => media.addEventListener('change', update))
  onUnmounted(() => media.removeEventListener('change', update))
  return mobile
}

export function useBookingSteps() {
  const mobile = useMobile()
  const step = ref(1)
  function back() {
    if (!mobile.value || step.value !== 2) return false
    step.value = 1
    return true
  }
  return { mobile, step, back }
}

/** Keep fixed mobile actions above the on-screen keyboard, without disabling zoom. */
export function useMobileKeyboard() {
  const offset = ref(0)
  const viewport = window.visualViewport
  const update = () => {
    const editing = document.activeElement?.matches('input, textarea, select')
    offset.value = editing && viewport ? Math.max(0, window.innerHeight - viewport.height - viewport.offsetTop) : 0
  }
  onMounted(() => {
    viewport?.addEventListener('resize', update)
    viewport?.addEventListener('scroll', update)
    window.addEventListener('resize', update)
    document.addEventListener('focusin', update)
    document.addEventListener('focusout', update)
  })
  onUnmounted(() => {
    viewport?.removeEventListener('resize', update)
    viewport?.removeEventListener('scroll', update)
    window.removeEventListener('resize', update)
    document.removeEventListener('focusin', update)
    document.removeEventListener('focusout', update)
  })
  return offset
}
