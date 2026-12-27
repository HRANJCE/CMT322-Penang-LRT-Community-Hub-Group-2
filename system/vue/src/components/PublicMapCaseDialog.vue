<template>
  <el-dialog :model-value="modelValue" @update:model-value="$emit('update:modelValue', $event)"
    :title="t('Public case details')" width="min(980px, 95vw)" top="4vh" append-to-body
    :z-index="5000" :close-on-click-modal="false" class="lrt-public-case-dialog" destroy-on-close>
    <div v-if="item" class="lrt-public-case">
      <header class="lrt-case-header">
        <div>
          <h2>{{ t('Case #') }}{{ item.id }} · {{ label('title') }}</h2>
          <p class="lrt-case-location">{{ label('location') }}<span v-if="point"> · {{ point }}</span></p>
        </div>
        <div class="lrt-case-tags">
          <el-tag effect="plain">{{ enumLabel(detail?.category || item.category) }}</el-tag>
          <el-tag :type="done ? 'success' : 'warning'" effect="light">{{ enumLabel(detail?.status || item.status) }}</el-tag>
        </div>
      </header>
      <div v-if="state === 'loading'" class="lrt-case-empty">{{ t('Loading') }}</div>
      <div v-else-if="state === 'error'" class="lrt-case-empty">
        <p>{{ t('Unable to load public map details') }}</p>
        <el-button @click="$emit('retry')">{{ t('Retry loading') }}</el-button>
      </div>
      <div v-else-if="state === 'incompatible'" class="lrt-case-empty">{{ t('Map detail service version mismatch') }}</div>
      <div v-else-if="state !== 'ready' || !detail" class="lrt-case-empty">
        <p>{{ t('Map details not published') }}</p>
        <p>{{ t('Public map details require consent and review') }}</p>
      </div>
      <div v-else class="lrt-case-grid">
        <main class="lrt-case-report">
          <section class="lrt-case-section">
            <h3>{{ t('Issue and requested action') }}</h3>
            <p v-if="detail.createdAt" class="lrt-case-date">{{ t('Submitted') }} · {{ detail.createdAt }}</p>
            <p class="lrt-case-text">{{ detail.description || '—' }}</p>
          </section>
          <section class="lrt-case-section">
            <h3>{{ t('Reported photos') }}</h3>
            <p v-if="!images.length" class="lrt-case-date">{{ t('No photos attached') }}</p>
            <div v-else class="lrt-case-images">
              <a v-for="(id,i) in images" :key="id" :href="imageUrl(id)" target="_blank" rel="noopener noreferrer"
                :aria-label="t('Open reported photo') + ' ' + (i+1)">
                <img v-if="!failedImages.has(id)" :src="imageUrl(id)" :alt="t('Reported photos') + ' ' + (i+1)"
                  loading="lazy" @error="failedImages.add(id)" />
                <span v-else>{{ t('Image unavailable') }}</span>
              </a>
            </div>
            <p v-if="images.length" class="lrt-case-date">{{ t('Open reported photo') }}</p>
          </section>
        </main>
        <section class="lrt-case-discussion" :aria-label="t('Public reply history')">
          <div class="lrt-case-discussion-head">
            <h3>{{ t('Public reply history') }}</h3>
            <span>{{ t('Public replies: {count}', {count: replies.length}) }}</span>
          </div>
          <p v-if="!replies.length" class="lrt-case-empty">{{ t('No public response yet') }}</p>
          <ol v-else class="lrt-case-timeline">
            <li v-for="entry in replies" :key="entry.id" :class="{ 'lrt-case-admin': entry.role === 'ADMIN' }">
              <div class="lrt-case-reply-head">
                <span class="lrt-case-author">{{ enumLabel(entry.role || 'OFFICIAL') }}</span>
                <time>{{ entry.createdAt }}</time>
              </div>
              <span v-if="entry.status" class="lrt-case-reply-status">{{ enumLabel(entry.status) }}</span>
              <p class="lrt-case-text">{{ entry.text }}</p>
            </li>
          </ol>
        </section>
      </div>
    </div>
    <template #footer>
      <el-button @click="$emit('update:modelValue', false)">{{ t('Close') }}</el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import { computed, reactive, watch } from 'vue';
import { t, enumLabel, language } from '@/i18n/index.js';
import request from '@/utils/request.js';
import { validPoint } from '@/utils/mapCoordinates.js';

const props = defineProps({ modelValue: Boolean, item: Object, detail: Object, state: String });
defineEmits(['update:modelValue', 'retry']);
const failedImages = reactive(new Set());
watch(() => [props.item?.id, props.modelValue], () => failedImages.clear());
const done = computed(() => ['RESOLVED','CLOSED'].includes(props.detail?.status || props.item?.status));
const point = computed(() => validPoint(props.detail || props.item)
  ? [Number((props.detail || props.item).latitude).toFixed(5), Number((props.detail || props.item).longitude).toFixed(5)].join(', ') : '');
