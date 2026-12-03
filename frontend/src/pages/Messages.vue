<script setup lang="ts">
import { computed, nextTick, onUnmounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ApiError, api, dayOf, message, newRequestKey, timeOf, workspaceFor, type Viewer } from '../api'
import { chatStatus, reminders, type Chat, type ChatMessage, type Preferences, type QuietNotice, type SentNotice } from '../social'
import SiteHeader from '../components/SiteHeader.vue'
import { syncInbox, unreadMessages as unread, inboxGroups,inboxServices,refreshInbox } from '../readerInbox'
import type { GroupNotification } from '../study'
import { useMobile } from '../mobile'
import { currentReservation, type SeatReservation } from '../library'
const mobile = useMobile()
const history = ref<HTMLElement>()
const conversationMenu = ref<HTMLDetailsElement>()
const root = '/reader/social'
const route = useRoute()
const router = useRouter()
const chats = ref<Chat[]>([])
const notices = ref<QuietNotice[]>([])
const sentNotices = ref<SentNotice[]>([])
const messages = ref<ChatMessage[]>([])
const preferences = ref<Preferences>({ nickname: '同馆读者', chatEnabled: true })
const selected = ref(typeof route.query.chat === 'string' ? route.query.chat : '')
const messageTab = ref<'chats' | 'reminders'>('chats')
const draft = ref('')
const reservation = ref<SeatReservation>()
const startingChat = ref(false)
const entryNotice = ref('')
const busy = ref(false)
const loading = ref(true)
const error = ref('')
const chatError = ref('')
const openingGroup = ref<number | null>(null)
const notice = ref('')
const active = computed(() => chats.value.find(chat => chat.id === selected.value))
watch([selected, () => messages.value.at(-1)?.id], async ([id], [previousId]) => {
  if (!mobile.value) return
  const list = history.value
  const atBottom = !list || list.scrollHeight - list.scrollTop - list.clientHeight < 64
  const follow = id !== previousId || atBottom || messages.value.at(-1)?.mine
  if (id !== previousId && conversationMenu.value) conversationMenu.value.open = false
  await nextTick()
  if (follow && history.value) history.value.scrollTop = history.value.scrollHeight
})
let disposed = false
let poll: ReturnType<typeof setTimeout> | undefined
let lastSend: { id: string; text: string; key: string } | undefined

