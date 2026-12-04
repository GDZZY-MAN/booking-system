<script setup lang="ts">
import { computed, ref, onUnmounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { api, ApiError, message, dayOf, timeRange, timeOf, workspaceFor, type Viewer } from '../api'
import { currentWeek, nextWeek, type StudyGroup, type GroupPlan } from '../study'
import SiteHeader from '../components/SiteHeader.vue'
import RecruitmentEditor from '../components/RecruitmentEditor.vue'
import { onBeforeRouteLeave } from 'vue-router'
const route = useRoute(), router = useRouter(), id = String(route.params.id)
const group = ref<StudyGroup>(), plans = ref<GroupPlan[]>([]), busy = ref(false), error = ref(''), notice = ref(''), searched = ref(false)
const recruitEditing=ref(false),recruitEditor=ref<InstanceType<typeof RecruitmentEditor>>()
const backLink=computed(()=>group.value?.kind==='PARTNER'?'/reader/study?view=match':'/reader/study?view=friends')
onBeforeRouteLeave(()=>!recruitEditor.value?.dirty || window.confirm('招募修改尚未保存，确认离开？'))
function cancelRecruitEdit(){if(!recruitEditor.value?.dirty || window.confirm('招募修改尚未保存，确认放弃？'))recruitEditing.value=false}
function recruitSaved(g:StudyGroup){const changed=group.value?.activity.version!==g.activity.version;update(g);recruitEditing.value=false;notice.value=changed?'招募已更新，请成员核对新时间。':'招募信息已更新，已有时间确认保留。'}
async function toggleRecruit(){await act(async()=>{update(await api('/reader/study/recruitments/'+id+'/status','POST',{version:group.value!.recruitment!.version,open:group.value!.recruitment!.state!=='OPEN'}))})}
const remaining = ref(Date.now()), proposedLocal=ref(''), editing=ref(false), editGoal=ref(''), editDuration=ref(60), editWeek=ref(currentWeek()), editVersion=ref(0)
const timer = setInterval(() => { remaining.value = Date.now(); if (!document.hidden && !busy.value) void refresh() }, 15000)
onUnmounted(() => { clearInterval(timer); document.removeEventListener('visibilitychange', foreground) })
function foreground() { if(!document.hidden && !busy.value) void refresh() }
document.addEventListener('visibilitychange', foreground)
const mine = computed(() => group.value?.members.find(m=>m.mine))
const joined = computed(() => group.value?.members.filter(m=>m.state==='JOINED') ?? [])
const pending = computed(() => group.value?.members.filter(m=>m.state==='PENDING') ?? [])
const confirmedCount = computed(() => joined.value.filter(m=>m.timeConfirmed).length)
const activityFuture = computed(() => Date.parse(group.value?.activity.startsAt ?? '')>remaining.value)
const timeEditable = computed(() => editable.value && activityFuture.value && ['PROPOSED','CONFIRMED'].includes(group.value?.activity.state ?? ''))
const recruitmentStatus = computed(() => !editable.value || !activityFuture.value?'招募已结束':joined.value.length>=(group.value?.recruitment?.capacity ?? 6)?'人数已满':group.value?.recruitment?.state==='OPEN'?'招募中':'招募已暂停')
const nextAction = computed(() => {
  if(!editable.value)return headline.value
  if(mine.value?.state==='PENDING')return '请等待发起人审核加入申请'
  if(group.value?.owner && pending.value.some(m=>m.requested))return `有 ${pending.value.filter(m=>m.requested).length} 条加入申请待审核`
  if(group.value?.activity.startsAt && !activityFuture.value)return '活动已开始，请查看当前安排'
  if(group.value?.activity.state==='PROPOSED' && !mine.value?.timeConfirmed)return '请确认活动时间是否方便'
  if(joined.value.length<2)return '邀请同学加入；你可以先确认自己的活动时间'
  if(group.value?.activity.state==='PROPOSED')return '你已确认，等待其他正式成员确认时间'
  if(group.value?.activity.state==='CONFIRMED')return '时间已确定，可查看安排或按需预约座位'
  return '准备时间资料，与成员选择共同空档'
})
const allReady = computed(() => joined.value.length>=2 && joined.value.every(m=>m.enabled && m.timetableReady))
const editable = computed(() => group.value && ['DRAFT','CONFIRMING'].includes(group.value.state))
const canConfirm = computed(() => mine.value?.state === 'JOINED' && !mine.value.confirmed && group.value?.state==='CONFIRMING' && Date.parse(group.value.expiresAt ?? '')>remaining.value)
const link = computed(() => group.value?.joinToken ? location.origin + '/reader/study?join=' + group.value.joinToken : '')
const profileLink = computed(() => ({path:'/reader/timetable',query:{week:group.value?.activity.weekStart,returnTo:'/reader/groups/'+id}}))
const headline = computed(() => group.value?.state==='CLOSED'?'小组已关闭':group.value?.state==='BOOKED'?'活动已约好，座位已预约':group.value?.state==='CONFIRMING'?'活动已约好，等待确认座位':group.value?.activity.state==='CONFIRMED'?'活动时间已确定':group.value?.activity.state==='PROPOSED'?'等待全员确认活动时间':'先准备资料，再找共同空闲')
function update(value:StudyGroup) {
  if(group.value?.version!==value.version || group.value?.activity.version!==value.activity.version) { plans.value=[];searched.value=false;proposedLocal.value='' }
  group.value=value
}
async function refresh() { try { update(await api<StudyGroup>('/reader/groups/'+id)); error.value='' } catch(e) { error.value = message(e) } }
async function start() { try { const v = await api<Viewer>('/auth/me'); if(v.role!=='READER') { await router.replace(workspaceFor(v.role)); return } await refresh() } catch(e) { if(e instanceof ApiError && e.status===401) await router.replace({path:'/reader/login',query:{next:route.fullPath}}); else error.value=message(e) } }
async function act(fn:()=>Promise<void>, onError: (e: unknown) => string = message) { if(busy.value)return; busy.value=true;error.value='';notice.value='';try{await fn()}catch(e){error.value=onError(e)}finally{busy.value=false} }
function bookingError(e: unknown) { const raw = message(e); return /余位|座位.*(不足|不可用)|(不足|不可用).*座位/.test(raw) ? '余位不足，整组未能预约。请返回重新选择时段或座位组合。' : raw }
async function approve(publicId:string,accept:boolean) { await act(async()=>{update(await api('/reader/groups/'+id+'/approve','POST',{publicId,accept}));plans.value=[];searched.value=false}) }
async function findPlans(){await act(async()=>{const result=await api<GroupPlan[]>('/reader/groups/'+id+'/plans');await refresh();plans.value=result;searched.value=true})}
async function select(p:GroupPlan){await act(async()=>{update(await api('/reader/groups/'+id+'/select','POST',{version:group.value!.version,slug:p.slug,startsAt:p.startsAt,seatIds:p.seatIds}));plans.value=[];searched.value=false})}
async function confirm(){await act(async()=>{update(await api('/reader/groups/'+id+'/confirm','POST',{version:group.value!.version}));notice.value=group.value!.state==='BOOKED'?'全组座位预约成功，请查看我的安排。':group.value!.state==='DRAFT'?group.value!.notice:'已确认座位方案，等待其他成员。'}, bookingError)}
async function leave(){if(!window.confirm(group.value?.owner?'关闭小组将取消活动约定，确认关闭？':'退出后将重新计算确认进度，其他成员的确认保留。确认退出？'))return;await act(async()=>{await api('/reader/groups/'+id+'/leave','POST');await router.push(backLink.value)})}
async function copy(){try{await navigator.clipboard.writeText(link.value);notice.value='邀请链接已复制。'}catch{notice.value='请选中下方链接复制。'}}
async function requestJoin(){await act(async()=>{update(await api('/reader/groups/'+id+'/request','POST'));notice.value='已申请加入，等待发起人审核。'})}
function editSettings() { if(!group.value)return;const a=group.value.activity;editGoal.value=a.goal;editDuration.value=a.durationMinutes;editWeek.value=a.weekStart;editVersion.value=a.version;editing.value=true }
async function saveSettings(){await act(async()=>{const previous=group.value!.activity.version;update(await api('/reader/groups/'+id+'/activity/settings','POST',{version:editVersion.value,goal:editGoal.value,durationMinutes:editDuration.value,weekStart:editWeek.value}));editing.value=false;notice.value=group.value!.activity.version===previous?'活动目标已更新，已有时间确认保留。':'活动要求已更新，请重新选择并确认时间。'})}
function chooseWindow(startsAt:string) {const start=new Date(Math.ceil(Date.parse(startsAt)/60000)*60000).toISOString();proposedLocal.value=dayOf(start)+'T'+timeOf(start)}
async function propose(){await act(async()=>{update(await api('/reader/groups/'+id+'/activity/propose','POST',{version:group.value!.activity.version,startsAt:proposedLocal.value+':00+08:00'}));notice.value='已提出活动时间，请每位成员确认。'})}
async function answerTime(accept:boolean){await act(async()=>{update(await api('/reader/groups/'+id+'/activity/'+(accept?'confirm':'decline'),'POST',{version:group.value!.activity.version}));notice.value=!accept?'已反馈时间不方便，请重新协商；其他成员的确认保留。':group.value!.activity.state==='CONFIRMED'?'全员已确认，活动已加入我的安排。':'你已确认时间，等待其他成员。'})}
void start()
</script>
<template>
  <SiteHeader />
  <main id="main" class="content-width page-space group-page">
    <div class="panel-heading"><div><p class="campus-eyebrow">先约好时间，座位按需预约</p><h1>{{ group?.title || '小组约时间' }}</h1></div><RouterLink class="button button-small" :to="backLink">{{ group?.kind==='PARTNER'?'返回学习小组':'返回朋友小组' }}</RouterLink></div>
    <p v-if="error" role="alert" class="notice error">{{ error }} <button class="text-button" @click="refresh">刷新</button></p><p v-if="notice" role="status" class="notice success">{{ notice }}</p>
    <template v-if="group">
      <section class="panel form-stack"><div class="panel-heading"><span class="group-status">{{ headline }}</span><button class="text-button" :disabled="busy" @click="refresh">刷新状态</button></div>
        <p class="muted">{{ group.kind==='PARTNER'?'搭子学习小组':'朋友私人小组' }}</p><p>{{ group.activity.goal }} · {{ group.activity.durationMinutes }}分钟 · {{ group.activity.weekStart }} 起的一周</p>
        <p v-if="group.recruitment && !group.owner" class="preserve-lines">{{ group.recruitment.description }}</p><div class="activity-facts"><span v-if="group.activity.startsAt && group.activity.endsAt">{{ dayOf(group.activity.startsAt) }} · {{ timeRange({startsAt:group.activity.startsAt,endsAt:group.activity.endsAt}) }}（北京时间）</span><span>{{ joined.length }}/{{ group.recruitment?.capacity ?? 6 }} 名正式成员</span><span v-if="group.recruitment">{{ recruitmentStatus }}</span></div>
        <template v-if="group.owner && editable && !group.recruitment"><label>分享给同学申请加入<input :value="link" readonly @focus="($event.target as HTMLInputElement).select()" /></label><button class="button button-small" @click="copy">复制邀请链接</button><button class="text-button" :disabled="busy" @click="editSettings">调整活动目标、时长或周次</button></template>
        <form v-if="editing && !group.recruitment" class="form-stack" @submit.prevent="saveSettings"><label>活动目标<input v-model.trim="editGoal" maxlength="100" required /></label><label>活动时长（分钟）<input v-model.number="editDuration" type="number" min="15" max="480" required /></label><label>活动周次<select v-model="editWeek"><option :value="currentWeek()">本周 · {{ currentWeek() }}</option><option :value="nextWeek()">下周 · {{ nextWeek() }}</option></select></label><p class="notice">修改时长或周次后需要重新约时间，未完成的选座方案会清除；仅修改目标保留已有确认。</p><div class="actions"><button class="button button-dark" :disabled="busy">保存活动设置</button><button type="button" class="button button-ghost" @click="editing=false">暂不修改</button></div></form>
        <p v-if="mine?.state==='PENDING' && group.recruitment" class="notice">{{ mine.requested?'你已申请加入，等待发起人审核。':'招募已更新，请核对最新活动时间后重新申请。' }}<RouterLink class="text-button" :to="'/reader/recruitments/'+id">查看当前招募与申请</RouterLink></p><p v-if="mine?.state==='PENDING' && !group.recruitment" class="notice">{{ mine.requested?'你已申请加入，等待发起人审核。':'你收到组队邀请，是否申请加入？' }}<button v-if="!mine.requested" class="text-button" :disabled="busy" @click="requestJoin">同意邀请，申请加入</button></p>
      </section>
      <section class="panel group-todo" aria-labelledby="group-todo-title">
        <div class="panel-heading"><div><p class="campus-eyebrow">当前待办</p><h2 id="group-todo-title">{{ nextAction }}</h2></div><a v-if="group.owner && pending.some(m=>m.requested) && editable" class="button button-dark" href="#group-applications">审核申请</a><a v-else-if="mine?.state==='JOINED' && timeEditable && !mine.timeConfirmed" class="button button-dark" href="#group-time">确认我的时间</a></div>
        <p v-if="group.notice && group.notice!==notice && group.activity.state!=='CONFIRMED'" class="notice">{{ group.notice }}</p>
      </section>
      <section v-if="mine?.state==='JOINED' && editable && !group.recruitment && group.activity.state!=='CONFIRMED'" class="panel form-stack"><h2>选择共同空闲时间</h2>
        <p v-if="joined.length<2" class="notice">至少两名正式成员加入后，才能分析共同空闲。</p><p v-else-if="!allReady" class="notice">请先让每位成员确认所选周的时间资料。未确认不能当作全天有空。</p>
        <template v-else><p class="muted">以下交集已扣除课程、私人安排和已有安排，且至少能容纳 {{ group.activity.durationMinutes }} 分钟活动。</p><p v-if="!group.common.length" class="notice">暂时没有满足时长的共同空档。可以调整活动时长、周次，或请成员补充可用时间。</p>
          <article v-for="(w,i) in group.common" :key="i" class="member-row"><strong>{{ dayOf(w.startsAt) }} · {{ timeRange(w) }}</strong><button v-if="group.owner" class="button button-small" :disabled="busy" @click="chooseWindow(w.startsAt)">选择这段空档</button></article>
          <form v-if="group.owner && proposedLocal" class="form-stack" @submit.prevent="propose"><label>活动开始时间（北京时间）<input v-model="proposedLocal" type="datetime-local" required /></label><p class="muted">活动持续 {{ group.activity.durationMinutes }} 分钟，提交时会重新检查是否仍在共同空档内。</p><button class="button button-dark" :disabled="busy">提议时间，请全员确认</button></form>
        </template>
      </section>
      <section v-if="mine?.state==='JOINED' && group.activity.startsAt && group.activity.endsAt" id="group-time" class="panel form-stack"><h2>{{ group.activity.state==='CONFIRMED'?'活动时间已确定':group.activity.state==='CANCELLED'?'活动已取消':'确认活动时间' }}</h2>
        <strong>{{ dayOf(group.activity.startsAt) }} · {{ timeRange({startsAt:group.activity.startsAt,endsAt:group.activity.endsAt}) }}</strong>
        <p v-if="joined.length<2 && editable" class="notice">至少两名正式成员且全员确认后，活动时间才算确定。你可以先确认自己的时间。</p>
        <p v-for="warning in group.scheduleWarnings" :key="warning" class="notice">{{ warning }}</p>
        <p v-if="group.activity.conflict" class="notice">成员时间资料或已有安排与活动存在冲突，请自行核对；仍可确认参加。座位预约会单独校验。</p>
        <p class="muted">已确认 {{ confirmedCount }}/{{ joined.length }} 名正式成员 · 确认时间不会预约座位</p>
        <template v-if="timeEditable"><p v-if="mine.timeConfirmed" class="personal-confirmation">你已确认这个时间，可修改表态。</p><div class="actions"><button v-if="!mine.timeConfirmed" class="button button-dark" :disabled="busy || !mine.enabled" @click="answerTime(true)">这个时间方便，确认参加</button><button class="button button-outline" :disabled="busy" @click="answerTime(false)">这个时间不方便</button></div></template>
        <template v-if="group.activity.state==='CONFIRMED'"><p class="notice success">约时间已完成，活动已加入“我的安排”。不需要座位时，到这里就可以了。</p><RouterLink class="button button-outline" to="/reader">查看我的安排</RouterLink></template>
      </section>
      <section class="panel form-stack" aria-labelledby="group-members-title">
        <div class="panel-heading"><h2 id="group-members-title">正式成员 <span class="muted">{{ joined.length }}/{{ group.recruitment?.capacity ?? 6 }}</span></h2><RouterLink v-if="mine?.state==='JOINED'" class="text-button" :to="profileLink">管理我的课表与可用时间</RouterLink></div>
        <p class="muted">{{ group.recruitment?'课表核对可选；课程或其他安排冲突仅提醒，是否参加由本人决定。':'每位成员只管理自己的课表，其他人只能看到准备状态和共同空闲。' }}</p>
        <article v-for="m in joined" :key="m.publicId" class="member-row"><div><strong>{{ m.nickname }}{{ m.mine?'（我）':'' }}</strong><p class="muted">{{ !m.enabled?'账号暂不可用':m.timetableReady?'时间资料已准备':group.recruitment?'未核对课表（可选）':'尚未确认所选周课表与可用时间' }}</p><small v-if="m.hasReservation && group.state!=='BOOKED'" class="muted">已有座位预约；再次预约前需处理。</small></div><span class="member-state" :class="{'is-confirmed':m.timeConfirmed}">{{ m.timeConfirmed?'已确认时间':'待确认时间' }}</span></article>
        <div v-if="pending.length" id="group-applications" class="group-applications"><h3>待审核申请 <span class="muted">{{ pending.length }}</span></h3><p class="muted">审核通过后才计入正式成员和时间确认进度。</p>
          <article v-for="m in pending" :key="m.publicId" class="member-row"><div><strong>{{ m.nickname }}{{ m.mine?'（我）':'' }}</strong><p class="muted">{{ m.requested?'等待加入审核':'等待申请人确认最新邀请或时间' }}</p></div><div v-if="group.owner && editable" class="actions"><button class="button button-small button-dark" :disabled="busy || !m.requested" @click="approve(m.publicId,true)">同意加入</button><button class="button button-ghost" :disabled="busy" @click="approve(m.publicId,false)">移除申请</button></div></article>
        </div>
      </section>
      <section v-if="group.recruitment && group.owner" class="panel form-stack"><div class="panel-heading"><h2>招募管理</h2><span class="group-status">{{ recruitmentStatus }}</span></div><p class="preserve-lines">{{ group.recruitment.description }}</p><p class="muted">{{ recruitmentStatus==='招募中'?'全员确认后仍继续招募，满员或活动开始后停止接收新申请。':recruitmentStatus }} 时间调整后需要全员重新确认。</p><div v-if="group.owner && editable && Date.parse(group.recruitment.startsAt)>remaining" class="actions"><button class="button button-small" :disabled="busy" @click="recruitEditing=true">调整招募与活动时间</button><button class="button button-outline" :disabled="busy" @click="toggleRecruit">{{ group.recruitment.state==='OPEN'?'暂停招募':'恢复招募' }}</button></div><RecruitmentEditor v-if="recruitEditing" ref="recruitEditor" :group="group" @saved="recruitSaved" @cancel="cancelRecruitEdit" /></section>
      <section v-if="mine?.state==='JOINED' && editable && group.activity.state==='CONFIRMED'" class="panel form-stack"><h2>需要学习座位？（可选）</h2><p class="muted">按已经约定的活动时间查询同一场馆的座位。大家有空不代表场馆有座位，确认期间不占座。</p>
        <button v-if="group.owner" class="button button-dark" :disabled="busy || group.activity.conflict" @click="findPlans">查找这个时间的座位方案</button><p v-else class="muted">如需座位，由发起人查询并提出方案。</p>
        <p v-if="group.state==='CONFIRMING'" class="notice">座位方案请在 {{ timeOf(group.expiresAt!) }} 前全员确认，最终提交时重新检查余位。</p>
      </section>
      <section v-if="plans.length || searched" class="form-stack"><h2>可选座位方案</h2><p v-if="!plans.length" class="panel">这个活动时间暂无满足全员需求的座位。可能是场馆开放时间、固定预约时段或余位不匹配；成员已有有效座位预约时也无法再次预约。活动时间仍保留，可以换地点或重新协商时间。</p>
        <article v-for="(p,i) in plans" :key="i" class="panel form-stack"><h3>{{ p.venueName }}</h3><strong>{{ dayOf(p.startsAt) }} {{ timeRange(p) }}</strong><p>{{ p.seatLabels.join('、') }} · {{ p.placement }}</p><button class="button button-dark" :disabled="busy" @click="select(p)">选择座位方案，请全员确认</button></article>
      </section>
      <section v-if="group.assignments.length" class="panel form-stack"><h2>{{ group.state==='BOOKED'?'已预约座位':'待确认的座位方案' }}</h2>
        <article v-for="a in group.assignments" :key="a.publicId" class="member-row"><strong>{{ a.nickname }}</strong><span>{{ a.venueName }} · {{ a.seatLabel }}<br />{{ dayOf(a.startsAt) }} {{ timeRange(a) }}</span></article>
        <button v-if="canConfirm" class="button button-dark" :disabled="busy" @click="confirm">我同意此时间与座位，确认预约</button><p v-else-if="mine?.confirmed && group.state==='CONFIRMING'" class="notice">你已确认座位方案，正在等待其他成员。</p>
        <template v-if="group.state==='BOOKED'"><p>每个人的座位已加入“我的安排”。取消自己的座位不会取消活动或同伴的座位。</p><RouterLink class="button button-dark" to="/reader">查看我的安排与座位</RouterLink></template>
      </section>
      <button v-if="editable" class="button button-ghost" :disabled="busy" @click="leave">{{ group.owner?'关闭小组并取消活动':'退出小组' }}</button>
    </template>
  </main>
</template>
<style scoped>
.group-page{display:grid;gap:20px;max-width:1120px;min-width:0}.group-page>.panel{padding:24px;min-width:0;align-content:start;gap:16px}.group-page h1{font-size:28px;line-height:1.3}.group-page h2{font-size:20px;line-height:1.4}.group-page h3{font-size:16px}.group-page p,.group-page h2,.group-page h3{margin:0}.group-page .panel-heading{margin:0;gap:12px}.group-page .muted,.group-page small{font-size:14px;line-height:1.6}.group-page .notice{padding:12px 16px;line-height:1.6}.group-status,.member-state{display:inline-flex;align-items:center;padding:6px 12px;border-radius:8px;background:var(--surface-soft,rgba(128,128,128,.08));font-size:13px;line-height:1.5}.activity-facts{display:flex;flex-wrap:wrap;gap:8px 24px;font-size:14px}.group-todo{border-left:3px solid var(--accent,#ddc85c)}.group-todo .panel-heading h2{font-size:18px}.group-todo .campus-eyebrow{margin-bottom:6px}.member-row{display:flex;align-items:center;justify-content:space-between;gap:16px;border-bottom:1px solid var(--line);padding:12px 0;min-width:0}.member-row>div{min-width:0}.member-row strong{overflow-wrap:anywhere}.member-row p{margin:4px 0}.member-state{flex-shrink:0;color:var(--muted)}.member-state.is-confirmed{color:var(--ink);font-weight:600}.group-applications{display:grid;gap:12px;padding-top:16px;border-top:1px solid var(--line);scroll-margin-top:100px}#group-time{scroll-margin-top:100px}.group-page label{display:grid;gap:8px}.group-page input{width:100%;min-width:0}.group-page .actions{display:flex;flex-wrap:wrap;gap:10px;margin-top:0}.group-page .panel>.button{justify-self:start}.group-page{padding-bottom:100px}.group-page .button{max-width:100%;white-space:normal}.group-page .personal-confirmation{font-size:14px;font-weight:600}
@media(max-width:640px){.group-page{gap:16px}.group-page>.panel{padding:16px}.group-page h1{font-size:24px}.group-page h2{font-size:18px}.member-row{flex-wrap:wrap;align-items:flex-start}.member-row .actions{width:100%}.group-todo .panel-heading>.button{width:100%}.activity-facts{flex-direction:column;gap:6px}.group-page .actions>.button{flex:1 1 140px}.member-state{max-width:100%}}
</style>