function label(field) {
  return props.item?.__translations?.[language.locale]?.[field] || props.detail?.[field] || props.item?.[field] || '';
}
const replies = computed(() => Array.isArray(props.detail?.replies) ? props.detail.replies : []);
const images = computed(() => Array.isArray(props.detail?.imageIds)
  ? props.detail.imageIds.map(Number).filter(id => Number.isSafeInteger(id) && id > 0).slice(0, 5) : []);
function imageUrl(id) {
  return request.getUri({url: `/files/public-map/${Number(props.item.id)}/${Number(id)}`});
}
</script>

<style>
.lrt-public-case-dialog.el-dialog {
  border-radius: 16px;
  max-height: 92vh;
  display: flex;
  flex-direction: column;
}
.lrt-public-case-dialog .el-dialog__body { overflow: auto; min-height: 0; }
.lrt-public-case-dialog .el-dialog__header { flex-shrink: 0; padding-bottom: 10px; }
.lrt-public-case-dialog .el-dialog__footer { flex-shrink: 0; padding-top: 12px; }
.lrt-public-case { color: var(--el-text-color-primary); }
.lrt-case-header { display: flex; align-items: flex-start; justify-content: space-between; flex-wrap: wrap; gap: 12px; padding: 1px 0 17px; border-bottom: 1px solid var(--el-border-color-lighter); margin-bottom: 18px; }
.lrt-case-header h2 { margin: 0 0 6px; font-size: 22px; line-height: 1.35; overflow-wrap: anywhere; }
.lrt-case-location { margin: 0; color: var(--el-text-color-secondary); overflow-wrap: anywhere; }
.lrt-case-tags { display: flex; gap: 7px; flex-wrap: wrap; }
.lrt-case-grid { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1fr); gap: 22px; }
.lrt-case-report,.lrt-case-discussion { min-width:0; }
.lrt-case-section { padding: 0 0 18px; margin-bottom: 16px; border-bottom: 1px solid var(--el-border-color-lighter); }
.lrt-case-section h3,.lrt-case-discussion h3 { margin: 0 0 10px; font-size: 16px; }
.lrt-case-text { white-space: pre-wrap; overflow-wrap: anywhere; line-height: 1.65; margin: 9px 0 0; font-size: 14px; }
.lrt-case-date,.lrt-case-reply-status { font-size: 12px; color: var(--el-text-color-secondary); }
.lrt-case-images { display: grid; grid-template-columns: repeat(2,minmax(0,1fr)); gap: 9px; }
.lrt-case-images a { display: grid; place-items: center; aspect-ratio: 4/3; background: var(--el-fill-color-light); overflow:hidden; border-radius: 9px; color: var(--el-text-color-secondary); }
.lrt-case-images a:only-child { grid-column: 1/-1; }
.lrt-case-images img { display: block; width:100%; height:100%; object-fit: contain; }
.lrt-case-discussion-head { display: flex; align-items: baseline; flex-wrap:wrap; justify-content:space-between; gap:6px; }
.lrt-case-discussion-head span { font-size:12px; color:var(--el-text-color-secondary); }
.lrt-case-timeline { list-style:none; margin: 7px 0 0; padding: 0 0 0 13px; border-left:2px solid var(--el-border-color-light); display:grid; gap:12px; }
.lrt-case-timeline li { position:relative; border:1px solid var(--el-border-color-lighter); border-radius:10px; padding:12px; background:var(--el-fill-color-extra-light); }
.lrt-case-timeline li:before { content:""; position:absolute; top: 17px; left:-19px; width:9px;height:9px;border-radius:50%;background:#176fa2; border:2px solid var(--el-bg-color); }
.lrt-case-timeline .lrt-case-admin:before { background:#148f72; }
.lrt-case-reply-head { display:flex;justify-content:space-between;gap:8px;align-items:center;flex-wrap:wrap; }
.lrt-case-author { padding:3px 8px; border-radius:5px; background:#e5f0fb; color:#17619a; font-size:12px; font-weight:600; }
.lrt-case-admin .lrt-case-author { background:#dff4e9;color:#176c50; }
.lrt-case-reply-head time { font-size:11px;color:var(--el-text-color-secondary); }
.lrt-case-empty { padding:24px 10px; text-align:center; color:var(--el-text-color-secondary); }
@media(max-width:700px) { .lrt-case-grid { grid-template-columns:1fr; gap:8px; } .lrt-case-header h2 {font-size:18px;} }
</style>
