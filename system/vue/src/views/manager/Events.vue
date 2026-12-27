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
      <el-button type="primary" plain :disabled="!registrationReady || loading" @click="openForm()">{{ t('Add event') }}</el-button>
      <el-alert v-if="error" :title="error" type="warning" :closable="false" />
    </div>
    <div class="card u-mb-xs">
      <el-table v-loading="loading" :data="items" stripe>
        <el-table-column :label="t('Title')" min-width="180">
          <template #default="{ row }">{{ eventText(row, 'title') }}<div v-if="row.status === 'PUBLISHED' && translationState(row)" class="u-muted-note">{{t('Showing original until translation is available')}}</div></template>
        </el-table-column>
        <el-table-column :label="t('Location')" min-width="150">
          <template #default="{ row }">{{ eventText(row, 'venue') }}</template>
        </el-table-column>
        <el-table-column prop="startTime" :label="t('Start time')" min-width="175" />
        <el-table-column prop="endTime" :label="t('End time')" min-width="175" />
        <el-table-column :label="t('Status')" min-width="115">
          <template #default="{ row }">
            <el-tag :type="row.status === 'PUBLISHED' ? 'success' : row.status === 'CANCELLED' ? 'danger' : 'info'">
              {{ statusLabel(row.status) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column :label="t('Registered / capacity')" min-width="130">
          <template #default="{ row }">{{ row.registeredCount }} / {{ row.capacity }}</template>
        </el-table-column>
        <el-table-column :label="t('Actions')" width="235" fixed="right">
          <template #default="{ row }">
            <el-button type="primary" link @click="openForm(row)">{{ t('Edit') }}</el-button>
            <el-button type="primary" link @click="openRoster(row)">{{ t('Registrations') }}</el-button>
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
        <p class="u-muted-note">{{ t('Write in any language. Published events are translated automatically.') }}</p>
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
        <el-form-item :label="t('Event capacity')" required>
          <el-input-number v-model="form.capacity" :min="0" :max="100000" :precision="0" />
          <p class="u-muted-note">{{ t('Set capacity to zero to disable registration.') }}</p>
        </el-form-item>
        <el-form-item v-if="form.capacity > 0" :label="t('Registration deadline')" required>
          <el-date-picker v-model="form.registrationDeadline" type="datetime"
            format="YYYY-MM-DD HH:mm:ss" value-format="YYYY-MM-DD HH:mm:ss" />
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
    <el-dialog v-model="rosterVisible" :title="t('Registrations') + ' · ' + eventText(rosterEvent, 'title')" width="min(960px,94vw)">
      <p>{{ t('Registered / capacity') }}: {{ rosterEvent?.registeredCount }} / {{ rosterEvent?.capacity }}</p>
      <el-alert v-if="rosterError" :title="rosterError" type="warning" :closable="false" />
      <el-table v-loading="rosterLoading" :data="rosterItems" stripe>
        <el-table-column prop="username" :label="t('Username')" min-width="130" />
        <el-table-column prop="name" :label="t('Name')" min-width="130" />
        <el-table-column :label="t('Status')" min-width="145">
          <template #default="{ row }">
            <el-tag :type="row.registrationStatus === 'REGISTERED' ? 'success' : 'info'">
              {{ t(row.registrationStatus === 'REGISTERED' ? 'Registered for event' : 'Registration cancelled') }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="registeredAt" :label="t('Registration time')" min-width="165" />
        <el-table-column :label="t('Actual attendance')" min-width="165">
          <template #default="{ row }">{{ row.checkedInAt || t('Not checked in') }}</template>
        </el-table-column>
        <el-table-column prop="cancelledAt" :label="t('Cancellation time')" min-width="165" />
      </el-table>
      <el-pagination v-if="rosterTotal > pageSize" v-model:current-page="rosterPage" :page-size="pageSize"
        :total="rosterTotal" layout="prev, pager, next" @current-change="loadRoster" />
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { t } from '@/i18n/index.js';
import request from '@/utils/request.js';
import { useEventTranslations } from '@/utils/useEventTranslations.js';
import { hasRegistrationData, hasRegistrationVersion } from '@/utils/eventRegistration.js';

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
const registrationReady = ref(false);
const error = ref('');
const formVisible = ref(false);
const form = ref({});
let loadId = 0;
const rosterVisible = ref(false);
const rosterLoading = ref(false);
const rosterEvent = ref(null);
const { eventText, translationState } = useEventTranslations(() => [...items.value, ...(rosterEvent.value ? [rosterEvent.value] : [])]);
const rosterItems = ref([]);
const rosterError = ref('');
const rosterPage = ref(1);
const rosterTotal = ref(0);
let rosterLoadId = 0;

function openRoster(row) {
  rosterEvent.value = row;
  rosterPage.value = 1;
  rosterVisible.value = true;
  void loadRoster();
}

async function loadRoster() {
  const id = ++rosterLoadId;
  rosterLoading.value = true;
  rosterItems.value = [];
  rosterError.value = '';
  try {
    const res = await request.get(`/lrt/events/admin/registrations/${rosterEvent.value.id}`, {
      params: { pageNum: rosterPage.value, pageSize }
    });
    if (id !== rosterLoadId) return;
    if (res.code === '200') {
      rosterItems.value = res.data.list;
      rosterTotal.value = res.data.total;
    } else {
      rosterTotal.value = 0;
      rosterError.value = res.msg;
    }
  } catch {
    if (id !== rosterLoadId) return;
    rosterTotal.value = 0;
    rosterError.value = t('Unable to load registrations');
  } finally {
    if (id === rosterLoadId) rosterLoading.value = false;
  }
}

async function load() {
  const id = ++loadId;
  loading.value = true;
  registrationReady.value = false;
  error.value = '';
  try {
    const res = await request.get('/lrt/events/admin/list', {
      params: { status: status.value || '', keyword: keyword.value.trim(), pageNum: pageNum.value, pageSize }
    });
    if (id !== loadId) return;
    if (res.code === '200' && !hasRegistrationData(res.data)) {
      items.value = [];
      total.value = 0;
      error.value = t('Event registration backend is out of date');
      return;
    }
    if (res.code === '200') {
      registrationReady.value = true;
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
  if (saving.value || !registrationReady.value) return;
  form.value = row ? { ...row } : { title: '', venue: '', description: '', startTime: '', endTime: '', capacity: 0, registrationDeadline: '', status: 'DRAFT' };
  formVisible.value = true;
}

async function save() {
  if (saving.value || !registrationReady.value) return;
  const { id, title, venue, description, startTime, endTime, status, capacity, registrationDeadline } = form.value;
  const body = { title, venue, description, startTime, endTime, status, capacity, registrationDeadline };
  if (!body.title.trim() || !body.venue.trim() || !body.description.trim() || !body.startTime || !body.endTime) {
    ElMessage.warning(t('Complete event details'));
    return;
  }
  if (body.endTime <= body.startTime) {
    ElMessage.warning(t('Event end must follow start'));
    return;
  }
  if (!Number.isInteger(body.capacity) || body.capacity < 0 || body.capacity > 100000) {
    ElMessage.warning(t('Invalid event capacity'));
    return;
  }
  if (body.capacity > 0 && (!body.registrationDeadline || body.registrationDeadline > body.startTime)) {
    ElMessage.warning(t('Registration deadline must not follow event start'));
    return;
  }
  saving.value = true;
  try {
    const res = id ? await request.put(`/lrt/events/admin/update/${id}`, body)
      : await request.post('/lrt/events/admin/add', body);
    if (res.code !== '200') {
      ElMessage.error(res.msg);
      return;
    }
    if (!hasRegistrationVersion(res.data)) {
      ElMessage.error(t('Event registration backend is out of date'));
      registrationReady.value = false;
      formVisible.value = false;
      await load();
      return;
    }
    ElMessage.success(t(body.status === 'PUBLISHED' ? 'Saved. Translations are being generated in the background.' : 'Saved successfully'));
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
