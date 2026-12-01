import { computed, shallowRef,watch } from 'vue'
import { api } from './api'
import { session } from './session'
import type { Chat, QuietNotice } from './social'
import type { ServiceNotice } from './merchant'
import type { GroupNotification } from './study'

export const inboxChats = shallowRef<Chat[]>([])
export const inboxReminders = shallowRef<QuietNotice[]>([])
export const inboxServices=shallowRef<ServiceNotice[]>([])
watch(()=>session.value?.readerId,()=>{inboxServices.value=[]})
export const inboxGroups = shallowRef<GroupNotification[]>([])
export const unreadMessages = computed(() => inboxReminders.value.filter(item => !item.acknowledged).length
  + inboxChats.value.reduce((total, chat) => total + chat.unread + (chat.incoming && chat.status === 'PENDING' ? 1 : 0), 0)
  + inboxGroups.value.filter(item => !item.seen).length + inboxServices.value.filter(item=>!item.seen).length)

export function syncInbox(reminders: QuietNotice[], chats: Chat[]) {
  inboxReminders.value = reminders
  inboxChats.value = chats
  if (!session.value || session.value.role !== 'READER') {inboxGroups.value = [];inboxServices.value=[]}
}

export async function refreshInbox() {
  const readerId = session.value?.readerId
  if (session.value?.role !== 'READER') return
  try {
    const [reminders, chats, groups,services] = await Promise.all([
      api<QuietNotice[]>('/reader/social/reminders'), api<Chat[]>('/reader/social/chats'),
      api<GroupNotification[]>('/reader/groups/notifications'),api<ServiceNotice[]>('/reader/service-notices'),
    ])
    if (session.value?.role === 'READER' && session.value.readerId === readerId) { syncInbox(reminders, chats); inboxGroups.value = groups;inboxServices.value=services }
  } catch { /* Retain messages during a temporary connection interruption. */ }
}
