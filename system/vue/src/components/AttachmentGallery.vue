<template>
  <div v-if="feedbackId" class="case-gallery">
    <h4>{{ t('Attachments') }}<span v-if="!loading && !listError"> ({{ items.length }})</span></h4>
    <p v-if="loading" class="muted">{{ t('Loading') }}</p>
    <p v-else-if="!listError && !items.length" class="muted">{{ t('No attachments in this case') }}</p>
    <div v-if="listError">
      <p class="muted">{{ listError }}</p>
      <el-button link type="primary" @click="load(props.feedbackId)">{{ t('Retry loading') }}</el-button>
    </div>
    <div class="case-gallery-grid">
      <div v-for="item in items" :key="item.id" class="case-gallery-item">
        <p class="muted">{{ historyLabel(item) }} · {{ item.createdAt }}</p>
        <a v-if="previews[item.id]" :href="previews[item.id]" target="_blank" rel="noopener">
          <img :src="previews[item.id]" :alt="item.originalName" @error="brokenImage(item)" />
          <span>{{ item.originalName }}</span>
        </a>
        <div v-else>
          <span>{{ item.originalName }}</span>
          <p class="muted">{{ errors[item.id] || t('Loading') }}</p>
          <el-button v-if="errors[item.id]" link type="primary" @click="retry(item)">
            {{ t('Retry loading') }}
          </el-button>
        </div>
      </div>
    </div>
  </div>
</template>
<script setup>
import { ref, watch, onUnmounted } from 'vue';
import request from '@/utils/request.js';
import { t } from '@/i18n/index.js';

const props = defineProps({ feedbackId: { type: Number, default: 0 }, history: { type: Array, default: () => [] }, revision: { type: Number, default: 0 } });
const items = ref([]);
const previews = ref({});
const errors = ref({});
const listError = ref('');
const loading = ref(false);
let sequence = 0;
let controller = null;

function clean() {
  Object.values(previews.value).forEach(url => URL.revokeObjectURL(url));
  previews.value = {};
  errors.value = {};
  listError.value = '';
  items.value = [];
}

async function fetchImage(item, current, signal = controller?.signal) {
  try {
    const blob = await request.get(`/files/feedback/${item.id}`, { responseType: 'blob', signal, silentError: true });
    if (!(blob instanceof Blob) || !String(blob.type).startsWith('image/')) {
      throw Object.assign(new Error('Unexpected image response'), { userMessage: t('Unexpected server response') });
    }
    if (current !== sequence) return;
    const previous = previews.value[item.id];
    if (previous) URL.revokeObjectURL(previous);
    previews.value = { ...previews.value, [item.id]: URL.createObjectURL(blob) };
    errors.value = { ...errors.value, [item.id]: false };
  } catch (e) {
    if (current === sequence) errors.value = { ...errors.value, [item.id]: e.userMessage || t('Unable to load image') };
  }
}

async function load(id) {
  const current = ++sequence;
  controller?.abort();
  controller = new AbortController();
  const signal = controller.signal;
  clean();
  loading.value = Boolean(id);
  if (!id) return;
  try {
    const result = await request.get(`/lrt/feedback/${id}/attachments`, { signal, silentError: true });
    if (current !== sequence) return;
    if (result.code !== '200') {
      listError.value = result.msg || t('Unable to load image');
      return;
    }
    if (!Array.isArray(result.data)) throw new Error('Invalid attachment list');
    items.value = result.data;
    loading.value = false;
    const entries = [...items.value];
    for (let i = 0; i < entries.length && current === sequence; i += 3) {
      await Promise.all(entries.slice(i, i + 3).map(item => fetchImage(item, current, signal)));
    }
  } catch (e) {
    if (current === sequence) listError.value = e.userMessage || t('Unable to load image');
  } finally {
    if (current === sequence) loading.value = false;
  }
}

function retry(item) {
  errors.value = { ...errors.value, [item.id]: false };
  void fetchImage(item, sequence);
}

function brokenImage(item) {
  const url = previews.value[item.id];
  if (url) URL.revokeObjectURL(url);
  previews.value = { ...previews.value, [item.id]: null };
  errors.value = { ...errors.value, [item.id]: t('Unable to load image') };
}

function historyLabel(item) {
  const event = props.history.find(h => Number(h.id) === Number(item.historyId));
  if (!item.historyId || event?.actionType === 'SUBMIT') return t('Initial submission images');
  if (event?.actionType === 'REPLY') return t('Reply images');
  return t('Case attachment');
}

watch(() => [props.feedbackId, props.revision], ([id]) => load(id), { immediate: true });
onUnmounted(() => {
  sequence++;
  controller?.abort();
  clean();
});
</script>
