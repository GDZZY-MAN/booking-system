<script setup lang="ts">
import {ref,computed} from 'vue'
import WeeklyTimeline from './WeeklyTimeline.vue'
import {api,message} from '../api'
import { MAX_IMAGE_BYTES, readDataUrl } from '../image'
import {weekdays,minuteText,parseMinute,type Busy} from '../study'
import {parseTimetable,type OcrResult,type CourseDraft} from '../timetableParser'
const emit=defineEmits<{imported:[rows:Busy[]]}>()
const source=ref(''),result=ref<OcrResult>(),courses=ref<CourseDraft[]>([]),loading=ref(false),error=ref(''),warnings=ref<string[]>([]),timeText=ref('')
const selected=ref<number|null>(null),draft=ref<CourseDraft>(),editStart=ref(''),editEnd=ref('')
const details=ref<HTMLDetailsElement>()
function open(){if(details.value){details.value.open=true;details.value.scrollIntoView({behavior:matchMedia('(prefers-reduced-motion: reduce)').matches?'auto':'smooth',block:'start'})}}
defineExpose({dirty:computed(()=>!!source.value),open})
const timelineItems=computed(()=>courses.value.map((course,id)=>({...course,id,badge:course.warnings.length?'待核对':'已识别',uncertain:!!course.warnings.length})))
const included=computed(()=>courses.value.filter(c=>!c.excluded))
const unresolved=computed(()=>included.value.filter(c=>c.warnings.length||c.startMinute===null||c.endMinute===null))
const highlight=computed(()=>{const box=draft.value?.box;if(!box||!result.value)return {};return {left:box[0]!/result.value.width*100+'%',top:box[1]!/result.value.height*100+'%',width:(box[2]!-box[0]!)/result.value.width*100+'%',height:(box[3]!-box[1]!)/result.value.height*100+'%'}})
function apply(manual=false){if(!result.value)return;let times: {startMinute:number;endMinute:number}[]|undefined
 if(manual){times=timeText.value.split('\n').filter(s=>s.trim()).map(s=>{const m=s.trim().match(/^(\d{1,2}:\d{2})\s*[-–—]\s*(\d{1,2}:\d{2})$/);return {startMinute:m?parseMinute(m[1]!):NaN,endMinute:m?parseMinute(m[2]!):NaN}});if(!times.length||times.some(t=>!Number.isFinite(t.startMinute)||!Number.isFinite(t.endMinute)||t.startMinute>=t.endMinute||t.endMinute>1440)){error.value='请填写有效的每节课起止时间。';return}}
 const parsed=parseTimetable(result.value,times);courses.value=parsed.courses;warnings.value=parsed.warnings;selected.value=null;draft.value=undefined
 if(!manual)timeText.value=parsed.times.map(t=>minuteText(t.startMinute)+'-'+minuteText(t.endMinute)).join('\n')
}
async function upload(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (!file || loading.value) return
  if (!['image/png', 'image/jpeg'].includes(file.type) || file.size > MAX_IMAGE_BYTES) {
    error.value = '请选择5MB以内的PNG或JPG课表截图。'
    return
  }
  loading.value = true
  error.value = ''
  try {
    source.value = await readDataUrl(file)
  } catch (issue) {
    error.value = message(issue)
    return
  } finally {
    loading.value = false
  }
  await recognize()
}
async function recognize(){if(!source.value||loading.value)return;loading.value=true;error.value='';courses.value=[];result.value=undefined
 try{result.value=await api<OcrResult>('/reader/study/recognize','POST',{image:source.value},60000);apply();if(!courses.value.length)error.value='未能定位课程块，请换一张完整清晰的周课表，或直接在下方手动添加课程。'}
 catch(e){error.value=message(e)}finally{loading.value=false}}
function edit(index:number){selected.value=index;draft.value={...courses.value[index]!,warnings:[...courses.value[index]!.warnings]};editStart.value=draft.value.startMinute===null?'':minuteText(draft.value.startMinute);editEnd.value=draft.value.endMinute===null?'':minuteText(draft.value.endMinute);error.value=''}
function saveCourse(){if(!draft.value||selected.value===null)return;const start=parseMinute(editStart.value),end=parseMinute(editEnd.value)
 if(!draft.value.excluded&&(!draft.value.label.trim()||!Number.isFinite(start)||!Number.isFinite(end)||start>=end)){error.value='请填写课程名称和有效的开始、结束时间。';return}
 courses.value[selected.value]={...draft.value,startMinute:Number.isFinite(start)?start:null,endMinute:Number.isFinite(end)?end:null,warnings:[]};draft.value=undefined;selected.value=null;error.value=''}
