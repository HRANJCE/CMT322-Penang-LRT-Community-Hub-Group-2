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
        <template #default="{row}">{{row.title}}</template>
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
      <el-table-column prop="attachmentCount" :label="t('Attachments')" width="110"/>
      <el-table-column :label="t('Details')" width="95">
        <template #default="{row}">
          <el-button link type="primary" @click="open(row)">{{t('View')}}</el-button>
        </template>
      </el-table-column>
    </el-table>
    <div v-if="listError" class="u-my-16">
      <el-alert :title="listError" type="warning" :closable="false" />
      <el-button link type="primary" @click="load()">{{ t('Retry loading') }}</el-button>
    </div>
    <el-empty v-if="!records.length&&!loading&&!listError" :description="t('You have not submitted feedback yet')"/>
    <el-dialog v-model="visible" :close-on-click-modal="!saving" :close-on-press-escape="!saving" :show-close="!saving" :title="t('Case #') + selected?.id" width="min(640px,96%)">
      <div v-if="selected" class="u-mb-18">
        <h3>{{ t('Issue title') }}</h3>
        <FeedbackTranslationText :key="selected.id + '-title'" :raw="selected.title" :entry="entry('field','title',selected.title)" />
        <p class="muted">{{ t('Location') }} · {{ selected.createdAt }}</p>
        <FeedbackTranslationText :key="selected.id + '-location'" :raw="selected.location" :entry="entry('field','location',selected.location)" />
        <h3>{{ t('Description') }}</h3>
        <FeedbackTranslationText :key="selected.id + '-description'" :raw="selected.description" :entry="entry('field','description',selected.description)" />
      </div>
      <p v-if="selected?.publicationStatus && selected.publicationStatus !== 'NOT_REQUESTED'" class="muted">
        {{ t('Public sharing review') }}: {{ enumLabel(selected.publicationStatus) }}
      </p>
      <div v-if="selected && Number(selected.showOnMap) === 1 && selected.publicationStatus !== 'REJECTED'" class="u-my-16">
        <h3>{{ t('Public map details') }}</h3>
        <p class="muted">{{ t('Map detail sharing notice') }}</p>
        <p>{{ t('Public sharing review') }}: {{ enumLabel(selected.mapDetailState || 'NOT_REQUESTED') }}</p>
        <el-button v-if="!['MAP_DETAILS_REQUEST','MAP_DETAILS_APPROVE'].includes(selected.mapDetailState)"
          type="primary" plain :loading="saving" @click="setMapDetails(true)">{{ t('Share original report and photos') }}</el-button>
        <el-button v-else plain :loading="saving" @click="setMapDetails(false)">{{ t('Hide public map details') }}</el-button>
      </div>
      <div v-if="selected?.latitude != null && selected?.longitude != null" class="lrt-feedback-location-map">
        <h3>{{t('Reported location')}}</h3>
        <LrtMap mode="read" :markers="[selected]" height="220px" />
      </div>
      <AttachmentGallery v-if="visible && selected" :key="galleryRevision" :feedback-id="Number(selected.id)" :history="history"/>
      <h3>{{t('Latest official response')}}</h3>
      <div v-if="selected?.staffReply" class="response-box">
        <FeedbackTranslationText :key="selected.id + '-reply'" :raw="selected.staffReply" :entry="entry('field','staffReply',selected.staffReply)" />
      </div>
      <p v-else class="response-box">{{ t('No staff response yet') }}</p>
      <h3>{{t('Case history')}}</h3>
      <p v-if="historyLoading" class="muted">{{ t('Loading') }}</p>
      <div v-if="historyError">
        <el-alert :title="historyError" type="warning" :closable="false" />
        <el-button link type="primary" @click="loadHistory()">{{ t('Retry loading') }}</el-button>
      </div>
      <el-timeline>
        <el-timeline-item v-for="h in history.filter(entry => !['MAP_REPLY_PUBLISH','MAP_REPLY_HIDE'].includes(entry.actionType))" :key="h.id" :timestamp="h.createdAt">
          <b>{{enumLabel(h.newStatus)}}</b> · {{enumLabel(h.operatorRole)}} <el-tag v-if="Number(h.attachmentCount) > 0" size="small" type="info">{{ t('Attachments') }}: {{ h.attachmentCount }}</el-tag><div v-if="h.note" class="muted">
            <span v-if="isInitialFeedbackHistory(h)">{{ t('Feedback received for review') }}</span>
            <FeedbackTranslationText v-else-if="isReplyHistory(h)" :raw="h.note" :entry="entry('history',String(h.id),h.note)" />
            <span v-else>{{ h.note }}</span>
          </div>
        </el-timeline-item>
      </el-timeline>
      <el-divider/>
      <h3>{{t('Add a reply')}}</h3>
      <p class="muted">{{ t('Private translation notice') }}</p>
      <el-input :disabled="saving" v-model="reply" type="textarea" :rows="3" maxlength="5000" show-word-limit />
      <el-upload v-model:file-list="replyImages" multiple :limit="5" :http-request="uploadEvidence"
        :before-upload="validateEvidence" :on-remove="removeEvidence" :on-exceed="imageLimit"
        accept="image/png,image/jpeg,image/webp" list-type="picture" :disabled="saving">
        <el-button :disabled="saving">{{t('Add images (max 5 MB each)')}}</el-button>
      </el-upload>
      <div v-if="imageFailures.length" class="u-mb-18">
  <el-alert :title="t('Some images failed to upload. Retry the image or explicitly remove it before submitting.')" type="warning" show-icon :closable="false" />
  <div v-for="failure in imageFailures" :key="failure.key" class="u-my-16">
    <span>{{ failure.name }}: {{ failure.message }}</span>
    <el-button link type="danger" :disabled="saving" @click="discardFailure(failure.key)">{{ t('Remove failed image') }}</el-button>
  </div>
