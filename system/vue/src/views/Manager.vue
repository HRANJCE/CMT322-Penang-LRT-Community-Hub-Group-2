<template><div class="manager-container">
 <div class="manager-header"><div class="manager-header-left"><span class="mgr-mark">🚈</span><div class="title">{{t('LRT Admin')}}</div></div>
 <div class="manager-header-center"><el-breadcrumb separator="/"><el-breadcrumb-item :to="{path:'/manager/home'}">{{t('Dashboard')}}</el-breadcrumb-item><el-breadcrumb-item>{{t(route.meta.name||'Dashboard')}}</el-breadcrumb-item></el-breadcrumb></div>
 <div class="manager-header-right"><LanguageSwitcher /><NotificationCenter /><el-button size="small" @click="router.push('/front/home')">{{t('Public portal')}}</el-button><span style="color:white;margin:0 12px">{{displayName(user)}}</span><el-button size="small" @click="logout">{{t('Log out')}}</el-button></div></div>
 <div style="display:flex"><div class="manager-main-left"><el-menu :default-active="route.path" router>
  <el-menu-item index="/manager/home"><el-icon><HomeFilled/></el-icon>{{t('Dashboard')}}</el-menu-item>
  <el-menu-item v-if="isAdmin" index="/manager/construction"><el-icon><Guide/></el-icon>{{t('Construction Updates')}}</el-menu-item>
  <el-menu-item index="/manager/feedback"><el-icon><ChatLineSquare/></el-icon>{{t('Feedback Cases')}}</el-menu-item>
  <el-menu-item v-if="isAdmin" index="/manager/notice"><el-icon><Bell/></el-icon>{{t('Announcements')}}</el-menu-item>
  <el-menu-item v-if="isAdmin" index="/manager/admin"><el-icon><UserFilled/></el-icon>{{t('Administrators')}}</el-menu-item>
  <el-menu-item v-if="isAdmin" index="/manager/audit">{{t('Audit log')}}</el-menu-item>
  <el-menu-item index="/manager/person">{{t('My Profile')}}</el-menu-item>
  <el-menu-item index="/manager/password">{{t('Change Password')}}</el-menu-item>
 </el-menu></div><div class="manager-main-right"><RouterView/></div></div></div></template>
<script setup>
import {t,displayName} from '@/i18n/index.js'
import LanguageSwitcher from '@/components/LanguageSwitcher.vue'
import NotificationCenter from '@/components/NotificationCenter.vue'
import {useRoute,useRouter} from 'vue-router'
import {ref,computed,onMounted,onUnmounted} from 'vue'
import {HomeFilled,Guide,ChatLineSquare,Bell,UserFilled} from '@element-plus/icons-vue'
const route=useRoute(),router=useRouter()
const read=()=>{try{return JSON.parse(localStorage.getItem('xm-user')||'{}')}catch{return {}}}
const user=ref(read()),isAdmin=computed(()=>user.value.role==='ADMIN'),sync=()=>user.value=read()
onMounted(()=>window.addEventListener('lrt322:profile-updated',sync))
onUnmounted(()=>window.removeEventListener('lrt322:profile-updated',sync))
function logout(){localStorage.removeItem('xm-user');router.push('/login')}
</script>
<style scoped>@import '@/assets/css/manager.css';.mgr-mark{background:white;color:#075a9d;border-radius:8px;font-weight:900;padding:6px 10px}.manager-header-right{display:flex;align-items:center;gap:8px}</style>
