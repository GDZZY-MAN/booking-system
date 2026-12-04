<script setup lang="ts">
import { nextTick, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ApiError, api, message } from '../../api'
import { setSession } from '../../session'
import { useMobile } from '../../mobile'
import ActionMenu from '../../components/ActionMenu.vue'
const mobile = useMobile()
const props = defineProps<{ username: string }>()
type Account = { username: string; role: string; enabled: boolean; shopName: string }
type Page = { items: Account[]; total: number; page: number; pageSize: number }
const roles: Record<string, string> = { READER: '学生', ADMIN: '平台管理员' }
const router = useRouter()
const data = ref<Page>({ items: [], total: 0, page: 1, pageSize: 20 })
const query = ref(''), role = ref(''), status = ref(''), page = ref(1)
const loading = ref(false), busy = ref(false), error = ref(''), notice = ref('')
const target = ref<Account>(), password = ref(''), confirmation = ref('')
const deleteTarget = ref<Account>(), deleteConfirmation = ref('')
const deleteDialog = ref<HTMLDialogElement>(), deleteField = ref<HTMLInputElement>()
const deleteError = ref(''), noticeField = ref<HTMLParagraphElement>()
const passwordField = ref<HTMLInputElement>()
const resetPanel = ref<HTMLDialogElement | HTMLDivElement>()
let resetTrigger: HTMLElement | null = null
const oldPassword = ref(''), newPassword = ref(''), confirmOwn = ref(''), ownError = ref('')
let request = 0
const self = (row: Account) => row.role === 'ADMIN' && row.username === props.username
const path = (row: Account) => '/admin/accounts/' + row.role + '/' + encodeURIComponent(row.username)
async function load(reset = false) {
  if (reset) page.value = 1
  const version = ++request
  loading.value = true; error.value = ''
  try {
    const params = new URLSearchParams({ q: query.value, role: role.value, page: String(page.value) })
    if (status.value) params.set('enabled', status.value)
    const result = await api<Page>('/admin/accounts?' + params)
    if (version !== request) return
    data.value = result
    if (!result.items.length && page.value > 1) { page.value = Math.max(1, Math.ceil(result.total / result.pageSize)); await load() }
  } catch (issue) {
    if (version !== request) return
    if (issue instanceof ApiError && issue.status === 401) {
      setSession(null)
      await router.replace('/admin/login')
    } else error.value = message(issue)
  }
  finally { if (version === request) loading.value = false }
}
async function changeStatus(row: Account) {
  if (busy.value || self(row)) return
  if (!confirm((row.enabled ? '停用' : '恢复') + ' ' + roles[row.role] + '账号“' + row.username + '”？' + (row.enabled ? '旧登录会失效，已有预约不会自动取消。' : '恢复后需要重新登录。'))) return
  busy.value = true; notice.value = ''; error.value = ''
  try {
    await api(path(row) + '/status', 'PUT', { enabled: !row.enabled })
    notice.value = '账号“' + row.username + '”已' + (row.enabled ? '停用。' : '恢复。')
    await load()
  } catch (issue) { error.value = message(issue) }
  finally { busy.value = false }
}
async function openDelete(row: Account, event: MouseEvent) {
  if (busy.value || loading.value || self(row)) return
  const menu = (event.currentTarget as HTMLElement | null)?.closest('details')
  if (menu) { menu.open = false; menu.querySelector('summary')?.focus() }
  deleteTarget.value = row; deleteConfirmation.value = ''; deleteError.value = ''; error.value = ''; notice.value = ''
  await nextTick()
  deleteDialog.value?.showModal()
  deleteField.value?.focus()
}
function closeDelete() {
  if (!busy.value) deleteDialog.value?.close()
}
function clearDelete() {
  deleteTarget.value = undefined; deleteConfirmation.value = ''; deleteError.value = ''
}
async function removeAccount() {
  const row = deleteTarget.value
  if (!row || busy.value || deleteConfirmation.value !== row.username) return
  busy.value = true; deleteError.value = ''; notice.value = ''
  try {
    await api(path(row), 'DELETE', { confirmation: deleteConfirmation.value })
    if (target.value?.username === row.username && target.value?.role === row.role) target.value = undefined
    deleteDialog.value?.close()
    await load(); notice.value = '账号“' + row.username + '”已删除。'
    await nextTick()
    noticeField.value?.focus()
  } catch (issue) { deleteError.value = message(issue) }
  finally { busy.value = false }
}
async function select(row: Account) {
  if (busy.value || loading.value) return
  const active = document.activeElement as HTMLElement | null
  resetTrigger = active?.closest('details')?.querySelector('summary') ?? active
  target.value = row; password.value = ''; confirmation.value = ''; error.value = ''; notice.value = ''
  await nextTick()
  showReset()
  passwordField.value?.focus()
}
function showReset() {
  if (resetPanel.value instanceof HTMLDialogElement && !resetPanel.value.open) resetPanel.value.showModal()
}
async function closeReset() {
  if (busy.value) return
  if (resetPanel.value instanceof HTMLDialogElement) resetPanel.value.close()
  target.value = undefined
  password.value = confirmation.value = ''
  error.value = ''
  await nextTick()
  if (resetTrigger?.isConnected) resetTrigger.focus({ preventScroll: true })
}
watch(mobile, async () => {
  if (!target.value) return
  await nextTick()
  showReset()
})
async function resetPassword() {
  if (!target.value || busy.value) return
  if (password.value !== confirmation.value) { error.value = '两次输入的新密码不一致。'; return }
  busy.value = true; error.value = ''; notice.value = ''
  try {
    await api(path(target.value) + '/password', 'POST', { password: password.value })
    notice.value = '账号“' + target.value.username + '”的密码已重置，旧登录已失效。'
    busy.value = false
    await closeReset()
  } catch (issue) { error.value = message(issue) }
  finally { busy.value = false }
}
async function changeOwn() {
  if (busy.value) return
  if (newPassword.value !== confirmOwn.value) { ownError.value = '两次输入的新密码不一致。'; return }
  busy.value = true; ownError.value = ''
  try {
    await api('/admin/password', 'POST', { oldPassword: oldPassword.value, newPassword: newPassword.value })
    oldPassword.value = ''; newPassword.value = ''; confirmOwn.value = ''
    setSession(null)
    await router.replace('/admin/login?changed=1')
  } catch (issue) { ownError.value = message(issue) }
  finally { busy.value = false }
}
void load()
</script>
<template>
  <div class="workspace-stack account-management">
    <section class="panel account-directory"><h2 v-if="!mobile">账号管理</h2>
      <p v-if="!mobile" class="muted">管理学生与平台管理员账号。停用后旧登录会失效，已有预约保留。</p>
      <form class="account-search" @submit.prevent="load(true)">
        <label><span :class="{ 'sr-only': mobile }">查找账号</span><input v-model.trim="query" type="search" maxlength="80" placeholder="输入用户名" /></label>
        <label><span :class="{ 'sr-only': mobile }">账号角色</span><select v-model="role" aria-label="账号角色" @change="mobile && load(true)"><option value="">全部角色</option><option v-for="(label, key) in roles" :key="key" :value="key">{{ label }}</option></select></label>
        <label><span :class="{ 'sr-only': mobile }">账号状态</span><select v-model="status" aria-label="账号状态" @change="mobile && load(true)"><option value="">全部状态</option><option value="true">正常</option><option value="false">已停用</option></select></label>
        <button class="button button-dark" :disabled="loading || busy">查询</button>
      </form>
      <p v-if="loading" role="status">正在查询账号…</p><p v-if="error && (!mobile || !target)" class="notice error" role="alert">{{ error }}</p><p v-if="notice" ref="noticeField" class="notice success" role="status" tabindex="-1">{{ notice }}</p>
      <p v-if="!loading && !error && !data.items.length" class="muted">没有符合条件的账号。</p>
      <p v-if="mobile && !error && data.total" class="account-count" role="status">共 {{ data.total }} 个账号</p>
      <ul class="data-list account-list" :aria-busy="loading"><li v-for="row in data.items" :key="row.role + '/' + row.username">
        <div><strong>{{ row.username }}</strong><small>{{ roles[row.role] }}{{ row.shopName ? ' · ' + row.shopName : '' }}{{ self(row) ? ' · 当前账号' : '' }}</small></div>
        <span class="status" :class="{ live: row.enabled }">{{ row.enabled ? '正常' : '已停用' }}</span>
        <div v-if="!self(row)" class="actions">
          <ActionMenu v-if="mobile" label="管理">
            <button type="button" :disabled="busy || loading" @click="changeStatus(row)">{{ row.enabled ? '停用账号' : '恢复账号' }}</button>
            <button type="button" :disabled="busy || loading" @click="select(row)">重置密码</button>
            <button type="button" class="danger-link" :disabled="busy || loading" @click="openDelete(row, $event)">删除账号</button>
          </ActionMenu>
          <template v-else><button class="button button-small" :disabled="busy || loading" @click="changeStatus(row)">{{ row.enabled ? '停用账号' : '恢复账号' }}</button><button class="button button-small" :disabled="busy" @click="select(row)">重置密码</button><details><summary class="text-button">更多操作</summary><button type="button" class="button button-small" :disabled="busy || loading" @click="openDelete(row, $event)">删除账号</button></details></template>
        </div>
      </li></ul>
      <div v-if="!error && data.total" class="actions account-pagination"><button class="button button-small" :disabled="page <= 1 || loading || busy" @click="page--; load()">上一页</button><span>{{ mobile ? data.page + ' / ' + Math.ceil(data.total / data.pageSize) : '第 ' + data.page + ' 页 · 共 ' + data.total + ' 个账号' }}</span><button class="button button-small" :disabled="page * data.pageSize >= data.total || loading || busy" @click="page++; load()">下一页</button></div>
      <component :is="mobile ? 'dialog' : 'div'" v-if="target" ref="resetPanel" :class="{ 'account-reset-dialog': mobile }" aria-labelledby="account-reset-title" @cancel.prevent="closeReset">
      <form class="form-stack notice" @submit.prevent="resetPassword"><h3 id="account-reset-title">重置密码 · {{ target.username }}</h3>
        <p class="muted">保存后该账号的旧登录会失效。请将新密码单独告知账号使用者。</p>
        <p v-if="mobile && error" class="notice error" role="alert">{{ error }}</p>
        <label>新密码<input ref="passwordField" v-model="password" type="password" required minlength="8" maxlength="72" autocomplete="new-password" /></label>
        <label>确认新密码<input v-model="confirmation" type="password" required minlength="8" maxlength="72" autocomplete="new-password" /></label>
        <div class="actions"><button class="button button-dark" :disabled="busy">确认重置</button><button type="button" class="button" :disabled="busy" @click="closeReset">取消</button></div>
      </form>
      </component>
    </section>
    <dialog ref="deleteDialog" class="account-delete-dialog" aria-labelledby="account-delete-title" aria-describedby="account-delete-description" @cancel.prevent="closeDelete" @close="clearDelete">
      <form v-if="deleteTarget" class="form-stack" :aria-busy="busy" @submit.prevent="removeAccount">
        <h2 id="account-delete-title">删除{{ roles[deleteTarget.role] }}账号：{{ deleteTarget.username }}</h2>
        <p id="account-delete-description">删除后无法登录，操作不能撤销。有关联预约、课表或活动的账号会被拒绝删除。需要暂时限制登录时，请使用停用账号。</p>
        <label>输入完整账号名称确认<input ref="deleteField" v-model="deleteConfirmation" required autocomplete="off" :disabled="busy" /></label>
        <p v-if="deleteError" class="notice error" role="alert">{{ deleteError }}</p>
        <div class="actions"><button type="submit" class="button button-dark" :disabled="busy || deleteConfirmation !== deleteTarget.username">{{ busy ? '正在删除…' : '确认删除账号' }}</button><button type="button" class="button" :disabled="busy" @click="closeDelete">取消</button></div>
      </form>
    </dialog>
    <details class="panel compact-details"><summary>修改我的管理员密码</summary>
      <form class="form-stack account-own-password" @submit.prevent="changeOwn">
        <p class="muted">当前账号：{{ username }}。修改成功后需要重新登录，建议使用至少12位的独立密码。</p>
        <label>原密码<input v-model="oldPassword" type="password" required minlength="8" maxlength="72" autocomplete="current-password" /></label>
        <label>我的新密码<input v-model="newPassword" type="password" required minlength="8" maxlength="72" autocomplete="new-password" /></label>
        <label>再次确认密码<input v-model="confirmOwn" type="password" required minlength="8" maxlength="72" autocomplete="new-password" /></label>
        <p v-if="ownError" class="notice error" role="alert">{{ ownError }}</p><button class="button button-dark" :disabled="busy">修改密码并重新登录</button>
      </form>
    </details>
  </div>
