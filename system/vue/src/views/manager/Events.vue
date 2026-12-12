<template>
  <div>
    <div class="card manager-toolbar u-mb-xs">
      <el-input v-model="keyword" class="manager-search-input" maxlength="120" clearable
        :placeholder="t('Search event title or venue')" @keyup.enter="search" />
      <el-select v-model="status" class="manager-search-input" :placeholder="t('Status')" clearable @change="search">
        <el-option v-for="value in statuses" :key="value" :label="statusLabel(value)" :value="value" />
      </el-select>
      <el-button type="info" plain @click="search">{{ t('Search') }}</el-button>
      <el-button type="warning" plain @click="reset">{{ t('Reset') }}</el-button>
    </div>
    <div class="card u-mb-xs">
      <el-button type="primary" plain @click="openForm()">{{ t('Add event') }}</el-button>
      <el-alert v-if="error" :title="error" type="warning" :closable="false" />
    </div>
    <div class="card u-mb-xs">
      <el-table v-loading="loading" :data="items" stripe>
        <el-table-column prop="title" :label="t('Title')" min-width="180" />
        <el-table-column prop="venue" :label="t('Location')" min-width="150" />
        <el-table-column prop="startTime" :label="t('Start time')" min-width="175" />
        <el-table-column prop="endTime" :label="t('End time')" min-width="175" />
        <el-table-column :label="t('Status')" min-width="115">
          <template #default="{ row }">
            <el-tag :type="row.status === 'PUBLISHED' ? 'success' : row.status === 'CANCELLED' ? 'danger' : 'info'">
              {{ statusLabel(row.status) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column :label="t('Actions')" width="150" fixed="right">
          <template #default="{ row }">
            <el-button type="primary" link @click="openForm(row)">{{ t('Edit') }}</el-button>
            <el-button type="danger" link :disabled="saving" @click="remove(row)">{{ t('Delete') }}</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>
    <div v-if="total > pageSize" class="card">
      <el-pagination v-model:current-page="pageNum" :page-size="pageSize" :total="total"
        layout="prev, pager, next" background @current-change="load" />
    </div>
    <el-dialog v-model="formVisible" class="lrt-spacious-dialog" :title="t(form.id ? 'Edit event' : 'Add event')"
      width="min(780px,94vw)" :close-on-click-modal="!saving" :close-on-press-escape="!saving" :show-close="!saving">
      <el-form :model="form" label-position="top" :disabled="saving">
        <el-form-item :label="t('Title')" required>
          <el-input v-model="form.title" maxlength="180" show-word-limit />
        </el-form-item>
        <el-form-item :label="t('Location')" required>
          <el-input v-model="form.venue" maxlength="160" show-word-limit />
        </el-form-item>
        <el-form-item :label="t('Description')" required>
          <el-input v-model="form.description" type="textarea" :rows="5" maxlength="5000" show-word-limit />
        </el-form-item>
        <div class="u-muted-strip">{{ t('Event times use Malaysia time. Event content is shown as published.') }}</div>
        <el-form-item :label="t('Start time')" required>
          <el-date-picker v-model="form.startTime" type="datetime" format="YYYY-MM-DD HH:mm:ss" value-format="YYYY-MM-DD HH:mm:ss" />
        </el-form-item>
        <el-form-item :label="t('End time')" required>
          <el-date-picker v-model="form.endTime" type="datetime" format="YYYY-MM-DD HH:mm:ss" value-format="YYYY-MM-DD HH:mm:ss" />
        </el-form-item>
        <el-form-item :label="t('Status')" required>
          <el-select v-model="form.status">
            <el-option v-for="value in statuses" :key="value" :label="statusLabel(value)" :value="value" />
          </el-select>
        </el-form-item>
        <p>{{ t('Only published events are visible to the public.') }}</p>
      </el-form>
      <template #footer>
        <el-button :disabled="saving" @click="formVisible = false">{{ t('Cancel') }}</el-button>
        <el-button type="primary" :loading="saving" @click="save">{{ t('Save') }}</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { t } from '@/i18n/index.js';
import request from '@/utils/request.js';

const statuses = ['DRAFT', 'PUBLISHED', 'CANCELLED'];
const statusKeys = { DRAFT: 'Event draft', PUBLISHED: 'Event published', CANCELLED: 'Event cancelled' };
const statusLabel = value => t(statusKeys[value]);
const keyword = ref('');
const status = ref('');
const items = ref([]);
const pageNum = ref(1);
const pageSize = 10;
const total = ref(0);
const loading = ref(false);
const saving = ref(false);
const error = ref('');
const formVisible = ref(false);
const form = ref({});
let loadId = 0;

async function load() {
  const id = ++loadId;
  loading.value = true;
  error.value = '';
  try {
    const res = await request.get('/lrt/events/admin/list', {
      params: { status: status.value || '', keyword: keyword.value.trim(), pageNum: pageNum.value, pageSize }
    });
    if (id !== loadId) return;
    if (res.code === '200') {
      items.value = res.data.list;
      total.value = res.data.total;
      const lastPage = Math.max(1, Math.ceil(total.value / pageSize));
      if (pageNum.value > lastPage) {
        pageNum.value = lastPage;
        void load();
      }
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
  status.value = '';
  search();
}

function openForm(row) {
  if (saving.value) return;
  form.value = row ? { ...row } : { title: '', venue: '', description: '', startTime: '', endTime: '', status: 'DRAFT' };
  formVisible.value = true;
}

async function save() {
  if (saving.value) return;
  const body = { ...form.value };
  if (!body.title.trim() || !body.venue.trim() || !body.description.trim() || !body.startTime || !body.endTime) {
    ElMessage.warning(t('Complete event details'));
    return;
  }
  if (body.endTime <= body.startTime) {
    ElMessage.warning(t('Event end must follow start'));
    return;
  }
  saving.value = true;
  try {
    const res = body.id ? await request.put(`/lrt/events/admin/update/${body.id}`, body)
      : await request.post('/lrt/events/admin/add', body);
    if (res.code !== '200') {
      ElMessage.error(res.msg);
      return;
    }
    ElMessage.success(t('Saved successfully'));
    formVisible.value = false;
    search();
  } catch {
    // Network errors are handled by the request interceptor.
  } finally {
    saving.value = false;
  }
}

async function remove(row) {
  try {
    await ElMessageBox.confirm(t('Delete this event?'), t('Confirm'), { type: 'warning' });
  } catch {
    return;
  }
  if (saving.value) return;
  saving.value = true;
  try {
    const res = await request.delete(`/lrt/events/admin/delete/${row.id}`);
    if (res.code === '200') {
      ElMessage.success(t('Deleted successfully'));
      await load();
    } else ElMessage.error(res.msg);
  } catch {
    // Network errors are handled by the request interceptor.
  } finally {
    saving.value = false;
  }
}

onMounted(load);
</script>
