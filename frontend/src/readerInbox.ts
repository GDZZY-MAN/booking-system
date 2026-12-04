import { computed, shallowRef } from 'vue'
import { api } from './api'
import { session } from './session'
import type { Chat, QuietNotice } from './social'
import type { GroupNotification } from './study'

export const inboxChats = shallowRef<Chat[]>([])
export const inboxReminders = shallowRef<QuietNotice[]>([])
export const inboxGroups = shallowRef<GroupNotification[]>([])
export const unreadMessages = computed(() => inboxReminders.value.filter(item => !item.acknowledged).length
  + inboxChats.value.reduce((total, chat) => total + chat.unread + (chat.incoming && chat.status === 'PENDING' ? 1 : 0), 0)
  + inboxGroups.value.filter(item => !item.seen).length)

export function syncInbox(reminders: QuietNotice[], chats: Chat[]) {
  inboxReminders.value = reminders
  inboxChats.value = chats
  if (!session.value || session.value.role !== 'READER') {inboxGroups.value = []}
}

export async function refreshInbox() {
  const readerId = session.value?.readerId
  if (session.value?.role !== 'READER') return
  try {
    const [reminders, chats, groups] = await Promise.all([
      api<QuietNotice[]>('/reader/social/reminders'), api<Chat[]>('/reader/social/chats'),
      api<GroupNotification[]>('/reader/groups/notifications'),
    ])
    if (session.value?.role === 'READER' && session.value.readerId === readerId) { syncInbox(reminders, chats); inboxGroups.value = groups }
  } catch { /* Retain messages during a temporary connection interruption. */ }
}
