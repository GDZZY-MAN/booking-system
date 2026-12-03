import type { StudyProfile } from './study'

export type AgendaKind = 'seat' | 'service' | 'activity' | 'course' | 'personal'
export const agendaLabels: Record<AgendaKind, string> = { seat: '座位预约', service: '服务预约', activity: '组队活动', course: '课程', personal: '私人安排' }
export function weekDates(week: string) {
  return Array.from({ length: 7 }, (_, i) => new Date(Date.parse(week + 'T00:00:00Z') + i * 86400000).toISOString().slice(0, 10))
}
export function courseTone(label: string) {
  return [...label.trim()].reduce((hash, c) => (hash * 31 + c.codePointAt(0)!) >>> 0, 0) % 6
}
export function scheduleEntries(profile: StudyProfile, week: string, now: number) {
  if (profile.weekStart !== week) return []
  const dates = weekDates(week)
  return profile.busy.map((row, index) => {
    const midnight = Date.parse(dates[row.weekday - 1] + 'T00:00:00+08:00')
    const startsAt = new Date(midnight + row.startMinute * 60000).toISOString()
    const endsAt = new Date(midnight + row.endMinute * 60000).toISOString()
    const end = Date.parse(endsAt)
    return { id: week + '-' + index, kind: row.kind === 'COURSE' ? 'course' as const : 'personal' as const, row, index, week,
      startsAt, endsAt, title: row.label, detail: '来自我的课表 · 仅自己可见',
      status: end <= now ? '已结束' : Date.parse(startsAt) <= now ? '正在进行' : '待开始', live: end > now }
  })
}
export function overlaps(a: { startsAt: string; endsAt: string }, b: { startsAt: string; endsAt: string }) {
  return Date.parse(a.startsAt) < Date.parse(b.endsAt) && Date.parse(b.startsAt) < Date.parse(a.endsAt)
}
