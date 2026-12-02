<script setup lang="ts">
import { ref, watch } from 'vue'
import { useRouter, onBeforeRouteLeave, onBeforeRouteUpdate } from 'vue-router'
import { api, message, dayOf, timeRange } from '../api'
import { currentWeek, nextWeek, recruitStates, type RecruitCard, type StudyGroup } from '../study'
import RecruitmentEditor from './RecruitmentEditor.vue'
const router=useRouter(),query=ref(''),week=ref(currentWeek()),available=ref(false),page=ref(0),more=ref(false)
const items=ref<RecruitCard[]>([]),loading=ref(false),error=ref(''),creating=ref(false),editor=ref<InstanceType<typeof RecruitmentEditor>>()
let generation=0
async function load(reset=true){if(reset)page.value=0;const token=++generation;loading.value=true;error.value='';try{
 const params=new URLSearchParams({query:query.value,week:week.value,available:String(available.value),page:String(page.value)})
 const result=await api<{items:RecruitCard[];hasMore:boolean}>('/reader/study/recruitments?'+params)
 if(token===generation){items.value=result.items;more.value=result.hasMore}
}catch(e){if(token===generation)error.value=message(e)}finally{if(token===generation)loading.value=false}}
function cancel(){if(!editor.value?.dirty || window.confirm('招募内容尚未发布，确认放弃？'))creating.value=false}
function saved(g:StudyGroup){creating.value=false;void router.push('/reader/groups/'+g.id)}
const guard=()=>!editor.value?.dirty || window.confirm('招募内容尚未发布，确认离开？')
onBeforeRouteLeave(guard)
onBeforeRouteUpdate(guard)
watch([week,available],()=>void load())
void load()
</script>
<template>
 <section class="form-stack">
  <div class="panel-heading"><div><h2>学习小组招募</h2><p class="muted">选择时间合适的小组，申请加入。由发起人审核。</p></div><button v-if="!creating" class="button button-dark" @click="creating=true">发布学习小组</button></div>
  <RecruitmentEditor v-if="creating" ref="editor" @cancel="cancel" @saved="saved" />
  <form class="panel recruit-filters" @submit.prevent="load()"><label>查找学习小组<input v-model.trim="query" type="search" maxlength="100" placeholder="搜索小组名称或学习目标" /></label><label>活动周次<select v-model="week" aria-label="活动周次"><option :value="currentWeek()">本周</option><option :value="nextWeek()">下周</option></select></label><label class="check"><input v-model="available" type="checkbox" /> 与我的时间相符</label><button class="button button-small" :disabled="loading">查询</button></form>
  <p v-if="loading" role="status">正在查询招募…</p><p v-if="error" class="notice error" role="alert">{{ error }} <button class="text-button" @click="load()">重试</button></p>
  <p v-if="!loading && !error && !items.length" class="panel">暂无符合条件的招募，可以调整筛选条件或发布学习小组。</p>
  <article v-for="r in items" :key="r.id" class="panel form-stack"><div class="panel-heading"><h3>{{ r.title }}</h3><span class="status live">{{ recruitStates[r.state] }}</span></div><p>{{ r.goal }} · {{ dayOf(r.startsAt) }} {{ timeRange(r) }}</p><p class="muted preserve-lines">{{ r.description }}</p><div class="panel-heading"><span>{{ r.nickname }} · {{ r.joined }}/{{ r.capacity }} 人{{ r.membership==='JOINED'?' · 已加入':r.membership==='PENDING'?' · 已申请':'' }}</span><RouterLink class="button button-small" :to="'/reader/recruitments/'+r.id">查看小组</RouterLink></div></article>
  <div v-if="page>0 || more" class="actions"><button class="button button-small" :disabled="loading || page===0" @click="page--;load(false)">上一页</button><span>第 {{ page+1 }} 页</span><button class="button button-small" :disabled="loading || !more" @click="page++;load(false)">下一页</button></div>
 </section>
</template>
<style scoped>
.recruit-filters{display:flex;flex-wrap:wrap;align-items:end;gap:12px}.recruit-filters label:not(.check){display:grid;gap:6px;flex:1;min-width:130px}.recruit-filters .check{align-self:center}.recruit-filters input[type=search]{min-width:0;width:100%}h3{margin:0}@media(max-width:760px){.panel-heading{flex-wrap:wrap}.recruit-filters{align-items:stretch}.recruit-filters label:not(.check){min-width:100%}}
</style>