function useCourses(){if(unresolved.value.length||!included.value.length)return;emit('imported',included.value.map(c=>({weekday:c.weekday,label:c.label,startMinute:c.startMinute!,endMinute:c.endMinute!,kind:'COURSE'})));source.value='';result.value=undefined;courses.value=[]}
</script>
<template>
  <details ref="details" class="import-panel">
    <summary>从课表截图识别课程</summary>
    <p class="muted">上传课表截图，自动识别，保存前记得核对；有疑点的课程会单独标出。</p>
    <label class="upload-label">上传所选周截图，JPG / PNG，5 MB 以内。<input type="file" aria-label="上传所选周截图" accept="image/png,image/jpeg" :disabled="loading" @change="upload" /></label>
    <p v-if="loading" role="status">正在识别课程和时间，请稍候…</p>
    <p v-if="error" role="alert" class="notice error">{{error}}</p>
    <div v-if="source" class="import-review">
      <section class="original"><h3>原始课表</h3><p class="muted">点击右侧课程，对照高亮位置核对。</p><div class="image-stage"><img :src="source" alt="所选周课表原图" /><div v-if="draft" class="source-highlight" :style="highlight"></div></div><button type="button" class="text-button" :disabled="loading" @click="recognize">重新识别</button></section>
      <section v-if="result" class="preview">
        <h3>整理后的课程</h3><p class="muted">识别到 {{included.length}} 门所选周课程 · {{courses.filter(c=>c.excluded).length}} 门未纳入所选周</p>
        <p v-for="warning in warnings" :key="warning" class="notice">{{warning}}</p>
        <p v-if="unresolved.length" class="notice">有 {{unresolved.length}} 门课程待核对。点击黄色卡片修改，确认后才能应用。</p>
        <WeeklyTimeline :items="timelineItems" :selected="selected" card-class="draft-card" @select="edit" />
        <form v-if="draft" class="draft-editor" @submit.prevent="saveCourse"><div class="panel-heading"><h4>核对这门课程</h4><button type="button" class="text-button" @click="draft=undefined;selected=null">收起</button></div><p v-for="warning in draft.warnings" :key="warning" class="notice">{{warning}}</p><div class="edit-fields"><label>课程名称<input v-model.trim="draft.label" maxlength="80" /></label><label>星期<select v-model.number="draft.weekday"><option v-for="(name,i) in weekdays" :key="name" :value="i+1">{{name}}</option></select></label><label>开始时间<input v-model="editStart" type="time" :required="!draft.excluded" /></label><label>结束时间<input v-model="editEnd" type="time" :required="!draft.excluded" /></label></div><label class="check"><input v-model="draft.excluded" type="checkbox" /> 不纳入所选周课程</label><button class="button button-dark">确认这门课程</button></form>
        <details class="advanced"><summary>高级校正：每节课时间</summary><p class="muted">仅在时间轴没有读清时补充。不会套用其他学校的默认时间。</p><label>逐节上课时间（每行一节）<textarea v-model="timeText" rows="6" placeholder="08:10-08:55&#10;09:00-09:45"></textarea></label><button class="button button-small" type="button" @click="apply(true)">按补充时间重新整理</button></details>
        <button type="button" class="button button-dark apply-button" :disabled="!included.length||!!unresolved.length" @click="useCourses">应用 {{included.length}} 门课程到所选周课表</button>
      </section>
    </div>
  </details>
</template>
<style scoped>
.import-panel{border:1px solid var(--line);border-radius:16px;padding:18px;background:var(--night-panel-33, #ffffff55)}.import-panel>summary{font-weight:700;cursor:pointer}.import-panel[open]>*:not(summary){margin-top:18px}.import-review{display:grid;grid-template-columns:minmax(220px,.7fr) minmax(0,1.3fr);gap:24px}.original,.preview{min-width:0}.image-stage{position:relative}.image-stage img{display:block;width:100%;border-radius:10px}.source-highlight{position:absolute;pointer-events:none;border:3px solid var(--night-warning, #c58124);background:var(--night-warning-surface-16, #f6b74228)}.draft-editor{display:grid;gap:16px;padding:18px;margin:8px 0 20px;background:var(--field);border:1px solid var(--line);border-radius:14px}.edit-fields{display:grid;grid-template-columns:1fr 1fr;gap:16px}.edit-fields label:first-child{grid-column:1/-1}label:not(.check){display:grid;gap:8px}input,select,textarea{min-width:0;max-width:100%;width:100%}.check input{width:auto}.advanced{margin:20px 0}.advanced>*:not(summary){margin-top:12px}.empty{font-size:12px;color:var(--muted);text-align:center}.apply-button{width:100%}@media(max-width:900px){.import-review{grid-template-columns:1fr}.image-stage{max-width:450px;margin:auto}}
</style>