</div>
      <p class="muted">{{ t('Evidence will be saved with this case after you send your reply.') }}</p>
      <el-button type="primary" :loading="saving" :disabled="pendingUploads > 0" @click="sendReply" class="u-mt-12">{{t('Send reply / reopen case')}}</el-button>
      <el-button v-if="selected?.status === 'RESOLVED'" :disabled="pendingUploads > 0" :loading="saving" @click="confirmCase" class="u-mt-12">{{t('Confirm resolved and close case')}}</el-button>
    </el-dialog>
  </div>
</template>
<script setup>
import { onScopeDispose } from 'vue';
import { t, enumLabel, language } from "@/i18n/index.js";
import { ref, onMounted, onUnmounted, watch } from 'vue';
import { useRoute } from 'vue-router';
import AttachmentGallery from '@/components/AttachmentGallery.vue';
import LrtMap from '@/components/LrtMap.vue';
import { stationByCode, stationName } from '@/data/mutiaraStations.js';
import request from '@/utils/request.js';
import { attachmentId, submittedAttachmentIds, validateImageFile, postImage, recordImageFailure, clearImageFailure } from '@/utils/imageUploads.js';
import FeedbackTranslationText from '@/components/FeedbackTranslationText.vue';
import { useFeedbackTranslations, isInitialFeedbackHistory, isReplyHistory } from '@/utils/useFeedbackTranslations.js';
import { ElMessage, ElMessageBox } from 'element-plus';
import { useSmartRefresh } from '@/utils/useSmartRefresh.js';

const records = ref([]), loading = ref(false), visible = ref(false), selected = ref(null);
const history = ref([]), reply = ref(''), saving = ref(false), route = useRoute();
const { entry } = useFeedbackTranslations(selected, visible);
const replyImages = ref([]), pendingUploads = ref(0), galleryRevision = ref(0);
const cancelledEvidenceUploadIds = new Set(), activeEvidenceUploadIds = new Set();

const imageFailures = ref([]);
const discardFailure = key => { imageFailures.value = imageFailures.value.filter(item => item.key !== key); };
const historyLoading = ref(false), historyError = ref(''), listError = ref('');
let historySequence = 0;
let loadSequence = 0;
let loadController = null;

onScopeDispose(() => {
  loadSequence++;
  historySequence++;
  loadController?.abort();
});

async function load(silent = false) {
  silent = silent === true;
  if (silent && loading.value) return false;
  const sequence = ++loadSequence;
  loadController?.abort();
  loadController = new AbortController();
  if (!silent)
    loading.value = true;
  try {
    const r = await request.get('/lrt/feedback/mine', { silentError: silent, signal: loadController.signal });
    if (sequence !== loadSequence) return false;
    if (r.code === '200') {
      records.value = r.data || [];
      listError.value = '';
      return true;
    }
    if (!silent) listError.value = r.msg || t('Unable to load feedback cases');
    return false;
  }
  catch (error) {
    if (!silent && sequence === loadSequence) listError.value = error.userMessage || t('Unable to load feedback cases');
    return false;
  }
  finally {
    if (!silent && sequence === loadSequence)
      loading.value = false;
  }
}

async function open(row) {
  if (!row) return;
  if (visible.value && selected.value?.id !== row.id) {
    if (saving.value || pendingUploads.value > 0 || reply.value.trim() || replyImages.value.length || imageFailures.value.length) {
      ElMessage.warning(t('Finish or discard your current reply before opening another case.'));
      return;
    }
  }
  selected.value = row;
  galleryRevision.value++;
  visible.value = true;
  await loadHistory();
}

async function loadHistory() {
  const id = selected.value?.id;
  if (!id || !visible.value) return;
  const sequence = ++historySequence;
  historyLoading.value = true;
  historyError.value = '';
  history.value = [];
  try {
    const r = await request.get('/lrt/feedback/history/' + id, { silentError: true });
    if (sequence !== historySequence || !visible.value) return;
    if (r.code === '200') history.value = r.data || [];
    else historyError.value = r.msg || t('Unable to load case history');
  } catch (error) {
    if (sequence === historySequence) historyError.value = error.userMessage || t('Unable to load case history');
  } finally {
    if (sequence === historySequence) historyLoading.value = false;
  }
}

