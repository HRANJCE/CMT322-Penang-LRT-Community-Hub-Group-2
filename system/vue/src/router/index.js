import { createRouter, createWebHistory } from 'vue-router';
import { ElMessage } from 'element-plus';
import { t } from '@/i18n/index.js';
import { getSessionUser } from '@/utils/authSession.js';

const routes = [
  { path: '/', redirect: '/front/home' },
  {
    path: '/front', component: () => import('@/views/Front.vue'), redirect: '/front/home', children: [
      { path: 'home', component: () => import('@/views/front/Home.vue') },
      { path: 'events', component: () => import('@/views/front/Events.vue') },
      { path: 'construction', component: () => import('@/views/front/Construction.vue') },
      { path: 'feedback', component: () => import('@/views/front/Feedback.vue') },
      { path: 'my-feedback', meta: { requiresUser: true }, component: () => import('@/views/front/MyFeedback.vue') },
      { path: 'person', meta: { requiresUser: true }, component: () => import('@/views/front/Person.vue'), children: [
        { path: '', component: () => import('@/components/ProfileForm.vue') },
        { path: 'activities', component: () => import('@/views/front/MyEvents.vue') }
      ] },
      { path: 'password', meta: { requiresUser: true }, component: () => import('@/views/front/Password.vue') }
    ]
  },
  {
    path: '/manager', component: () => import('@/views/Manager.vue'), redirect: '/manager/home', meta: { requiresStaff: true }, children: [
      { path: 'home', meta: { name: 'Dashboard' }, component: () => import('@/views/manager/Home.vue') },
      { path: 'feedback', meta: { name: 'Community Feedback' }, component: () => import('@/views/manager/Feedback.vue') },
      { path: 'construction', meta: { name: 'Construction Updates', requiresAdmin: true }, component: () => import('@/views/manager/Construction.vue') },
      { path: 'events', meta: { name: 'Event management', requiresAdmin: true }, component: () => import('@/views/manager/Events.vue') },
      { path: 'attendance', meta: { name: 'Event attendance' }, component: () => import('@/views/manager/EventAttendance.vue') },
      { path: 'event-logistics', meta: { name: 'Event logistics' }, component: () => import('@/views/manager/EventLogistics.vue') },
      { path: 'notice', meta: { name: 'Announcements', requiresAdmin: true }, component: () => import('@/views/manager/Notice.vue') },
      { path: 'admin', meta: { name: 'Administrators', requiresAdmin: true }, component: () => import('@/views/manager/Admin.vue') },
      { path: 'staff', meta: { name: 'Staff management', requiresAdmin: true }, component: () => import('@/views/manager/Staff.vue') },
      { path: 'audit', meta: { name: 'Audit log', requiresAdmin: true }, component: () => import('@/views/manager/Audit.vue') },
      { path: 'person', meta: { name: 'Profile' }, component: () => import('@/views/manager/Person.vue') },
      { path: 'password', meta: { name: 'Change Password' }, component: () => import('@/views/manager/Password.vue') }
    ]
  },
  { path: '/login', component: () => import('@/views/Login.vue') },
  { path: '/register', component: () => import('@/views/Register.vue') },
  { path: '/forgot-password', component: () => import('@/views/ForgotPassword.vue') },
  { path: '/reset-password', component: () => import('@/views/ResetPassword.vue') },
  { path: '/404', component: () => import('@/views/404.vue') },
  { path: '/:pathMatch(.*)*', redirect: '/404' }
];
const router = createRouter({ history: createWebHistory(import.meta.env.BASE_URL), routes });
router.beforeEach(to => {
  const user = getSessionUser();
  if (to.matched.some(r => r.meta.requiresAdmin) && (!user.token || user.role !== 'ADMIN'))
    return '/login';
  if (to.matched.some(r => r.meta.requiresStaff) && (!user.token || !['ADMIN', 'STAFF'].includes(user.role)))
    return '/login';
  if (to.matched.some(r => r.meta.requiresUser) && (!user.token || user.role !== 'USER'))
    return '/login';
});
// A tab can still reference the previous release's hashed lazy-loaded chunks.
let lastChunkWarning = 0;
function reportChunkLoadFailure() {
  if (Date.now() - lastChunkWarning < 5000) return;
  lastChunkWarning = Date.now();
  ElMessage.error(t('Page files may have changed after deployment or failed to load. Save any unsent work and refresh the page.'));
}
router.onError(error => {
  if (/Failed to fetch dynamically imported module|Importing a module script failed|error loading dynamically imported module|Loading chunk .* failed|Unable to preload CSS/i.test(String(error?.message)))
    reportChunkLoadFailure();
});
window.addEventListener('vite:preloadError', reportChunkLoadFailure);
export default router;
