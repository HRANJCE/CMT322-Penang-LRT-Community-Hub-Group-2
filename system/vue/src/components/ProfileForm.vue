<template>
 <div class="card u-profile-panel">
    <h2>{{t('My Profile')}}</h2>
    <el-form :model="form" label-width="125px" v-loading="loading" class="u-pt-18">
      <el-form-item :label="t('Avatar')">
        <el-upload :show-file-list="false" :http-request="uploadAvatar" accept="image/png,image/jpeg,image/webp">
          <img v-if="form.avatar" :src="form.avatar" class="u-avatar-large" />
          <el-button v-else>{{t('Upload avatar')}}</el-button>
        </el-upload>
      </el-form-item>
      <el-form-item :label="t('Username')">
        <el-input v-model="form.username" disabled />
      </el-form-item>
      <el-form-item :label="t('Name')">
        <el-input v-model="form.name" maxlength="80" />
      </el-form-item>
      <el-form-item :label="t('Phone')">
        <el-input v-model="form.phone" maxlength="32" />
      </el-form-item>
      <el-form-item :label="t('Email')">
        <el-input v-model="form.email" maxlength="120" />
      </el-form-item>
      <div class="recovery-contact-tip">{{t('Save both email and phone so you can recover your password.')}}</div>
      <el-form-item>
        <el-button type="primary" :loading="saving" @click="save">{{t('Save')}}</el-button>
      </el-form-item>
    </el-form>
  </div>
</template>
<script setup>
import { reactive, ref, onMounted } from 'vue';
import request from '@/utils/request.js';
import { ElMessage } from 'element-plus';
import { t } from '@/i18n/index.js';
import { getSessionUser, setSessionUser } from '@/utils/authSession.js';

const form = reactive({ username: '', name: '', phone: '', email: '', avatar: '' }), loading = ref(false), saving = ref(false);

async function load() {
  loading.value = true;
  try {
    const r = await request.get('/account/profile');
    if (r.code === '200')
      Object.assign(form, r.data || {});
  }
  finally {
    loading.value = false;
  }
}

async function uploadAvatar({ file, onSuccess, onError }) {
  if (file.size > 5 * 1024 * 1024) {
    ElMessage.error(t('Image must be under 5 MB'));
    onError(new Error('Too large'));
    return;
  }
  const data = new FormData();
  data.append('file', file);
  try {
    const r = await request.post('/files/upload/avatar', data);
    if (r.code === '200') {
      form.avatar = r.data;
      onSuccess(r);
    }
    else {
      ElMessage.error(r.msg);
      onError(new Error(r.msg));
    }
  }
  catch (e) {
    onError(e);
  }
}

async function save() {
  if (!form.name.trim()) {
    ElMessage.warning(t('Enter name'));
    return;
  }
  saving.value = true;
  try {
    const r = await request.put('/account/profile', form);
    if (r.code === '200') {
      const u = getSessionUser();
      setSessionUser({ ...u, ...r.data, token: u.token });
      window.dispatchEvent(new Event('lrt322:profile-updated'));
      ElMessage.success(t('Saved successfully'));
    }
    else
      ElMessage.error(r.msg);
  }
  finally {
    saving.value = false;
  }
}
onMounted(load);
</script>
