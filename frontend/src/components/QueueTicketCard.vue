<script setup lang="ts">
import {queueStates,type QueueTicket} from '../merchant'
import {dayOf,timeOf} from '../api'
defineProps<{ticket:QueueTicket;canCancel?:boolean;busy?:boolean}>()
const emit=defineEmits<{cancel:[id:string]}>()
</script>
<template><article class="panel form-stack queue-ticket"><div class="panel-heading"><h3>{{ ticket.shopName }} · {{ ticket.number }}号</h3><span class="status">{{ queueStates[ticket.state] }}</span></div><p>{{ ticket.serviceName }} · {{ ticket.employeeName }} · {{ ticket.durationMinutes }}分钟</p><template v-if="['WAITING','CALLED'].includes(ticket.state)"><strong>前面还有 {{ ticket.aheadCount }} 人等待 · {{ ticket.inServiceCount }} 人服务中</strong><p v-if="ticket.unknown" class="notice">预计时间待商家更新，请稍后刷新。</p><p v-else-if="ticket.estimatedStartAt">预计 {{ dayOf(ticket.estimatedStartAt) }} {{ timeOf(ticket.estimatedStartAt) }} 开始 · 约等 {{ ticket.waitMinutes }} 分钟</p><p v-if="ticket.state==='CALLED' && ticket.calledUntil" class="notice success">请前往接待，商家叫号保留至 {{ timeOf(ticket.calledUntil) }}。</p><small class="muted">等待时间为估算，预约优先，不同服务可能先后接待。</small></template><p v-if="ticket.state==='IN_SERVICE'" class="notice success">正在为你服务，实际进度由商家更新。</p><button v-if="canCancel&&['WAITING','CALLED'].includes(ticket.state)" class="button button-outline" :disabled="busy" @click="emit('cancel',ticket.id)">取消排队</button></article></template>
<style scoped>.queue-ticket h3{margin:0}.queue-ticket .panel-heading{flex-wrap:wrap}.queue-ticket p{margin:0;overflow-wrap:anywhere}</style>
