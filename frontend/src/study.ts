import { today, type Slot } from './api'
export interface Busy { weekday: number; startMinute: number; endMinute: number; kind: 'COURSE' | 'PERSONAL'; label: string }
export interface StudyProfile { publicId: string | null; nickname: string; goals: string[]; venueSlugs: string[]; discoverable: boolean; weekStart: string | null; dayStart: number; dayEnd: number; busy: Busy[] }
export interface Candidate { publicId: string; nickname: string; goals: string[]; reasons: string[]; common: Slot[]; chatId: string | null; chatStatus: string | null }
export interface GroupMember { publicId: string; nickname: string; state: 'PENDING' | 'JOINED'; mine: boolean; confirmed: boolean; timetableReady: boolean; hasReservation: boolean; enabled: boolean; requested: boolean; timeConfirmed: boolean }
export interface Assignment extends Slot { publicId: string; nickname: string; seatId: number; seatLabel: string; slug: string; venueName: string }
export interface Recruitment { description: string; startsAt: string; endsAt: string; capacity: number; state: 'OPEN' | 'PAUSED'; version: number }
export interface RecruitCard extends Omit<Recruitment, 'state'> { id: string; title: string; goal: string; joined: number; state: 'OPEN' | 'PAUSED' | 'FULL' | 'CLOSED'; nickname: string; owner: boolean; membership: string; available: boolean; scheduleMatches: boolean; scheduleWarnings: string[] }
export const recruitStates = { OPEN: '招募中', PAUSED: '已暂停招募', FULL: '人数已满', CLOSED: '招募已结束' }
export interface StudyGroup { id: string; title: string; state: 'DRAFT' | 'CONFIRMING' | 'BOOKED' | 'CLOSED'; version: number; expiresAt: string | null; notice: string; owner: boolean; joinToken: string | null; members: GroupMember[]; common: Slot[]; assignments: Assignment[]; activity: GroupActivity; kind: 'PARTNER' | 'FRIENDS'; recruitment: Recruitment | null; scheduleWarnings: string[] }
export interface GroupPlan extends Slot { slug: string; venueName: string; seatIds: number[]; seatLabels: string[]; placement: string; distance: number }
export interface GroupNotification { id: number; groupId: string; body: string; seen: boolean; createdAt: string }
export const groupStates = { DRAFT: '约时间与安排活动', CONFIRMING: '等待确认座位', BOOKED: '整组预约成功', CLOSED: '已关闭' }
export const weekdays = ['周一', '周二', '周三', '周四', '周五', '周六', '周日']
export function currentWeek() { const date = new Date(today() + 'T00:00:00Z'); date.setUTCDate(date.getUTCDate() - (date.getUTCDay() + 6) % 7); return date.toISOString().slice(0, 10) }
export function minuteText(minute: number) { return String(Math.floor(minute / 60)).padStart(2, '0') + ':' + String(minute % 60).padStart(2, '0') }
export function parseMinute(value: string) { const [h, m] = value.split(':').map(Number); return h! * 60 + m! }

export interface GroupActivity { goal: string; durationMinutes: number; weekStart: string; state: 'DRAFT' | 'PROPOSED' | 'CONFIRMED' | 'CANCELLED'; version: number; startsAt: string | null; endsAt: string | null; conflict: boolean }
export interface ActivityArrangement extends Slot { id: string; title: string; state: 'CONFIRMED' | 'CANCELLED'; conflict: boolean }
export function nextWeek() { return new Date(Date.parse(currentWeek() + 'T00:00:00Z') + 7 * 86400000).toISOString().slice(0, 10) }
