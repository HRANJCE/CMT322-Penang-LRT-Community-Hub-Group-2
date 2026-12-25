<template>
  <div v-if="items.length || listError" class="case-gallery">
    <h4>{{ t('Attachments') }}</h4>
    <div v-if="listError">
      <p class="muted">{{ listError }}</p>
      <el-button link type="primary" @click="load(props.feedbackId)">{{ t('Retry loading') }}</el-button>
    </div>
    <div class="case-gallery-grid">
      <div v-for="item in items" :key="item.id" class="case-gallery-item">
        <a v-if="previews[item.id]" :href="previews[item.id]" target="_blank" rel="noopener">
          <img :src="previews[item.id]" :alt="item.originalName" />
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

const props = defineProps({ feedbackId: { type: Number, default: 0 } });
const items = ref([]);
const previews = ref({});
const errors = ref({});
const listError = ref('');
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
  if (!id) return;
  try {
    const result = await request.get(`/lrt/feedback/${id}/attachments`, { signal });
    if (current !== sequence) return;
    if (result.code !== '200') {
      listError.value = result.msg || t('Unable to load image');
      return;
    }
    items.value = result.data || [];
    const entries = [...items.value];
    for (let i = 0; i < entries.length && current === sequence; i += 3) {
      await Promise.all(entries.slice(i, i + 3).map(item => fetchImage(item, current, signal)));
    }
  } catch (e) {
    if (current === sequence) listError.value = e.userMessage || t('Unable to load image');
  }
}

function retry(item) {
  void fetchImage(item, sequence);
}

watch(() => props.feedbackId, load, { immediate: true });
onUnmounted(() => {
  sequence++;
  controller?.abort();
  clean();
});
</script>
