<template>
<div class="lrt-container lrt-section my-feedback-page">
    <div class="page-hero">
      <span class="lrt-kicker">{{t('CASE TRACKING')}}</span>
      <h1>{{t('My Feedback')}}</h1>
      <p>{{t('Follow your submitted concerns and responses from the project team.')}}</p>
    </div>
    <el-button type="primary" @click="$router.push('/front/feedback')" class="u-mb-18">{{t('+ New feedback')}}</el-button>
    <el-table :data="records" v-loading="loading" stripe class="lrt-table">
      <el-table-column prop="id" :label="t('Case #')" width="90"/>
      <el-table-column :label="t('Subject')" min-width="210">
        <template #default="{row}">{{content(row,'title')}}</template>
      </el-table-column>
      <el-table-column :label="t('Category')" min-width="120">
        <template #default="{row}">{{enumLabel(row.category)}}</template>
      </el-table-column>
      <el-table-column prop="createdAt" :label="t('Submitted')" min-width="170"/>
      <el-table-column :label="t('Related station')" min-width="120">
        <template #default="{row}">
          <span>{{ row.stationCode ? `${row.stationCode} · ${stationName(stationByCode(row.stationCode), language.locale)}` : '—' }}</span>
        </template>
      </el-table-column>
      <el-table-column :label="t('Status')" min-width="140">
        <template #default="{row}">
          <el-tag :type="row.status==='RESOLVED'||row.status==='CLOSED'?'success':row.status==='SUBMITTED'?'info':'warning'">{{enumLabel(row.status)}}</el-tag>
        </template>
      </el-table-column>
      <el-table-column :label="t('Details')" width="95">
        <template #default="{row}">
          <el-button link type="primary" @click="open(row)">{{t('View')}}</el-button>
        </template>
      </el-table-column>
    </el-table>
    <el-empty v-if="!records.length&&!loading" :description="t('You have not submitted feedback yet')"/>
    <el-dialog v-model="visible" :title="t('Case #') + selected?.id + ' · ' + content(selected,'title')" width="min(640px,96%)">
      <p class="muted">{{content(selected,'location')}} · {{selected?.createdAt}}</p>
      <p class="u-pre-wrap">{{content(selected,'description')}}</p>
      <el-button v-if="selected" class="u-mb-18" :loading="selected.__translationState?.[language.locale] === 'loading'"
        @click="translateFeedbackCase(selected, history)">{{ t('External translation') }}</el-button>
      <p v-if="selected?.publicationStatus && selected.publicationStatus !== 'NOT_REQUESTED'" class="muted">
        {{ t('Public sharing review') }}: {{ enumLabel(selected.publicationStatus) }}
      </p>
      <div v-if="selected?.latitude != null && selected?.longitude != null" class="lrt-feedback-location-map">
        <h3>{{t('Reported location')}}</h3>
        <LrtMap mode="read" :markers="[selected]" height="220px" />
      </div>
      <AttachmentGallery :key="galleryRevision" :feedback-id="selected?.id||0"/>
      <h3>{{t('Latest official response')}}</h3>
      <p class="response-box">{{selected?.staffReply ? content(selected,'staffReply') : t('No staff response yet')}}</p>
      <h3>{{t('Case history')}}</h3>
      <el-timeline>
        <el-timeline-item v-for="h in history" :key="h.id" :timestamp="h.createdAt">
          <b>{{enumLabel(h.newStatus)}}</b> · {{enumLabel(h.operatorRole)}}<div v-if="h.note" class="muted">{{h.operatorRole==='USER' && h.newStatus==='SUBMITTED' ? t('Feedback received for review') : content(h,'note')}}</div>
        </el-timeline-item>
      </el-timeline>
      <el-divider/>
      <h3>{{t('Add a reply')}}</h3>
      <el-input v-model="reply" type="textarea" :rows="3" maxlength="5000" show-word-limit />
      <el-upload v-model:file-list="replyImages" multiple :limit="5" :http-request="uploadEvidence"
        :before-upload="validateEvidence" :on-remove="removeEvidence" :on-exceed="imageLimit"
        accept="image/png,image/jpeg,image/webp" list-type="picture" :disabled="saving">
        <el-button :disabled="saving">{{t('Add images (max 5 MB each)')}}</el-button>
      </el-upload>
      <p class="muted">{{ t('Evidence will be saved with this case after you send your reply.') }}</p>
      <el-button type="primary" :loading="saving" :disabled="pendingUploads > 0" @click="sendReply" class="u-mt-12">{{t('Send reply / reopen case')}}</el-button>
      <el-button v-if="selected?.status === 'RESOLVED'" :loading="saving" @click="confirmCase" class="u-mt-12">{{t('Confirm resolved and close case')}}</el-button>
    </el-dialog>
  </div>
</template>
<script setup>
import { t, enumLabel, content, displayName, language } from "@/i18n/index.js";
import { ref, onMounted, onUnmounted, watch } from 'vue';
import { useRoute } from 'vue-router';
import AttachmentGallery from '@/components/AttachmentGallery.vue';
import LrtMap from '@/components/LrtMap.vue';
import { stationByCode, stationName } from '@/data/mutiaraStations.js';
import request from '@/utils/request.js';
import { autoTranslateFeedbackRows, translateFeedbackCase } from '@/utils/autoTranslate.js';
import { ElMessage } from 'element-plus';
import { useSmartRefresh } from '@/utils/useSmartRefresh.js';

