<script setup lang="ts">
import { nextTick, ref, watch } from 'vue'
import { useMobile } from '../mobile'
const props = defineProps<{ step: number; labels: [string, string]; ready: boolean }>()
defineEmits<{ change: [step: number] }>()
const mobile = useMobile()
const heading = ref<HTMLElement>()
watch(() => props.step, async () => {
  if (!mobile.value) return
  await nextTick()
  heading.value?.focus({ preventScroll: true })
  window.scrollTo({ top: 0, behavior: 'instant' })
})
</script>
<template>
  <div class="mobile-only booking-steps">
    <div role="group" aria-label="预约步骤">
      <button v-for="(label, index) in labels" :key="label" type="button" :aria-current="step === index + 1 ? 'step' : undefined"
        :disabled="index === 1 && !ready" @click="$emit('change', index + 1)"><span>{{ index + 1 }}</span>{{ label }}</button>
    </div>
    <h2 ref="heading" class="mobile-step-title sr-only" tabindex="-1">{{ labels[step - 1] }}</h2>
  </div>
</template>
