<template>
  <div class="lrt-site">
    <div ref="fixedTopRef" class="lrt-fixed-top">
      <div class="lrt-topbar">
        <span>{{ t('PROJECT SIMULATION • PENANG MUTIARA LINE') }}</span>
        <span>{{ t('Community information & feedback') }}</span>
      </div>
      <header class="lrt-header">
        <div class="lrt-header-inner">
          <div class="lrt-brand" role="link" tabindex="0" @click="router.push('/front/home')" @keydown.enter="router.push('/front/home')">
            <img :src="brandLogo" alt="" class="lrt-brand-icon" aria-hidden="true" />
            <div class="lrt-brand-copy">
              <b>{{ t('LRT Community Hub') }}</b>
              <small>{{ t('Penang Mutiara Line') }}</small>
            </div>
          </div>
          <nav class="lrt-nav" :aria-label="t('Pages')">
            <router-link to="/front/home">{{ t('Home') }}</router-link>
            <router-link class="lrt-nav-construction" to="/front/construction">{{ t('Construction Updates') }}</router-link>
            <router-link to="/front/feedback">{{ t('Submit Feedback') }}</router-link>
            <router-link v-if="user.role === 'USER'" class="lrt-nav-feedback" to="/front/my-feedback">{{ t('My Feedback') }}</router-link>
            <el-dropdown class="lrt-nav-overflow" trigger="click" popper-class="lrt-menu-popper">
              <button type="button" class="lrt-menu-trigger" :class="{ 'is-current': ['/front/my-feedback', '/front/events'].includes(route.path) }" :aria-label="t('More')">
                <el-icon>
                  <MoreFilled />
                </el-icon>
                <span>{{ t('More') }}</span>
                <el-icon class="lrt-menu-chevron">
                  <ArrowDown />
                </el-icon>
              </button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item class="lrt-overflow-construction" @click="router.push('/front/construction')">{{ t('Construction Updates') }}</el-dropdown-item>
                  <el-dropdown-item @click="router.push('/front/events')">{{ t('Community events') }}</el-dropdown-item>
                  <el-dropdown-item class="lrt-overflow-feedback" @click="router.push('/front/feedback')">{{ t('Submit Feedback') }}</el-dropdown-item>
                  <el-dropdown-item v-if="user.role === 'USER'" @click="router.push('/front/my-feedback')">{{ t('My Feedback') }}</el-dropdown-item>
                  <el-dropdown-item v-if="['ADMIN','STAFF'].includes(user.role)" @click="router.push('/manager/home')">{{ t('Staff portal') }}</el-dropdown-item>
                  <el-dropdown-item v-if="!user.token" @click="router.push('/login')">{{ t('Log in') }}</el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </nav>
          <div class="lrt-account">
            <LanguageSwitcher />
            <NotificationCenter compact />
            <el-dropdown v-if="user.token" trigger="click" popper-class="lrt-menu-popper">
              <button type="button" class="lrt-user-trigger" :aria-label="t('Account')">
                <span class="lrt-user-avatar" aria-hidden="true">
                  <el-icon>
                    <UserFilled />
                  </el-icon>
                </span>
                <span class="lrt-user-name">{{ displayName(user) }}</span>
                <el-icon class="lrt-menu-chevron">
                  <ArrowDown />
                </el-icon>
              </button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item v-if="user.role === 'USER'" @click="router.push('/front/person')">{{ t('My Profile') }}</el-dropdown-item>
                  <el-dropdown-item v-if="user.role === 'USER'" @click="router.push('/front/password')">{{ t('Change Password') }}</el-dropdown-item>
                  <el-dropdown-item v-if="['ADMIN','STAFF'].includes(user.role)" @click="router.push('/manager/home')">{{ t('Staff portal') }}</el-dropdown-item>
                  <el-dropdown-item @click="openSeparateLogin">{{ t('Open separate login') }}</el-dropdown-item>
                  <el-dropdown-item divided @click="logout">{{ t('Log out') }}</el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
            <div v-else class="lrt-guest-actions">
              <el-button @click="router.push('/login')">{{ t('Log in') }}</el-button>
              <el-button type="primary" @click="router.push('/register')">{{ t('Sign up') }}</el-button>
              <button type="button" class="lrt-new-login" :title="t('Open separate login')" @click="openSeparateLogin">
                <el-icon>
                  <Plus />
                </el-icon>
              </button>
            </div>
          </div>
        </div>
      </header>
    </div>
    <div
      class="lrt-fixed-top-spacer"
      :style="{ height: `${fixedTopHeight}px` }"
      aria-hidden="true"
    ></div>
    <main>
      <RouterView />
    </main>
    <footer class="lrt-footer">
      <span>{{ t('© 2026 LRT Community Hub · Academic demonstration') }}</span>
      <span>{{ t('Not an official MRT Corp service. All sample roadworks are fictional.') }}</span>
    </footer>
  </div>
</template>

<script setup>
import { ref, onMounted, onUnmounted } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { ArrowDown, MoreFilled, Plus, UserFilled } from '@element-plus/icons-vue';
import { t, displayName } from '@/i18n/index.js';
import LanguageSwitcher from '@/components/LanguageSwitcher.vue';
import NotificationCenter from '@/components/NotificationCenter.vue';
import { getSessionUser } from '@/utils/authSession.js';
import { logoutSession } from '@/utils/sessionActivity.js';
import brandLogo from '@/assets/lrt-brand-logo.png';

const router = useRouter();
const route = useRoute();
const user = ref(getSessionUser());
const fixedTopRef = ref(null);
const fixedTopHeight = ref(134);

let fixedTopResizeObserver = null;

function updateFixedTopHeight() {
  if (!fixedTopRef.value) {
    return;
  }

  const height = Math.ceil(fixedTopRef.value.getBoundingClientRect().height);

  if (height > 0) {
    fixedTopHeight.value = height;
  }
}

const sync = () => {
  user.value = getSessionUser();
};
const stopRouteHook = router.afterEach(sync);
onMounted(() => {
  window.addEventListener('storage', sync);
  window.addEventListener('lrt322:profile-updated', sync);

  updateFixedTopHeight();

  if (typeof ResizeObserver !== 'undefined' && fixedTopRef.value) {
    fixedTopResizeObserver = new ResizeObserver(updateFixedTopHeight);
    fixedTopResizeObserver.observe(fixedTopRef.value);
  } else {
    window.addEventListener('resize', updateFixedTopHeight);
  }
});

onUnmounted(() => {
  window.removeEventListener('storage', sync);
  window.removeEventListener('lrt322:profile-updated', sync);
  window.removeEventListener('resize', updateFixedTopHeight);

  fixedTopResizeObserver?.disconnect();
  stopRouteHook();
});

function openSeparateLogin() {
  // noopener prevents browsers from cloning this tab's sessionStorage to the new tab.
  window.open(router.resolve('/login').href, '_blank', 'noopener,noreferrer');
}

async function logout() {
  if (!await logoutSession())
    return;
  user.value = {};
  router.push('/front/home');
}
</script>
