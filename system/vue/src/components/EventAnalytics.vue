<template>
  <section class="u-my-16">
    <div class="card u-dashboard-recent">
      <h3>{{ t('Event analytics') }}</h3>
      <p v-if="!isAdmin" class="u-muted-note">{{ t('Analytics staff scope') }}</p>
      <p class="u-muted-note">{{ t('Analytics registration scope') }}</p>
      <el-form inline :model="filters" @submit.prevent="search">
        <el-form-item>
          <el-input v-model="filters.keyword" maxlength="120" clearable
            :placeholder="t('Search event title or venue')" />
        </el-form-item>
        <el-form-item :label="t('Status')">
          <el-select v-model="filters.status" class="u-max-w-270" :placeholder="t('All event statuses')" clearable>
            <el-option v-for="status in statuses" :key="status" :label="statusLabel(status)" :value="status" />
          </el-select>
        </el-form-item>
        <el-form-item :label="t('Event start date')">
          <el-date-picker v-model="filters.dates" type="daterange" value-format="YYYY-MM-DD"
            :start-placeholder="t('Start date')" :end-placeholder="t('End date')" />
        </el-form-item>
        <el-form-item>
          <el-button native-type="submit" type="primary">{{ t('Search') }}</el-button>
          <el-button @click="reset">{{ t('Reset') }}</el-button>
          <el-button :loading="loading" @click="load">{{ t('Refresh') }}</el-button>
        </el-form-item>
      </el-form>
      <el-alert v-if="error" :title="error" type="warning" :closable="false" />
    </div>

    <div v-if="summary" class="stat-cards u-my-16" v-loading="loading">
      <div class="card stat-card">
        <small>{{ t('Total events') }}</small>
        <strong>{{ summary.totalEvents }}</strong>
        <span>{{ t('Event published') }}: {{ summary.publishedEvents }}</span>
        <span>{{ t('Event draft') }}: {{ summary.draftEvents }} · {{ t('Event cancelled') }}: {{ summary.cancelledEvents }}</span>
      </div>
      <div class="card stat-card">
        <small>{{ t('Registered / capacity') }}</small>
        <strong>{{ summary.registeredCount }} / {{ summary.capacity }}</strong>
        <el-progress v-if="summary.capacity > 0" :percentage="percentage(summary.registeredCount, summary.capacity)" />
        <span>{{ t('Cancelled registrations') }}: {{ summary.cancelledCount }}</span>
        <span>{{ t('Actual attendance') }}: {{ summary.checkedInCount }} / {{ summary.registeredCount }}</span>
      </div>
      <div class="card stat-card">
        <small>{{ t(isAdmin ? 'Logistics tasks' : 'My event tasks') }}</small>
        <strong>{{ summary.completedCount }} / {{ summary.taskCount }}</strong>
        <el-progress v-if="summary.taskCount > 0" :percentage="percentage(summary.completedCount, summary.taskCount)" />
        <span>{{ t('Task completed') }}: {{ summary.completedCount }} · {{ t('Task pending') }}: {{ summary.pendingCount }}</span>
        <span>{{ t('Task in progress') }}: {{ summary.inProgressCount }}</span>
        <span>{{ t('Committee assignments') }}: {{ summary.committeeCount }}</span>
      </div>
    </div>

    <div v-if="summary" class="card u-dashboard-recent">
      <h3>{{ t('Event statistics') }}</h3>
      <div class="u-mb-16">
        <el-button type="primary" plain :disabled="loading || !!exporting"
          :loading="exporting === 'csv'" @click="download('csv')">{{ t('Export CSV') }}</el-button>
        <el-button type="primary" plain :disabled="loading || !!exporting"
          :loading="exporting === 'pdf'" @click="download('pdf')">{{ t('Export PDF') }}</el-button>
      </div>
      <p class="u-muted-note">{{ t('Analytics export scope') }}</p>
      <el-table v-loading="loading" :data="items" stripe>
        <el-table-column :label="t('Title')" min-width="150">
          <template #default="{ row }">{{ eventText(row, 'title') }}</template>
        </el-table-column>
        <el-table-column :label="t('Location')" min-width="130">
          <template #default="{ row }">{{ eventText(row, 'venue') }}</template>
        </el-table-column>
        <el-table-column prop="startTime" :label="t('Start time')" min-width="175" />
        <el-table-column :label="t('Status')" min-width="110">
          <template #default="{ row }">
            <el-tag :type="row.status === 'PUBLISHED' ? 'success' : row.status === 'CANCELLED' ? 'danger' : 'info'">
              {{ statusLabel(row.status) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column :label="t('Registered / capacity')" min-width="140">
          <template #default="{ row }">{{ row.registeredCount }} / {{ row.capacity }}</template>
        </el-table-column>
        <el-table-column prop="checkedInCount" :label="t('Actual attendance')" min-width="130" />
        <el-table-column prop="cancelledCount" :label="t('Cancelled registrations')" min-width="115" />
        <el-table-column prop="committeeCount" :label="t('Committee assignments')" min-width="125" />
        <el-table-column :label="t('Task completion')" min-width="160">
          <template #default="{ row }">
            <span>{{ row.completedCount }} / {{ row.taskCount }}</span>
            <el-progress v-if="row.taskCount > 0" :percentage="percentage(row.completedCount, row.taskCount)" />
          </template>
        </el-table-column>
        <el-table-column prop="pendingCount" :label="t('Task pending')" min-width="105" />
        <el-table-column prop="inProgressCount" :label="t('Task in progress')" min-width="105" />
      </el-table>
      <el-pagination v-if="total > pageSize" class="u-my-16" v-model:current-page="pageNum"
        :page-size="pageSize" :total="total" layout="prev, pager, next" background @current-change="load" />
    </div>
  </section>
</template>

<script setup>
import { ref, onMounted, onBeforeUnmount } from 'vue';
import { ElMessage } from 'element-plus';
import { t } from '@/i18n/index.js';
import request from '@/utils/request.js';
import { useEventTranslations } from '@/utils/useEventTranslations.js';
import { getSessionUser } from '@/utils/authSession.js';
import { useSmartRefresh } from '@/utils/useSmartRefresh.js';

const isAdmin = getSessionUser().role === 'ADMIN';
const statuses = ['DRAFT', 'PUBLISHED', 'CANCELLED'];
const statusKeys = { DRAFT: 'Event draft', PUBLISHED: 'Event published', CANCELLED: 'Event cancelled' };
const statusLabel = value => t(statusKeys[value]);
const emptyFilters = () => ({ keyword: '', status: '', dates: null });

const filters = ref(emptyFilters());
const summary = ref(null);
const items = ref([]);
const { eventText } = useEventTranslations(() => items.value);
const loading = ref(false);
const error = ref('');
const exporting = ref('');
const pageNum = ref(1);
const total = ref(0);
const pageSize = 10;
let appliedFilters = {};
let loadId = 0;
let disposed = false;
let loadController = null;

function percentage(value, total) {
  return total > 0 ? Math.min(100, Math.round(value / total * 100)) : 0;
}

function search() {
  pageNum.value = 1;
  appliedFilters = {
    keyword: filters.value.keyword.trim(),
    status: filters.value.status || '',
    fromDate: filters.value.dates?.[0] || '',
    toDate: filters.value.dates?.[1] || ''
  };
  void load();
}

function reset() {
  filters.value = emptyFilters();
  search();
}

async function load(silent = false) {
  silent = silent === true;
  if (silent && loading.value) return;
  const id = ++loadId;
  loadController?.abort();
  loadController = new AbortController();
  if (!silent) {
    loading.value = true;
    error.value = '';
  }
  try {
    const res = await request.get('/lrt/events/management/overview', {
      params: { ...appliedFilters, pageNum: pageNum.value, pageSize },
      signal: loadController.signal, silentError: true
    });
    if (id !== loadId) return;
    if (res.code === '200') {
      error.value = '';
      summary.value = res.data.summary;
      items.value = res.data.list;
      total.value = res.data.total;
      const lastPage = Math.max(1, Math.ceil(total.value / pageSize));
      if (pageNum.value > lastPage) {
        pageNum.value = lastPage;
        void load();
      }
    } else {
      if (!silent || !summary.value) {
        clearData();
        error.value = res.msg;
      }
    }
  } catch (e) {
    if (id !== loadId || e.code === 'ERR_CANCELED') return;
    if (!silent || !summary.value) {
      clearData();
      error.value = e.userMessage || t('Unable to load event analytics');
    }
  } finally {
    if (id === loadId) loading.value = false;
  }
}

async function download(format) {
  if (exporting.value || loading.value || !summary.value) return;
  const token = getSessionUser().token;
  exporting.value = format;
  try {
    const result = await request.get(`/lrt/events/management/export/${format}`, {
      params: { ...appliedFilters },
      responseType: 'blob',
      handleJsonBlob: true,
      timeout: 120000
    });
    if (disposed || token !== getSessionUser().token) return;

    if (!(result instanceof Blob)) {
      if (result?.code !== '401') {
        ElMessage.error(result?.msg || t('Unable to export analytics'));
      }
      return;
    }

    const expected = format === 'csv' ? 'text/csv' : 'application/pdf';
    if (!result.size || result.type.split(';')[0] !== expected) {
      ElMessage.error(t('Unable to export analytics'));
      return;
    }

    const url = URL.createObjectURL(result);
    const link = document.createElement('a');
    link.href = url;
    link.download = `event-analytics.${format}`;
    document.body.appendChild(link);
    link.click();
    link.remove();
    window.setTimeout(() => URL.revokeObjectURL(url), 1000);
  } catch {
    // Network errors are displayed by the request interceptor.
  } finally {
    exporting.value = '';
  }
}

function clearData() {
  summary.value = null;
  items.value = [];
  total.value = 0;
}

onMounted(search);
useSmartRefresh(() => load(true), { intervalMs: 30000, enabled: () => !loading.value && !exporting.value });
onBeforeUnmount(() => {
  disposed = true;
  loadId++;
  loadController?.abort();
});
</script>
