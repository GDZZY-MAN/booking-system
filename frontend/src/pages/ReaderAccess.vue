<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { api, message, readerDestination, timeOf, type Viewer } from '../api'
import { readDraft } from '../bookingDraft'
import { setSession } from '../session'
import SiteHeader from '../components/SiteHeader.vue'

import { useMobile } from '../mobile'
const mobile = useMobile()
const props = defineProps<{ register: boolean }>()
const route = useRoute()
const router = useRouter()
const username = ref('')
const password = ref('')
const showPassword = ref(false)
const pending = ref(false)
const error = ref('')
const next = computed(() => readerDestination(route.query.next))
const bookingDraft = computed(() => { const draft = readDraft(); return draft?.path === next.value ? draft : undefined })
async function submit() {
  pending.value = true
  error.value = ''
  try {
    const viewer = await api<Viewer>('/auth/reader/' + (props.register ? 'register' : 'login'), 'POST', { username: username.value, password: password.value })
    setSession(viewer)
    await router.replace(next.value)
  } catch (issue) { error.value = message(issue) }
  finally { pending.value = false }
}
</script>

<template>
  <SiteHeader show-home />
  <main id="main" class="narrow page-space panel auth-panel">
    <p v-if="!mobile" class="section-label">时宜 · 我的安排</p><h1>{{ register ? '注册校园账号' : '校园账号登录' }}</h1>
    <p v-if="next.startsWith('/library/')" class="muted">登录后会回到场馆，继续确认座位。提交预约成功后才占座。</p>
    <p v-else-if="next.startsWith('/reader/study')" class="muted">登录后继续学习组队，与朋友约时间。</p>
    <p v-else class="muted">使用学生账号预约座位、加入学习小组，在“我的安排”查看课表与活动。</p>
    <p v-if="bookingDraft?.startsAt" class="notice">继续确认 {{ bookingDraft.venueName }} · {{ bookingDraft.date }} · {{ timeOf(bookingDraft.startsAt) }}<template v-if="bookingDraft.endsAt">–{{ timeOf(bookingDraft.endsAt) }}</template> · {{ bookingDraft.seatLabel || '待选座' }}</p>
    <form class="form-stack" @submit.prevent="submit">
      <label>校园账号<input v-model.trim="username" required minlength="3" maxlength="80" autocomplete="username" autocapitalize="none" inputmode="text" placeholder="请输入学号或账号" /></label>
      <label>密码
        <span class="password-field">
          <input v-model="password" :type="showPassword ? 'text' : 'password'" required minlength="8" maxlength="72"
            :autocomplete="register ? 'new-password' : 'current-password'" placeholder="请输入密码" />
          <button type="button" class="password-toggle" :aria-label="showPassword ? '隐藏密码' : '显示密码'" :aria-pressed="showPassword" @click="showPassword = !showPassword">{{ showPassword ? '隐藏' : '显示' }}</button>
        </span>
      </label>
      <p v-if="error" class="notice error" role="alert">{{ error }}</p>
      <button class="button button-dark" :disabled="pending">{{ pending ? '正在提交…' : register ? '注册并登录' : '登录' }}</button>
    </form>
    <p class="auth-switch"><RouterLink :to="{ path: register ? '/reader/login' : '/reader/register', query: { next } }">{{ register ? '已有校园账号？去登录' : '没有校园账号？去注册' }}</RouterLink></p>
  </main>
</template>
<style scoped>
.password-field { position: relative; display: block; }
.password-field input { padding-right: 56px; }
.password-toggle { position: absolute; top: 50%; right: 8px; transform: translateY(-50%); min-height: 32px; padding: 4px 10px; border: 0; border-radius: 8px; background: transparent; color: var(--accent); font-size: 13px; font-weight: 600; cursor: pointer; }
.password-toggle:active { background: var(--action-soft-bg); }
</style>
