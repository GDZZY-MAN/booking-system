export interface Viewer { shopId: number; employeeId: number | null; username: string; role: 'READER' | 'ADMIN'; readerId: number | null }
export function workspaceFor(role: Viewer['role']): string {
  return { READER: '/reader', ADMIN: '/admin' }[role]
}
export function readerDestination(value: unknown): string {
  if (typeof value !== 'string' || !value.startsWith('/') || value.startsWith('//')) return '/reader'
  try {
    const url = new URL(value, location.origin)
    const allowed = /^\/library\/[a-z0-9-]+$/.test(url.pathname)
      || ['/reader/study', '/reader/messages', '/reader/timetable'].includes(url.pathname)
      || /^\/reader\/groups\/[a-f0-9-]{36}$/.test(url.pathname)
      || /^\/reader\/recruitments\/[a-f0-9-]{36}$/.test(url.pathname)
    return url.origin === location.origin && allowed ? url.pathname + url.search : '/reader'
  } catch { return '/reader' }
}
export interface Shop { id: number; slug: string; name: string; description: string; published: boolean; resourceKind: 'CAMPUS'; setupComplete: boolean }
export interface Slot { startsAt: string; endsAt: string }
interface Csrf { token: string; headerName: string }

export class ApiError extends Error {
  constructor(readonly status: number, readonly code: string, message: string) {
    super(message)
  }
}

let csrfRequest: Promise<Csrf> | undefined

// randomUUID requires HTTPS; getRandomValues also works for local HTTP phone previews.
export function newRequestKey(): string {
  if (typeof crypto.randomUUID === 'function') return crypto.randomUUID()
  const bytes = crypto.getRandomValues(new Uint8Array(16))
  bytes[6] = (bytes[6] & 0x0f) | 0x40
  bytes[8] = (bytes[8] & 0x3f) | 0x80
  const hex = Array.from(bytes, byte => byte.toString(16).padStart(2, '0')).join('')
  return [hex.slice(0, 8), hex.slice(8, 12), hex.slice(12, 16), hex.slice(16, 20), hex.slice(20)].join('-')
}

export async function api<T>(path: string, method = 'GET', body?: unknown, timeoutMs = 12000): Promise<T> {
  try {
    const headers = new Headers({ Accept: 'application/json' })
    if (body !== undefined) headers.set('Content-Type', 'application/json')
    if (method !== 'GET') {
      const csrf = await (csrfRequest ??= api<Csrf>('/auth/csrf').catch(error => {
        csrfRequest = undefined
        throw error
      }))
      headers.set(csrf.headerName, csrf.token)
    }
    const response = await fetch('/api/v1' + path, {
      method, headers, body: body === undefined ? undefined : JSON.stringify(body),
      cache: 'no-store', signal: AbortSignal.timeout(timeoutMs),
    })
    if (!response.ok) {
      if (response.status === 401 || response.status === 403) csrfRequest = undefined
      const details = await response.json().catch(() => null)
      throw new ApiError(response.status, details?.code ?? 'HTTP_ERROR',
        details?.message ?? '服务暂时无法响应，请稍后重试。')
    }
    if (method === 'POST' && (path.startsWith('/auth/') || path === '/admin/password')) csrfRequest = undefined
    if (response.status === 204) return undefined as T
    // Several successful command endpoints return 200 with no response body.
    const payload = await response.text()
    if (!payload.trim()) return undefined as T
    try { return JSON.parse(payload) as T }
    catch { throw new ApiError(response.status, 'INVALID_RESPONSE', '服务返回的数据格式异常，请稍后重试。') }
  } catch (error) {
    if (error instanceof ApiError) throw error
    throw new ApiError(0, 'NETWORK_ERROR', '连接中断或超时，请检查网络后重试。')
  }
}

export function message(error: unknown): string {
  return error instanceof Error ? error.message : '操作失败，请重试。'
}

const localDay = new Intl.DateTimeFormat('sv-SE', {
  timeZone: 'Asia/Shanghai', year: 'numeric', month: '2-digit', day: '2-digit',
})
const localTime = new Intl.DateTimeFormat('zh-CN', {
  timeZone: 'Asia/Shanghai', hour: '2-digit', minute: '2-digit', hourCycle: 'h23',
})
export function today(offset = 0): string {
  return localDay.format(Date.now() + offset * 86_400_000)
}
export function dayOf(value: string): string { return localDay.format(new Date(value)) }
export function timeOf(value: string): string { return localTime.format(new Date(value)) }
export function timeRange(slot: Slot): string { return timeOf(slot.startsAt) + '–' + timeOf(slot.endsAt) }
