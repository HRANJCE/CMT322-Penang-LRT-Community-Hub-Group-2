<template><div class="lrt-auth-page"><div class="lrt-auth-box"><h1>{{t('Reset password')}}</h1><p>{{t('Enter your account username and registered email.')}}</p>
 <el-form label-position="top"><el-form-item :label="t('Username')"><el-input v-model="username" /></el-form-item><el-form-item :label="t('Email')"><el-input v-model="email" type="email" /></el-form-item>
 <el-button type="primary" :loading="loading" @click="send">{{t('Send reset link')}}</el-button><el-button @click="$router.push('/login')">{{t('Back to login')}}</el-button></el-form></div></div></template>
<script setup>
import {ref} from 'vue';import request from '@/utils/request.js';import {ElMessage} from 'element-plus';import {t} from '@/i18n/index.js'
const username=ref(''),email=ref(''),loading=ref(false)
async function send(){if(!username.value||!email.value){ElMessage.warning(t('Complete required fields'));return}
 loading.value=true;try{const r=await request.post('/auth/password-reset/request',{username:username.value,email:email.value});if(r.code==='200')ElMessage.success(t('If the details match, a reset email will be sent.'));else ElMessage.error(r.msg)}finally{loading.value=false}}
</script>
