<script setup lang="ts">
import { ref, computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { api, ApiError, message, dayOf, timeRange, workspaceFor, type Viewer } from '../api'
import { recruitStates, type RecruitCard, type StudyGroup } from '../study'
import SiteHeader from '../components/SiteHeader.vue'
const route=useRoute(),router=useRouter(),card=ref<RecruitCard>(),busy=ref(false),error=ref('')
const id=String(route.params.id)
const profileLink=computed(()=>{const date=new Date(dayOf(card.value!.startsAt)+'T00:00:00Z');date.setUTCDate(date.getUTCDate()-(date.getUTCDay()+6)%7);return {path:'/reader/study',query:{view:'profile',week:date.toISOString().slice(0,10)}}})
async function load(){error.value='';try{const v=await api<Viewer>('/auth/me');if(v.role!=='READER'){await router.replace(workspaceFor(v.role));return}card.value=await api('/reader/study/recruitments/'+id)}catch(e){if(e instanceof ApiError && e.status===401)await router.replace({path:'/reader/login',query:{next:route.fullPath}});else error.value=message(e)}}
async function apply(){if(busy.value||!card.value)return;busy.value=true;error.value='';try{const g=await api<StudyGroup>('/reader/study/recruitments/'+id+'/apply','POST',{version:card.value.version});await router.push('/reader/groups/'+g.id)}catch(e){error.value=message(e)}finally{busy.value=false}}
void load()
</script>
<template>
 <SiteHeader /><main id="main" class="content-width page-space form-stack">
  <div class="panel-heading"><h1>{{ card?.title || '学习小组招募' }}</h1><RouterLink class="button button-small" to="/reader/study?view=match">返回小组招募</RouterLink></div>
  <p v-if="error" class="notice error" role="alert">{{ error }} <button class="text-button" @click="load">刷新</button></p>
  <section v-if="card" class="panel form-stack"><div class="panel-heading"><h2>{{ card.goal }}</h2><span class="status">{{ recruitStates[card.state] }}</span></div><p>{{ dayOf(card.startsAt) }} · {{ timeRange(card) }}（北京时间）</p><p>{{ card.nickname }} 发起 · 已加入 {{ card.joined }}/{{ card.capacity }} 人</p><p class="preserve-lines">{{ card.description }}</p>
   <p class="muted">加入申请由发起人审核。活动时间如有调整，需要重新确认；预约座位为可选步骤。</p>
   <RouterLink v-if="card.membership==='JOINED'" class="button button-dark" :to="'/reader/groups/'+id">进入我的学习小组</RouterLink>
   <template v-else><p v-for="warning in card.scheduleWarnings" :key="warning" class="notice">{{ warning }}</p><p v-if="!card.available" class="notice error">活动时间与私人安排、已有预约或已确认活动冲突，请调整安排后再申请。</p><RouterLink v-if="!card.available || card.scheduleWarnings.length" class="button button-outline" :to="profileLink">查看我的课表与安排（可选）</RouterLink><button class="button button-dark" :disabled="busy || !card.available || card.state!=='OPEN'" @click="apply">{{ card.membership==='PENDING'?'核对当前时间并重新申请':'申请加入学习小组' }}</button><RouterLink v-if="card.membership==='PENDING'" class="button button-outline" :to="'/reader/groups/'+id">查看申请状态</RouterLink></template>
  </section><p v-else-if="!error" role="status">正在读取招募信息…</p>
 </main>
</template>
