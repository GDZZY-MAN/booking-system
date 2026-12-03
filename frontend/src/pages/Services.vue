<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute } from 'vue-router'
import { api, message, yuan } from '../api'
import { serviceTypeLabel, type ServiceListing } from '../campus'
import SiteHeader from '../components/SiteHeader.vue'
import { useMobile } from '../mobile'
const mobile = useMobile()
const route = useRoute()
const listings = ref<ServiceListing[]>([])
const category = ref('')
const query = ref(typeof route.query.q === 'string' ? route.query.q : '')
const types=computed(()=>[...new Set(listings.value.map(serviceTypeLabel))].sort((a,b)=>a.localeCompare(b,'zh-CN')))
const loading = ref(true)
const error = ref('')
const filtered = computed(() => {
  const keyword = query.value.trim().toLowerCase()
  return listings.value.filter(item => (!category.value || serviceTypeLabel(item) === category.value)
    && (item.name + item.description + item.address + serviceTypeLabel(item)).toLowerCase().includes(keyword))
})
async function load() {
  loading.value = true; error.value = ''
  try { listings.value = await api<ServiceListing[]>('/public/campus/services') }
  catch (issue) { error.value = message(issue) }
  finally { loading.value = false }
}
void load()
</script>
<template>
  <SiteHeader />
  <main id="main" class="content-width page-space directory-page">
    <div class="campus-page-heading"><p class="campus-eyebrow">校园服务</p><h1>约服务</h1><p class="muted">选择店铺，查看项目、价格、服务人员和可约时间。</p></div>
    <div class="discovery-filters panel"><label class="directory-search">查找服务<input v-model="query" type="search" placeholder="搜索服务商名称、介绍或地点" /></label>
      <details class="directory-more" :open="!mobile"><summary class="mobile-only directory-filter-toggle">筛选服务 <span>{{ category || '全部分类' }} · 展开⌄</span></summary><div class="directory-extra">
      <label>服务分类<select v-model="category"><option value="">全部服务</option><option v-for="label in types" :key="label" :value="label">{{ label }}</option></select></label>
      </div></details></div>
    <p v-if="loading" role="status">正在查找已发布的服务…</p>
    <p v-else-if="error" class="notice error" role="alert">{{ error }} <button class="text-button" @click="load">重试</button></p>
    <div v-else-if="!filtered.length" class="panel"><h2>{{ listings.length ? '没有找到匹配的服务' : '暂无已发布的服务' }}</h2><p class="muted">{{ listings.length ? '试试其他分类或关键词。' : '服务商发布项目后会显示在这里。' }}</p><RouterLink v-if="!listings.length" to="/register">开通服务预约</RouterLink></div>
    <div v-else class="venue-grid service-directory-grid">
      <RouterLink v-for="item in filtered" :key="item.slug" :to="'/s/' + item.slug" class="panel venue-card discovery-card service-directory-card">
        <img v-if="item.cover" :src="item.cover" class="venue-cover" loading="lazy" alt="" />
        <div class="store-card-heading"><img v-if="item.logo" :src="item.logo" class="directory-logo" loading="lazy" alt="" />
          <div><span class="discovery-category">{{ serviceTypeLabel(item) }}</span><h2>{{ item.name }}</h2></div></div>
        <p class="price-summary">{{ [item.hasFree ? '含免费项目' : '', item.minPriceCents != null ? yuan(item.minPriceCents) + ' 起' : ''].filter(Boolean).join(' · ') || '价格咨询' }}</p>
        <p class="muted preserve-lines">{{ item.description || '进入服务页查看项目、服务人员和可约时段。' }}</p>
        <p class="discovery-location">{{ item.address || '地点由服务商补充' }}</p>
        <div class="discovery-facts"><span>{{ item.serviceCount }} 项服务</span><span>{{ item.staffCount }} 位服务人员</span><span>{{ item.rating ? item.rating.toFixed(1) + ' 分 · ' + item.reviewCount + ' 条评价' : '暂无评价' }}</span></div>
        <span class="button button-dark">查看项目与时间</span>
      </RouterLink>
    </div>
  </main>
</template>
