<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ApiError, api, message, type Viewer } from '../api'
import SiteHeader from '../components/SiteHeader.vue'
import WorkspaceNav from '../components/WorkspaceNav.vue'
import Overview from './admin/Overview.vue'
import Venues from './admin/Venues.vue'
import Accounts from './admin/Accounts.vue'
import { useMobile } from '../mobile'
const mobile = useMobile()
const route = useRoute(), router = useRouter()
const viewer = ref<Viewer>(), error = ref('')
const sections = [
  { id: 'overview', label: '运营总览', to: '/admin' },
  { id: 'venues', label: '校园空间管理', to: '/admin?tab=venues' },
  { id: 'accounts', label: '账号管理', to: '/admin?tab=accounts' },
]
const tab = computed(() => ['venues', 'accounts'].includes(String(route.query.tab)) ? String(route.query.tab) : 'overview')
const groups = computed(() => [{ title: '平台运营', items: sections.map(item => ({ ...item, active: tab.value === item.id })) }])
async function load() {
  error.value = ''
  try {
    const me = await api<Viewer>('/auth/me')
    if (me.role !== 'ADMIN') error.value = '请使用平台管理员账号登录。'
    else viewer.value = me
  } catch (issue) {
    if (issue instanceof ApiError && issue.status === 401) await router.replace('/admin/login')
    else error.value = message(issue)
  }
}
void load()
</script>
<template>
  <SiteHeader context="admin" />
  <main id="main" class="workspace content-width">
    <p v-if="error" class="notice error" role="alert">{{ error }} <RouterLink to="/admin/login">管理员登录</RouterLink></p>
    <div v-if="viewer" class="workspace-body">
      <nav v-if="mobile" class="mobile-workspace-tabs" aria-label="工作台功能">
        <RouterLink v-for="item in sections" :key="item.id" v-slot="{ href, navigate }" :to="item.to" custom>
          <a :href="href" :aria-current="tab === item.id ? 'page' : undefined" @click="navigate">{{ item.label }}</a>
        </RouterLink>
      </nav>
      <WorkspaceNav v-else :groups="groups" />
      <div class="workspace-content">
        <div class="workspace-intro"><h1>{{ sections.find(item => item.id === tab)?.label }}</h1></div>
        <Venues v-if="tab === 'venues'" /><Accounts v-else-if="tab === 'accounts'" :username="viewer.username" /><Overview v-else />
      </div>
    </div>
    <p v-else-if="!error" role="status">正在打开平台管理…</p>
  </main>
</template>
