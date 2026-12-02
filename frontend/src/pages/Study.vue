<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { onBeforeRouteLeave, useRoute, useRouter } from 'vue-router'
import { api, ApiError, message, dayOf, timeRange, workspaceFor, newRequestKey, type Viewer } from '../api'
import { currentWeek, nextWeek, minuteText, parseMinute, type StudyProfile, type Candidate, type StudyGroup, groupStates, type Busy } from '../study'
import type { Venue } from '../library'
import SiteHeader from '../components/SiteHeader.vue'
import TimetableImport from '../components/TimetableImport.vue'
import WeekSchedule from '../components/WeekSchedule.vue'
import RecruitmentBoard from '../components/RecruitmentBoard.vue'
const router = useRouter(), route = useRoute()
type View = 'home' | 'match' | 'friends' | 'profile'
const view = computed<View>(() => ['match','friends','profile'].includes(String(route.query.view)) ? route.query.view as View : route.query.chat ? 'friends' : 'home')
const matchMode=computed(()=>route.query.mode==='people'?'people':'groups')
const groupFilter=ref('owned')
const chatCreating=computed(()=>typeof route.query.chat==='string')
const visibleGroups=computed(()=>groups.value.filter(g=>(view.value==='match'?g.kind==='PARTNER':g.kind==='FRIENDS') && (view.value!=='match' || (groupFilter.value==='owned'?g.owner:groupFilter.value==='joined'?!g.owner && g.members.some(m=>m.mine && m.state==='JOINED'):g.members.some(m=>m.mine && m.state==='PENDING')))))
async function setMatchMode(mode:string){
  if(busy.value)return
  if(mode==='people' && selectedWeek.value!==currentWeek()) {
    if(dirty.value && !window.confirm('找同学使用本周资料，切换会放弃尚未保存的修改，确认切换？'))return
    busy.value=true;const previous=selectedWeek.value;selectedWeek.value=currentWeek()
    try{await loadProfile()}catch(e){selectedWeek.value=previous;error.value=message(e);return}finally{busy.value=false}
  }
  await router.replace({query:{...route.query,view:'match',mode:mode==='groups'?undefined:mode}})
}
const selectedWeek = ref(route.query.week === nextWeek() ? nextWeek() : currentWeek())
const profile = ref<StudyProfile>({ publicId: null, nickname: '学习伙伴', goals: [], venueSlugs: [], discoverable: false, weekStart: null, dayStart: 480, dayEnd: 1320, busy: [] })
const goals = ref(''), checked = ref(false), candidates = ref<Candidate[]>([]), groups = ref<StudyGroup[]>([]), venues = ref<Venue[]>([])
const loading = ref(true), busy = ref(false), error = ref(''), notice = ref(''), searched = ref(false), title = ref('一起学习'), goal = ref('一起学习'), duration = ref(60), groupWeek = ref(currentWeek())
const saved = ref('')
const signature = () => JSON.stringify({ ...profile.value, goals: goals.value })
const dirty = computed(() => saved.value !== '' && saved.value !== signature())
const ready = computed(() => profile.value.weekStart === currentWeek() && checked.value && !dirty.value)
const joinToken = computed(() => typeof route.query.join === 'string' ? route.query.join : '')
const returnTo = computed(() => typeof route.query.returnTo === 'string' && /^\/reader\/groups\/[a-f0-9-]+$/.test(route.query.returnTo) ? route.query.returnTo : '')
let lastCreate: { input: string; key: string } | undefined
const shortcuts = ['考研', '考公', '六级', '四级', '编程', '专业课']
async function show(value: View) {
  if(busy.value)return
  error.value='';notice.value=''
  if(value==='match' && matchMode.value==='people' && selectedWeek.value!==currentWeek()) {
    if(dirty.value && !window.confirm('找新搭子使用本周资料，切换会放弃尚未保存的修改，确认切换？'))return
    busy.value=true;const previous=selectedWeek.value;selectedWeek.value=currentWeek()
    try {await loadProfile()}catch(e){selectedWeek.value=previous;error.value=message(e);return}finally{busy.value=false}
  }
  await router.replace({query:{...route.query,view:value==='home'?undefined:value,chat:value==='friends'?undefined:route.query.chat}})
}
function addGoal(value: string) { const items = goals.value.split(/[，,、\n]/).map(s => s.trim()).filter(Boolean); if (!items.includes(value)) items.push(value); goals.value = items.join('，') }
async function loadProfile() {
  const p = await api<StudyProfile>('/reader/study/profile?week=' + selectedWeek.value)
  profile.value = p; goals.value = p.goals.join('，'); checked.value = p.weekStart === selectedWeek.value; saved.value = signature()
}
async function load() {
  loading.value = true; error.value = ''
  try {
    const viewer = await api<Viewer>('/auth/me'); if (viewer.role !== 'READER') { await router.replace(workspaceFor(viewer.role)); return }
    const [, g, v] = await Promise.all([loadProfile(), api<StudyGroup[]>('/reader/groups'), api<Venue[]>('/public/libraries')])
    groups.value = g; venues.value = v
  } catch (e) { if (e instanceof ApiError && e.status === 401) await router.replace({ path: '/reader/login', query: { next: route.fullPath } }); else error.value = message(e) }
  finally { loading.value = false }
}
async function act(fn: () => Promise<void>) { if(busy.value) return; busy.value = true; error.value = ''; notice.value = ''; try { await fn() } catch (e) { error.value = message(e) } finally { busy.value = false } }
async function changeWeek(event: Event) {
  const week = (event.target as HTMLSelectElement).value
  if(dirty.value && !window.confirm('切换周次会放弃尚未保存的修改，确认切换？')) { (event.target as HTMLSelectElement).value=selectedWeek.value; return }
  await act(async () => { const previous=selectedWeek.value; selectedWeek.value=week; try { await loadProfile() } catch(e) { selectedWeek.value=previous; throw e } })
}
async function save() { await act(async () => {
  if (!checked.value) throw new Error('请先逐日核对所选周课表，并勾选确认。')
  profile.value = await api<StudyProfile>('/reader/study/profile', 'PUT', { ...profile.value, goals: goals.value.split(/[，,、\n]/).map(s=>s.trim()).filter(Boolean), weekStart: selectedWeek.value })
  goals.value=profile.value.goals.join('，'); checked.value=true; saved.value=signature()
  notice.value = '课表与可用时间已保存。未确定的活动时间需重新确认，已确定的约定会保留。'; searched.value = false; candidates.value = []
}) }
function imported(rows: Busy[]) { profile.value.busy = [...profile.value.busy.filter(r=>r.kind!=='COURSE'), ...rows]; checked.value = false; notice.value = '课程已整理到下方周课表，请核对所选周后保存；私人安排已保留。' }
async function find() { await act(async () => { candidates.value = await api<Candidate[]>('/reader/study/candidates'); searched.value = true }) }
async function invite(c: Candidate) { await act(async () => { const result = await api<{chatId: string}>('/reader/study/invitations', 'POST', {publicId:c.publicId}); await router.push('/reader/messages?chat='+result.chatId) }) }
async function create() { await act(async () => {
  const data={title:title.value,chatId:typeof route.query.chat === 'string'?route.query.chat:null,goal:goal.value,durationMinutes:duration.value,weekStart:groupWeek.value}
  const input=JSON.stringify(data);if(lastCreate?.input!==input)lastCreate={input,key:newRequestKey()}
  const group=await api<StudyGroup>('/reader/groups','POST',{...data,requestKey:lastCreate.key});await router.push('/reader/groups/'+group.id)
}) }
async function join() { await act(async () => { const g = await api<StudyGroup>('/reader/groups/join/'+encodeURIComponent(joinToken.value), 'POST'); await router.push('/reader/groups/'+g.id) }) }
watch(() => profile.value.busy, () => { if(!loading.value) checked.value=false }, {deep:true,flush:'sync'})
onBeforeRouteLeave(() => !dirty.value || window.confirm('课表还有尚未保存的修改，确认离开？'))
void load()
</script>
<template>
  <SiteHeader />
  <main id="main" class="content-width page-space study-page">
    <div class="panel-heading"><div><p class="campus-eyebrow">学习小组招募与朋友约时间</p><h1>学习搭子</h1></div><RouterLink class="button button-small" to="/reader">我的安排</RouterLink></div>
    <nav class="actions" aria-label="搭子功能"><button v-for="tab in [{id:'home',label:'搭子首页'},{id:'match',label:'找新搭子'},{id:'friends',label:'和朋友约时间'},{id:'profile',label:'我的课表与空闲'}]" :key="tab.id" class="button button-small" :aria-pressed="view===tab.id" @click="show(tab.id as View)">{{ tab.label }}</button></nav>
    <p v-if="loading" role="status">正在读取学习资料…</p><p v-if="error" class="notice error" role="alert">{{ error }}</p><p v-if="notice" class="notice success" role="status">{{ notice }}</p>
    <button v-if="error && !loading" class="text-button" @click="load">重新加载</button>
    <template v-if="!loading">
      <section v-if="joinToken" class="panel form-stack"><h2>你收到了一份组队邀请</h2><p>申请加入后，各自在自己的账号里确认课表；小组只看共同空档，不看个人课程。</p><button class="button button-dark" :disabled="busy" @click="join">申请加入小组</button></section>
      <template v-if="view==='home'">
        <p class="muted">找新朋友，或邀请熟悉的人。大家约好时间就能完成，需要学习场地时再预约座位。</p>
        <div class="study-columns study-entry-cards"><section class="panel form-stack"><p class="campus-eyebrow">还没有同行的人</p><h2>找新搭子</h2><p>发布学习小组招募同学，或按共同目标查找学习搭子。</p><button class="button button-soft" @click="show('match')">去找新搭子</button></section>
          <section class="panel form-stack"><p class="campus-eyebrow">已经有朋友人选</p><h2>和朋友约时间</h2><p>建组分享链接，各自确认课表，找出大家共同有空的时间。</p><button class="button button-soft" @click="show('friends')">邀请朋友约时间</button></section></div>
        <section class="panel panel-heading"><div><h2>我的课表与空闲</h2><p class="muted">供找搭子和小组排期共用，不会公开课程明细。{{ selectedWeek!==currentWeek()?'当前查看的是下周课表。':profile.weekStart===currentWeek()?'本周已确认。':'本周还未确认。' }}</p></div><button class="text-button" @click="show('profile')">管理我的时间</button></section>
      </template>
      <template v-if="view==='profile'">
        <p class="muted">每个人只导入自己的课表。也可以不上传截图，手动填写课程、私人安排和愿意参加活动的时间，再逐日确认。</p>
        <p v-if="dirty" class="notice">你有尚未保存的修改，请核对后保存。</p>
        <label>课表周次<select aria-label="课表周次" :value="selectedWeek" :disabled="busy" @change="changeWeek"><option :value="currentWeek()">本周 · {{ currentWeek() }}</option><option :value="nextWeek()">下周 · {{ nextWeek() }}</option></select></label>
        <div class="study-columns">
          <section class="panel form-stack study-profile"><h2>我的学习资料</h2>
            <label>公开昵称<input v-model.trim="profile.nickname" maxlength="30" /></label>
            <label>学习目标（逗号分隔，最多10个）<input v-model="goals" maxlength="310" placeholder="例如：六级，英语口语" /></label>
            <div class="goal-shortcuts" aria-label="常用学习目标"><button v-for="tag in shortcuts" :key="tag" type="button" class="goal-chip" @click="addGoal(tag)">{{ tag }}</button></div>
            <fieldset class="venue-picker"><legend>偏好场馆（可选）</legend><div class="venue-options"><label v-for="v in venues" :key="v.slug" class="venue-option"><input v-model="profile.venueSlugs" type="checkbox" :value="v.slug" /><span>{{ v.name }}</span></label></div></fieldset>
            <label class="check"><input v-model="profile.discoverable" type="checkbox" /> 自愿参与全平台搭子匹配</label><p class="muted">和已有朋友约时间无需开启匹配。公开推荐只展示昵称、共同目标和共同空档。</p>
          </section>
          <section class="panel form-stack"><h2>所选周可用时间</h2><p>从 {{ selectedWeek }}（周一）开始，所有时间按北京时间。</p><p v-if="!profile.weekStart" class="notice">这周尚未确认，不会被当作全天有空。</p>
            <div class="time-fields"><label>每天愿意参加活动的开始时间<input type="time" :value="minuteText(profile.dayStart)" @input="profile.dayStart=parseMinute(($event.target as HTMLInputElement).value);checked=false" /></label><label>结束时间<input type="time" :value="minuteText(profile.dayEnd)" @input="profile.dayEnd=parseMinute(($event.target as HTMLInputElement).value);checked=false" /></label></div>
            <p class="muted">从允许活动的时间中，扣除课程、课程前后各15分钟、私人安排、已有预约和已确定的搭子活动。</p>
          </section>
        </div>
        <TimetableImport :key="selectedWeek" @imported="imported" />
        <section class="panel form-stack"><h2>核对所选周课程与私人安排</h2><p class="muted">请确认截图属于所选周。没有课程也需明确确认；没课但有其他安排时，请补充私人安排。</p><WeekSchedule v-model:rows="profile.busy" @modified="checked=false" />
          <label class="check"><input v-model="checked" type="checkbox" /> 我已逐日核对所选周课程与私人安排，确认剩余时间可以参加活动</label><button class="button button-dark" :disabled="busy || !checked" @click="save">保存课表与可用时间</button>
          <RouterLink v-if="returnTo && !dirty && checked" class="button button-outline" :to="returnTo">返回小组，查看共同空闲</RouterLink>
        </section>
      </template>
      <section v-if="view==='match'" class="form-stack"><nav class="actions" aria-label="找搭子方式"><button class="button button-small" :aria-pressed="matchMode==='groups'" @click="setMatchMode('groups')">找学习小组</button><button class="button button-small" :aria-pressed="matchMode==='people'" @click="setMatchMode('people')">找同学</button></nav><RecruitmentBoard v-if="matchMode==='groups'" /><template v-else><h2>找目标相近的新搭子</h2><p class="muted">本周至少有一个共同目标、60分钟共同空档才会推荐。邀请由对方决定是否接受，接受后可以私聊和组队。</p>
        <div v-if="!ready || !profile.discoverable" class="panel form-stack"><p>先确认本周课表与可用时间，并自愿开启搭子匹配。</p><button class="button button-outline" @click="show('profile')">完善我的课表与匹配资料</button></div>
        <button class="button button-dark" :disabled="busy || !ready || !profile.discoverable" @click="find">查找学习搭子</button>
        <p v-if="searched && !candidates.length" class="panel">暂未找到目标相符且有共同空档的伙伴，可以查看学习小组招募。</p>
        <div class="study-columns"><article v-for="c in candidates" :key="c.publicId" class="panel form-stack"><h3>{{ c.nickname }}</h3><p v-for="reason in c.reasons" :key="reason">{{ reason }}</p><p v-if="c.common[0]" class="muted">最近共同空档：{{ dayOf(c.common[0].startsAt) }} {{ timeRange(c.common[0]) }}</p>
          <RouterLink v-if="c.chatId" class="button button-outline" :to="'/reader/messages?chat='+c.chatId">{{ c.chatStatus==='ACCEPTED'?'进入聊天':c.chatStatus==='PENDING'?'查看待处理邀请':'查看邀请记录' }}</RouterLink><button v-else class="button button-dark" :disabled="busy" @click="invite(c)">发送搭子邀请</button></article></div>
      </template></section>
      <section v-if="view==='friends'" class="panel form-stack"><h2>{{ chatCreating?'和聊天搭子创建小组':'和朋友约时间' }}</h2><p class="muted">创建2–6人的小组 → 分享邀请链接 → 各自确认课表 → 全员约定时间。座位预约是可选的后续步骤。</p>
        <form class="form-stack" @submit.prevent="create"><label>小组名称<input v-model.trim="title" maxlength="80" required /></label><label>活动目标<input v-model.trim="goal" maxlength="100" required placeholder="例如：六级复习、讨论小组作业" /></label>
          <div class="time-fields"><label>活动时长（分钟）<input v-model.number="duration" type="number" min="15" max="480" required /></label><label>约哪一周<select v-model="groupWeek"><option :value="currentWeek()">本周 · {{ currentWeek() }}</option><option :value="nextWeek()">下周 · {{ nextWeek() }}</option></select></label></div><button class="button button-dark" :disabled="busy">{{ route.query.chat ? '邀请聊天搭子组队' : '创建小组并邀请朋友' }}</button>
        </form>
      </section>
      <section v-if="view==='match' || (view==='friends' && !chatCreating)" class="panel form-stack"><h2>{{ view==='match'?'我的学习小组':'我的朋友小组' }}</h2><nav v-if="view==='match'" class="actions" aria-label="我的学习小组分类"><button v-for="t in [{id:'owned',label:'我发起的'},{id:'joined',label:'我加入的'},{id:'applied',label:'我申请的'}]" :key="t.id" class="button button-small" :aria-pressed="groupFilter===t.id" @click="groupFilter=t.id">{{ t.label }}</button></nav><RouterLink v-for="g in visibleGroups" :key="g.id" class="group-link" :to="'/reader/groups/'+g.id"><strong>{{ g.title }}</strong><span>{{ g.activity.state==='CONFIRMED'?'活动时间已确定':g.activity.state==='PROPOSED'?'等待确认活动时间':groupStates[g.state] }} · {{ g.members.filter(m=>m.state==='JOINED').length }}人</span></RouterLink><p v-if="!visibleGroups.length" class="muted">{{ view==='match'?'暂无此类学习小组，可以浏览招募或发布小组。':'暂无朋友小组，可以创建小组并分享邀请链接。' }}</p></section>
    </template>
  </main>
