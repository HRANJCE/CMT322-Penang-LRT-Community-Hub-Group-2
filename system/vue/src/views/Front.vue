<template>
<div class="lrt-site">
 <div class="lrt-topbar"><span>PROJECT SIMULATION • PENANG MUTIARA LINE</span><span>Community information & feedback</span></div>
 <header class="lrt-header">
  <div class="lrt-brand" @click="router.push('/front/home')"><span class="lrt-brand-icon">M</span><div><b>LRT Community Hub</b><small>Penang Mutiara Line</small></div></div>
  <nav class="lrt-nav">
   <router-link to="/front/home">Home</router-link>
   <router-link to="/front/construction">Construction Updates</router-link>
   <router-link to="/front/feedback">Submit Feedback</router-link>
   <router-link v-if="user.role==='USER'" to="/front/my-feedback">My Feedback</router-link>
  </nav>
  <div class="lrt-account">
   <template v-if="user.token"><span class="user-label">{{user.name || user.username}}</span><el-button v-if="user.role==='ADMIN'" size="small" @click="router.push('/manager/home')">Admin</el-button><el-button size="small" @click="logout">Log out</el-button></template>
   <template v-else><el-button size="small" @click="router.push('/login')">Log in</el-button><el-button size="small" type="primary" @click="router.push('/register')">Sign up</el-button></template>
  </div>
 </header>
 <main><RouterView /></main>
 <footer class="lrt-footer"><span>© 2026 LRT Community Hub · Academic demonstration</span><span>Not an official MRT Corp service. All sample roadworks are fictional.</span></footer>
</div>
</template>
<script setup>
import {ref,onMounted,onUnmounted} from 'vue'
import router from '@/router/index.js'
const read=()=>{try{return JSON.parse(localStorage.getItem('xm-user')||'{}')}catch{return {}}}
const user=ref(read())
const sync=()=>user.value=read()
onMounted(()=>window.addEventListener('storage',sync))
onUnmounted(()=>window.removeEventListener('storage',sync))
router.afterEach(sync)
function logout(){localStorage.removeItem('xm-user');user.value={};router.push('/front/home')}
</script>
<style>@import '@/assets/css/lrt.css';</style>
