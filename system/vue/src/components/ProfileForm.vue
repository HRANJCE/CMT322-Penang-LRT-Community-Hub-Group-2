<template>
 <div class="card u-profile-panel">
    <h2>{{t('My Profile')}}</h2>
    <div v-if="loadError" class="u-mb-18">
      <el-alert :title="loadError" type="warning" :closable="false" />
      <el-button link type="primary" @click="load">{{ t('Retry loading') }}</el-button>
    </div>
    <el-form :model="form" :disabled="loading || saving || !loaded" label-width="125px" v-loading="loading" class="u-pt-18">
      <el-form-item :label="t('Avatar')">
        <el-upload :show-file-list="false" :http-request="uploadAvatar" :before-upload="beforeImage" :disabled="loading || !loaded || saving || uploading" accept="image/png,image/jpeg,image/webp">
          <el-image v-if="imageSource(form.avatar)" :src="imageSource(form.avatar)" class="u-avatar-large"><template #error>{{ t('Unable to load image') }}</template></el-image>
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
      <div class="recovery-contact-tip">{{t('Save your email so you can recover your password.')}}</div>
      <el-form-item>
        <el-button type="primary" :loading="saving" :disabled="uploading" @click="save">{{t('Save')}}</el-button>
      </el-form-item>
    </el-form>
  </div>
</template>
<script setup>
import { reactive, ref, onMounted } from 'vue';
import request from '@/utils/request.js';
import { avatarSource, validateImageFile, postImage } from '@/utils/imageUploads.js';
import { ElMessage } from 'element-plus';
import { t } from '@/i18n/index.js';
import { getSessionUser, setSessionUser } from '@/utils/authSession.js';

const form = reactive({ username: '', name: '', phone: '', email: '', avatar: '' }), loading = ref(false), saving = ref(false), uploading = ref(false);
const loaded = ref(false), loadError = ref('');
const imageSource = value => avatarSource(value, import.meta.env.VITE_BASE_URL);

async function load() {
  if (loading.value || saving.value || uploading.value) return;
  loading.value = true;
  loaded.value = false;
  loadError.value = '';
  try {
    const r = await request.get('/account/profile', { silentError: true });
    if (r.code === '200' && r.data) {
      Object.assign(form, r.data);
      loaded.value = true;
    } else loadError.value = r.msg || t('Unable to load profile');
  } catch (error) {
    loadError.value = error.userMessage || t('Unable to load profile');
  }
  finally {
    loading.value = false;
  }
}

function beforeImage(file) {
  const error = validateImageFile(file);
  if (error) ElMessage.error(t(error));
  return !error && loaded.value && !loading.value && !uploading.value && !saving.value;
}

async function uploadAvatar({ file }) {
  
  uploading.value = true;
  try {
    const value = await postImage(request, '/files/upload/avatar', file);
    if (!imageSource(value)) throw new Error('Invalid avatar path');
    form.avatar = value;
    return value;
  } catch (error) {
    ElMessage.error(error.userMessage || t('Image upload failed'));
    throw error;
  } finally {
    uploading.value = false;
  }
}

async function save() {
  if (!loaded.value || loading.value || saving.value || uploading.value) return;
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
  catch { /* Request interceptor reports transport failures. */ }
  finally {
    saving.value = false;
  }
}
onMounted(load);
</script>
