<script setup lang="ts">
import { computed, ref, onMounted, onUnmounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import Brand from './Brand.vue'
import BackButton from './BackButton.vue'
import ActionMenu from './ActionMenu.vue'
import ThemePicker from './ThemePicker.vue'
import ThemeOptions from './ThemeOptions.vue'
import { message, workspaceFor, readerDestination } from '../api'
import { session, signOut } from '../session'
import { unreadMessages } from '../readerInbox'
import { useMobile } from '../mobile'
import { requestCloud } from '../cloudNavigation'
const props = defineProps<{ showHome?: boolean; context?: 'admin' | 'merchant' | 'employee'; readerLogin?: () => void; beforeBack?: () => boolean; title?: string }>()
const route = useRoute(), router = useRouter()
const mobile = useMobile()
const timetableTitle = computed(() => route.path === '/reader/timetable' ? '我的课表' : '')
const pageTitle = computed(() => props.title || timetableTitle.value || (props.context ? props.context === 'admin' ? '平台管理' : '工作台' :
  ({ '/libraries': '找座位', '/services': '约服务', '/reader': '我的安排', '/reader/study': '学习搭子', '/reader/messages': '消息与聊天', '/reader/login': '校园账号登录', '/reader/register': '注册校园账号' } as Record<string, string>)[route.path]
  || (route.path.startsWith('/reader/groups/') ? '小组约时间' : route.path.startsWith('/reader/recruitments/') ? '学习小组招募' : '')
  || (route.path.startsWith('/library/') ? route.path.endsWith('/social') ? '同馆交流' : '空间预约' : route.path.startsWith('/s/') ? '服务预约' : '时宜')))
const business = computed(() => !!session.value && session.value.role !== 'READER')
const stickyReaderHeader = computed(() => !props.context && !business.value && (
  ['/', '/libraries', '/services'].includes(route.path) || /^\/(reader(?:\/|$)|library\/|s\/|queue\/)/.test(route.path)
))
const headerElement = ref<HTMLElement>()
const scrolled = ref(false)
let headerObserver: ResizeObserver | undefined
function syncHeader() {
  const enabled = stickyReaderHeader.value && !mobile.value
  scrolled.value = enabled && window.scrollY > 8
  document.documentElement.classList.toggle('has-reader-sticky-header', enabled)
  if (headerElement.value) {
    const height = `${headerElement.value.getBoundingClientRect().height}px`
    headerElement.value.closest<HTMLElement>('.app-shell')?.style.setProperty('--mobile-header-height', height)
    if (enabled) document.documentElement.style.setProperty('--reader-header-height', height)
    else document.documentElement.style.removeProperty('--reader-header-height')
  }
}
function syncScroll() { scrolled.value = stickyReaderHeader.value && !mobile.value && window.scrollY > 8 }
onMounted(() => {
  syncHeader()
  headerObserver = new ResizeObserver(syncHeader)
  if (headerElement.value) headerObserver.observe(headerElement.value)
  window.addEventListener('scroll', syncScroll, { passive: true })
})
watch([stickyReaderHeader, mobile], syncHeader, { flush: 'post' })
onUnmounted(() => {
  headerObserver?.disconnect()
  headerElement.value?.closest<HTMLElement>('.app-shell')?.style.removeProperty('--mobile-header-height')
  window.removeEventListener('scroll', syncScroll)
  document.documentElement.classList.remove('has-reader-sticky-header')
  document.documentElement.style.removeProperty('--reader-header-height')
})
const homeTarget = computed(() => business.value ? workspaceFor(session.value!.role) : '/')
const busy = ref(false), error = ref('')
const workspaceNames = { OWNER: '商家工作台', EMPLOYEE: '员工工作台', ADMIN: '平台管理', READER: '我的安排' }
const active = computed(() => route.path.startsWith('/library') ? '/libraries'
  : route.path.startsWith('/s/') ? '/services' : route.path.startsWith('/reader/study') || route.path.startsWith('/reader/groups/') ? '/reader/study' : route.path.startsWith('/reader') ? '/reader' : route.path)
const loginTarget = computed(() => ({ path: '/reader/login', query: { next: readerDestination(route.fullPath) } }))
async function logout() {
  busy.value = true; error.value = ''
  try {
    await signOut()
    await router.push(props.context === 'admin' ? '/admin/login' : props.context ? '/login' : '/reader/login')
  } catch (issue) { error.value = message(issue) }
  finally { busy.value = false }
}
</script>
<template>
  <header ref="headerElement" class="site-header" :class="{ 'mobile-detail-header': route.path !== '/', 'site-header--reader': stickyReaderHeader, 'site-header--scrolled': scrolled }">
    <div class="site-header-inner clean-header">
      <div class="header-brand"><Brand /><div v-if="route.path !== '/'" class="mobile-only mobile-page-title"><BackButton :before-back="mobile ? beforeBack : undefined" /><span>{{ pageTitle }}</span></div><span v-if="context" class="workspace-label">{{ context === 'admin' ? '平台管理' : context === 'employee' ? '员工工作台' : '商家工作台' }}</span></div>
      <nav v-if="!context && !business" class="campus-nav" aria-label="平台导航">
        <RouterLink v-for="item in [{ to: '/', label: '首页' }, { to: '/libraries', label: '找座位' }, { to: '/services', label: '约服务' }, { to: '/reader/study', label: '学习搭子' }, { to: '/reader', label: '我的安排' }]"
          :key="item.to" class="button button-small" :to="item.to" :aria-current="active === item.to ? 'page' : undefined" @click.capture="route.path === '/' && item.to !== '/' && requestCloud($event, '/', item.to)">{{ item.label }}</RouterLink>
      </nav>
      <div class="header-account">
        <ThemePicker class="desktop-only" />
        <ThemePicker v-if="!session && context" class="mobile-only" />
        <template v-if="session">
          <RouterLink v-if="session.role === 'READER'" class="button button-small" to="/reader/messages">消息 <span v-if="unreadMessages" class="unread-badge">{{ unreadMessages }}</span></RouterLink>
          <RouterLink v-else-if="!context" class="button button-small workspace-jump" :to="workspaceFor(session.role)">{{ workspaceNames[session.role] }}</RouterLink>
          <ActionMenu :label="session.username">
            <RouterLink v-if="!business" class="mobile-only" to="/">返回首页</RouterLink>
              <RouterLink v-if="session.role === 'READER'" to="/reader/study">学习搭子与我的组队</RouterLink>
            <RouterLink v-if="!context && !business" to="/welcome">重看介绍</RouterLink>
            <RouterLink :to="workspaceFor(session.role)">{{ workspaceNames[session.role] }}</RouterLink>
            <template v-if="session.role !== 'READER'">
              <button v-if="readerLogin" type="button" @click="readerLogin">切换校园账号</button>
              <RouterLink v-else :to="loginTarget">切换校园账号</RouterLink>
            </template>
            <RouterLink v-if="!context && !business" class="mobile-only" to="/login">商家 / 员工登录</RouterLink>
            <RouterLink v-if="!context && !business" class="mobile-only" to="/register">商家注册入驻</RouterLink>
            <button type="button" :disabled="busy" @click="logout">退出登录</button>
            <ThemeOptions class="mobile-only" />
          </ActionMenu>
        </template>
        <template v-else-if="!context">
          <button v-if="readerLogin" class="button button-small desktop-only" type="button" @click="readerLogin">校园账号登录</button>
          <RouterLink v-else class="button button-small desktop-only" :to="loginTarget">校园账号登录</RouterLink>
          <ActionMenu label="账户" class="mobile-only">
            <RouterLink to="/">返回首页</RouterLink>
            <RouterLink to="/welcome">重看介绍</RouterLink>
            <button v-if="readerLogin" type="button" @click="readerLogin">校园账号登录</button>
            <RouterLink v-else :to="loginTarget">校园账号登录</RouterLink>
            <RouterLink to="/login">商家 / 员工登录</RouterLink><RouterLink to="/register">商家注册入驻</RouterLink>
            <ThemeOptions />
          </ActionMenu>
        </template>
        <ActionMenu v-if="!context && !business" label="商家入口" class="desktop-only">
          <RouterLink to="/login">商家 / 员工登录</RouterLink>
          <RouterLink to="/register">商家注册入驻</RouterLink>
          <RouterLink v-if="!session" to="/welcome">重看介绍</RouterLink>
        </ActionMenu>
      </div>
    </div>
    <div v-if="route.path !== '/' && !stickyReaderHeader" class="return-navigation content-width" aria-label="返回导航">
      <BackButton /><RouterLink class="button button-small" :to="homeTarget">{{ business ? '返回工作台' : '返回首页' }}</RouterLink>
    </div>
    <p v-if="error" class="notice error content-width" role="alert">{{ error }}</p>
  </header>
  <div v-if="route.path !== '/' && stickyReaderHeader" class="return-navigation content-width desktop-only" aria-label="返回导航">
    <BackButton /><RouterLink class="button button-small" :to="homeTarget">返回首页</RouterLink>
  </div>
</template>
