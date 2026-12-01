<script setup lang="ts">
import { computed, ref, onUnmounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { api, ApiError, message, dayOf, timeRange, timeOf, workspaceFor, type Viewer } from '../api'
import { currentWeek, nextWeek, type StudyGroup, type GroupPlan } from '../study'
import SiteHeader from '../components/SiteHeader.vue'
const route = useRoute(), router = useRouter(), id = String(route.params.id)
const group = ref<StudyGroup>(), plans = ref<GroupPlan[]>([]), busy = ref(false), error = ref(''), notice = ref(''), searched = ref(false)
const remaining = ref(Date.now()), proposedLocal=ref(''), editing=ref(false), editGoal=ref(''), editDuration=ref(60), editWeek=ref(currentWeek()), editVersion=ref(0)
const timer = setInterval(() => { remaining.value = Date.now(); if (!document.hidden && !busy.value) void refresh() }, 15000)
onUnmounted(() => { clearInterval(timer); document.removeEventListener('visibilitychange', foreground) })
function foreground() { if(!document.hidden && !busy.value) void refresh() }
document.addEventListener('visibilitychange', foreground)
const mine = computed(() => group.value?.members.find(m=>m.mine))
const joined = computed(() => group.value?.members.filter(m=>m.state==='JOINED') ?? [])
const allReady = computed(() => joined.value.length>=2 && joined.value.every(m=>m.enabled && m.timetableReady))
const editable = computed(() => group.value && ['DRAFT','CONFIRMING'].includes(group.value.state))
const canConfirm = computed(() => mine.value?.state === 'JOINED' && !mine.value.confirmed && group.value?.state==='CONFIRMING' && Date.parse(group.value.expiresAt ?? '')>remaining.value)
const link = computed(() => group.value?.joinToken ? location.origin + '/reader/study?join=' + group.value.joinToken : '')
const profileLink = computed(() => ({path:'/reader/study',query:{view:'profile',week:group.value?.activity.weekStart,returnTo:'/reader/groups/'+id}}))
const headline = computed(() => group.value?.state==='CLOSED'?'小组已关闭':group.value?.state==='BOOKED'?'活动已约好，座位已预约':group.value?.state==='CONFIRMING'?'活动已约好，等待确认座位':group.value?.activity.state==='CONFIRMED'?'活动时间已确定':group.value?.activity.state==='PROPOSED'?'等待全员确认活动时间':'先准备资料，再找共同空闲')
function update(value:StudyGroup) {
  if(group.value?.version!==value.version || group.value?.activity.version!==value.activity.version) { plans.value=[];searched.value=false;proposedLocal.value='' }
  group.value=value
}
async function refresh() { try { update(await api<StudyGroup>('/reader/groups/'+id)); error.value='' } catch(e) { error.value = message(e) } }
async function start() { try { const v = await api<Viewer>('/auth/me'); if(v.role!=='READER') { await router.replace(workspaceFor(v.role)); return } await refresh() } catch(e) { if(e instanceof ApiError && e.status===401) await router.replace({path:'/reader/login',query:{next:route.fullPath}}); else error.value=message(e) } }
async function act(fn:()=>Promise<void>) { if(busy.value)return; busy.value=true;error.value='';notice.value='';try{await fn()}catch(e){error.value=message(e)}finally{busy.value=false} }
async function approve(publicId:string,accept:boolean) { await act(async()=>{update(await api('/reader/groups/'+id+'/approve','POST',{publicId,accept}));plans.value=[];searched.value=false}) }
async function findPlans(){await act(async()=>{const result=await api<GroupPlan[]>('/reader/groups/'+id+'/plans');await refresh();plans.value=result;searched.value=true})}
async function select(p:GroupPlan){await act(async()=>{update(await api('/reader/groups/'+id+'/select','POST',{version:group.value!.version,slug:p.slug,startsAt:p.startsAt,seatIds:p.seatIds}));plans.value=[];searched.value=false})}
async function confirm(){await act(async()=>{update(await api('/reader/groups/'+id+'/confirm','POST',{version:group.value!.version}));notice.value=group.value!.state==='BOOKED'?'全组座位预约成功，请查看我的安排。':group.value!.state==='DRAFT'?group.value!.notice:'已确认座位方案，等待其他成员。'})}
async function leave(){if(!window.confirm(group.value?.owner?'关闭小组将取消活动约定，确认关闭？':'退出后小组需重新约定时间，确认退出？'))return;await act(async()=>{await api('/reader/groups/'+id+'/leave','POST');await router.push('/reader/study')})}
async function copy(){try{await navigator.clipboard.writeText(link.value);notice.value='邀请链接已复制。'}catch{notice.value='请选中下方链接复制。'}}
async function requestJoin(){await act(async()=>{update(await api('/reader/groups/'+id+'/request','POST'));notice.value='已申请加入，等待发起人审核。'})}
function editSettings() { if(!group.value)return;const a=group.value.activity;editGoal.value=a.goal;editDuration.value=a.durationMinutes;editWeek.value=a.weekStart;editVersion.value=a.version;editing.value=true }
async function saveSettings(){await act(async()=>{update(await api('/reader/groups/'+id+'/activity/settings','POST',{version:editVersion.value,goal:editGoal.value,durationMinutes:editDuration.value,weekStart:editWeek.value}));editing.value=false;notice.value='活动要求已更新，请重新选择并确认时间。'})}
function chooseWindow(startsAt:string) {const start=new Date(Math.ceil(Date.parse(startsAt)/60000)*60000).toISOString();proposedLocal.value=dayOf(start)+'T'+timeOf(start)}
async function propose(){await act(async()=>{update(await api('/reader/groups/'+id+'/activity/propose','POST',{version:group.value!.activity.version,startsAt:proposedLocal.value+':00+08:00'}));notice.value='已提出活动时间，请每位成员确认。'})}
async function answerTime(accept:boolean){await act(async()=>{update(await api('/reader/groups/'+id+'/activity/'+(accept?'confirm':'decline'),'POST',{version:group.value!.activity.version}));notice.value=!accept?'已反馈时间不方便，请重新协商。':group.value!.activity.state==='CONFIRMED'?'全员已确认，活动已加入我的安排。':group.value!.activity.state==='DRAFT'?'时间已不可用，请重新选择。':'你已确认时间，等待其他成员。'})}
void start()
</script>
<template>
  <SiteHeader />
  <main id="main" class="content-width page-space group-page">
    <div class="panel-heading"><div><p class="campus-eyebrow">先约好时间，座位按需预约</p><h1>{{ group?.title || '小组约时间' }}</h1></div><RouterLink class="button button-small" to="/reader/study">搭子首页与我的组队</RouterLink></div>
    <p v-if="error" role="alert" class="notice error">{{ error }} <button class="text-button" @click="refresh">刷新</button></p><p v-if="notice" role="status" class="notice success">{{ notice }}</p>
    <template v-if="group">
      <section class="panel form-stack"><div class="panel-heading"><h2>{{ headline }}</h2><button class="text-button" :disabled="busy" @click="refresh">刷新状态</button></div>
        <p>{{ group.activity.goal }} · {{ group.activity.durationMinutes }}分钟 · {{ group.activity.weekStart }} 起的一周</p>
        <ol class="group-steps" aria-label="约时间流程"><li>邀请成员</li><li>各自确认课表</li><li>全员约定时间</li><li>按需预约座位</li></ol>
        <p v-if="group.notice" class="notice">{{ group.notice }}</p>
        <template v-if="group.owner && editable"><label>分享给同学申请加入<input :value="link" readonly @focus="($event.target as HTMLInputElement).select()" /></label><button class="button button-small" @click="copy">复制邀请链接</button><button class="text-button" :disabled="busy" @click="editSettings">调整活动目标、时长或周次</button></template>
        <form v-if="editing" class="form-stack" @submit.prevent="saveSettings"><label>活动目标<input v-model.trim="editGoal" maxlength="100" required /></label><label>活动时长（分钟）<input v-model.number="editDuration" type="number" min="15" max="480" required /></label><label>活动周次<select v-model="editWeek"><option :value="currentWeek()">本周 · {{ currentWeek() }}</option><option :value="nextWeek()">下周 · {{ nextWeek() }}</option></select></label><p class="notice">保存后需要全员重新确认活动时间，未完成的选座方案也会清除。</p><div class="actions"><button class="button button-dark" :disabled="busy">保存并重新约时间</button><button type="button" class="button button-ghost" @click="editing=false">暂不修改</button></div></form>
        <p v-if="mine?.state==='PENDING'" class="notice">{{ mine.requested?'你已申请加入，等待发起人审核。':'你收到组队邀请，是否申请加入？' }}<button v-if="!mine.requested" class="text-button" :disabled="busy" @click="requestJoin">同意邀请，申请加入</button></p>
      </section>
      <section class="panel form-stack"><h2>1 · 成员准备情况（{{ joined.length }}/6）</h2><p class="muted">每位成员只管理自己的课表，其他人只能看到准备状态和共同空闲。</p>
        <article v-for="m in group.members" :key="m.publicId" class="member-row"><div><strong>{{ m.nickname }}{{ m.mine?'（我）':'' }}</strong><p class="muted">{{ m.state==='PENDING'?'等待加入审核':!m.enabled?'账号暂不可用':!m.timetableReady?'尚未确认所选周课表与可用时间':m.timeConfirmed?'已确认活动时间':'时间资料已准备' }}</p><small v-if="m.hasReservation && group.state!=='BOOKED'">已有座位预约，不影响约时间；再次订座前需处理。</small></div>
          <div v-if="group.owner && m.state==='PENDING' && editable" class="actions"><button class="button button-small" :disabled="busy || !m.requested" @click="approve(m.publicId,true)">{{ m.requested?'同意加入':'等待对方同意' }}</button><button class="button button-ghost" :disabled="busy" @click="approve(m.publicId,false)">移除申请</button></div></article>
        <RouterLink v-if="mine?.state==='JOINED'" class="button button-outline" :to="profileLink">管理我这周的课表与可用时间</RouterLink>
      </section>
      <section v-if="mine?.state==='JOINED' && editable && group.activity.state!=='CONFIRMED'" class="panel form-stack"><h2>2 · 大家共同有空的时间</h2>
        <p v-if="joined.length<2" class="notice">至少两名正式成员加入后，才能分析共同空闲。</p><p v-else-if="!allReady" class="notice">请先让每位成员确认所选周的时间资料。未确认不能当作全天有空。</p>
        <template v-else><p class="muted">以下交集已扣除课程、私人安排和已有安排，且至少能容纳 {{ group.activity.durationMinutes }} 分钟活动。</p><p v-if="!group.common.length" class="notice">暂时没有满足时长的共同空档。可以调整活动时长、周次，或请成员补充可用时间。</p>
          <article v-for="(w,i) in group.common" :key="i" class="member-row"><strong>{{ dayOf(w.startsAt) }} · {{ timeRange(w) }}</strong><button v-if="group.owner" class="button button-small" :disabled="busy" @click="chooseWindow(w.startsAt)">选择这段空档</button></article>
          <form v-if="group.owner && proposedLocal" class="form-stack" @submit.prevent="propose"><label>活动开始时间（北京时间）<input v-model="proposedLocal" type="datetime-local" required /></label><p class="muted">活动持续 {{ group.activity.durationMinutes }} 分钟，提交时会重新检查是否仍在共同空档内。</p><button class="button button-dark" :disabled="busy">提议时间，请全员确认</button></form>
        </template>
      </section>
      <section v-if="mine?.state==='JOINED' && group.activity.startsAt && group.activity.endsAt" class="panel form-stack"><h2>3 · {{ group.activity.state==='CONFIRMED'?'活动时间已确定':group.activity.state==='CANCELLED'?'活动已取消':'确认活动时间' }}</h2>
        <strong>{{ dayOf(group.activity.startsAt) }} · {{ timeRange({startsAt:group.activity.startsAt,endsAt:group.activity.endsAt}) }}</strong>
        <p v-if="group.activity.conflict" class="notice error">成员时间资料或已有安排发生冲突，请联系成员协商；原约定仍保留。</p>
        <template v-if="group.activity.state==='PROPOSED' && editable"><p class="muted">已确认 {{ joined.filter(m=>m.timeConfirmed).length }}/{{ joined.length }} 人。这里确认的是活动时间，不会预约座位。</p><div class="actions"><button v-if="!mine.timeConfirmed" class="button button-dark" :disabled="busy" @click="answerTime(true)">这个时间方便，确认参加</button><button class="button button-outline" :disabled="busy" @click="answerTime(false)">这个时间不方便</button></div><p v-if="mine.timeConfirmed" class="notice">你已确认，等待其他成员。</p></template>
        <template v-if="group.activity.state==='CONFIRMED'"><p class="notice success">约时间已完成，活动已加入“我的安排”。不需要座位时，到这里就可以了。</p><RouterLink class="button button-outline" to="/reader">查看我的安排</RouterLink></template>
      </section>
      <section v-if="mine?.state==='JOINED' && editable && group.activity.state==='CONFIRMED'" class="panel form-stack"><h2>4 · 需要学习座位？（可选）</h2><p class="muted">按已经约定的活动时间查询同一场馆的座位。大家有空不代表场馆有座位，确认期间不占座。</p>
        <button v-if="group.owner" class="button button-dark" :disabled="busy || group.activity.conflict" @click="findPlans">查找这个时间的座位方案</button><p v-else class="muted">如需座位，由发起人查询并提出方案。</p>
        <p v-if="group.state==='CONFIRMING'" class="notice">座位方案请在 {{ timeOf(group.expiresAt!) }} 前全员确认，最终提交时重新检查余位。</p>
      </section>
      <section v-if="plans.length || searched" class="form-stack"><h2>可选座位方案</h2><p v-if="!plans.length" class="panel">这个活动时间暂无满足全员需求的座位。可能是场馆开放时间、固定预约时段或余位不匹配；成员已有有效座位预约时也无法再次订座。活动时间仍保留，可以换地点或重新协商时间。</p>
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
.group-page{display:grid;gap:24px}.member-row{display:flex;justify-content:space-between;gap:16px;border-bottom:1px solid var(--line);padding:12px 0}.member-row p{margin:6px 0}.group-page label{display:grid;gap:8px}.group-page input{width:100%;min-width:0}.group-steps{display:flex;flex-wrap:wrap;gap:12px 32px;padding-left:22px;color:var(--muted);font-size:14px}@media(max-width:640px){.member-row{flex-direction:column}.panel-heading{flex-wrap:wrap}}
</style>