async function loadMessages() {
  const id = selected.value
  if (!id || !active.value || !['ACCEPTED', 'CLOSED'].includes(active.value.status)) { messages.value = []; return }
  try {
    const result = await api<ChatMessage[]>(root + '/chats/' + id + '/messages')
    if (disposed || selected.value !== id) return
    messages.value = result
    chatError.value = ''
    if (result.length) await api(root + '/chats/' + id + '/seen', 'POST', { through: result[result.length - 1].id })
  } catch (issue) { if (selected.value === id) chatError.value = message(issue) }
}
async function refresh() {
  const results = await Promise.allSettled([
    api<QuietNotice[]>(root + '/reminders'), api<Chat[]>(root + '/chats'), api<SentNotice[]>(root + '/sent-reminders'),
    api<GroupNotification[]>('/reader/groups/notifications'),
  ])
  if (disposed) return
  const [alerts, threads, sent, groups] = results
  if (groups.status === 'fulfilled') inboxGroups.value = groups.value
  error.value = ''
  if (alerts.status === 'fulfilled') notices.value = alerts.value
  else error.value = message(alerts.reason)
  if (threads.status === 'fulfilled') chats.value = threads.value
  else error.value = message(threads.reason)
  if (sent.status === 'fulfilled') sentNotices.value = sent.value
  else error.value = message(sent.reason)
  if (alerts.status === 'fulfilled' && threads.status === 'fulfilled') syncInbox(alerts.value, threads.value)
  await loadMessages()
}
async function start() {
  clearTimeout(poll)
  try {
    const viewer = await api<Viewer>('/auth/me')
    if (viewer.role !== 'READER') { await router.replace(workspaceFor(viewer.role)); return }
    preferences.value = await api<Preferences>(root + '/preferences')
    reservation.value = currentReservation(await api<SeatReservation[]>('/reader/reservations'))
    await refresh()
  } catch (issue) {
    if (issue instanceof ApiError && issue.status === 401) await router.replace('/reader/login')
    else error.value = message(issue)
  } finally { loading.value = false; schedule() }
}
function schedule() {
  if (disposed) return
  poll = setTimeout(async () => {
    if (!document.hidden && !busy.value) await refresh()
    schedule()
  }, 15000)
}
async function open(chat: Pick<Chat, 'id'>) {
  selected.value = chat.id
  messages.value = []
  draft.value = ''
  chatError.value = ''
  await loadMessages()
}
watch(() => route.query.chat, async id => {
  if (typeof id === 'string') {
    messageTab.value = 'chats'
    await open({ id })
    if (!active.value || active.value.status === 'PENDING') await refresh()
  } else { selected.value = ''; messages.value = []; draft.value = ''; chatError.value = '' }
})
function selectChat(chat: Chat) {
  if (route.query.chat === chat.id) void open(chat)
  else void router.push({ query: { ...route.query, chat: chat.id } })
}
function returnToChats() {
  const { chat, ...query } = route.query
  void router.replace({ query })
}
function backFromChat() {
  if (!mobile.value || !selected.value) return false
  returnToChats()
  return true
}
async function perform(path: string, body?: unknown) {
  busy.value = true
  error.value = ''
  notice.value = ''
  try { await api(root + path, 'POST', body); await refresh(); notice.value = '操作已完成。' }
  catch (issue) { error.value = message(issue) }
  finally { busy.value = false }
}
async function openGroup(item: GroupNotification) {
  if (openingGroup.value !== null) return
  openingGroup.value = item.id
  error.value = ''
  try {
    if (!item.seen) {
      await api('/reader/groups/notifications/'+item.id+'/seen','POST')
      // inboxGroups is a shallowRef: replace the array to update the unread count.
      inboxGroups.value = inboxGroups.value.map(n => n.id === item.id ? { ...n, seen: true } : n)
    }
    await router.push('/reader/groups/'+item.groupId)
  }
  catch(e) { error.value=message(e) }
  finally { openingGroup.value = null }
}
async function savePreferences() {
  busy.value = true
  error.value = ''
  try {
    preferences.value = await api<Preferences>(root + '/preferences', 'PUT', preferences.value)
    await refresh()
    notice.value = '昵称与聊天邀请设置已保存。'
  } catch (issue) { error.value = message(issue) }
  finally { busy.value = false }
}
async function newChat() {
  if (startingChat.value) return
  startingChat.value = true
  entryNotice.value = ''; error.value = ''
  try {
    reservation.value = currentReservation(await api<SeatReservation[]>('/reader/reservations'))
    if (reservation.value) await router.push('/library/' + encodeURIComponent(reservation.value.slug) + '/social')
    else entryNotice.value = '还没有有效的座位预约。预约成功后即可联系该馆读者，不用等预约开始。'
  } catch (issue) { error.value = message(issue) }
  finally { startingChat.value = false }
}
async function send() {
  const id = selected.value
  const text = draft.value.trim()
  if (!id || !text || busy.value) return
  busy.value = true
  chatError.value = ''
  try {
    if (lastSend?.id !== id || lastSend.text !== text) lastSend = { id, text, key: newRequestKey() }
    await api(root + '/chats/' + id + '/messages', 'POST', { body: text, requestKey: lastSend.key })
    lastSend = undefined
    draft.value = ''
    await refresh()
  } catch (issue) { chatError.value = message(issue) }
  finally { busy.value = false }
}
onUnmounted(() => { disposed = true; clearTimeout(poll) })
void start()
</script>

