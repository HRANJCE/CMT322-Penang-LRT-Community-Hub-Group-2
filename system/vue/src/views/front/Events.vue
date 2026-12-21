<template>
  <div class="lrt-container lrt-section">
    <div class="page-hero">
      <span class="lrt-kicker">{{ t('PUBLIC INFORMATION') }}</span>
      <h1>{{ t('Community events') }}</h1>
      <p>{{ t('Browse published community events and their schedules.') }}</p>
      <p>{{ t('Event times use Malaysia time. Event content is translated automatically when available.') }}</p>
    </div>
    <div class="filter-panel">
      <el-input v-model="keyword" class="u-max-w-360" maxlength="120" clearable
        :placeholder="t('Search event title or venue')" @keyup.enter="search" />
      <el-button type="primary" @click="search">{{ t('Search') }}</el-button>
      <el-button @click="reset">{{ t('Reset') }}</el-button>
      <el-button v-if="isUser" type="primary" plain @click="$router.push('/front/person/activities')">{{ t('My events') }}</el-button>
    </div>
    <el-alert v-if="error" :title="error" type="warning" :closable="false" class="u-mb-16" />
    <div v-if="statusError" class="event-actions u-mb-16">
      <el-alert :title="statusError" type="warning" :closable="false" />
      <el-button @click="load">{{ t('Retry') }}</el-button>
    </div>
    <div v-loading="loading" class="lrt-list">
      <article v-for="event in items" :key="event.id" class="update-row event-summary">
        <h2 class="event-summary-title">{{ eventText(event, 'title') }}</h2>
        <div class="event-meta-grid">
          <div class="event-meta-chip"><span>{{ t('Location') }}</span><strong>{{ eventText(event, 'venue') }}</strong></div>
          <div class="event-meta-chip"><span>{{ t('Event time') }}</span><strong>{{ event.startTime }} – {{ event.endTime }}</strong></div>
        </div>
        <p class="event-summary-description event-description">{{ eventText(event, 'description') }}</p>
        <p v-if="translationState(event)" class="u-muted-note" aria-live="polite">
          {{ t(translationState(event) === 'pending' ? 'Translating event content' : 'Event translation unavailable; showing original text') }}
        </p>
        <div v-if="event.capacity > 0" class="event-meta-grid">
          <div class="event-meta-chip"><span>{{ t('Registration deadline') }}</span><strong>{{ event.registrationDeadline }}</strong></div>
          <div class="event-meta-chip"><span>{{ t('Registered / capacity') }}</span><strong>{{ event.registeredCount }} / {{ event.capacity }}</strong></div>
        </div>
        <div class="event-actions">
          <template v-if="isUser && registered(event)">
            <el-tag type="success">{{ t(personal[event.id]?.checkedInAt ? 'Checked in' : 'Registered for event') }}</el-tag>
            <el-button type="primary" @click="passDialog.open(event.id)">{{ t('View my QR code') }}</el-button>
          </template>
          <el-button v-else-if="isUser && !statusReady" disabled>{{ t(statusError ? 'Registration status unavailable' : 'Loading') }}</el-button>
          <el-button v-else-if="event.registrationOpen && isUser" type="primary"
            :disabled="saving" @click="register(event)">{{ t('Register for event') }}</el-button>
          <el-button v-else-if="event.registrationOpen && !user.token" type="primary"
            @click="$router.push('/login')">{{ t('Sign in to register') }}</el-button>
          <el-tag v-else-if="!event.registrationOpen" type="info">{{ t(registrationLabel(event)) }}</el-tag>
          <el-tag v-else type="info">{{ t('Please log in as a community user') }}</el-tag>
        </div>
      </article>
      <el-empty v-if="!items.length && !loading && !error" :description="t('No matching events')" />
    </div>
    <el-pagination v-if="total > pageSize" v-model:current-page="pageNum" :page-size="pageSize"
      :total="total" layout="prev, pager, next" background @current-change="load" />
    <EventPassDialog ref="passDialog" />
  </div>
</template>

<script setup>
import { ref, onMounted, onBeforeUnmount } from 'vue';
import { ElMessage } from 'element-plus';
import { getSessionUser } from '@/utils/authSession.js';
import { t } from '@/i18n/index.js';
import request from '@/utils/request.js';
import { hasRegistrationData } from '@/utils/eventRegistration.js';
import EventPassDialog from '@/components/EventPassDialog.vue';
import { useEventTranslations } from '@/utils/useEventTranslations.js';

const keyword = ref('');
const items = ref([]);
const pageNum = ref(1);
const total = ref(0);
const loading = ref(false);
const error = ref('');
const { eventText, translationState } = useEventTranslations(() => items.value);
const pageSize = 10;
const user = getSessionUser();
const isUser = user.token && user.role === 'USER';
const saving = ref(false);
const passDialog = ref(null);
const personal = ref({});
const statusReady = ref(!isUser);
const statusError = ref('');
let loadId = 0;

function registered(event) {
  return personal.value[event.id]?.registrationStatus === 'REGISTERED';
}

function registrationLabel(event) {
  if (event.capacity === 0) return 'Registration not enabled';
  if (event.registeredCount >= event.capacity) return 'Event is full';
  return 'Event registration is closed';
}

async function register(event) {
  if (saving.value || !statusReady.value || registered(event)) return;
  saving.value = true;
  try {
    const res = await request.post('/lrt/events/registration/' + event.id);
    if (res.code === '200') {
      personal.value = { ...personal.value, [event.id]: { registrationStatus: 'REGISTERED' } };
      ElMessage.success(t('Registration successful'));
      void passDialog.value?.open(event.id);
    } else ElMessage.warning(res.msg);
    await load();
  } catch { /* request interceptor handles transport errors */ }
  finally {
    saving.value = false;
  }
}

async function load() {
  const id = ++loadId;
  loading.value = true;
  error.value = '';
  statusError.value = '';
  statusReady.value = !isUser;
  personal.value = {};
  try {
    const res = await request.get('/lrt/events/public/list', {
      params: { keyword: keyword.value.trim(), pageNum: pageNum.value, pageSize }
    });
    if (id !== loadId) return;
    if (res.code !== '200' || !hasRegistrationData(res.data)) {
      items.value = [];
      total.value = 0;
      error.value = res.code !== '200' ? res.msg : t('Event registration backend is out of date');
      return;
    }
    items.value = res.data.list;
    total.value = res.data.total;
    if (!isUser || !items.value.length) {
      statusReady.value = true;
      return;
    }
    try {
      const result = await request.get('/lrt/events/registration/status', {
        params: { eventIds: items.value.map(e => e.id).join(',') }
      });
      if (id !== loadId) return;
      if (result.code !== '200' || !Array.isArray(result.data)) {
        statusError.value = result.msg || t('Registration status unavailable');
        return;
      }
      personal.value = Object.fromEntries(result.data.map(r => [r.eventId, r]));
      statusReady.value = true;
    } catch {
      if (id === loadId) statusError.value = t('Registration status unavailable');
    }
  } catch {
    if (id === loadId) {
      items.value = [];
      total.value = 0;
      error.value = t('Unable to load events');
    }
  } finally {
    if (id === loadId) loading.value = false;
  }
}

function search() {
  pageNum.value = 1;
  void load();
}

function reset() {
  keyword.value = '';
  search();
}
onMounted(load);
onBeforeUnmount(() => {
  ++loadId;
});
</script>
