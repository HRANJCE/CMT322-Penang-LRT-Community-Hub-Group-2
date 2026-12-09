<template>
  <div v-if="items.length || listError" class="case-gallery">
    <h4>{{ t('Attachments') }}</h4>
    <div v-if="listError">
      <p class="muted">{{ t('Unable to load image') }}</p>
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
          <p class="muted">{{ errors[item.id] ? t('Unable to load image') : t('Loading') }}</p>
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
const listError = ref(false);
let sequence = 0;

function clean() {
  Object.values(previews.value).forEach(url => URL.revokeObjectURL(url));
  previews.value = {};
  errors.value = {};
  listError.value = false;
  items.value = [];
}

async function fetchImage(item, current) {
  try {
    const blob = await request.get(`/files/feedback/${item.id}`, { responseType: 'blob' });
    if (!(blob instanceof Blob) || !String(blob.type).startsWith('image/')) {
      throw new Error('Server did not return an image');
    }
    if (current !== sequence) return;
    const previous = previews.value[item.id];
    if (previous) URL.revokeObjectURL(previous);
    previews.value = { ...previews.value, [item.id]: URL.createObjectURL(blob) };
    errors.value = { ...errors.value, [item.id]: false };
  } catch {
    if (current === sequence) errors.value = { ...errors.value, [item.id]: true };
  }
}

async function load(id) {
  const current = ++sequence;
  clean();
  if (!id) return;
  try {
    const result = await request.get(`/lrt/feedback/${id}/attachments`);
    if (current !== sequence) return;
    if (result.code !== '200') {
      listError.value = true;
      return;
    }
    items.value = result.data || [];
    await Promise.all(items.value.map(item => fetchImage(item, current)));
  } catch {
    if (current === sequence) listError.value = true;
  }
}

function retry(item) {
  void fetchImage(item, sequence);
}

watch(() => props.feedbackId, load, { immediate: true });
onUnmounted(() => {
  sequence++;
  clean();
});
</script>
