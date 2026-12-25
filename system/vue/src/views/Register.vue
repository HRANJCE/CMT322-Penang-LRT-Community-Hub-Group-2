<template>
  <div class="lrt-auth-page">
    <div class="lrt-auth-box">
      <div class="auth-lang">
        <LanguageSwitcher />
      </div>
      <router-link class="auth-back" to="/front/home">{{t('← Back to community portal')}}</router-link>
      <img :src="brandLogo" alt="" class="auth-mark" aria-hidden="true" />
      <h1>{{t('Join the community')}}</h1>
      <p>{{t('Register to submit feedback and track your reports.')}}</p>
      <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
        <el-form-item :label="t('Username')" prop="username">
          <el-input v-model="form.username" :placeholder="t('4–40 letters, numbers or _')"/>
        </el-form-item>
        <el-form-item :label="t('Display name')" prop="name">
          <el-input v-model="form.name"/>
        </el-form-item>
        <el-form-item :label="t('Community role')" prop="stakeholderType">
          <el-select v-model="form.stakeholderType" class="u-full-width">
            <el-option :label="t('Resident')" value="RESIDENT"/>
            <el-option :label="t('Commuter')" value="COMMUTER"/>
            <el-option :label="t('Business owner')" value="BUSINESS"/>
          </el-select>
        </el-form-item>
        <el-form-item :label="t('Email')" prop="email">
          <el-input v-model="form.email" type="email"/>
        </el-form-item>
        <el-form-item :label="t('Phone')" prop="phone">
          <el-input v-model="form.phone" autocomplete="tel" maxlength="32" :placeholder="t('Phone')"/>
        </el-form-item>
        <el-form-item :label="t('Password')" prop="password">
          <el-input type="password" show-password v-model="form.password" :placeholder="t('At least 8 characters')"/>
        </el-form-item>
        <el-form-item :label="t('Confirm password')" prop="confirm">
          <el-input type="password" show-password v-model="form.confirm"/>
        </el-form-item>
        <el-button type="primary" size="large" :loading="saving" @click="register" class="u-full-width">{{t('Create account')}}</el-button>
      </el-form>
      <p class="auth-link">{{t('Already have an account?')}} <router-link to="/login">{{t('Sign in')}}</router-link>
      </p>
    </div>
  </div>
</template>
<script setup>
import { t } from "@/i18n/index.js";
import LanguageSwitcher from "@/components/LanguageSwitcher.vue";
import { reactive, ref, computed } from 'vue';
import { ElMessage } from 'element-plus';
import brandLogo from '@/assets/lrt-brand-logo.png';
import { useRouter } from 'vue-router';
import request from '@/utils/request.js';

const router = useRouter(), formRef = ref(), saving = ref(false), form = reactive({ username: '', name: '', stakeholderType: 'RESIDENT', email: '', phone: '', password: '', confirm: '' });
const rules = computed(() => ({ username: [{ required: true, pattern: /^[a-zA-Z0-9_]{4,40}$/, message: t('Use 4–40 letters, numbers or _'), trigger: 'blur' }], name: [{ required: true, message: t('Enter name'), trigger: 'blur' }], email: [{ required: true, type: 'email', message: t('Enter a valid email'), trigger: 'blur' }], phone: [{ validator: (_rule, value, callback) => /^[0-9()+.\s-]{6,32}$/.test(value || '') && (value || '').replace(/\D/g, '').length >= 6 ? callback() : callback(new Error(t('Enter a valid phone'))), trigger: 'blur' }], password: [{ required: true, min: 8, message: t('Minimum 8 characters'), trigger: 'blur' }], confirm: [{ validator: (rule, value, callback) => value === form.password ? callback() : callback(new Error(t('Passwords do not match'))), trigger: 'blur' }] }));

async function register() {
  if (saving.value) return;
  if (!await formRef.value.validate().catch(() => false))
    return;
  if (saving.value) return;
  saving.value = true;
  try {
    const r = await request.post('/register', form);
    if (r.code === '200') {
      ElMessage.success(t('Account created. Please sign in.'));
      router.push('/login');
    }
    else
      ElMessage.error(r.msg || t('Registration failed'));
  }
  catch { }
  finally {
    saving.value = false;
  }
}
</script>
