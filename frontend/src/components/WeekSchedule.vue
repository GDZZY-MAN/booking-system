<script setup lang="ts">
import { computed, nextTick, ref } from 'vue'
import NotebookWeek from './NotebookWeek.vue'
import { weekdays, minuteText, parseMinute, type Busy } from '../study'
import { courseTone, weekDates } from '../schedule'
import { useMobile } from '../mobile'
const props=defineProps<{rows:Busy[];week:string;disabled?:boolean}>()
const emit=defineEmits<{'update:rows':[rows:Busy[]];modified:[]}>()
const mobile=useMobile(),weekView=ref(false)
const today=new Intl.DateTimeFormat('en-CA',{timeZone:'Asia/Shanghai'}).format(new Date())
const days=computed(()=>weekDates(props.week))
const selectedDay=ref(Math.max(0,days.value.indexOf(today))+1)
const entries=computed(()=>props.rows.map((row,index)=>({row,index})).filter(e=>e.row.weekday===selectedDay.value).sort((a,b)=>a.row.startMinute-b.row.startMinute))
const dialog=ref<HTMLDialogElement>(),selected=ref<number|null>(null),draft=ref<Busy>(),error=ref(''),baseline=ref('')
const dirty=computed(()=>!!draft.value && JSON.stringify(draft.value)!==baseline.value)
function close(){if(dirty.value && !window.confirm('这项安排还有未应用的修改，确认放弃？'))return;discard()}
function discard(){dialog.value?.close();draft.value=undefined;selected.value=null;error.value=''}
async function open(row:Busy,index:number){if(props.disabled)return;selected.value=index;draft.value={...row};baseline.value=JSON.stringify(row);error.value='';await nextTick();dialog.value?.showModal()}
function edit(index:number){const row=props.rows[index];if(row)void open(row,index)}
function add(kind:'COURSE'|'PERSONAL'){void open({weekday:selectedDay.value,startMinute:480,endMinute:570,label:'',kind},-1)}
function save(){
 if(!draft.value || props.disabled)return
 const row=draft.value
 if(!row.label.trim() || !Number.isFinite(row.startMinute) || !Number.isFinite(row.endMinute) || row.startMinute<0 || row.endMinute>1440 || row.startMinute>=row.endMinute){error.value='请填写名称和有效的起止时间。';return}
 const result=[...props.rows],value={...row,label:row.label.trim()}
 if(selected.value===-1)result.push(value);else result[selected.value!]=value
 emit('update:rows',result);emit('modified');discard()
}
function remove(){if(props.disabled || !window.confirm('确认删除这项安排？保存课表后会同步到我的安排。'))return;emit('update:rows',props.rows.filter((_,i)=>i!==selected.value));emit('modified');discard()}
defineExpose({dirty,edit,discard})
</script>
<template>
  <div class="notebook-tools"><p v-if="!mobile">按真实时间记录，给每一天留点空白。</p><div class="actions"><button type="button" class="button button-small button-dark" :disabled="disabled" @click="add('COURSE')">＋ 添加课程</button><button type="button" class="button button-small" :disabled="disabled" @click="add('PERSONAL')">添加私人安排</button><button v-if="mobile" type="button" class="text-button" :aria-pressed="weekView" @click="weekView=!weekView">{{ weekView?'按天查看':'查看整周' }}</button></div></div>
  <template v-if="mobile && !weekView">
    <div class="notebook-date-strip" role="group" aria-label="选择课表日期"><button v-for="(day,i) in days" :key="day" type="button" :aria-pressed="selectedDay===i+1" :class="{'is-today':day===today}" @click="selectedDay=i+1"><small>{{ weekdays[i]?.slice(1) }}</small><b>{{ Number(day.slice(-2)) }}</b><i v-if="rows.some(r=>r.weekday===i+1)" aria-label="有安排"></i></button></div>
    <div class="notebook-day-list"><h3>{{ weekdays[selectedDay-1] }} <span>{{ days[selectedDay-1] }}</span></h3><p v-if="!entries.length" class="notebook-blank">这一天还没有安排。<br /><small>可添加课程或私人安排。</small></p><button v-for="entry in entries" :key="entry.index" type="button" class="note-course note-day-card course-card" :class="{'is-personal':entry.row.kind==='PERSONAL'}" :data-tone="courseTone(entry.row.label)" @click="edit(entry.index)"><time>{{ minuteText(entry.row.startMinute) }}–{{ minuteText(entry.row.endMinute) }}</time><strong>{{ entry.row.label }}</strong><small>{{ entry.row.kind==='COURSE'?'课程':'私人安排' }} · 点击编辑<span v-if="entries.some(e=>e.index!==entry.index && e.row.startMinute<entry.row.endMinute && e.row.endMinute>entry.row.startMinute)"> · 时间重叠</span></small></button></div>
  </template>
  <NotebookWeek v-else :rows="rows" :week="week" @select="edit" />
  <dialog ref="dialog" class="notebook-editor" aria-labelledby="course-editor-title" @cancel.prevent="close" @click="e=>{if(e.target===dialog)close()}">
    <form v-if="draft" class="course-editor" @submit.prevent="save"><div class="panel-heading"><div><p class="notebook-kicker">记下一段时间</p><h2 id="course-editor-title">{{ selected===-1?'添加安排':'编辑这项安排' }}</h2></div><button type="button" class="text-button" @click="close">关闭</button></div><label>名称<input v-model.trim="draft.label" autofocus required maxlength="80" placeholder="例如：高等数学" /></label><div class="editor-fields"><label>星期<select aria-label="星期" v-model.number="draft.weekday"><option v-for="(name,i) in weekdays" :key="name" :value="i+1">{{ name }}</option></select></label><label>类型<select aria-label="类型" v-model="draft.kind"><option value="COURSE">课程</option><option value="PERSONAL">私人安排</option></select></label><label>开始时间<input type="time" required :value="minuteText(draft.startMinute)" @input="draft.startMinute=parseMinute(($event.target as HTMLInputElement).value)" /></label><label>结束时间（00:00 表示次日零点）<input type="time" required :value="draft.endMinute===1440?'00:00':minuteText(draft.endMinute)" @input="draft.endMinute=($event.target as HTMLInputElement).value==='00:00'?1440:parseMinute(($event.target as HTMLInputElement).value)" /></label></div><p class="muted">应用到课表后，核对并保存整周才会同步到“我的安排”。</p><p v-if="error" role="alert" class="notice error">{{ error }}</p><div class="actions"><button class="button button-dark" :disabled="disabled">保存这项安排</button><button v-if="selected!==-1" type="button" class="text-button" :disabled="disabled" @click="remove">删除这项安排</button></div></form>
  </dialog>
</template>
