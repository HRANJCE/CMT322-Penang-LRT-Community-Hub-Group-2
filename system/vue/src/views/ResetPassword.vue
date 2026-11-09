<template><div class="lrt-auth-page"><div class="lrt-auth-box"><h1>{{t('Set a new password')}}</h1>
 <el-form label-position="top"><el-form-item :label="t('New password')"><el-input v-model="password" type="password" show-password /></el-form-item><el-form-item :label="t('Confirm new password')"><el-input v-model="confirm" type="password" show-password /></el-form-item>
 <el-button type="primary" :loading="loading" @click="reset">{{t('Confirm')}}</el-button></el-form></div></div></template>
<script setup>
import {ref} from 'vue';import {useRoute,useRouter} from 'vue-router';import request from '@/utils/request.js';import {ElMessage} from 'element-plus';import {t} from '@/i18n/index.js'
const route=useRoute(),router=useRouter(),password=ref(''),confirm=ref(''),loading=ref(false)
async function reset(){if(password.value.length<8||password.value.length>72||password.value!==confirm.value){ElMessage.warning(t('Check password and confirmation'));return}
 loading.value=true;try{const r=await request.post('/auth/password-reset/confirm',{token:route.query.token,newPassword:password.value});if(r.code==='200'){ElMessage.success(t('Password changed. Please sign in again.'));router.push('/login')}else ElMessage.error(r.msg)}finally{loading.value=false}}
</script>
