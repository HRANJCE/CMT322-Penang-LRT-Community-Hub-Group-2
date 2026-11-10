<template>
  <div class="lrt-auth-page">
    <div class="lrt-auth-box recovery-box">
      <div class="auth-lang"><LanguageSwitcher /></div>
      <router-link class="auth-back" to="/login">{{ t('Back to login') }}</router-link>
      <h1>{{ t('Reset password') }}</h1>
      <p>{{ verified ? t('Identity matched. Set your new password within five minutes.') : t('Verify your username, registered email and phone before resetting your password.') }}</p>

      <el-form v-if="!verified" ref="verifyForm" :model="form" label-position="top" @submit.prevent="verify">
        <el-form-item :label="t('Account type')">
          <el-select v-model="form.role" style="width:100%">
            <el-option :label="t('Community member')" value="USER" />
            <el-option :label="t('Administrator')" value="ADMIN" />
            <el-option :label="t('Staff')" value="STAFF" />
          </el-select>
        </el-form-item>
        <el-form-item :label="t('Username')"><el-input v-model.trim="form.username" maxlength="255" autocomplete="username" /></el-form-item>
        <el-form-item :label="t('Email')"><el-input v-model.trim="form.email" type="email" maxlength="120" autocomplete="email" /></el-form-item>
        <el-form-item :label="t('Phone')"><el-input v-model.trim="form.phone" maxlength="32" autocomplete="tel" /></el-form-item>
        <p class="recovery-tip">{{ t('Both email and phone must match your saved profile.') }}</p>
        <el-button native-type="submit" type="primary" size="large" :loading="loading" style="width:100%">{{ t('Verify account details') }}</el-button>
      </el-form>

      <el-form v-else label-position="top" @submit.prevent="changePassword">
        <el-form-item :label="t('New password')"><el-input v-model="password" type="password" show-password maxlength="72" autocomplete="new-password" /></el-form-item>
        <el-form-item :label="t('Confirm new password')"><el-input v-model="confirm" type="password" show-password maxlength="72" autocomplete="new-password" /></el-form-item>
        <el-button native-type="submit" type="primary" size="large" :loading="loading" style="width:100%">{{ t('Confirm password reset') }}</el-button>
        <el-button style="width:100%;margin:12px 0 0" @click="startOver">{{ t('Verify account again') }}</el-button>
      </el-form>
      <p class="recovery-bottom"><router-link to="/login">{{ t('Back to login') }}</router-link></p>
    </div>
  </div>
</template>
<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import request from '@/utils/request.js'
import { t } from '@/i18n/index.js'
import LanguageSwitcher from '@/components/LanguageSwitcher.vue'

const router = useRouter()
const form = reactive({ role: 'USER', username: '', email: '', phone: '' })
const verified = ref(false)
const resetToken = ref('')
const password = ref('')
const confirm = ref('')
const loading = ref(false)

function startOver() {
  verified.value = false
  resetToken.value = ''
  password.value = ''
  confirm.value = ''
}
async function verify() {
  if (!form.username || !/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(form.email) || !/^[0-9()+.\s-]{6,32}$/.test(form.phone) || form.phone.replace(/\D/g, '').length < 6) {
    ElMessage.warning(t('Enter a valid username, email and phone'))
    return
  }
  loading.value = true
  try {
    const r = await request.post('/auth/password-reset/verify', { ...form })
    if (r.code === '200' && r.data?.resetToken) {
      resetToken.value = r.data.resetToken
      verified.value = true
      ElMessage.success(t('Account details verified'))
    } else {
      ElMessage.error(r.code === '429' ? t('Too many attempts. Try again later.') : t('Account information does not match'))
    }
  } catch (e) { /* Network errors are handled by the global request interceptor. */ }
  finally { loading.value = false }
}
async function changePassword() {
  if (password.value.length < 8 || password.value.length > 72 || password.value !== confirm.value) {
    ElMessage.warning(t('Check password and confirmation'))
    return
  }
  loading.value = true
  try {
    const r = await request.post('/auth/password-reset/confirm', {resetToken:resetToken.value, newPassword:password.value})
    if (r.code === '200') {
      startOver()
      ElMessage.success(t('Password changed. Please sign in again.'))
      router.replace('/login')
    } else {
      ElMessage.error(t('Reset verification expired. Please verify again.'))
      startOver()
    }
  } catch (e) { /* Network errors are handled by the global request interceptor. */ }
  finally { loading.value = false }
}
</script>
<style scoped>
@import '@/assets/css/lrt.css';
.recovery-box{width:min(510px,100%);padding:clamp(24px,4vw,42px)}
.auth-lang{display:flex;justify-content:flex-end;margin-bottom:16px}
.recovery-tip{font-size:13px;color:#6b7d92;line-height:1.7;margin:-3px 0 18px}
.recovery-bottom{text-align:center;margin:18px 0 0}
.recovery-bottom a{color:#0876b2}
</style>
