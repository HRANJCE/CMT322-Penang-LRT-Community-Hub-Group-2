<template>
  <div
    class="manager-container"
    :style="{ '--manager-header-height': `${managerHeaderHeight}px` }"
  >
    <header ref="managerHeaderRef" class="manager-header">
      <div class="manager-header-inner">
        <div class="manager-header-left" role="link" tabindex="0" @click="router.push('/manager/home')" @keydown.enter="router.push('/manager/home')">
          <img :src="brandLogo" alt="" class="mgr-mark" aria-hidden="true" />
          <div class="manager-brand-copy">
            <strong>{{ t('LRT Admin') }}</strong>
            <small>{{ t('Penang Mutiara Line') }}</small>
          </div>
        </div>
        <div class="manager-header-center">
          <el-breadcrumb separator="/">
            <el-breadcrumb-item :to="{ path: '/manager/home' }">{{ t('Dashboard') }}</el-breadcrumb-item>
            <el-breadcrumb-item>{{ t(route.meta.name || 'Dashboard') }}</el-breadcrumb-item>
          </el-breadcrumb>
        </div>
        <div class="manager-header-right">
          <LanguageSwitcher />
          <NotificationCenter compact />
          <el-dropdown trigger="click" popper-class="lrt-menu-popper">
            <button type="button" class="manager-user-trigger" :aria-label="t('Account')">
              <span class="manager-user-icon">
                <el-icon>
                  <UserFilled />
                </el-icon>
              </span>
              <span class="manager-user-name">{{ displayName(user) }}</span>
              <el-icon>
                <ArrowDown />
              </el-icon>
            </button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item @click="router.push('/manager/person')">{{ t('My Profile') }}</el-dropdown-item>
                <el-dropdown-item @click="router.push('/manager/password')">{{ t('Change Password') }}</el-dropdown-item>
                <el-dropdown-item @click="router.push('/front/home')">{{ t('Public portal') }}</el-dropdown-item>
                <el-dropdown-item @click="openSeparateLogin">{{ t('Open separate login') }}</el-dropdown-item>
                <el-dropdown-item divided @click="logout">{{ t('Log out') }}</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </div>
    </header>
    <div class="manager-layout">
      <aside class="manager-main-left" :aria-label="t('Pages')">
        <nav class="manager-mobile-navigation">
          <label for="manager-mobile-page">{{ t('Pages') }}</label>
          <select id="manager-mobile-page" :value="route.path" @change="router.push($event.target.value)">
            <option v-for="page in mobilePages" :key="page.path" :value="page.path">{{ t(page.label) }}</option>
          </select>
        </nav>
        <el-menu :default-active="route.path" router>
          <el-menu-item index="/manager/home">
            <el-icon>
              <HomeFilled />
            </el-icon>
            <span class="manager-menu-label">{{ t('Dashboard') }}</span>
          </el-menu-item>
          <el-menu-item v-if="isAdmin" index="/manager/construction">
            <el-icon>
              <Guide />
            </el-icon>
            <span class="manager-menu-label">{{ t('Construction Updates') }}</span>
          </el-menu-item>
          <el-menu-item index="/manager/feedback">
            <el-icon>
              <ChatLineSquare />
            </el-icon>
            <span class="manager-menu-label">{{ t('Feedback Cases') }}</span>
          </el-menu-item>
          <el-menu-item v-if="isAdmin" index="/manager/events">
            <el-icon>
              <Calendar />
            </el-icon>
            <span class="manager-menu-label">{{ t('Event management') }}</span>
          </el-menu-item>
          <el-menu-item index="/manager/event-logistics">
            <el-icon>
              <Tickets />
            </el-icon>
            <span class="manager-menu-label">{{ t('Event logistics') }}</span>
          </el-menu-item>
          <el-menu-item index="/manager/attendance">
            <el-icon><Tickets /></el-icon>
            <span class="manager-menu-label">{{ t('Event attendance') }}</span>
          </el-menu-item>
          <el-menu-item v-if="isAdmin" index="/manager/notice">
            <el-icon>
              <Bell />
            </el-icon>
            <span class="manager-menu-label">{{ t('Announcements') }}</span>
          </el-menu-item>
          <el-menu-item v-if="isAdmin" index="/manager/admin">
            <el-icon>
              <UserFilled />
            </el-icon>
            <span class="manager-menu-label">{{ t('Administrators') }}</span>
          </el-menu-item>
          <el-menu-item v-if="isAdmin" index="/manager/staff">
            <el-icon>
              <User />
            </el-icon>
            <span class="manager-menu-label">{{ t('Staff management') }}</span>
          </el-menu-item>
          <el-menu-item v-if="isAdmin" index="/manager/audit">
            <el-icon>
              <Document />
            </el-icon>
            <span class="manager-menu-label">{{ t('Audit log') }}</span>
          </el-menu-item>
          <el-menu-item index="/manager/person">
            <el-icon>
              <User />
            </el-icon>
            <span class="manager-menu-label">{{ t('My Profile') }}</span>
          </el-menu-item>
          <el-menu-item index="/manager/password">
            <el-icon>
              <Lock />
            </el-icon>
            <span class="manager-menu-label">{{ t('Change Password') }}</span>
          </el-menu-item>
        </el-menu>
      </aside>
      <main class="manager-main-right">
        <RouterView />
      </main>
    </div>
  </div>
