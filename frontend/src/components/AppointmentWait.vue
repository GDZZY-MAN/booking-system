<script setup lang="ts">
import {onUnmounted,ref,watch} from 'vue'
import {api,dayOf,timeOf} from '../api'
const props=defineProps<{slug:string;employeeId:number;startsAt:string}>()
const value=ref<{aheadCount:number;inServiceCount:number;estimatedStartAt:string|null;minutesUntilStart:number;unknown:boolean}>(),failed=ref(false)
let sequence=0
async function load(){const request=++sequence;try{const q=new URLSearchParams({employeeId:String(props.employeeId),startsAt:props.startsAt});const result=await api<typeof value.value>('/public/'+encodeURIComponent(props.slug)+'/appointment-progress?'+q);if(request===sequence){value.value=result;failed.value=false}}catch{if(request===sequence)failed.value=true}}
watch(()=>[props.employeeId,props.startsAt],()=>{value.value=undefined;void load()},{immediate:true})
function refresh(){if(!document.hidden)void load()}
const timer=setInterval(refresh,15000);document.addEventListener('visibilitychange',refresh);onUnmounted(()=>{++sequence;clearInterval(timer);document.removeEventListener('visibilitychange',refresh)})
</script>
<template><aside v-if="value||failed" class="notice booking-second-step"><template v-if="value"><p>当日该员工前面还有 {{ value.aheadCount }} 笔待接待预约 · {{ value.inServiceCount }} 人服务中</p><p>距所选预约开始约 {{ value.minutesUntilStart>=60?Math.floor(value.minutesUntilStart/60)+'小时'+value.minutesUntilStart%60+'分钟':value.minutesUntilStart+'分钟' }}</p><p v-if="value.unknown">前序服务超时，预计服务时间待商家更新。</p><p v-else-if="value.estimatedStartAt&&Date.parse(value.estimatedStartAt)>Date.parse(startsAt)+60000">当前预计 {{ dayOf(value.estimatedStartAt) }} {{ timeOf(value.estimatedStartAt) }} 才能服务，请刷新时段。</p><small>这是时段预约信息，不是取号排队位置，实际进度可能变化。</small></template><p v-if="failed">进度暂未更新，可稍后刷新查看。</p></aside></template>