<template>
  <SiteHeader show-home :before-back="backFromChat" :title="selected && active ? active.nickname : '消息与聊天'" />
  <main id="main" class="content-width page-space messages-page" :class="{ 'in-chat': selected && messageTab === 'chats' }">
    <div class="panel-heading messages-heading"><h1>消息与聊天 <small v-if="unread" class="status">{{ unread }} 条未读</small></h1>
      <div class="actions"><button class="button button-dark button-small" :disabled="startingChat || loading" @click="newChat">发起同馆聊天</button><RouterLink to="/reader" class="button button-small">返回我的安排</RouterLink></div></div>
    <p v-if="reservation && !selected" class="muted">当前预约：{{ reservation.venueName }} · {{ dayOf(reservation.startsAt) }} {{ timeOf(reservation.startsAt) }}–{{ timeOf(reservation.endsAt) }}。新邀请将绑定这个场馆。</p>
    <div class="section-tabs" role="group" aria-label="消息分类">
      <button type="button" class="button button-small" :aria-pressed="messageTab === 'chats'" @click="messageTab = 'chats'">聊天</button>
      <button type="button" class="button button-small" :aria-pressed="messageTab === 'reminders'" @click="messageTab = 'reminders'">提醒 <span v-if="notices.some(item => !item.acknowledged)" class="unread-badge">{{ notices.filter(item => !item.acknowledged).length }}</span></button>
    </div>
    <p v-if="loading" role="status">正在加载消息…</p>
    <p v-if="error" class="notice error" role="alert">{{ error }} <button class="text-button" @click="start">重试</button></p>
    <p v-if="notice" class="notice success" role="status">{{ notice }}</p>
    <p v-if="entryNotice" class="notice" role="status">{{ entryNotice }} <RouterLink to="/libraries">去预约座位</RouterLink></p>
    <details v-if="inboxServices.length" class="panel compact-details message-notifications" :open="inboxServices.some(n=>!n.seen)"><summary>服务进度通知 · {{ inboxServices.filter(n=>!n.seen).length }} 条未读</summary><article v-for="n in inboxServices" :key="n.id" class="social-notice"><p>{{ n.body }}</p><small>{{ dayOf(n.createdAt) }} {{ timeOf(n.createdAt) }}</small><div class="actions"><button v-if="!n.seen" class="button button-small" @click="api('/reader/service-notices/'+n.id+'/seen','POST').then(()=>refreshInbox()).catch(e=>error=message(e))">标记已读</button><RouterLink class="button button-small" to="/reader">查看我的安排</RouterLink></div></article></details>
    <details v-if="inboxGroups.length" class="panel compact-details message-notifications" :open="inboxGroups.some(n=>!n.seen)"><summary>组队通知 · {{ inboxGroups.filter(n=>!n.seen).length }} 条未读</summary><article v-for="item in inboxGroups" :key="item.id" class="social-notice"><p>{{ item.body }}</p><small>{{ dayOf(item.createdAt) }} {{ timeOf(item.createdAt) }}</small><div class="actions"><button class="button button-small" :disabled="openingGroup !== null" @click="openGroup(item)">{{ item.seen?'查看小组':'查看并标记已读' }}</button></div></article></details>
    <details class="social-settings compact-details">
      <summary>昵称与免打扰</summary>
      <form class="form-stack" @submit.prevent="savePreferences">
        <label>聊天昵称<input v-model.trim="preferences.nickname" maxlength="30" required /></label>
        <label class="check"><input v-model="preferences.chatEnabled" type="checkbox" /> 接受新的聊天邀请</label>
        <small class="muted">关闭后拒绝待处理的新邀请，已接受的聊天可继续。安静提醒仍可接收。</small>
        <button class="button button-dark" :disabled="busy">保存设置</button>
      </form>
    </details>
    <section v-if="messageTab === 'reminders'" class="panel social-notices">
      <h2>安静提醒</h2><p v-if="!notices.length" class="muted">暂时没有提醒。</p>
      <article v-for="item in notices" :key="item.id" class="social-notice">
        <p>{{ reminders[item.kind] }}</p><small class="muted">{{ dayOf(item.createdAt) }} {{ timeOf(item.createdAt) }}</small>
        <div class="actions"><button v-if="!item.acknowledged" class="button button-outline" :disabled="busy" @click="perform('/reminders/' + item.id + '/acknowledge')">收到，我会注意</button>
          <span v-else class="muted">已回应</span>
          <button class="button button-ghost" :disabled="busy" @click="perform('/reminders/' + item.id + '/block')">屏蔽该发送者</button></div>
      </article>
    </section>
    <details v-if="messageTab === 'reminders' && sentNotices.length" class="compact-details social-notices">
      <summary>我发出的提醒</summary>
      <article v-for="item in sentNotices" :key="item.id" class="social-notice">
        <p>{{ item.seatLabel }} · {{ item.acknowledged ? '对方已回应' : '已发送，等待回应' }}</p>
        <small class="muted">{{ dayOf(item.createdAt) }} {{ timeOf(item.createdAt) }}</small>
      </article>
    </details>
    <div v-if="messageTab === 'chats'" class="social-layout message-layout" :class="{ 'conversation-open': selected }">
      <section class="panel conversation-list">
        <h2>聊天邀请与会话</h2><p v-if="!chats.length" class="muted">暂时没有聊天。</p>
        <ul class="social-threads"><li v-for="chat in chats" :key="chat.id">
          <button class="social-thread" :class="{ current: selected === chat.id }" :disabled="busy" @click="selectChat(chat)">
            <strong>{{ chat.nickname }}</strong><small>{{ chat.venueName }}</small><span>{{ chatStatus(chat) }}{{ chat.unread ? ' · ' + chat.unread + ' 条未读' : '' }}</span>
          </button></li></ul>
      </section>
      <section class="panel social-conversation">
        <button v-if="selected" type="button" class="nav-link conversation-back" @click="returnToChats">‹ 返回会话列表</button>
        <p v-if="!active" class="muted">选择一个聊天邀请或会话。</p>
        <template v-else>
          <div class="panel-heading conversation-heading"><h2>{{ active.nickname }}</h2><span class="status">{{ chatStatus(active) }}</span></div>
          <div class="panel-heading conversation-context"><p class="muted">{{ active.context === 'STUDY' ? '学习搭子交流' : active.venueName + ' · 馆内聊天' }}<span class="mobile-only conversation-mobile-status">{{ chatStatus(active) }}</span></p><RouterLink v-if="active.status === 'ACCEPTED'" class="button button-small desktop-only" :to="'/reader/study?chat='+active.id">邀请一起约时间</RouterLink></div>
          <template v-if="active.status === 'PENDING'">
            <p>{{ active.incoming ? (active.context === 'STUDY' ? '这位学习搭子想与你交流，共同学习需要你接受邀请。' : '有位同馆读者想和你聊聊。你可以稍后再处理；在你选择前，邀请会一直保留。') : '邀请已发送，等待对方接受。' }}</p>
            <div v-if="active.incoming" class="actions">
              <button class="button button-dark" :disabled="busy" @click="perform('/chats/' + active.id + '/accept')">接受邀请</button>
              <button class="button button-outline" :disabled="busy" @click="perform('/chats/' + active.id + '/decline')">拒绝邀请</button>
            </div>
          </template>
          <div v-if="['ACCEPTED', 'CLOSED'].includes(active.status)" ref="history" class="chat-history" aria-label="最近 100 条聊天消息">
            <p v-if="!messages.length" class="muted">还没有消息。</p>
            <article v-for="entry in messages" :key="entry.id" class="chat-bubble" :class="{ mine: entry.mine }">
              <small>{{ entry.mine ? '我' : active.nickname }} · {{ timeOf(entry.createdAt) }}</small><p>{{ entry.body }}</p>
            </article>
          </div>
          <p v-if="chatError" class="notice error" role="alert">{{ chatError }} <button class="text-button" @click="loadMessages">刷新会话</button></p>
          <template v-if="active.status === 'ACCEPTED'">
            <form class="chat-compose" @submit.prevent="send()">
              <label>聊天消息<input v-model="draft" maxlength="500" required :disabled="busy" autocomplete="off" /></label>
              <button class="button button-dark" :disabled="busy || !draft.trim()">发送</button>
            </form>
          </template>
          <details ref="conversationMenu" class="conversation-options" :open="!mobile">
          <summary class="mobile-only" aria-label="会话操作">•••</summary>
          <div class="actions conversation-actions">
            <RouterLink v-if="active.status === 'ACCEPTED'" class="button button-small mobile-only" :to="'/reader/study?chat='+active.id">邀请一起约时间</RouterLink>
            <button v-if="active.status === 'PENDING' && !active.incoming" class="button button-ghost" :disabled="busy" @click="perform('/chats/' + active.id + '/withdraw')">撤回邀请</button>
            <button v-if="active.status === 'ACCEPTED'" class="button button-ghost" :disabled="busy" @click="perform('/chats/' + active.id + '/close')">结束会话</button>
            <button class="button button-ghost" :disabled="busy" @click="perform('/chats/' + active.id + '/block')">屏蔽对方</button>
          </div>
          </details>
        </template>
      </section>
    </div>
  </main>
</template>
