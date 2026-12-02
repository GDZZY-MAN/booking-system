<script setup lang="ts">
import { nextTick, ref } from 'vue'
import { useRouter } from 'vue-router'
import { api, message } from '../../api'
import { setSession } from '../../session'
const props = defineProps<{ username: string }>()
type Account = { username: string; role: string; enabled: boolean; shopName: string }
type Page = { items: Account[]; total: number; page: number; pageSize: number }
const roles: Record<string, string> = { READER: '学生', OWNER: '商家', EMPLOYEE: '员工', ADMIN: '平台管理员' }
const router = useRouter()
const data = ref<Page>({ items: [], total: 0, page: 1, pageSize: 20 })
const query = ref(''), role = ref(''), status = ref(''), page = ref(1)
const loading = ref(false), busy = ref(false), error = ref(''), notice = ref('')
const target = ref<Account>(), password = ref(''), confirmation = ref('')
const deleteTarget = ref<Account>(), deleteConfirmation = ref('')
const passwordField = ref<HTMLInputElement>()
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
  } catch (issue) { if (version === request) error.value = message(issue) }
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
async function removeAccount() {
  const row = deleteTarget.value
  if (!row || busy.value || deleteConfirmation.value !== row.username) return
  busy.value = true; error.value = ''; notice.value = ''
  try {
    await api(path(row), 'DELETE', { confirmation: deleteConfirmation.value })
    if (target.value?.username === row.username && target.value?.role === row.role) target.value = undefined
    deleteTarget.value = undefined; deleteConfirmation.value = ''
    await load(); notice.value = '账号“' + row.username + '”已删除。'
  } catch (issue) { error.value = message(issue) }
  finally { busy.value = false }
}
async function select(row: Account) {
  target.value = row; password.value = ''; confirmation.value = ''; error.value = ''; notice.value = ''
  await nextTick()
  passwordField.value?.focus()
}
async function resetPassword() {
  if (!target.value || busy.value) return
  if (password.value !== confirmation.value) { error.value = '两次输入的新密码不一致。'; return }
  busy.value = true; error.value = ''; notice.value = ''
  try {
    await api(path(target.value) + '/password', 'POST', { password: password.value })
    notice.value = '账号“' + target.value.username + '”的密码已重置，旧登录已失效。'
    target.value = undefined; password.value = ''; confirmation.value = ''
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
    <section class="panel"><h2>账号管理</h2>
      <p class="muted">学生、商家、员工与平台管理员分别管理。停用账号不等于下架店铺，也不会自动取消已有预约。</p>
      <form class="account-search" @submit.prevent="load(true)">
        <label>查找账号<input v-model.trim="query" type="search" maxlength="80" placeholder="输入用户名" /></label>
        <label>账号角色<select v-model="role"><option value="">全部角色</option><option v-for="(label, key) in roles" :key="key" :value="key">{{ label }}</option></select></label>
        <label>账号状态<select v-model="status"><option value="">全部状态</option><option value="true">正常</option><option value="false">已停用</option></select></label>
        <button class="button button-dark" :disabled="loading || busy">查询</button>
      </form>
      <p v-if="loading" role="status">正在查询账号…</p><p v-if="error" class="notice error" role="alert">{{ error }}</p><p v-if="notice" class="notice success" role="status">{{ notice }}</p>
      <p v-if="!loading && !data.items.length" class="muted">没有符合条件的账号。</p>
      <ul class="data-list"><li v-for="row in data.items" :key="row.role + '/' + row.username">
        <div><strong>{{ row.username }}</strong><small>{{ roles[row.role] }}{{ row.shopName ? ' · ' + row.shopName : '' }}{{ self(row) ? ' · 当前账号' : '' }}</small></div>
        <span class="status" :class="{ live: row.enabled }">{{ row.enabled ? '正常' : '已停用' }}</span>
        <div v-if="!self(row)" class="actions"><button class="button button-small" :disabled="busy || loading" @click="changeStatus(row)">{{ row.enabled ? '停用账号' : '恢复账号' }}</button><button class="button button-small" :disabled="busy" @click="select(row)">重置密码</button><details><summary class="text-button">更多操作</summary><button class="button button-small" :disabled="busy" @click="deleteTarget = row; deleteConfirmation = ''; error = ''">删除账号</button></details></div>
      </li></ul>
      <div class="actions"><button class="button button-small" :disabled="page <= 1 || loading || busy" @click="page--; load()">上一页</button><span>第 {{ data.page }} 页 · 共 {{ data.total }} 个账号</span><button class="button button-small" :disabled="page * data.pageSize >= data.total || loading || busy" @click="page++; load()">下一页</button></div>
      <form v-if="deleteTarget" class="form-stack notice" @submit.prevent="removeAccount">
        <h3>删除{{ roles[deleteTarget.role] }}账号：{{ deleteTarget.username }}</h3>
        <p>删除后无法登录，操作不能撤销。有关联预约、课表或活动的账号会被拒绝删除；商家须先处理关联店铺。需要暂时限制登录时，请使用停用账号。</p>
        <label>输入完整账号名称确认<input v-model="deleteConfirmation" required autocomplete="off" :disabled="busy" /></label>
        <div class="actions"><button class="button button-dark" :disabled="busy || deleteConfirmation !== deleteTarget.username">确认删除账号</button><button type="button" class="button" :disabled="busy" @click="deleteTarget = undefined; deleteConfirmation = ''">取消</button></div>
      </form>
      <form v-if="target" class="form-stack notice" @submit.prevent="resetPassword"><h3>重置 {{ roles[target.role] }}账号：{{ target.username }}</h3>
        <p class="muted">保存后该账号的旧登录会失效。请将新密码单独告知账号使用者。</p>
        <label>新密码<input ref="passwordField" v-model="password" type="password" required minlength="8" maxlength="72" autocomplete="new-password" /></label>
        <label>确认新密码<input v-model="confirmation" type="password" required minlength="8" maxlength="72" autocomplete="new-password" /></label>
        <div class="actions"><button class="button button-dark" :disabled="busy">确认重置</button><button type="button" class="button" :disabled="busy" @click="target = undefined; password = ''; confirmation = ''">取消</button></div>
      </form>
    </section>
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
@media (max-width: 900px) { .account-search { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
@media (max-width: 420px) { .account-search { grid-template-columns: minmax(0, 1fr); } }
</style>
