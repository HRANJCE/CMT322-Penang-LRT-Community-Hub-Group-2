<template>
<div class="lrt-site">
 <div class="lrt-topbar"><span>{{t('PROJECT SIMULATION • PENANG MUTIARA LINE')}}</span><span>{{t('Community information & feedback')}}</span></div>
 <header class="lrt-header">
  <div class="lrt-brand" @click="router.push('/front/home')"><span class="lrt-brand-icon">🚈</span><div><b>{{t('LRT Community Hub')}}</b><small>{{t('Penang Mutiara Line')}}</small></div></div>
  <nav class="lrt-nav">
   <router-link to="/front/home">{{t('Home')}}</router-link>
   <router-link to="/front/construction">{{t('Construction Updates')}}</router-link>
   <router-link to="/front/feedback">{{t('Submit Feedback')}}</router-link>
   <router-link v-if="user.role==='USER'" to="/front/my-feedback">{{t('My Feedback')}}</router-link>
  </nav>
  <div class="lrt-account"><LanguageSwitcher /><NotificationCenter />
   <template v-if="user.token"><span class="user-label">{{displayName(user)}}</span><el-button v-if="['ADMIN','STAFF'].includes(user.role)" size="small" @click="router.push('/manager/home')">{{t('Staff portal')}}</el-button>
   <el-button v-if="user.role==='USER'" size="small" @click="router.push('/front/person')">{{t('My Profile')}}</el-button>
   <el-button v-if="user.role==='USER'" size="small" @click="router.push('/front/password')">{{t('Change Password')}}</el-button><el-button size="small" @click="logout">{{t('Log out')}}</el-button></template>
   <template v-else><el-button size="small" @click="router.push('/login')">{{t('Log in')}}</el-button><el-button size="small" type="primary" @click="router.push('/register')">{{t('Sign up')}}</el-button></template>
  </div>
 </header>
 <main><RouterView /></main>
 <footer class="lrt-footer"><span>{{t('© 2026 LRT Community Hub · Academic demonstration')}}</span><span>{{t('Not an official MRT Corp service. All sample roadworks are fictional.')}}</span></footer>
</div>
</template>
<script setup>
import { t, enumLabel, content, displayName } from "@/i18n/index.js"

import {ref,onMounted,onUnmounted} from 'vue'
import router from '@/router/index.js'
import LanguageSwitcher from '@/components/LanguageSwitcher.vue'
import NotificationCenter from '@/components/NotificationCenter.vue'
const read=()=>{try{return JSON.parse(localStorage.getItem('xm-user')||'{}')}catch{return {}}}
const user=ref(read())
const sync=()=>user.value=read()
onMounted(()=>{window.addEventListener('storage',sync);window.addEventListener('lrt322:profile-updated',sync)})
onUnmounted(()=>{window.removeEventListener('storage',sync);window.removeEventListener('lrt322:profile-updated',sync)})
router.afterEach(sync)
function logout(){localStorage.removeItem('xm-user');user.value={};router.push('/front/home')}
</script>
<style>@import '@/assets/css/lrt.css';</style>
