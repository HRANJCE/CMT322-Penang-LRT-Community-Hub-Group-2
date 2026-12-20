<template>
  <div class="lrt-container lrt-section">
    <div class="page-hero">
      <span class="lrt-kicker">{{ t('PUBLIC INFORMATION') }}</span>
      <h1>{{ t('Community events') }}</h1>
      <p>{{ t('Browse published community events and their schedules.') }}</p>
      <p>{{ t('Event times use Malaysia time. Event content is shown as published.') }}</p>
    </div>
    <div class="filter-panel">
      <el-input v-model="keyword" class="u-max-w-360" maxlength="120" clearable
        :placeholder="t('Search event title or venue')" @keyup.enter="search" />
      <el-button type="primary" @click="search">{{ t('Search') }}</el-button>
      <el-button @click="reset">{{ t('Reset') }}</el-button>
      <el-button v-if="isUser" type="primary" plain @click="openMine">{{ t('My registrations') }}</el-button>
    </div>
    <el-alert v-if="error" :title="error" type="warning" :closable="false" class="u-mb-16" />
    <div v-loading="loading" class="lrt-list">
      <article v-for="event in items" :key="event.id" class="update-row">
        <h2>{{ event.title }}</h2>
        <div class="update-meta">
          <span>{{ t('Location') }}: {{ event.venue }}</span>
          <span>{{ event.startTime }} – {{ event.endTime }}</span>
        </div>
        <p class="event-description">{{ event.description }}</p>
        <div v-if="event.capacity > 0" class="update-meta">
          <span>{{ t('Registration deadline') }}: {{ event.registrationDeadline }}</span>
          <span>{{ t('Registered / capacity') }}: {{ event.registeredCount }} / {{ event.capacity }}</span>
        </div>
        <div class="u-mt-12">
          <el-button v-if="event.registrationOpen && isUser" type="primary"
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
    <el-dialog v-model="mineVisible" :title="t('My registrations')" width="min(960px,94vw)">
      <el-alert v-if="mineError" :title="mineError" type="warning" :closable="false" />
      <el-table v-loading="mineLoading" :data="mineItems" stripe>
        <el-table-column prop="title" :label="t('Title')" min-width="150" />
        <el-table-column prop="startTime" :label="t('Start time')" min-width="165" />
        <el-table-column :label="t('Status')" min-width="155">
          <template #default="{ row }">
            <el-tag :type="row.registrationStatus === 'CANCELLED' || row.eventStatus === 'CANCELLED' ? 'info' : 'success'">
              {{ t(row.registrationStatus === 'CANCELLED' ? 'Registration cancelled'
                : row.eventStatus === 'CANCELLED' ? 'Event cancelled' : 'Registered for event') }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="registeredAt" :label="t('Registration time')" min-width="165" />
        <el-table-column :label="t('Actions')" min-width="155">
          <template #default="{ row }">
            <el-button v-if="row.canCancel" type="danger" link :disabled="saving"
              @click="cancelRegistration(row)">{{ t('Cancel registration') }}</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination v-if="mineTotal > pageSize" v-model:current-page="minePage" :page-size="pageSize"
        :total="mineTotal" layout="prev, pager, next" @current-change="loadMine" />
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { getSessionUser } from '@/utils/authSession.js';
import { t } from '@/i18n/index.js';
import request from '@/utils/request.js';
import { hasRegistrationData } from '@/utils/eventRegistration.js';

const keyword = ref('');
const items = ref([]);
const pageNum = ref(1);
const pageSize = 10;
const total = ref(0);
const loading = ref(false);
const error = ref('');
let loadId = 0;
const user = getSessionUser();
const isUser = user.token && user.role === 'USER';
const saving = ref(false);
const mineVisible = ref(false);
const mineLoading = ref(false);
const mineItems = ref([]);
const mineError = ref('');
const minePage = ref(1);
const mineTotal = ref(0);
let mineLoadId = 0;

function registrationLabel(event) {
  if (event.capacity === 0) return 'Registration not enabled';
  if (event.registeredCount >= event.capacity) return 'Event is full';
  return 'Event registration is closed';
}

async function register(event) {
  if (saving.value) return;
  saving.value = true;
  try {
    const res = await request.post(`/lrt/events/registration/${event.id}`);
    if (res.code === '200') {
      ElMessage.success(t('Registration successful'));
      openMine();
    } else {
      ElMessage.warning(res.msg);
    }
    await load();
  } catch {
    // Network errors are handled by the request interceptor.
  } finally {
    saving.value = false;
  }
}

function openMine() {
  minePage.value = 1;
  mineVisible.value = true;
  void loadMine();
}

async function loadMine() {
  const id = ++mineLoadId;
  mineLoading.value = true;
  mineError.value = '';
  try {
    const res = await request.get('/lrt/events/registration/mine', {
      params: { pageNum: minePage.value, pageSize }
    });
    if (id !== mineLoadId) return;
    if (res.code === '200') {
      mineItems.value = res.data.list;
      mineTotal.value = res.data.total;
    } else {
      mineError.value = res.msg;
      mineItems.value = [];
      mineTotal.value = 0;
    }
  } catch {
    if (id !== mineLoadId) return;
    mineItems.value = [];
    mineTotal.value = 0;
    mineError.value = t('Unable to load registrations');
  } finally {
    if (id === mineLoadId) mineLoading.value = false;
  }
}

async function cancelRegistration(row) {
  try {
    await ElMessageBox.confirm(t('Cancel this registration?'), t('Confirm'), { type: 'warning' });
  } catch {
    return;
  }
  if (saving.value) return;
  saving.value = true;
  try {
    const res = await request.delete(`/lrt/events/registration/${row.eventId}`);
    if (res.code === '200') ElMessage.success(t('Registration cancelled'));
    else ElMessage.warning(res.msg);
    await Promise.all([loadMine(), load()]);
  } catch {
    // Network errors are handled by the request interceptor.
  } finally {
    saving.value = false;
  }
}

async function load() {
  const id = ++loadId;
  loading.value = true;
  error.value = '';
  try {
    const res = await request.get('/lrt/events/public/list', {
      params: { keyword: keyword.value.trim(), pageNum: pageNum.value, pageSize }
    });
    if (id !== loadId) return;
    if (res.code === '200' && !hasRegistrationData(res.data)) {
      items.value = [];
      total.value = 0;
      error.value = t('Event registration backend is out of date');
      return;
    }
    if (res.code === '200') {
      items.value = res.data.list;
      total.value = res.data.total;
    } else {
      items.value = [];
      total.value = 0;
      error.value = res.msg;
    }
  } catch {
    if (id !== loadId) return;
    items.value = [];
    total.value = 0;
    error.value = t('Unable to load events');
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
</script>
