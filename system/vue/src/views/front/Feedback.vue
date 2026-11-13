<template>
<div class="lrt-container lrt-section">
    <div class="page-hero">
      <span class="lrt-kicker">{{t('YOUR VOICE MATTERS')}}</span>
      <h1>{{t('Submit Community Feedback')}}</h1>
      <p>{{t('Tell the project team about access difficulties, noise, safety or other construction-related impacts. This demo does not send reports to authorities.')}}</p>
    </div>
    <div class="form-layout">
      <div class="lrt-form-panel">
        <el-alert v-if="!isUser" :title="t('Sign in with a community account to submit your feedback.')" show-icon type="info" :closable="false" class="u-mb-20" />
        <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
          <el-form-item :label="t('Issue title')" prop="title">
            <el-input v-model="form.title" maxlength="160" show-word-limit :placeholder="t('e.g. Access to shop temporarily blocked')"/>
          </el-form-item>
          <div class="form-grid">
            <el-form-item :label="t('Issue category')" prop="category">
              <el-select v-model="form.category" :placeholder="t('Select a category')" class="u-full-width">
                <el-option v-for="x in categories" :key="x.value" :label="t(x.label)" :value="x.value"/>
              </el-select>
            </el-form-item>
            <el-form-item :label="t('Affected location')" prop="location">
              <el-input v-model="form.location" maxlength="180" :placeholder="t('Street or nearby landmark')"/>
            </el-form-item>
          </div>
          <el-form-item :label="t('Related construction notice (optional)')">
            <el-select v-model="form.constructionId" clearable :placeholder="t('Select if applicable')" class="u-full-width">
              <el-option v-for="c in constructions" :key="c.id" :label="content(c,'title')+' — '+content(c,'zone')" :value="c.id"/>
            </el-select>
          </el-form-item>
          <el-form-item :label="t('Pin the affected location on the map')">
            <div class="lrt-map-picker">
              <p class="lrt-map-hint">{{t('Click on the map or drag the pin to select the exact location.')}}</p>
              <LrtMap v-model="pin" mode="pick" height="285px" />
              <p v-if="pin" class="lrt-map-coordinate">{{t('Selected coordinates')}}: {{Number(pin.latitude).toFixed(6)}}, {{Number(pin.longitude).toFixed(6)}}</p>
              <el-checkbox v-model="form.showOnMap" :disabled="!pin">{{t('Share this report on the public community map')}}</el-checkbox>
              <p class="lrt-map-hint">{{t('Public pins show the report title, category and status without your name. Leave unchecked to keep your report private.')}}</p>
            </div>
          </el-form-item>
          <el-form-item :label="t('Description')" prop="description">
            <el-input v-model="form.description" type="textarea" :rows="6" maxlength="5000" show-word-limit :placeholder="t('What happened? When? How does it affect you?')"/>
          </el-form-item>
          <el-form-item :label="t('Attachments')">
            <el-upload multiple :limit="5" :http-request="uploadImage" :before-upload="validateImage" :on-exceed="onExceed"
   :on-remove="removeImage" :on-preview="previewImage" list-type="picture" v-model:file-list="uploads"
   :disabled="!isUser || saving" accept="image/png,image/jpeg,image/webp">
              <el-button :disabled="!isUser || saving">{{t('Add images (max 5 MB each)')}}</el-button>
              <template #tip>
                <div class="el-upload__tip">{{t('Image upload privacy')}}</div>
              </template>
            </el-upload>
            <el-dialog v-model="previewVisible" :title="t('Preview image')" append-to-body width="min(780px,95%)">
              <img v-if="previewUrl" :src="previewUrl" :alt="t('Preview image')" class="u-preview-image" />
            </el-dialog>
          </el-form-item>
          <div class="form-actions">
            <el-button type="primary" size="large" :loading="saving" :disabled="uploadingCount>0" @click="submit">{{t('Submit feedback')}}</el-button>
            <el-button @click="$router.push('/front/my-feedback')" v-if="isUser">{{t('Track my reports')}}</el-button>
          </div>
        </el-form>
      </div>
      <aside class="lrt-help-panel">
        <h3>{{t('What happens next?')}}</h3>
        <div class="help-step">
          <b>01</b>
          <span>{{t('Receive a reference number after submission.')}}</span>
        </div>
        <div class="help-step">
          <b>02</b>
          <span>{{t('Administrators review your report and update its status.')}}</span>
        </div>
        <div class="help-step">
          <b>03</b>
          <span>{{t('Review replies and the status timeline in My Feedback.')}}</span>
        </div>
        <div class="help-warning">{{t('For an immediate emergency, contact local emergency services. This classroom simulation is not an emergency reporting channel.')}}</div>
      </aside>
    </div>
  </div>