</template>
<style scoped>
.study-page{display:grid;gap:20px}.study-columns{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:16px}.time-fields{display:grid;grid-template-columns:1fr 1fr;gap:12px}.busy-row{display:grid;grid-template-columns:92px 112px minmax(180px,1fr) 104px 104px 64px;align-items:center;gap:8px}.busy-row label,.study-page label:not(.check){display:grid;gap:5px;min-width:0}.group-link{display:flex;justify-content:space-between;gap:16px;padding:14px 0;border-top:1px solid var(--line);color:inherit;text-decoration:none}.study-page input,.study-page select{max-width:100%;min-width:0}
.study-profile{gap:12px}.goal-shortcuts{display:flex;flex-wrap:wrap;gap:7px}.goal-chip{min-height:34px;padding:6px 12px;border:1px solid var(--line);border-radius:999px;background:var(--field);color:var(--accent);font:inherit;font-size:13px;font-weight:700;cursor:pointer;transition:background-color .18s,border-color .18s,color .18s}.goal-chip:hover{background:var(--soft);border-color:var(--accent)}.goal-chip:focus-visible,.busy-delete:focus-visible{outline:3px solid var(--focus);outline-offset:2px}
.venue-picker{display:grid;gap:8px}.venue-picker legend{margin-bottom:2px}.venue-options{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(100%,180px),1fr));gap:7px;max-height:150px;overflow:auto;padding:2px}.study-page .venue-options>.venue-option{display:flex;align-items:center;gap:8px;min-height:40px;padding:8px 10px;border:1px solid var(--line);border-radius:10px;background:var(--field);font-size:13px;font-weight:600;cursor:pointer}.venue-option input{flex:none;width:16px;height:16px;margin:0}.venue-option span{min-width:0;overflow-wrap:anywhere}.venue-option:has(input:checked){border-color:var(--accent);background:var(--soft);color:var(--accent)}.venue-empty{margin:0;font-size:13px}
.busy-schedule{display:grid;gap:0}.busy-column-heads{display:grid;grid-template-columns:92px 112px minmax(180px,1fr) 104px 104px 64px;align-items:end;gap:8px;padding:0 8px 6px;color:var(--muted);font-size:12px;font-weight:700}.busy-day{padding:9px 0;border-top:1px solid var(--line)}.busy-day-heading{display:flex;align-items:baseline;gap:10px;margin:0 0 7px;font-size:15px;letter-spacing:0}.busy-day-count{color:var(--muted);font-size:12px;font-weight:500;letter-spacing:0}.busy-empty{margin:0;padding:3px 8px;color:var(--muted);font-size:13px}.busy-row{padding:0 8px}.busy-row label{display:grid;gap:4px;min-width:0}.busy-row input:not([type=checkbox]),.busy-row select{min-height:40px;padding:7px 9px;font-size:14px}.busy-field-label{position:absolute;width:1px;height:1px;overflow:hidden;clip-path:inset(50%);white-space:nowrap}.busy-delete{min-height:40px;padding:7px 8px;border:0;border-radius:9px;background:transparent;color:var(--red);font:inherit;font-size:13px;font-weight:700;cursor:pointer}.busy-delete:hover{background:var(--danger-soft)}
@media(max-width:1000px){.busy-row,.busy-column-heads{grid-template-columns:82px 104px minmax(140px,1fr) 96px 96px 58px;gap:6px}.busy-row{padding-inline:4px}.busy-column-heads{padding-inline:4px}}
@media(max-width:760px){.study-columns{grid-template-columns:1fr}.busy-column-heads{display:none}.busy-schedule{gap:4px}.busy-day{padding:8px 0}.busy-row{grid-template-columns:1fr 1fr;gap:8px;padding:10px;border:1px solid var(--line);border-radius:12px;background:var(--field)}.busy-row label:nth-child(3){grid-column:1/-1}.busy-row label{gap:4px}.busy-field-label{position:static;width:auto;height:auto;overflow:visible;clip-path:none;white-space:normal;color:var(--muted);font-size:12px;font-weight:600}.busy-row input:not([type=checkbox]),.busy-row select{min-height:44px}.busy-delete{grid-column:1/-1;justify-self:end;min-height:36px;padding:5px 10px}.group-link{flex-direction:column}.venue-options{grid-template-columns:repeat(auto-fit,minmax(min(100%,145px),1fr));max-height:180px}}
</style>
