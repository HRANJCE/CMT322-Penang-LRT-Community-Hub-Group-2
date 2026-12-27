<template>
  <section v-if="result" class="qr-result" aria-live="polite">
    <strong>{{ t(result.multiple ? 'Multiple QR codes detected' : 'QR code decoded successfully') }}</strong>
    <p v-if="result.multiple">{{ t('Show only one QR code at a time. No check-in was submitted.') }}</p>
    <template v-else>
      <p>{{ t('Decoded content') }} · {{ result.engine }} · {{ t(result.source === 'camera' ? 'Live camera' : 'QR image') }}</p>
      <pre>{{ visibleContent }}</pre>
      <el-button v-if="result.valid" size="small" @click="reveal = !reveal">{{ t(reveal ? 'Hide full pass code' : 'Show full pass code') }}</el-button>
      <p>{{ t(result.valid ? 'LRT pass format is valid. Attendance is confirmed only by the server.' : 'Decoded correctly, but not an LRT event pass. No check-in was submitted.') }}</p>
    </template>
  </section>
</template>

<script setup>
import { computed, ref, watch } from 'vue';
import { t } from '@/i18n/index.js';
const props = defineProps({ result: Object });
const reveal = ref(false);
watch(() => props.result, () => { reveal.value = false; });
const visibleContent = computed(() => {
  const result = props.result;
  if (!result) return '';
  if (result.valid && !reveal.value) return result.raw.slice(0, 17) + '…' + result.raw.slice(-8);
  return result.raw || result.binary || t('Empty QR content');
});
</script>

<style scoped>
.qr-result { border: 1px solid var(--el-border-color); border-radius: 8px; padding: 12px; margin: 10px 0; overflow: hidden; text-align: left; }
.qr-result p { margin: 6px 0; font-size: .9rem; line-height: 1.5; }
.qr-result pre { white-space: pre-wrap; overflow-wrap: anywhere; word-break: break-word; font: inherit; margin: 8px 0; padding: 10px; background: var(--el-fill-color-light); border-radius: 5px; max-height: 10rem; overflow: auto; }
</style>