</template>
<style scoped>
.account-search { display: grid; grid-template-columns: minmax(140px, 2fr) repeat(2, minmax(100px, 1fr)) auto; align-items: end; gap: 12px; }
.account-own-password { margin-top: 18px; max-width: 480px; }
.account-delete-dialog { width: min(520px, calc(100% - 32px)); max-height: calc(100dvh - 32px); overflow: auto; margin: auto; padding: 26px; border: 1px solid var(--line); border-radius: 18px; background: var(--white, var(--paper)); color: var(--ink); box-shadow: var(--shadow-overlay, 0 20px 60px #17161d30); }
.account-delete-dialog::backdrop { background: var(--night-accent-surface-50, #14293d80); }
.account-delete-dialog h2 { margin: 0; font-size: 21px; overflow-wrap: anywhere; }
.account-delete-dialog p { line-height: 1.8; }
.account-delete-dialog input { min-width: 0; width: 100%; }
@media (max-width: 420px) { .account-delete-dialog { padding: 20px; } }
@media (max-width: 900px) { .account-search { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
@media (max-width: 420px) { .account-search { grid-template-columns: minmax(0, 1fr); } }
@media (max-width: 760px) {
  .account-management > .account-directory { padding: 0; border: 0; border-radius: 0; background: transparent; box-shadow: none; }
  .account-search { grid-template-columns: repeat(4,minmax(0,1fr)); grid-template-areas: "search search search submit" "role role status status"; gap: 8px; margin-bottom: 14px; }
  .account-search label { display: grid; min-width: 0; }
  .account-search label:first-child { grid-area: search; }
  .account-search label:nth-child(2) { grid-area: role; }
  .account-search label:nth-child(3) { grid-area: status; }
  .account-search > button { grid-area: submit; min-height: 48px; padding-inline: 5px; }
  .account-count { margin: 0 0 9px; color: var(--muted); font-size: .8rem; }
  .account-list { display: grid; grid-template-columns: repeat(2,minmax(0,1fr)); gap: 9px; margin: 0; }
  .account-list > li { position: relative; display: flex; flex-direction: column; align-items: stretch; gap: 8px; min-width: 0; min-height: 136px; padding: 12px; border: 1px solid var(--line); border-radius: 14px; background: var(--white); }
  .account-list > li:has(details[open]) { z-index: 10; }
  .account-list > li > div:first-child { flex: none; min-width: 0; }
  .account-list strong { display: -webkit-box; -webkit-box-orient: vertical; -webkit-line-clamp: 2; overflow: hidden; overflow-wrap: anywhere; font-size: .97rem; line-height: 1.4; }
  .account-list small { margin-top: 3px; font-size: .75rem; line-height: 1.5; }
  .account-list .status { align-self: flex-start; padding: 2px 7px; font-size: .72rem; font-weight: 500; }
  .account-list .actions { display: block; width: 100%; margin-top: auto; }
  .account-list :deep(.action-menu) { width: 100%; }
  .account-list :deep(.action-menu > summary) { width: 100%; min-height: 44px; padding: 7px 10px; background: var(--surface); }
  .account-list :deep(.action-menu-content) { right: 0; width: 12rem; max-width: calc(100vw - 32px); }
  .account-list > li:nth-child(odd) :deep(.action-menu-content) { left: 0; right: auto; }
  .account-list :deep(.action-menu-content button) { width: 100%; text-align: start; }
  .account-pagination { display: flex; flex-wrap: nowrap; justify-content: space-between; gap: 6px; margin-top: 14px; }
  .account-pagination > span { color: var(--muted); font-size: .8rem; white-space: nowrap; font-variant-numeric: tabular-nums; }
  .account-reset-dialog { position: fixed; inset: auto 0 0; width: min(100%,42rem); max-width: 100%; max-height: 90dvh; margin: 0 auto; padding: 20px 20px max(20px,env(safe-area-inset-bottom)); box-sizing: border-box; overflow-y: auto; overscroll-behavior: contain; border: 1px solid var(--line); border-bottom: 0; border-radius: 22px 22px 0 0; background: var(--white); color: var(--ink); }
  .account-reset-dialog::backdrop { background: rgb(15 17 25 / .36); }
  .account-reset-dialog > form { margin: 0; padding: 0; border: 0; background: transparent; }
  .account-reset-dialog h3 { margin: 0; overflow-wrap: anywhere; }
  .account-reset-dialog .actions > button { flex: 1; }
  :global(html:has(.account-reset-dialog[open])) { overflow: hidden; }
}
</style>
