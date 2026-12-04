<script setup lang="ts">
import { useRoute, useRouter } from 'vue-router'
const route = useRoute()
const router = useRouter()
const props = defineProps<{ beforeBack?: () => boolean; label?: string; iconOnly?: boolean }>()
function goBack() {
  if (props.beforeBack?.()) return
  const previous = router.options.history.state.back
  if (typeof previous === 'string' && previous.startsWith('/') && !previous.startsWith('//')) {
    router.back()
  } else {
    void router.replace('/')
  }
}
</script>
<template>
  <button v-if="route.path !== '/'" type="button" class="button button-small back-button"
    :aria-label="iconOnly ? label || '返回上一页' : undefined" @click="goBack">
    <span aria-hidden="true">‹</span><template v-if="!iconOnly">{{ label || '返回上一页' }}</template>
  </button>
</template>
