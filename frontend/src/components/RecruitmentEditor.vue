<script setup lang="ts">
import { computed, ref, watch, onUnmounted } from 'vue'
import { api, message, newRequestKey, dayOf, timeOf } from '../api'
import { currentWeek, type StudyGroup } from '../study'
const props=defineProps<{ group?: StudyGroup }>()
const emit=defineEmits<{ saved: [group: StudyGroup]; cancel: [] }>()
const initial=props.group
const title=ref(initial?.title ?? ''), goal=ref(initial?.activity.goal ?? ''), description=ref(initial?.recruitment?.description ?? '')
const local=(iso?:string)=>iso?dayOf(iso)+'T'+timeOf(iso):''
const startsAt=ref(local(initial?.recruitment?.startsAt)),endsAt=ref(local(initial?.recruitment?.endsAt)),capacity=ref(initial?.recruitment?.capacity ?? 4)
const busy=ref(false),error=ref(''),warnings=ref<string[]>([]),timeConflict=ref(false)
let checkTimer:ReturnType<typeof setTimeout>|undefined,checkVersion=0
watch([startsAt,endsAt],()=>{clearTimeout(checkTimer);const token=++checkVersion;warnings.value=[];timeConflict.value=false;if(!startsAt.value || !endsAt.value)return;checkTimer=setTimeout(async()=>{try{const r=await api<{available:boolean;scheduleWarnings:string[]}>('/reader/study/recruitments/check','POST',{groupId:initial?.id ?? null,startsAt:startsAt.value+':00+08:00',endsAt:endsAt.value+':00+08:00'});if(token===checkVersion){warnings.value=r.scheduleWarnings;timeConflict.value=!r.available}}catch{/* Submission supplies validation errors for incomplete or invalid dates. */}},250)},{immediate:true})
onUnmounted(()=>{clearTimeout(checkTimer);checkVersion++})
let last: {input:string;key:string}|undefined
const dirty=computed(()=>title.value!==(initial?.title ?? '')||goal.value!==(initial?.activity.goal ?? '')||description.value!==(initial?.recruitment?.description ?? '')||startsAt.value!==local(initial?.recruitment?.startsAt)||endsAt.value!==local(initial?.recruitment?.endsAt)||capacity.value!==(initial?.recruitment?.capacity ?? 4))
defineExpose({dirty})
async function save(){if(busy.value)return;busy.value=true;error.value='';try{
 const data={title:title.value,goal:goal.value,description:description.value,startsAt:startsAt.value+':00+08:00',endsAt:endsAt.value+':00+08:00',capacity:capacity.value,version:initial?.recruitment?.version ?? 0}
 const signature=JSON.stringify(data);if(last?.input!==signature)last={input:signature,key:newRequestKey()}
 const g=await api<StudyGroup>('/reader/study/recruitments'+(initial?'/'+initial.id:''),initial?'PUT':'POST',{...data,requestKey:last.key});emit('saved',g)
}catch(e){error.value=message(e)}finally{busy.value=false}}
</script>
<template>
 <form class="panel form-stack" @submit.prevent="save">
  <h2>{{ initial?'调整学习小组招募':'发布学习小组' }}</h2>
  <p class="muted">先确定活动时间，再招募能参加的同学。所有时间为北京时间，仅支持本周和下周；人数包含发起人。</p>
  <p v-if="error" class="notice error" role="alert">{{ error }}</p>
  <label>小组名称<input v-model.trim="title" maxlength="80" required /></label>
  <label>学习目标<input v-model.trim="goal" maxlength="100" placeholder="例如：六级复习、编程练习" required /></label>
  <label>招募介绍<textarea v-model.trim="description" maxlength="500" rows="3" placeholder="说明学习内容和参加要求，请勿填写联系方式等个人信息。" required /></label>
  <div class="recruit-fields"><label>活动开始时间<input v-model="startsAt" type="datetime-local" :min="currentWeek()+'T00:00'" required /></label><label>活动结束时间<input v-model="endsAt" type="datetime-local" :min="startsAt" required /></label><label>人数上限<input v-model.number="capacity" type="number" min="2" max="6" required /></label></div>
  <p v-if="initial" class="notice">修改活动起止时间后，全员需重新确认，待审核申请需按新时间重新申请，未完成的座位方案会清除。仅修改介绍、目标或人数上限会保留时间确认。</p>
  <p v-for="warning in warnings" :key="warning" class="notice" role="status">{{ warning }}</p><p v-if="timeConflict" class="notice error" role="status">活动时间与私人安排、已有预约或已确认活动冲突，或不在可发布的未来时间内，请调整。</p><p class="muted">课表核对为可选操作。课程冲突仅作提醒，可按实际情况发布；私人安排、已有预约和已确认活动的冲突仍需处理。</p>
  <div class="actions"><button class="button button-dark" :disabled="busy">{{ busy?'正在保存…':initial?'保存并通知成员':'发布招募' }}</button><button class="button button-ghost" type="button" :disabled="busy" @click="emit('cancel')">取消</button></div>
 </form>
</template>
<style scoped>
label{display:grid;gap:6px;min-width:0}.recruit-fields{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:12px}input,textarea{min-width:0;max-width:100%}@media(max-width:760px){.recruit-fields{grid-template-columns:1fr}}
</style>
