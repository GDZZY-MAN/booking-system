<script setup lang="ts">
import {serviceStates,type ServiceProgress} from '../merchant'
import {timeOf} from '../api'
defineProps<{progress:ServiceProgress;busy:boolean}>()
const emit=defineEmits<{action:[id:string,action:string]}>()
</script>
<template><div class="form-stack"><span class="status">{{ serviceStates[progress.serviceState] || progress.serviceState }}</span><p v-if="progress.unknown" class="notice error">服务已超时，请结束服务或更新预计时间；这位员工不能开始下一笔服务。</p><small v-else-if="progress.estimatedStartAt && progress.estimatedEndAt">预计 {{ timeOf(progress.estimatedStartAt) }}–{{ timeOf(progress.estimatedEndAt) }}{{ progress.delayed?' · 已有延误':'' }}</small><div class="actions"><template v-if="['WAITING','LEGACY','CALLED'].includes(progress.serviceState)"><button class="button button-small" :disabled="busy" @click="emit('action',progress.bookingId,'start')">开始服务</button><button class="button button-ghost" :disabled="busy" @click="emit('action',progress.bookingId,'no-show')">标记过号</button></template><template v-if="progress.serviceState==='IN_SERVICE'"><button class="button button-dark" :disabled="busy" @click="emit('action',progress.bookingId,'finish')">结束服务</button><button class="button button-outline" :disabled="busy" @click="emit('action',progress.bookingId,'extend')">延长服务</button></template></div></div></template>
