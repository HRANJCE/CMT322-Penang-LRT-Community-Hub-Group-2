<template>
  <div class="lrt-auth-page">
    <div class="lrt-auth-box">
      <div class="auth-lang">
        <LanguageSwitcher />
      </div>
      <router-link class="auth-back" to="/front/home">{{t('← Back to community portal')}}</router-link>
      <img :src="brandLogo" alt="" class="auth-mark" aria-hidden="true" />
      <h1>{{t('Welcome back')}}</h1>
      <p>{{t('Sign in to your community or staff account.')}}</p>
      <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
        <el-form-item :label="t('Account type')" prop="role">
          <el-select v-model="form.role" class="u-full-width">
            <el-option :label="t('Community member')" value="USER"/>
            <el-option :label="t('Administrator')" value="ADMIN"/>
            <el-option :label="t('Staff')" value="STAFF"/>
          </el-select>
        </el-form-item>
        <el-form-item :label="t('Username')" prop="username">
          <el-input v-model="form.username" size="large" :placeholder="t('Your username')"/>
        </el-form-item>
        <el-form-item :label="t('Password')" prop="password">
          <el-input v-model="form.password" size="large" show-password type="password" @keyup.enter="login"/>
        </el-form-item>
        <el-button type="primary" size="large" :loading="loading" @click="login" class="u-full-width">{{t('Sign in')}}</el-button>
      </el-form>
      <p class="auth-link">{{t('New to the community?')}} <router-link to="/register">{{t('Create an account')}}</router-link>
      </p>
      <p class="auth-link">
        <router-link to="/forgot-password">{{t('Forgot password?')}}</router-link>
      </p>
      <p class="auth-link">
        <a :href="router.resolve('/login').href" target="_blank" rel="noopener noreferrer">{{t('Open separate login')}}</a>
      </p>
    </div>
  </div>
</template>
<script setup>
import { t } from "@/i18n/index.js";
import LanguageSwitcher from "@/components/LanguageSwitcher.vue";
import { setSessionUser } from '@/utils/authSession.js';
import { ref, reactive, computed } from 'vue';
import { useRouter } from 'vue-router';
import request from '@/utils/request.js';
import { ElMessage } from 'element-plus';
import brandLogo from '@/assets/lrt-brand-logo.png';

const router = useRouter(), formRef = ref(), loading = ref(false), form = reactive({ role: 'USER', username: '', password: '' });
const rules = computed(() => ({ username: [{ required: true, message: t('Enter username'), trigger: 'blur' }], password: [{ required: true, message: t('Enter password'), trigger: 'blur' }] }));

async function login() {
  if (loading.value) return;
  if (!await formRef.value.validate().catch(() => false))
    return;
  if (loading.value) return;
  loading.value = true;
  try {
    const res = await request.post('/login', form);
    if (res.code === '200' && res.data?.token) {
      setSessionUser(res.data);
      ElMessage.success(t('Signed in successfully'));
      router.push(['ADMIN', 'STAFF'].includes(form.role) ? '/manager/home' : '/front/my-feedback');
    }
    else
      ElMessage.error(res.msg || t('Sign-in failed'));
  }
  catch { }
  finally {
    loading.value = false;
  }
}
</script>
