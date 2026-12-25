<template>
  <div class="lrt-auth-page">
    <div class="lrt-auth-box recovery-box">
      <div class="auth-lang">
        <LanguageSwitcher />
      </div>
      <router-link class="auth-back" to="/login">{{ t('Back to login') }}</router-link>
      <h1>{{ t('Reset password') }}</h1>
      <p>{{ verified ? t('Identity matched. Set your new password within five minutes.') :
        challengeId ? t('If your account details match, check your registered email for a verification code.') :
        t('Verify your username, registered email and phone before resetting your password.') }}</p>

      <el-form v-if="!challengeId && !verified" :model="form" label-position="top" @submit.prevent="sendCode">
        <el-form-item :label="t('Account type')">
          <el-select v-model="form.role" class="u-full-width">
            <el-option :label="t('Community member')" value="USER" />
            <el-option :label="t('Administrator')" value="ADMIN" />
            <el-option :label="t('Staff')" value="STAFF" />
          </el-select>
        </el-form-item>
        <el-form-item :label="t('Username')">
          <el-input v-model.trim="form.username" maxlength="255" autocomplete="username" />
        </el-form-item>
        <el-form-item :label="t('Email')">
          <el-input v-model.trim="form.email" type="email" maxlength="120" autocomplete="email" />
        </el-form-item>
        <el-form-item :label="t('Phone')">
          <el-input v-model.trim="form.phone" maxlength="32" autocomplete="tel" />
        </el-form-item>
        <p class="recovery-tip">{{ t('Both email and phone must match your saved profile.') }}</p>
        <el-button native-type="submit" type="primary" size="large" :loading="loading" class="u-full-width">
          {{ t('Send verification code') }}
        </el-button>
      </el-form>

      <el-form v-else-if="!verified" label-position="top" @submit.prevent="verify">
        <el-form-item :label="t('Email verification code')">
          <el-input v-model.trim="code" maxlength="6" inputmode="numeric" autocomplete="one-time-code" />
        </el-form-item>
        <p class="recovery-tip">{{ t('The verification code expires in five minutes.') }}</p>
        <el-button native-type="submit" type="primary" size="large" :loading="loading" class="u-full-width">
          {{ t('Verify code') }}
        </el-button>
        <el-button :disabled="loading || cooldown > 0" class="u-form-submit" @click="sendCode">
          {{ cooldown > 0 ? t('Resend code in {seconds}s', { seconds: cooldown }) : t('Resend code') }}
        </el-button>
        <el-button :disabled="loading" class="u-form-submit" @click="startOver">
          {{ t('Verify account again') }}
        </el-button>
      </el-form>

      <el-form v-else label-position="top" @submit.prevent="changePassword">
        <p id="reset-password-format" class="recovery-tip">
          {{ t('Use at least 6 characters. Letters, numbers and symbols are allowed; no spaces.') }}
        </p>
        <el-form-item :label="t('New password')">
          <el-input v-model="password" type="password" show-password
                    autocomplete="new-password"
                    :placeholder="t('Enter your new password (at least 6 characters)')" aria-describedby="reset-password-format" />
        </el-form-item>
        <el-form-item :label="t('Confirm new password')">
          <el-input v-model="confirm" type="password" show-password
                    autocomplete="new-password"
                    :placeholder="t('Enter the same new password again')" aria-describedby="reset-password-format" />
        </el-form-item>
        <el-button native-type="submit" type="primary" size="large" :loading="loading" class="u-full-width">
          {{ t('Confirm password reset') }}
        </el-button>
        <el-button :disabled="loading" @click="startOver" class="u-form-submit">{{ t('Verify account again') }}</el-button>
      </el-form>

      <p class="recovery-bottom">
        <router-link to="/login">{{ t('Back to login') }}</router-link>
      </p>
    </div>
  </div>
</template>

<script setup>
import { onBeforeUnmount, reactive, ref } from 'vue';
import { useRouter } from 'vue-router';
import { ElMessage } from 'element-plus';
import request from '@/utils/request.js';
import { t } from '@/i18n/index.js';
import LanguageSwitcher from '@/components/LanguageSwitcher.vue';

