<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue'
import { onBeforeRouteLeave, onBeforeRouteUpdate, useRoute, useRouter } from 'vue-router'
import { api, ApiError, message } from '../api'
import { currentWeek, nextWeek, minuteText, parseMinute, type Busy, type StudyProfile } from '../study'
import type { Venue } from '../library'
import SiteHeader from '../components/SiteHeader.vue'
import WeekSchedule from '../components/WeekSchedule.vue'
import TimetableImport from '../components/TimetableImport.vue'
import { useMobile } from '../mobile'
const mobile = useMobile()
const route=useRoute(),router=useRouter()
const week=computed(()=>route.query.week===nextWeek()?nextWeek():currentWeek())
const returnTo=computed(()=>typeof route.query.returnTo==='string' && (route.query.returnTo==='/reader' || /^\/reader\/groups\/[a-f0-9-]{36}$/.test(route.query.returnTo))?route.query.returnTo:'/reader')
const profile=ref<StudyProfile>(),venues=ref<Venue[]>([]),goals=ref(''),checked=ref(false),saved=ref(''),loading=ref(true),busy=ref(false),error=ref(''),notice=ref('')
const schedule=ref<InstanceType<typeof WeekSchedule>>(),importer=ref<InstanceType<typeof TimetableImport>>()
const signature=()=>JSON.stringify({profile:profile.value,goals:goals.value})
const dirty=computed(()=>saved.value!=='' && signature()!==saved.value)
const unsaved=computed(()=>dirty.value || schedule.value?.dirty || importer.value?.dirty)
function canLeave(){return !busy.value && (!unsaved.value || window.confirm('课表还有尚未保存的修改，确认放弃并离开？'))}
onBeforeRouteLeave(canLeave)
onBeforeRouteUpdate(()=>{if(!canLeave())return false;schedule.value?.discard()})
function beforeUnload(e:BeforeUnloadEvent){if(unsaved.value || busy.value){e.preventDefault();e.returnValue=''}}
window.addEventListener('beforeunload',beforeUnload)
let generation=0
onBeforeUnmount(()=>{generation++;window.removeEventListener('beforeunload',beforeUnload)})
async function openEntry(){await nextTick();const index=Number(route.query.entry);if(typeof route.query.entry==='string' && Number.isInteger(index) && index>=0)schedule.value?.edit(index)}
async function load(){
 const token=++generation,selected=week.value;loading.value=true;error.value='';notice.value='';profile.value=undefined;saved.value=''
 try{
  const p=await api<StudyProfile>('/reader/study/profile?week='+selected)
  if(token!==generation)return
  profile.value=p;goals.value=p.goals.join('，');checked.value=p.weekStart===selected;saved.value=signature()
  void api<Venue[]>('/public/libraries').then(rows=>{if(token===generation)venues.value=rows}).catch(()=>{})
 }catch(e){if(token!==generation)return;if(e instanceof ApiError && e.status===401)await router.replace({path:'/reader/login',query:{next:route.fullPath}});else error.value=message(e)}
 finally{if(token===generation){loading.value=false;await openEntry()}}
}
watch(week,()=>void load(),{immediate:true})
watch(()=>route.query.entry,()=>{if(!loading.value)void openEntry()})
watch(()=>profile.value?.busy,()=>{checked.value=false},{deep:true,flush:'sync'})
async function changeWeek(event:Event){const control=event.target as HTMLSelectElement;await router.replace({path:'/reader/timetable',query:{week:control.value,returnTo:route.query.returnTo}});control.value=week.value}
function imported(rows:Busy[]){if(!profile.value)return;profile.value.busy=[...profile.value.busy.filter(r=>r.kind!=='COURSE'),...rows];checked.value=false;notice.value='课程已应用到草稿，核对并保存后会同步到我的安排。'}
async function save(){
 if(busy.value || !profile.value || !checked.value)return
 busy.value=true;error.value='';notice.value=''
 try{profile.value=await api<StudyProfile>('/reader/study/profile','PUT',{...profile.value,goals:goals.value.split(/[，,、\n]/).map(s=>s.trim()).filter(Boolean),weekStart:week.value});goals.value=profile.value.goals.join('，');checked.value=true;saved.value=signature();notice.value='课表与可用时间已保存，已同步到我的安排。未确定的活动时间需重新确认，已确定的约定保留。'}catch(e){error.value=message(e)}finally{busy.value=false}
}
</script>
<template>
  <SiteHeader />
  <main id="main" class="content-width page-space timetable-page notebook">
    <header v-if="mobile" class="schedule-mobile-heading"><h1>我的课表</h1><RouterLink :to="returnTo">{{ returnTo === '/reader' ? '我的安排' : '返回小组' }}</RouterLink></header>
    <header v-else class="notebook-page-heading"><div><p class="notebook-kicker">MY LITTLE WEEK · 一周手账</p><h1>我的课表<span class="notebook-title-dot" aria-hidden="true">✳</span></h1><p class="muted">把课程和生活，慢慢安排好。</p></div><RouterLink class="button button-small" :to="returnTo">{{ returnTo==='/reader'?'返回我的安排':'返回小组' }}</RouterLink></header>
    <p v-if="loading" role="status">正在展开这一周…</p><p v-if="error" class="notice error" role="alert">{{ error }} <button v-if="!profile" class="text-button" @click="load">重新加载</button></p><p v-if="notice" class="notice success" role="status">{{ notice }}</p>
    <template v-if="profile && !loading">
      <section :inert="busy" class="notebook-paper" aria-labelledby="notebook-week-title">
        <div class="notebook-week-toolbar"><div><span class="notebook-sticker">WEEKLY PLAN</span><h2 id="notebook-week-title">{{ mobile ? (week === currentWeek() ? '本周安排' : '下周安排') : (week === currentWeek() ? '这一周' : '下一周') + '的小日常' }}</h2><p>{{ week }} 起 · {{ profile.busy.filter(r=>r.kind==='COURSE').length }} 段课程 · {{ profile.busy.filter(r=>r.kind==='PERSONAL').length }} 项私人安排</p></div><div class="notebook-week-controls"><label>课表周次<select aria-label="课表周次" :value="week" :disabled="busy" @change="changeWeek"><option :value="currentWeek()">本周</option><option :value="nextWeek()">下周</option></select></label><span role="status" class="notebook-save-state">{{ dirty?'有未保存修改':profile.weekStart===week?'已保存':'尚未确认' }}</span><button class="button button-small" :disabled="busy" @click="importer?.open()">截图导入</button></div></div>
        <WeekSchedule :key="week" ref="schedule" v-model:rows="profile.busy" :week="week" :disabled="busy" @modified="checked=false" />
        <footer class="notebook-footnote"><span>○ 不同课程用颜色区分</span><span>◇ 私人安排仅自己可见</span><span>北京时间 · 空白不代表已确认有空</span></footer>
      </section>
      <section class="notebook-save-panel"><div><h2>核对好，就保存这一周</h2><p>本周与下周分别保存。截图导入和单项编辑不会自动提交。</p><label class="check"><input v-model="checked" type="checkbox" :disabled="busy" /> 我已逐日核对所选周课程与私人安排，确认剩余时间可以参加活动</label></div><button class="button button-dark" :disabled="busy || !checked" @click="save">{{ busy?'正在保存…':'保存课表与可用时间' }}</button></section>
      <TimetableImport :key="week" ref="importer" @imported="imported" />
      <details :inert="busy" class="notebook-settings"><summary>可用时间与学习匹配设置 <span>按需展开</span></summary><div class="notebook-settings-grid"><section><h2>每天的可用时间</h2><p class="muted">仅用于匹配空闲，不会把整段时间加入日程；课程前后各留出15分钟。</p><div class="editor-fields"><label>每天愿意参加活动的开始时间<input type="time" :value="minuteText(profile.dayStart)" @input="profile.dayStart=parseMinute(($event.target as HTMLInputElement).value);checked=false" /></label><label>结束时间<input type="time" :value="profile.dayEnd===1440?'00:00':minuteText(profile.dayEnd)" @input="profile.dayEnd=($event.target as HTMLInputElement).value==='00:00'?1440:parseMinute(($event.target as HTMLInputElement).value);checked=false" /></label></div></section><section><h2>我的学习资料</h2><label>公开昵称<input v-model.trim="profile.nickname" maxlength="30" /></label><label>学习目标，用逗号隔开，最多 10 个。<input v-model="goals" maxlength="310" placeholder="例如：六级，编程" /></label><fieldset><legend>偏好场馆（可选）</legend><div class="notebook-venues"><label v-for="v in venues" :key="v.slug" class="check"><input v-model="profile.venueSlugs" type="checkbox" :value="v.slug" />{{ v.name }}</label></div><p v-if="!venues.length" class="muted">暂无可选场馆，已保存的偏好会保留。</p></fieldset><label class="check"><input v-model="profile.discoverable" type="checkbox" /> 自愿参与全平台搭子匹配</label><p class="muted">不参与匹配，也能管理课表和安排；课程明细不会公开。</p></section></div></details>
    </template>
  </main>
</template>