</template>
<script setup>
import { t, enumLabel, content, displayName } from "@/i18n/index.js";
import { autoTranslateRows } from '@/utils/autoTranslate.js';
import { getSessionUser } from '@/utils/authSession.js';
import { reactive, ref, onMounted, onBeforeUnmount, computed, watch } from 'vue';
import LrtMap from '@/components/LrtMap.vue';
import { useRoute, useRouter } from 'vue-router';
import request from '@/utils/request.js';
import { ElMessage } from 'element-plus';

const route = useRoute(), router = useRouter(), formRef = ref(), saving = ref(false), constructions = ref([]), pin = ref(null);
const current = getSessionUser();
const isUser = computed(() => current.role === 'USER' && !!current.token);
const categories = [{ value: 'ROAD_ACCESS', label: 'Road access / traffic' }, { value: 'PEDESTRIAN', label: 'Pedestrian access' }, { value: 'NOISE', label: 'Construction noise' }, { value: 'BUSINESS_ACCESS', label: 'Business premises access' }, { value: 'SAFETY', label: 'Safety concern' }, { value: 'OTHER', label: 'Other' }];
const form = reactive({ title: '', category: '', location: '', constructionId: undefined, description: '', showOnMap: false, attachmentIds: [] });
const lastAutoLocation = ref(''), uploads = ref([]), uploadingCount = ref(0), previewVisible = ref(false), previewUrl = ref('');
const cancelledUploadIds = new Set(), imagePreviewUrls = new Set();
const FORM_LANGUAGE_SNAPSHOT = 'lrt322-feedback-language-snapshot';

function saveDraftForLanguageChange(event) {
  // Do not interrupt a pending upload when the map locale changes and reloads the page.
  if (uploadingCount.value > 0) {
    event?.preventDefault?.();
    ElMessage.warning(t('Image upload in progress'));
    return;
  }
  try {
    sessionStorage.setItem(FORM_LANGUAGE_SNAPSHOT, JSON.stringify({
      path: window.location.pathname,
      savedAt: Date.now(),
      form: { ...form },
      pin: pin.value,
      lastAutoLocation: lastAutoLocation.value,
      uploads: uploads.value.filter(f => f.status === 'success' && Number(f.response?.id) > 0)
        .map(f => ({ name: f.name, status: 'success', uid: f.uid, response: { id: f.response.id } }))
    }));
  }
  catch { }
}

function restoreDraftAfterLanguageChange() {
  try {
    const raw = sessionStorage.getItem(FORM_LANGUAGE_SNAPSHOT);
    if (!raw)
      return;
    sessionStorage.removeItem(FORM_LANGUAGE_SNAPSHOT);
    const saved = JSON.parse(raw);
    if (saved.path !== window.location.pathname || Date.now() - saved.savedAt > 120000)
      return;
    for (const key of Object.keys(form)) {
      if (Object.prototype.hasOwnProperty.call(saved.form || {}, key))
        form[key] = saved.form[key];
    }
    if (saved.pin && Number.isFinite(Number(saved.pin.latitude)) &&
      Number.isFinite(Number(saved.pin.longitude)))
      pin.value = saved.pin;
    lastAutoLocation.value = saved.lastAutoLocation || '';
    uploads.value = (saved.uploads || []).filter(f => Number(f.response?.id) > 0);
    for (const entry of uploads.value) {
      void request.get(`/files/feedback/${entry.response.id}`, { responseType: 'blob' }).then(blob => {
        const url = URL.createObjectURL(blob);
        imagePreviewUrls.add(url);
        entry.url = url;
      }).catch(() => { });
    }
    return true;
  }
  catch { }
  return false;
}
watch(pin, p => {
  if (!p) {
    form.showOnMap = false;
    return;
  }
  if (!form.location.trim() || form.location === lastAutoLocation.value) {
    const next = `${Number(p.latitude).toFixed(5)}, ${Number(p.longitude).toFixed(5)}`;
    form.location = next;
    lastAutoLocation.value = next;
  }
});
const rules = computed(() => ({ title: [{ required: true, message: t('Enter an issue title'), trigger: 'blur' }], category: [{ required: true, message: t('Choose a category'), trigger: 'change' }], location: [{ required: true, message: t('Enter the affected location'), trigger: 'blur' }], description: [{ required: true, message: t('Describe your concern'), trigger: 'blur' }] }));
onMounted(async () => {
  window.addEventListener('lrt322:before-map-locale-reload', saveDraftForLanguageChange);
  const restoredDraft = restoreDraftAfterLanguageChange();
  const lat = Number(route.query.lat), lng = Number(route.query.lng);
  if (!restoredDraft && route.query.lat != null && route.query.lng != null && Number.isFinite(lat) && Number.isFinite(lng) && Math.abs(lat) <= 90 && Math.abs(lng) <= 180)
    pin.value = { latitude: lat, longitude: lng };
  try {
    const r = await request.get('/lrt/construction/list');
    if (r.code === '200') {
      constructions.value = r.data || [];
      void autoTranslateRows(constructions.value, 'construction');
    }
    if (route.query.constructionId) {
      const id = Number(route.query.constructionId);
      if (constructions.value.some(c => c.id === id))
        form.constructionId = id;
    }
  }
  catch { }
});
onBeforeUnmount(() => {
  window.removeEventListener('lrt322:before-map-locale-reload', saveDraftForLanguageChange);
  imagePreviewUrls.forEach(url => URL.revokeObjectURL(url));
});

