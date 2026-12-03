<script setup lang="ts">
import { ref } from 'vue'
import { useMobileBarHeight } from '../mobile'
const bar = ref<HTMLElement>()
useMobileBarHeight(bar, '--mobile-booking-height')

defineProps<{ title: string; detail?: string; label: string; disabled?: boolean; form?: string; busy?: boolean; error?: string }>()
defineEmits<{ action: [] }>()
</script>
<template>
  <div ref="bar" class="mobile-only mobile-booking-bar">
    <p v-if="error" class="notice error" role="alert">{{ error }}</p>
    <div class="mobile-booking-content">
      <div class="mobile-booking-summary" aria-live="polite"><strong>{{ title }}</strong><small v-if="detail">{{ detail }}</small></div>
      <button class="button button-dark" :type="form ? 'submit' : 'button'" :form="form" :disabled="disabled || busy"
        @click="!form && $emit('action')">{{ busy ? '正在确认…' : label }}</button>
    </div>
  </div>
</template>
