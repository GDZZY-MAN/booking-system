<script setup lang="ts">
import {computed,ref} from 'vue'
import WeeklyTimeline from './WeeklyTimeline.vue'
import {weekdays,minuteText,parseMinute,type Busy} from '../study'
const props=defineProps<{rows:Busy[]}>()
const emit=defineEmits<{'update:rows':[rows:Busy[]];modified:[]}>()
const selected=ref<number|null>(null), draft=ref<Busy>(), error=ref('')
const timelineItems=computed(()=>props.rows.map((row,id)=>({...row,id,badge:row.kind==='COURSE'?'课程':'私人安排',personal:row.kind==='PERSONAL'})))
function edit(index:number){selected.value=index;draft.value={...props.rows[index]!};error.value=''}
function add(kind:'COURSE'|'PERSONAL'){selected.value=-1;draft.value={weekday:1,startMinute:480,endMinute:570,label:'',kind};error.value=''}
function save(){if(!draft.value)return;if(!draft.value.label.trim()||!Number.isFinite(draft.value.startMinute)||!Number.isFinite(draft.value.endMinute)||draft.value.startMinute>=draft.value.endMinute){error.value='请填写名称和有效的起止时间。';return}const result=[...props.rows];if(selected.value===-1)result.push({...draft.value});else result[selected.value!]={...draft.value};emit('update:rows',result);emit('modified');draft.value=undefined}
function remove(){emit('update:rows',props.rows.filter((_,i)=>i!==selected.value));emit('modified');draft.value=undefined}
</script>
<template>
  <div class="week-scroll" aria-label="所选周课程预览"><WeeklyTimeline :items="timelineItems" :selected="draft?selected:null" @select="edit" /></div>
  <div class="actions"><button type="button" class="button button-outline" @click="add('COURSE')">添加课程</button><button type="button" class="button button-outline" @click="add('PERSONAL')">添加私人安排</button></div>
  <form v-if="draft" class="course-editor" @submit.prevent="save"><div class="panel-heading"><h3>{{selected===-1?'添加安排':'编辑这项安排'}}</h3><button type="button" class="text-button" @click="draft=undefined">收起</button></div><div class="editor-fields"><label>名称<input v-model.trim="draft.label" required maxlength="80" /></label><label>星期<select v-model.number="draft.weekday"><option v-for="(name,i) in weekdays" :key="name" :value="i+1">{{name}}</option></select></label><label>类型<select v-model="draft.kind"><option value="COURSE">课程</option><option value="PERSONAL">私人安排</option></select></label><label>开始时间<input type="time" required :value="minuteText(draft.startMinute)" @input="draft.startMinute=parseMinute(($event.target as HTMLInputElement).value)" /></label><label>结束时间<input type="time" required :value="minuteText(draft.endMinute)" @input="draft.endMinute=parseMinute(($event.target as HTMLInputElement).value)" /></label></div><p v-if="error" role="alert">{{error}}</p><div class="actions"><button class="button button-dark">保存这项安排</button><button v-if="selected!==-1" type="button" class="text-button" @click="remove">删除这项安排</button></div></form>
</template>
<style scoped>
.week-scroll{min-width:0;max-width:100%}.course-editor{display:grid;gap:20px;margin-top:8px;padding:24px;border:1px solid var(--line);border-radius:16px;background:var(--field)}.editor-fields{display:grid;grid-template-columns:2fr repeat(4,minmax(100px,1fr));gap:16px}.editor-fields label{display:grid;gap:8px;min-width:0}.editor-fields input,.editor-fields select{min-width:0;width:100%}@media(max-width:760px){.editor-fields{grid-template-columns:1fr 1fr}.editor-fields label:first-child{grid-column:1/-1}.course-editor{padding:16px}}
</style>