function validateImage(file) {
  if (!isUser.value) {
    ElMessage.warning(t('Please log in as a community user'));
    return false;
  }
  const typeOk = ['image/png', 'image/jpeg', 'image/webp'].includes(file.type);
  const extensionOk = /\.(png|jpe?g|webp)$/i.test(file.name);
  if (!typeOk || !extensionOk) {
    ElMessage.error(t('Only PNG JPG or WEBP images'));
    return false;
  }
  if (file.size > 5 * 1024 * 1024) {
    ElMessage.error(t('Image must be under 5 MB'));
    return false;
  }
  return true;
}

function onExceed() {
  ElMessage.warning(t('Image limit reached'));
}

async function previewImage(file) {
  if (file.url && file.url.startsWith('blob:'))
    previewUrl.value = file.url;
  else if (file.raw) {
    const url = URL.createObjectURL(file.raw);
    imagePreviewUrls.add(url);
    file.url = url;
    previewUrl.value = url;
  }
  else if (file.response?.id) {
    try {
      const blob = await request.get(`/files/feedback/${file.response.id}`, { responseType: 'blob' });
      const url = URL.createObjectURL(blob);
      imagePreviewUrls.add(url);
      file.url = url;
      previewUrl.value = url;
    }
    catch {
      return;
    }
  }
  else
    return;
  previewVisible.value = true;
}

async function deleteTemporaryImage(id) {
  try {
    await request.delete(`/files/feedback/pending/${id}`);
  }
  catch { }
}

async function uploadImage({ file, onSuccess, onError }) {
  // Element Plus calls onSuccess with the response body; keep that ID for case submission.
  uploadingCount.value++;
  const fd = new FormData();
  fd.append('file', file);
  try {
    const r = await request.post('/files/upload/feedback', fd, { timeout: 60000 });
    if (r.code === '200' && Number.isInteger(Number(r.data?.id))) {
      const id = Number(r.data.id);
      if (cancelledUploadIds.delete(file.uid)) {
        await deleteTemporaryImage(id);
        onError(new Error('Cancelled'));
        return;
      }
      form.attachmentIds.push(id);
      onSuccess({ id, name: r.data.name });
    }
    else {
      ElMessage.error(t('Image upload failed'));
      onError(new Error(r.msg || 'Upload failed'));
    }
  }
  catch (e) {
    ElMessage.error(t('Image upload failed'));
    onError(e);
  }
  finally {
    uploadingCount.value--;
  }
}

function removeImage(file) {
  if (file.status === 'uploading')
    cancelledUploadIds.add(file.uid);
  const id = Number(file.response?.id || file.serverId);
  if (Number.isInteger(id) && id > 0) {
    form.attachmentIds = form.attachmentIds.filter(x => Number(x) !== id);
    void deleteTemporaryImage(id);
  }
  if (file.url && imagePreviewUrls.has(file.url)) {
    URL.revokeObjectURL(file.url);
    imagePreviewUrls.delete(file.url);
  }
}

async function submit() {
  if (uploadingCount.value > 0) {
    ElMessage.warning(t('Image upload in progress'));
    return;
  }
  if (uploads.value.some(f => f.status === 'fail')) {
    ElMessage.error(t('Image upload failed'));
    return;
  }
  if (!isUser.value) {
    ElMessage.warning(t('Please log in as a community user'));
    router.push('/login');
    return;
  }
  if (!await formRef.value.validate().catch(() => false))
    return;
  saving.value = true;
  try {
    const r = await request.post('/lrt/feedback/submit', { ...form, ...(pin.value ? { latitude: pin.value.latitude, longitude: pin.value.longitude } : {}) });
    if (r.code === '200') {
      ElMessage.success(t('Feedback submitted') + ' · ' + r.data.id);
      router.push('/front/my-feedback');
    }
    else
      ElMessage.error(r.msg || t('Unable to submit'));
  }
  catch { }
  finally {
    saving.value = false;
  }
}
</script>