const records = ref([]), loading = ref(false), visible = ref(false), selected = ref(null);
const history = ref([]), reply = ref(''), saving = ref(false), route = useRoute();
const replyImages = ref([]), pendingUploads = ref(0), galleryRevision = ref(0);
const cancelledEvidenceUploadIds = new Set();

async function load(silent = false) {
  if (!silent)
    loading.value = true;
  try {
    const r = await request.get('/lrt/feedback/mine');
    if (r.code === '200') {
      records.value = r.data || [];
      void autoTranslateFeedbackRows(records.value);
    }
    else if (!silent)
      ElMessage.error(r.msg);
  }
  catch { }
  finally {
    if (!silent)
      loading.value = false;
  }
}

async function open(row) {
  selected.value = row;
  galleryRevision.value++;
  visible.value = true;
  history.value = [];
  try {
    const r = await request.get('/lrt/feedback/history/' + row.id);
    if (r.code === '200') {
      history.value = r.data || [];
      void autoTranslateFeedbackRows([row], { [row.id]: history.value });
    }
  }
  catch { }
}

async function sendReply() {
  if (!reply.value.trim() && !replyImages.value.some(x => x.status === 'success')) {
    ElMessage.warning(t('Add a message or attach evidence'));
    return;
  }
  if (pendingUploads.value > 0 || replyImages.value.some(x => x.status === 'fail')) {
    ElMessage.warning(t('Image upload in progress'));
    return;
  }
  saving.value = true;
  try {
    const r = await request.put('/lrt/feedback/reply/' + selected.value.id, {
      reply: reply.value,
      version: selected.value.version,
      attachmentIds: replyImages.value.map(item => Number(item.response?.id)).filter(x => x > 0)
    });
    if (r.code === '200') {
      ElMessage.success(t('Reply sent'));
      reply.value = '';
      replyImages.value = [];
      await load();
      const next = records.value.find(x => x.id === selected.value.id);
      if (next)
        await open(next);
    }
    else {
      ElMessage.error(r.msg);
      if (String(r.code) === '409') await refreshCase();
    }
  }
  finally {
    saving.value = false;
  }
}

async function refreshCase() {
  const id = selected.value?.id;
  await load();
  const next = records.value.find(row => row.id === id);
  if (next) await open(next);
}

async function confirmCase() {
  saving.value = true;
  try {
    const r = await request.put(`/lrt/feedback/confirm/${selected.value.id}`,
      { version: selected.value.version });
    if (r.code === '200') {
      ElMessage.success(t('Case updated'));
      await refreshCase();
    } else {
      ElMessage.error(r.msg);
      if (String(r.code) === '409') await refreshCase();
    }
  } finally {
    saving.value = false;
  }
}

function validateEvidence(file) {
  if (!['image/png', 'image/jpeg', 'image/webp'].includes(file.type) ||
      !/\.(png|jpe?g|webp)$/i.test(file.name)) {
    ElMessage.error(t('Only PNG JPG or WEBP images'));
    return false;
  }
  if (file.size > 5 * 1024 * 1024) {
    ElMessage.error(t('Image must be under 5 MB'));
    return false;
  }
  return true;
}

function imageLimit() {
  ElMessage.warning(t('Image limit reached'));
}

async function uploadEvidence({ file, onSuccess, onError }) {
  pendingUploads.value++;
  const data = new FormData();
  data.append('file', file);
  try {
    const r = await request.post('/files/upload/feedback', data, { timeout: 60000 });
    if (r.code === '200') {
      if (cancelledEvidenceUploadIds.delete(file.uid)) {
        await deletePendingImage(r.data?.id);
        onError(new Error('Cancelled'));
      } else {
        onSuccess(r.data);
      }
    } else {
      onError(new Error(r.msg || 'Upload failed'));
    }
  } catch (e) {
    onError(e);
  } finally {
    pendingUploads.value--;
  }
}

async function deletePendingImage(id) {
  if (Number(id) > 0) {
    try { await request.delete(`/files/feedback/pending/${id}`); } catch { }
  }
}

function removeEvidence(item) {
  if (item.status === 'uploading') cancelledEvidenceUploadIds.add(item.uid);
  void deletePendingImage(item.response?.id);
}

watch(visible, isOpen => {
  if (!isOpen && replyImages.value.length) {
    for (const item of replyImages.value) {
      if (item.status === 'uploading') cancelledEvidenceUploadIds.add(item.uid);
      void deletePendingImage(item.response?.id);
    }
    replyImages.value = [];
  }
});

async function openQuery() {
  const id = Number(route.query.case);
  if (id) {
    const row = records.value.find(x => x.id === id);
    if (row)
      await open(row);
  }
}

async function init() {
  await load();
  await openQuery();
}
watch(() => language.locale, () => {
  void autoTranslateFeedbackRows(records.value);
  if (selected.value && visible.value)
    void autoTranslateFeedbackRows([selected.value], { [selected.value.id]: history.value });
});
onMounted(() => {
  init();
  window.addEventListener('lrt322:notification-visit', openQuery);
});
onUnmounted(() => {
  window.removeEventListener('lrt322:notification-visit', openQuery);
  for (const item of replyImages.value) {
    if (item.status === 'uploading') cancelledEvidenceUploadIds.add(item.uid);
    void deletePendingImage(item.response?.id);
  }
});
useSmartRefresh(() => load(true), { intervalMs: 30000, enabled: () => !visible.value && !saving.value });
</script>