</template>
<script setup>
import { ref, computed, onMounted, onUnmounted } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { ArrowDown, HomeFilled, Guide, ChatLineSquare, Bell, UserFilled, User, Lock, Document, Calendar, Tickets } from '@element-plus/icons-vue';
import { t, displayName } from '@/i18n/index.js';
import LanguageSwitcher from '@/components/LanguageSwitcher.vue';
import NotificationCenter from '@/components/NotificationCenter.vue';
import brandLogo from '@/assets/lrt-brand-logo.png';
import { getSessionUser } from '@/utils/authSession.js';
import { logoutSession } from '@/utils/sessionActivity.js';

const route = useRoute();
const router = useRouter();
const user = ref(getSessionUser());
const managerHeaderRef = ref(null);
const managerHeaderHeight = ref(82);

let managerHeaderResizeObserver = null;

function updateManagerHeaderHeight() {
  if (!managerHeaderRef.value) {
    return;
  }

  const height = Math.ceil(managerHeaderRef.value.getBoundingClientRect().height);

  if (height > 0) {
    managerHeaderHeight.value = height;
  }
}

const isAdmin = computed(() => user.value.role === 'ADMIN');
const mobilePages = computed(() => [
  { path: '/manager/home', label: 'Dashboard' },
  { path: '/manager/construction', label: 'Construction Updates', admin: true },
  { path: '/manager/feedback', label: 'Feedback Cases' },
  { path: '/manager/events', label: 'Event management', admin: true },
  { path: '/manager/event-logistics', label: 'Event logistics' },
  { path: '/manager/attendance', label: 'Event attendance' },
  { path: '/manager/notice', label: 'Announcements', admin: true },
  { path: '/manager/admin', label: 'Administrators', admin: true },
  { path: '/manager/staff', label: 'Staff management', admin: true },
  { path: '/manager/audit', label: 'Audit log', admin: true },
  { path: '/manager/person', label: 'My Profile' },
  { path: '/manager/password', label: 'Change Password' }
].filter(item => !item.admin || isAdmin.value));
const sync = () => {
  user.value = getSessionUser();
};
const stopRouteHook = router.afterEach(sync);
onMounted(() => {
  window.addEventListener('lrt322:profile-updated', sync);
  updateManagerHeaderHeight();

  if (typeof ResizeObserver !== 'undefined' && managerHeaderRef.value) {
    managerHeaderResizeObserver = new ResizeObserver(updateManagerHeaderHeight);
    managerHeaderResizeObserver.observe(managerHeaderRef.value);
  } else {
    window.addEventListener('resize', updateManagerHeaderHeight);
  }
});

onUnmounted(() => {
  window.removeEventListener('lrt322:profile-updated', sync);
  window.removeEventListener('resize', updateManagerHeaderHeight);

  managerHeaderResizeObserver?.disconnect();
  stopRouteHook();
});

function openSeparateLogin() {
  window.open(router.resolve('/login').href, '_blank', 'noopener,noreferrer');
}

async function logout() {
  if (!await logoutSession())
    return;
  router.push('/login');
}
</script>
