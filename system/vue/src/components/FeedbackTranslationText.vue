<template>
  <div v-if="original !== ''" class="feedback-translation-text">
    <div class="u-pre-wrap">{{ original }}</div>
    <el-button v-if="canShow" link type="primary" size="small" class="feedback-translation-toggle"
      :aria-expanded="expanded" @click="expanded = !expanded">
      {{ t(expanded ? 'Hide translation' : 'Show translation') }}
    </el-button>
    <div v-if="canShow && expanded" class="feedback-translation-result u-pre-wrap" aria-live="polite">
      {{ entry?.state === 'READY' ? entry.text : pending ? t('Translating content...') : t('Translation unavailable') }}
    </div>
  </div>
</template>

<script setup>
import { computed, ref, watch } from 'vue';
import { language, t } from '@/i18n/index.js';

const props = defineProps({
  raw: { type: [String, Number], default: '' },
  entry: { type: Object, default: null }
});
const expanded = ref(false);
const original = computed(() => String(props.raw ?? ''));
const canShow = computed(() => !!original.value.trim() && /\p{L}/u.test(original.value) &&
  props.entry?.state !== 'SAME');
const pending = computed(() => !props.entry || ['PENDING', 'RUNNING', 'RETRY'].includes(props.entry.state));
watch([original, () => language.locale], () => {
  expanded.value = false;
});
</script>
