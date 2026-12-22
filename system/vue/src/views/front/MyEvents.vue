<template>
  <section class="card my-events-panel">
    <div class="event-actions my-events-heading">
      <h2>{{ t('My events') }}</h2>
      <el-button @click="load">{{ t('Refresh') }}</el-button>
      <el-button type="primary" plain @click="$router.push('/front/events')">{{ t('Community events') }}</el-button>
    </div>
    <el-alert v-if="error" :title="error" type="warning" :closable="false" />
    <div v-loading="loading" class="lrt-list">
      <article v-for="row in items" :key="row.id" class="event-summary my-event-card">
        <h3 class="event-summary-title">{{ eventText(row, 'title') }}</h3>
        <div class="event-meta-grid">
          <div class="event-meta-chip"><span>{{ t('Location') }}</span><strong>{{ eventText(row, 'venue') }}</strong></div>
          <div class="event-meta-chip"><span>{{ t('Event time') }}</span><strong>{{ row.startTime }}<template v-if="row.endTime"> – {{ row.endTime }}</template></strong></div>
          <div class="event-meta-chip"><span>{{ t('Registration time') }}</span><strong>{{ row.registeredAt }}</strong></div>
          <div class="event-meta-chip"><span>{{ t('Actual attendance') }}</span><strong>{{ row.checkedInAt || t('Not checked in') }}</strong></div>
        </div>
        <div class="event-actions">
          <el-tag :type="row.registrationStatus === 'REGISTERED' && row.eventStatus === 'PUBLISHED' ? 'success' : 'info'">
            {{ t(statusKey(row)) }}
          </el-tag>
          <el-button v-if="row.registrationStatus === 'REGISTERED' && row.eventStatus === 'PUBLISHED'" type="primary"
            @click="passDialog.open(row.eventId)">{{ t('View my QR code') }}</el-button>
          <el-button v-if="row.canCancel && !row.checkedInAt" type="danger" plain :disabled="saving"
            @click="cancel(row)">{{ t('Cancel registration') }}</el-button>
        </div>
      </article>
      <el-empty v-if="!items.length && !loading && !error" :description="t('No matching events')" />
    </div>
    <el-pagination v-if="total > size" v-model:current-page="page" :page-size="size" :total="total"
      layout="prev, pager, next" @current-change="load" />
    <EventPassDialog ref="passDialog" />
  </section>
</template>

<script setup>
import { ref, onMounted, onBeforeUnmount } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { t } from '@/i18n/index.js';
import request from '@/utils/request.js';
import EventPassDialog from '@/components/EventPassDialog.vue';
import { useEventTranslations } from '@/utils/useEventTranslations.js';

const size = 10;
const page = ref(1);
const total = ref(0);
const items = ref([]);
const passDialog = ref(null);
const { eventText } = useEventTranslations(() => items.value);
const loading = ref(false);
const saving = ref(false);
const error = ref('');
let seq = 0;
let disposed = false;
const statusKey = row => row.registrationStatus === 'CANCELLED' ? 'Registration cancelled'
  : row.eventStatus === 'CANCELLED' ? 'Event cancelled' : row.eventStatus !== 'PUBLISHED' ? 'Event draft'
  : row.checkedInAt ? 'Checked in' : 'Registered for event';

async function load() {
  if (disposed) return;
  const id = ++seq;
  loading.value = true;
  error.value = '';
  try {
    const res = await request.get('/lrt/events/registration/mine', { params: { pageNum: page.value, pageSize: size } });
    if (id !== seq) return;
    if (res.code === '200') {
      items.value = res.data.list;
      total.value = Number(res.data.total);
    } else {
      error.value = res.msg;
      items.value = [];
      total.value = 0;
    }
  } catch {
    if (id === seq) {
      error.value = t('Unable to load registrations');
      items.value = [];
      total.value = 0;
    }
  } finally {
    if (id === seq) loading.value = false;
  }
}

async function cancel(row) {
  if (saving.value) return;
  saving.value = true;
  try {
    try {
      await ElMessageBox.confirm(t('Cancel this registration?'), t('Confirm'), { type: 'warning' });
    } catch {
      return;
    }
    if (disposed) return;
    const res = await request.delete('/lrt/events/registration/' + row.eventId);
    if (res.code === '200') ElMessage.success(t('Registration cancelled'));
    else ElMessage.warning(res.msg);
    await load();
  } catch { /* request interceptor handles transport errors */ }
  finally {
    saving.value = false;
  }
}
onMounted(load);
onBeforeUnmount(() => {
  disposed = true;
  ++seq;
});
</script>