const router = useRouter();
const form = reactive({ role: 'USER', username: '', email: '', phone: '' });
const challengeId = ref('');
const code = ref('');
const verified = ref(false);
const resetToken = ref('');
const password = ref('');
const confirm = ref('');
const loading = ref(false);
const cooldown = ref(0);
let timer;
let active = true;

function clearTimer() {
  if (timer)
    clearInterval(timer);
  timer = undefined;
}

function startCooldown(seconds) {
  clearTimer();
  const deadline = Date.now() + seconds * 1000;
  cooldown.value = seconds;
  timer = setInterval(() => {
    cooldown.value = Math.max(0, Math.ceil((deadline - Date.now()) / 1000));
    if (!cooldown.value)
      clearTimer();
  }, 250);
}

onBeforeUnmount(() => {
  active = false;
  clearTimer();
});

function startOver() {
  clearTimer();
  cooldown.value = 0;
  challengeId.value = '';
  code.value = '';
  verified.value = false;
  resetToken.value = '';
  password.value = '';
  confirm.value = '';
}

async function sendCode() {
  if (loading.value || cooldown.value > 0)
    return;

  if (!form.username || !/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(form.email) ||
      !/^[0-9()+.\s-]{6,32}$/.test(form.phone) || form.phone.replace(/\D/g, '').length < 6) {
    ElMessage.warning(t('Enter a valid username, email and phone'));
    return;
  }

  loading.value = true;
  try {
    const r = await request.post('/auth/password-reset/send-code', { ...form });
    if (!active)
      return;
    if (r.code === '200' && r.data?.challengeId) {
      challengeId.value = r.data.challengeId;
      code.value = '';
      startCooldown(r.data.resendAfterSeconds || 60);
      ElMessage.success(t('If your account details match, check your registered email for a verification code.'));
    }
    else {
      ElMessage.error(r.msg || t('Request failed'));
    }
  }
  catch (e) { /* Transport errors are handled by the global request interceptor. */ }
  finally {
    loading.value = false;
  }
}

async function verify() {
  if (loading.value)
    return;

  if (!/^[0-9]{6}$/.test(code.value)) {
    ElMessage.warning(t('Enter a valid six-digit verification code'));
    return;
  }

  loading.value = true;
  try {
    const r = await request.post('/auth/password-reset/verify', { challengeId: challengeId.value, code: code.value });
    if (!active)
      return;
    if (r.code === '200' && r.data?.resetToken) {
      resetToken.value = r.data.resetToken;
      code.value = '';
      verified.value = true;
      clearTimer();
      ElMessage.success(t('Account details verified'));
    }
    else {
      ElMessage.error(r.msg || t('Request failed'));
    }
  }
  catch (e) { /* Transport errors are handled by the global request interceptor. */ }
  finally {
    loading.value = false;
  }
}

function validResetPassword(value) {
  return [...value].length >= 6 &&
    new TextEncoder().encode(value).length <= 72 &&
    !/[^\p{L}\p{M}\p{N}\p{P}\p{S}]/u.test(value);
}

async function changePassword() {
  if (loading.value)
    return;

  if (!validResetPassword(password.value)) {
    ElMessage.warning(t('New password must contain at least 6 characters, no spaces, and at most 72 UTF-8 bytes'));
    return;
  }

  if (!validResetPassword(confirm.value)) {
    ElMessage.warning(t('Confirmation must contain at least 6 characters, no spaces, and at most 72 UTF-8 bytes'));
    return;
  }

  if (password.value !== confirm.value) {
    ElMessage.warning(t('Passwords do not match. Enter the same password twice.'));
    return;
  }

  loading.value = true;
  try {
    const r = await request.post('/auth/password-reset/confirm', { resetToken: resetToken.value, newPassword: password.value });
    if (!active)
      return;
    if (r.code === '200') {
      startOver();
      ElMessage.success(t('Password changed. Please sign in again.'));
      router.replace('/login');
    }
    else {
      ElMessage.error(r.msg || t('Request failed'));
      // Format errors (422) do not consume the reset proof; let the user correct the password.
      if (r.code === '400' || r.code === '404' || r.code === '500' || r.code === '503')
        startOver();
    }
  }
  catch (e) { /* Transport errors are handled by the global request interceptor. */ }
  finally {
    loading.value = false;
  }
}
</script>
