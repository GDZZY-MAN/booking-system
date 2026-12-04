import { onMounted, onUnmounted, ref, watch, type Ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'

export function useMobile() {
  const media = window.matchMedia('(max-width: 760px)')
  const mobile = ref(media.matches)
  const update = () => { mobile.value = media.matches }
  onMounted(() => media.addEventListener('change', update))
  onUnmounted(() => media.removeEventListener('change', update))
  return mobile
}

export function useBookingSteps() {
  const mobile = useMobile()
  const step = ref(1)
  const route = useRoute()
  const router = useRouter()
  const path = route.path
  watch(() => route.query.bookingStep, value => {
    if (route.path === path && mobile.value) step.value = value === 'seats' ? 2 : 1
  })
  watch(step, value => {
    if (!mobile.value || route.path !== path) return
    const inSeats = route.query.bookingStep === 'seats'
    if ((value === 2) === inSeats) return
    const query = { ...route.query }
    if (value === 2) {
      query.bookingStep = 'seats'
      void router.push({ path, query, hash: route.hash })
    } else {
      delete query.bookingStep
      const previous = router.options.history.state.back
      const target = router.resolve({ path, query, hash: route.hash }).fullPath
      if (previous === target) router.back()
      else void router.replace({ path, query, hash: route.hash })
    }
  })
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

/** Match fixed-bar offsets to their actual height, including safe areas and text scaling. */
export function useMobileBarHeight(element: Ref<HTMLElement | undefined>, property: string) {
  let observer: ResizeObserver | undefined
  let shell: HTMLElement | null | undefined
  onMounted(() => {
    const target = element.value
    if (!target) return
    shell = target.closest<HTMLElement>('.app-shell')
    const measure = () => shell?.style.setProperty(property, `${Math.ceil(target.getBoundingClientRect().height)}px`)
    measure()
    observer = new ResizeObserver(measure)
    observer.observe(target)
  })
  onUnmounted(() => { observer?.disconnect(); shell?.style.removeProperty(property) })
}
