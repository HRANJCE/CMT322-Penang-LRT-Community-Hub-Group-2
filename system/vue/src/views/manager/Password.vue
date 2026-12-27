<template>
  <div class="card u-password-panel">
    <h2>{{t('Change Password')}}</h2>
    <el-form ref="formRef" :model="form" :rules="rules" :disabled="saving" label-position="top">
      <el-form-item :label="t('Old password')" prop="password">
        <el-input v-model="form.password" type="password" show-password />
      </el-form-item>
      <el-form-item :label="t('New password')" prop="newPassword">
        <el-input v-model="form.newPassword" type="password" show-password />
      </el-form-item>
      <el-form-item :label="t('Confirm new password')" prop="confirmPassword">
        <el-input v-model="form.confirmPassword" type="password" show-password />
      </el-form-item>
      <el-button type="primary" :loading="saving" @click="save">{{t('Save')}}</el-button>
    </el-form>
  </div>
</template>
<script setup>
import { reactive, ref, computed } from 'vue';
import { useRouter } from 'vue-router';
import request from '@/utils/request.js';
import { ElMessage } from 'element-plus';
import { t } from '@/i18n/index.js';
import { removeSessionUser } from '@/utils/authSession.js';

const router = useRouter(), formRef = ref(), saving = ref(false);
const form = reactive({ password: '', newPassword: '', confirmPassword: '' });
const rules = computed(() => ({
  password: [{ required: true, message: t('Original password is required'), trigger: 'blur' }],
  newPassword: [{ required: true, min: 8, max: 72, message: t('Password must be 8-72 characters'), trigger: 'blur' }],
  confirmPassword: [{ validator: (_, value, done) => value === form.newPassword ? done() : done(new Error(t('Password confirmation does not match'))), trigger: 'blur' }]
}));

async function save() {
  if (saving.value) return;
  saving.value = true;
  try {
    if (!await formRef.value.validate().catch(() => false)) return;
    const r = await request.put('/updatePassword', { password: form.password, newPassword: form.newPassword });
    if (r.code === '200') {
      removeSessionUser();
      ElMessage.success(t('Password changed. Please sign in again.'));
      router.push('/login');
    }
    else
      ElMessage.error(r.msg);
  }
  catch { /* Request interceptor reports transport failures. */ }
  finally {
    saving.value = false;
  }
}
</script>
