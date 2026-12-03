import { createApp } from 'vue'
import { createRouter, createWebHistory } from 'vue-router'
import App from './App.vue'
import { discardUnrelatedDraft } from './bookingDraft'
import { installCloudNavigation } from './cloudNavigation'
import './style.css'
import './mobile.css'
import './lumen.css'
import './themes.css'
import './night-surfaces.css'
import './theme-layout.css'
import './scene-layout.css'
import './notebook.css'
import './headerNavigation.css'
import './mobile-density.css'
import { initializeTheme } from './theme'
import { refreshSession, session } from './session'
import { workspaceFor } from './api'

initializeTheme()


declare module 'vue-router' {
  interface RouteMeta {
    background?: 'home' | 'public' | 'detail' | 'workspace'
  }
}

const router = createRouter({
  history: createWebHistory(),
  scrollBehavior: () => ({ top: 0 }),
  routes: [
    { path: '/', component: () => import('./pages/Home.vue'), meta: { background: 'home' } },
    { path: '/welcome', component: () => import('./pages/Welcome.vue'), meta: { background: 'home' } },
    { path: '/login', component: () => import('./pages/Access.vue'), props: { mode: 'login' } },
    { path: '/register', component: () => import('./pages/Access.vue'), props: { mode: 'register' } },
    { path: '/invite', component: () => import('./pages/Access.vue'), props: { mode: 'invite' } },
    { path: '/owner', component: () => import('./pages/Workspace.vue'), props: { role: 'OWNER' }, meta: { background: 'workspace' } },
    { path: '/employee', component: () => import('./pages/Workspace.vue'), props: { role: 'EMPLOYEE' }, meta: { background: 'workspace' } },
    { path: '/s/:slug', component: () => import('./pages/Reserve.vue'), props: true },
    { path: '/libraries', component: () => import('./pages/Libraries.vue'), meta: { background: 'public' } },
    { path: '/services', component: () => import('./pages/Services.vue'), meta: { background: 'public' } },
    { path: '/admin', component: () => import('./pages/Admin.vue'), meta: { background: 'workspace' } },
    { path: '/admin/login', component: () => import('./pages/AdminLogin.vue') },
    { path: '/library-admin', redirect: '/admin?tab=venues' },
    { path: '/library-admin/login', redirect: '/admin/login' },
    { path: '/library-admin/register', redirect: '/admin/login' },
    { path: '/library/:slug', component: () => import('./pages/LibraryReserve.vue'), props: true },
    { path: '/reader', component: () => import('./pages/Reader.vue'), meta: { background: 'public' } },
    { path: '/reader/timetable', component: () => import('./pages/Timetable.vue'), meta: { background: 'public' } },
    { path: '/reader/study', component: () => import('./pages/Study.vue'), meta: { background: 'public' } },
    { path: '/queue/:id', component: () => import('./pages/QueueProgress.vue') },
    { path: '/reader/recruitments/:id', component: () => import('./pages/RecruitmentDetail.vue') },
    { path: '/reader/groups/:id', component: () => import('./pages/StudyGroup.vue') },
    { path: '/reader/messages', component: () => import('./pages/Messages.vue') },
    { path: '/library/:slug/social', component: () => import('./pages/SeatSocial.vue'), props: true },
    { path: '/reader/login', component: () => import('./pages/ReaderAccess.vue'), props: { register: false } },
    { path: '/reader/register', component: () => import('./pages/ReaderAccess.vue'), props: { register: true } },
    { path: '/:pathMatch(.*)*', component: () => import('./pages/Missing.vue') },
  ],
})

// Resolve the server session before rendering campus entry pages.
router.beforeEach(async to => {
  if (to.path === '/reader/study' && to.query.view === 'profile') return { path: '/reader/timetable', query: { week: to.query.week, returnTo: to.query.returnTo }, replace: true }
  await refreshSession()
  const viewer = session.value
  if (!viewer || viewer.role === 'READER') return
  const campusEntry = to.path === '/' || to.path === '/welcome'
  const readerFeature = to.path.startsWith('/reader') && !['/reader/login', '/reader/register'].includes(to.path)
  const personalQueue = to.path.startsWith('/queue/') || to.path.endsWith('/social')
  if (campusEntry || readerFeature || personalQueue) return { path: workspaceFor(viewer.role), replace: true }
})
installCloudNavigation(router)
router.afterEach((to, _from, failure) => { if (!failure) discardUnrelatedDraft(to.path, to.query.next) })
createApp(App).use(router).mount('#app')
