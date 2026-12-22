<template>
  <el-dialog v-model="visible" :title="t('Electronic pass')" width="min(440px,94vw)" append-to-body @close="clear">
    <div v-loading="loading" class="event-pass u-text-center">
      <el-alert v-if="error" :title="error" type="warning" :closable="false" />
      <el-button v-if="error" class="u-mt-12" @click="open(eventId)">{{ t('Retry') }}</el-button>
      <template v-if="pass">
        <h2>{{ eventText(pass, 'title') }}</h2>
        <p>{{ eventText(pass, 'venue') }}</p>
        <p>{{ pass.startTime }} – {{ pass.endTime }}</p>
        <el-tag :type="pass.checkedInAt ? 'success' : 'info'">
          {{ pass.checkedInAt ? t('Checked in') + ' · ' + pass.checkedInAt : t('Not checked in') }}
        </el-tag>
        <img v-if="qrImage" :src="qrImage" :alt="t('Personal QR code')" class="event-pass-qr" />
        <p v-if="!pass.checkedInAt">{{ t('Present this pass to authorized event staff during the event.') }}</p>
        <a v-if="qrImage" :href="qrImage" :download="'lrt-event-pass-' + pass.eventId + '.gif'">{{ t('Save QR code') }}</a>
        <p v-if="!pass.checkedInAt" class="pass-code">{{ pass.passCode }}</p>
        <p>{{ t('You can reopen this same QR code at any time from My events.') }}</p>
        <p>{{ t('Keep your personal pass private.') }}</p>
      </template>
    </div>
  </el-dialog>
</template>

<script setup>
import { ref, onBeforeUnmount } from 'vue';
import qrcode from 'qrcode-generator';
import { t } from '@/i18n/index.js';
import request from '@/utils/request.js';
import { useEventTranslations } from '@/utils/useEventTranslations.js';
import { isValidEventPassCode } from '@/utils/eventRegistration.js';

const visible = ref(false);
const loading = ref(false);
const error = ref('');
const pass = ref(null);
const qrImage = ref('');
const { eventText } = useEventTranslations(() => pass.value ? [pass.value] : []);
const eventId = ref(null);
let seq = 0;

function clear() {
  ++seq;
  loading.value = false;
  error.value = '';
  pass.value = null;
  qrImage.value = '';
}

async function open(id) {
  const current = ++seq;
  eventId.value = id;
  visible.value = true;
  loading.value = true;
  error.value = '';
  pass.value = null;
  qrImage.value = '';
  try {
    // The server returns the stored credential, issuing one only for legacy registrations without a pass.
    const res = await request.post('/lrt/events/attendance/pass/' + id);
    if (current !== seq || !visible.value) return;
    if (res.code !== '200') {
      error.value = res.msg;
      return;
    }
    if (!isValidEventPassCode(res.data?.passCode || '')) throw new Error('Invalid pass');
    const qr = qrcode(0, 'M');
    qr.addData(res.data.passCode);
    qr.make();
    qrImage.value = qr.createDataURL(6, 24);
    pass.value = res.data;
  } catch {
    if (current === seq) error.value = t('Unable to load event pass');
  } finally {
    if (current === seq) loading.value = false;
  }
}
onBeforeUnmount(clear);
defineExpose({ open });
</script>