async function setMapDetails(consent) {
  if (saving.value || !selected.value) return;
  const id = selected.value.id;
  try {
    await ElMessageBox.confirm(t(consent ? 'Map detail sharing notice' : 'Hide public map details notice'),
      t('Public map details'), { type: 'warning' });
  } catch { return; }
  if (!selected.value || selected.value.id !== id || saving.value) return;
  saving.value = true;
  try {
    const r = await request.put('/lrt/feedback/map-details/' + id, { consent, version: selected.value.version });
    if (r.code === '200') { ElMessage.success(t('Case updated')); await refreshCase(); }
    else { ElMessage.error(r.msg); if (String(r.code) === '409') await refreshCase(); }
  } catch { /* transport errors handled by request interceptor */ }
  finally { saving.value = false; }
}

async function sendReply() {
  if (saving.value || !selected.value) return;
  if (pendingUploads.value > 0) {
    ElMessage.warning(t('Image upload in progress'));
    return;
  }
  let attachmentIds;
  try { attachmentIds = submittedAttachmentIds(replyImages.value, imageFailures.value); }
  catch { ElMessage.error(t('Image upload failed')); return; }
  if (!reply.value.trim() && !attachmentIds.length) {
    ElMessage.warning(t('Add a message or attach evidence'));
    return;
  }
  saving.value = true;
  try {
    const r = await request.put('/lrt/feedback/reply/' + selected.value.id, {
      reply: reply.value,
      version: selected.value.version,
      attachmentIds
    });
    if (r.code === '200') {
      ElMessage.success(t('Reply sent'));
      reply.value = '';
      replyImages.value = [];
      imageFailures.value = [];
      if (!await load()) return;
      const next = records.value.find(x => x.id === selected.value.id);
      if (next)
        await open(next);
    }
    else {
      ElMessage.error(r.msg);
      if (String(r.code) === '409') await refreshCase();
    }
  }
  catch { /* Request interceptor reports transport failures. */ }
  finally {
    saving.value = false;
  }
}

async function refreshCase() {
  const id = selected.value?.id;
  if (!await load()) return;
  const next = records.value.find(row => row.id === id);
  if (next) await open(next);
}

async function confirmCase() {
  if (saving.value || !selected.value || selected.value.status !== 'RESOLVED' || pendingUploads.value > 0) return;
  if (reply.value.trim() || replyImages.value.length || imageFailures.value.length) {
    ElMessage.warning(t('Send or remove your unsent reply and images before closing the case.'));
    return;
  }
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
  } catch { /* Request interceptor reports transport failures. */ } finally {
    saving.value = false;
  }
}

function validateEvidence(file) {
  const error = validateImageFile(file);
  if (error) { imageFailures.value = recordImageFailure(imageFailures.value, file, t(error)); ElMessage.error(t(error)); return false; }
  return true;
}

function imageLimit() {
  ElMessage.warning(t('Image limit reached'));
}

async function uploadEvidence({ file }) {
  activeEvidenceUploadIds.add(file.uid);
  pendingUploads.value++;
  try {
    const data = await postImage(request, '/files/upload/feedback', file);
    const id = attachmentId(data);
    if (!id) throw new Error('Image upload failed');
    if (cancelledEvidenceUploadIds.delete(file.uid) || !replyImages.value.some(item => item.uid === file.uid)) {
      await deletePendingImage(id);
      throw new Error('Cancelled');
    }
    imageFailures.value = clearImageFailure(imageFailures.value, file);
    return { id, name: data.name };
  } catch (error) {
    if (error.message !== 'Cancelled' && !cancelledEvidenceUploadIds.has(file.uid) && visible.value) {
      const message = error.userMessage || t('Image upload failed');
      imageFailures.value = recordImageFailure(imageFailures.value, file, message);
      ElMessage.error(message);
    }
    throw error;
  } finally {
    activeEvidenceUploadIds.delete(file.uid);
    cancelledEvidenceUploadIds.delete(file.uid);
    pendingUploads.value--;
  }
}

async function deletePendingImage(id) {
  if (Number(id) > 0) {
    try { await request.delete(`/files/feedback/pending/${id}`); } catch { }
  }
}

function removeEvidence(item) {
  if (activeEvidenceUploadIds.has(item.uid)) cancelledEvidenceUploadIds.add(item.uid);
  void deletePendingImage(attachmentId(item.response));
}

watch(visible, isOpen => {
  if (!isOpen) {
    historySequence++;
    reply.value = '';
    imageFailures.value = [];
    for (const item of replyImages.value) {
      if (activeEvidenceUploadIds.has(item.uid)) cancelledEvidenceUploadIds.add(item.uid);
      void deletePendingImage(attachmentId(item.response));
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
onMounted(() => {
  init();
  window.addEventListener('lrt322:notification-visit', openQuery);
});
onUnmounted(() => {
  window.removeEventListener('lrt322:notification-visit', openQuery);
  for (const item of replyImages.value) {
    if (activeEvidenceUploadIds.has(item.uid)) cancelledEvidenceUploadIds.add(item.uid);
    void deletePendingImage(attachmentId(item.response));
  }
});
useSmartRefresh(() => load(true), { intervalMs: 30000, enabled: () => !visible.value && !saving.value });
</script>
