<template>
  <div>
    <div class="card manager-toolbar u-mb-xs">
      <el-input v-model="keyword" class="manager-search-input" maxlength="120" clearable
        :placeholder="t('Search event title or venue')" @keyup.enter="searchEvents" />
      <el-button type="info" plain @click="searchEvents">{{ t('Search') }}</el-button>
      <el-button @click="resetEvents">{{ t('Reset') }}</el-button>
    </div>

    <div class="card u-mb-xs">
      <el-alert v-if="eventError" :title="eventError" type="warning" :closable="false" class="u-mb-16" />
      <el-table v-loading="eventLoading" :data="events" stripe>
        <el-table-column :label="t('Title')" min-width="180">
          <template #default="{ row }">{{ eventText(row, 'title') }}</template>
        </el-table-column>
        <el-table-column :label="t('Location')" min-width="150">
          <template #default="{ row }">{{ eventText(row, 'venue') }}</template>
        </el-table-column>
        <el-table-column prop="startTime" :label="t('Start time')" min-width="175" />
        <el-table-column :label="t('Status')" min-width="115">
          <template #default="{ row }">
            <el-tag :type="row.status === 'PUBLISHED' ? 'success' : row.status === 'CANCELLED' ? 'danger' : 'info'">
              {{ t(eventStatusKeys[row.status]) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column :label="t('Actions')" min-width="145">
          <template #default="{ row }">
            <el-button type="primary" link :disabled="saving" @click="openBoard(row.id)">{{ t('Open logistics board') }}</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination v-if="eventTotal > pageSize" v-model:current-page="eventPage" :page-size="pageSize"
        :total="eventTotal" layout="prev, pager, next" background @current-change="loadEvents" />
    </div>

    <div v-if="selectedId" v-loading="boardLoading">
      <el-alert v-if="boardError" :title="boardError" type="warning" :closable="false" class="u-mb-16" />
      <template v-if="board">
        <div class="card u-mb-xs event-summary">
          <h2 class="event-summary-title">{{ eventText(board.event, 'title') }}</h2>
          <div class="event-meta-grid">
            <div class="event-meta-chip"><span>{{ t('Location') }}</span><strong>{{ eventText(board.event, 'venue') }}</strong></div>
            <div class="event-meta-chip"><span>{{ t('Start time') }}</span><strong>{{ board.event.startTime }}</strong></div>
          </div>
          <div class="event-stat-grid">
            <div v-for="status in statuses" :key="status"><span>{{ statusLabel(status) }}</span><strong>{{ board.counts[status] }}</strong></div>
          </div>
          <div v-if="board.event.status !== 'DRAFT'" class="event-actions">
            <el-button type="primary" @click="$router.push({path:'/manager/attendance',query:{eventId:selectedId}})">
              {{ t(isAdmin ? 'View attendance records' : 'Event attendance') }}
            </el-button>
          </div>
        </div>

        <div class="card u-mb-xs">
          <h3>{{ t('Event committee') }}</h3>
          <el-button v-if="isAdmin" type="primary" plain :disabled="saving" @click="openMemberForm()">
            {{ t('Add committee member') }}
          </el-button>
          <el-table :data="board.members" stripe>
            <el-table-column prop="name" :label="t('Name')" min-width="125" />
            <el-table-column prop="username" :label="t('Username')" min-width="125" />
            <el-table-column prop="duty" :label="t('Committee responsibility')" min-width="180" />
            <el-table-column v-if="isAdmin" :label="t('Actions')" width="155">
              <template #default="{ row }">
                <el-button type="primary" link :disabled="saving" @click="openMemberForm(row)">{{ t('Edit') }}</el-button>
                <el-button type="danger" link :disabled="saving" @click="removeMember(row)">{{ t('Remove') }}</el-button>
              </template>
            </el-table-column>
          </el-table>
        </div>

        <div class="card u-mb-xs">
          <h3>{{ t(isAdmin ? 'Logistics tasks' : 'My event tasks') }}</h3>
          <div class="manager-toolbar u-mb-xs">
            <el-select v-model="taskStatus" class="manager-search-input" clearable :placeholder="t('Status')" @change="searchTasks">
              <el-option v-for="value in statuses" :key="value" :label="statusLabel(value)" :value="value" />
            </el-select>
            <el-button v-if="isAdmin" type="primary" plain :disabled="saving || !board.members.length" @click="openTaskForm()">
              {{ t('Add logistics task') }}
            </el-button>
            <el-button @click="loadBoard">{{ t('Refresh') }}</el-button>
          </div>
          <p v-if="isAdmin && !board.members.length" class="u-muted-note">{{ t('Add a committee member before assigning tasks.') }}</p>
          <el-table :data="board.list" stripe>
            <el-table-column prop="title" :label="t('Title')" min-width="165" />
            <el-table-column :label="t('Category')" min-width="130">
              <template #default="{ row }">{{ categoryLabel(row.category) }}</template>
            </el-table-column>
            <el-table-column prop="description" :label="t('Description')" min-width="170" show-overflow-tooltip />
            <el-table-column prop="staffName" :label="t('Assigned staff')" min-width="130" />
            <el-table-column prop="dueTime" :label="t('Task due time')" min-width="165" />
            <el-table-column :label="t('Status')" min-width="175">
              <template #default="{ row }">
                <el-select :model-value="row.status" :disabled="saving" @change="value => updateStatus(row, value)">
                  <el-option v-for="value in statuses" :key="value" :label="statusLabel(value)" :value="value" />
                </el-select>
              </template>
            </el-table-column>
            <el-table-column v-if="isAdmin" :label="t('Actions')" width="145">
              <template #default="{ row }">
                <el-button type="primary" link :disabled="saving" @click="openTaskForm(row)">{{ t('Edit') }}</el-button>
                <el-button type="danger" link :disabled="saving" @click="removeTask(row)">{{ t('Delete') }}</el-button>
              </template>
            </el-table-column>
          </el-table>
          <el-pagination v-if="board.total > pageSize" v-model:current-page="taskPage" :page-size="pageSize"
            :total="board.total" layout="prev, pager, next" background @current-change="loadBoard" />
        </div>
      </template>
    </div>

    <el-dialog v-model="memberVisible" :title="t(editingMember ? 'Edit committee member' : 'Add committee member')"
      width="min(560px,94vw)" :close-on-click-modal="!saving" :show-close="!saving" :close-on-press-escape="!saving">
      <el-form label-position="top" :disabled="saving">
        <el-form-item :label="t('Staff member')" required>
          <el-select v-model="memberForm.staffId" filterable :loading="staffLoading" :disabled="editingMember"
            :placeholder="t('Select a valid staff member')">
            <el-option v-for="staff in staffOptions" :key="staff.id" :value="staff.id"
              :label="staff.name + ' (' + staff.username + ')'" />
          </el-select>
        </el-form-item>
        <el-form-item :label="t('Committee responsibility')" required>
          <el-input v-model="memberForm.duty" maxlength="100" show-word-limit />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button :disabled="saving" @click="memberVisible = false">{{ t('Cancel') }}</el-button>
        <el-button type="primary" :loading="saving" :disabled="staffLoading" @click="saveMember">{{ t('Save') }}</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="taskVisible" :title="t(taskForm.id ? 'Edit logistics task' : 'Add logistics task')"
      width="min(700px,94vw)" :close-on-click-modal="!saving" :show-close="!saving" :close-on-press-escape="!saving">
      <el-form label-position="top" :disabled="saving">
        <el-form-item :label="t('Title')" required>
          <el-input v-model="taskForm.title" maxlength="180" show-word-limit />
        </el-form-item>
        <el-form-item :label="t('Category')" required>
          <el-select v-model="taskForm.category">
            <el-option v-for="value in categories" :key="value" :value="value" :label="categoryLabel(value)" />
          </el-select>
        </el-form-item>
        <el-form-item :label="t('Assigned staff')" required>
          <el-select v-model="taskForm.staffId" filterable :placeholder="t('Select a committee member for this event')">
            <el-option v-for="member in board?.members || []" :key="member.staffId" :value="member.staffId"
              :label="member.name + ' · ' + member.duty" />
          </el-select>
        </el-form-item>
        <el-form-item :label="t('Description')" required>
          <el-input v-model="taskForm.description" type="textarea" :rows="4" maxlength="5000" show-word-limit />
        </el-form-item>
        <el-form-item :label="t('Task due time')" required>
          <el-date-picker v-model="taskForm.dueTime" type="datetime" format="YYYY-MM-DD HH:mm:ss" value-format="YYYY-MM-DD HH:mm:ss" />
        </el-form-item>
        <p class="u-muted-note">{{ t('Task times use Malaysia time.') }}</p>
      </el-form>
      <template #footer>
        <el-button :disabled="saving" @click="taskVisible = false">{{ t('Cancel') }}</el-button>
        <el-button type="primary" :loading="saving" @click="saveTask">{{ t('Save') }}</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { t } from '@/i18n/index.js';
import { getSessionUser } from '@/utils/authSession.js';
import request from '@/utils/request.js';
import { useEventTranslations } from '@/utils/useEventTranslations.js';

const isAdmin = getSessionUser().role === 'ADMIN';
const statuses = ['PENDING', 'IN_PROGRESS', 'COMPLETED'];
const categories = ['VENUE', 'EQUIPMENT', 'COMMUNICATION', 'SAFETY', 'TRANSPORT', 'OTHER'];
const statusKeys = { PENDING: 'Task pending', IN_PROGRESS: 'Task in progress', COMPLETED: 'Task completed' };
const categoryKeys = {
  VENUE: 'Task venue', EQUIPMENT: 'Task equipment', COMMUNICATION: 'Task communication',
  SAFETY: 'Task safety', TRANSPORT: 'Task transport', OTHER: 'Task other'
};
const eventStatusKeys = { DRAFT: 'Event draft', PUBLISHED: 'Event published', CANCELLED: 'Event cancelled' };
const statusLabel = value => t(statusKeys[value]);
const categoryLabel = value => t(categoryKeys[value]);

const pageSize = 10;
const keyword = ref('');
const events = ref([]);
const eventPage = ref(1);
const eventTotal = ref(0);
const eventLoading = ref(false);
const eventError = ref('');
const selectedId = ref(null);
const board = ref(null);
const { eventText } = useEventTranslations(() => [...events.value, ...(board.value?.event ? [board.value.event] : [])]);
const boardLoading = ref(false);
const boardError = ref('');
const taskStatus = ref('');
const taskPage = ref(1);
const saving = ref(false);
const memberVisible = ref(false);
const editingMember = ref(false);
const memberForm = ref({});
const staffLoading = ref(false);
const staffOptions = ref([]);
const taskVisible = ref(false);
const taskForm = ref({});
let eventLoadId = 0;
let boardLoadId = 0;
let staffLoadId = 0;

async function loadEvents() {
  const id = ++eventLoadId;
  eventLoading.value = true;
  eventError.value = '';
  try {
    const res = await request.get('/lrt/events/logistics/list', {
      params: { keyword: keyword.value.trim(), pageNum: eventPage.value, pageSize }
    });
    if (id !== eventLoadId) return;
    if (res.code === '200') {
      events.value = res.data.list;
      eventTotal.value = res.data.total;
    } else {
      events.value = [];
      eventTotal.value = 0;
      eventError.value = res.msg;
    }
  } catch {
    if (id !== eventLoadId) return;
    events.value = [];
    eventTotal.value = 0;
    eventError.value = t('Unable to load events');
  } finally {
    if (id === eventLoadId) eventLoading.value = false;
  }
}

function searchEvents() {
  eventPage.value = 1;
  void loadEvents();
}

function resetEvents() {
  keyword.value = '';
  searchEvents();
}

function openBoard(eventId) {
  if (saving.value) return;
  selectedId.value = eventId;
  board.value = null;
  taskStatus.value = '';
  taskPage.value = 1;
  void loadBoard();
}

async function loadBoard() {
  if (!selectedId.value) return;
  const id = ++boardLoadId;
  boardLoading.value = true;
  boardError.value = '';
  try {
    const res = await request.get(`/lrt/events/logistics/board/${selectedId.value}`, {
      params: { status: taskStatus.value || '', pageNum: taskPage.value, pageSize }
    });
    if (id !== boardLoadId) return;
    if (res.code === '200') {
      board.value = res.data;
      const lastPage = Math.max(1, Math.ceil(board.value.total / pageSize));
      if (taskPage.value > lastPage) {
        taskPage.value = lastPage;
        void loadBoard();
      }
    } else {
      board.value = null;
      boardError.value = res.msg;
    }
  } catch {
    if (id !== boardLoadId) return;
    board.value = null;
    boardError.value = t('Unable to load event logistics');
  } finally {
    if (id === boardLoadId) boardLoading.value = false;
  }
}

function searchTasks() {
  taskPage.value = 1;
  void loadBoard();
}

async function openMemberForm(row) {
  if (saving.value || !board.value) return;
  const id = ++staffLoadId;
  editingMember.value = !!row;
  staffLoading.value = false;
  memberForm.value = row ? { staffId: row.staffId, duty: row.duty } : { staffId: null, duty: '' };
  staffOptions.value = row ? [{ id: row.staffId, name: row.name, username: row.username }] : [];
  memberVisible.value = true;
  if (row) return;
  staffLoading.value = true;
  try {
    const res = await request.get('/lrt/events/admin/logistics/staff');
    if (id !== staffLoadId || !memberVisible.value) return;
    if (res.code === '200') {
      const assigned = new Set(board.value?.members.map(member => member.staffId) || []);
      staffOptions.value = res.data.filter(staff => !assigned.has(staff.id));
    } else {
      ElMessage.error(res.msg);
    }
  } catch {
    // Network errors are handled by the request interceptor.
  } finally {
    if (id === staffLoadId) staffLoading.value = false;
  }
}

async function saveMember() {
  if (saving.value || staffLoading.value) return;
  const { staffId, duty } = memberForm.value;
  if (!staffId || !duty.trim()) {
    ElMessage.warning(t('Invalid committee or task details'));
    return;
  }
  const url = `/lrt/events/admin/logistics/${selectedId.value}/members/${staffId}`;
  await mutate(() => editingMember.value ? request.put(url, { duty }) : request.post(url, { duty }),
    () => { memberVisible.value = false; });
}

async function removeMember(row) {
  if (!await confirm(t('Remove this committee member?'))) return;
  await mutate(() => request.delete(`/lrt/events/admin/logistics/${selectedId.value}/members/${row.staffId}`));
}

function openTaskForm(row) {
  if (saving.value || !board.value) return;
  taskForm.value = row ? { ...row } : { title: '', category: 'VENUE', staffId: null, description: '', dueTime: '' };
  taskVisible.value = true;
}

async function saveTask() {
  if (saving.value) return;
  const { id, title, category, staffId, description, dueTime } = taskForm.value;
  if (!title.trim() || !description.trim() || !staffId || !dueTime) {
    ElMessage.warning(t('Invalid committee or task details'));
    return;
  }
  const body = { title, category, staffId, description, dueTime };
  const url = `/lrt/events/admin/logistics/${selectedId.value}/tasks`;
  await mutate(() => id ? request.put(`${url}/${id}`, body) : request.post(url, body),
    () => {
      taskVisible.value = false;
      if (!id) {
        taskStatus.value = '';
        taskPage.value = 1;
      }
    });
}

async function removeTask(row) {
  if (!await confirm(t('Delete this logistics task?'))) return;
  await mutate(() => request.delete(`/lrt/events/admin/logistics/${selectedId.value}/tasks/${row.id}`));
}

async function updateStatus(row, status) {
  if (saving.value || row.status === status) return;
  await mutate(() => request.put(`/lrt/events/logistics/${selectedId.value}/tasks/${row.id}/status`, { status }));
}

async function confirm(message) {
  try {
    await ElMessageBox.confirm(message, t('Confirm'), { type: 'warning' });
    return true;
  } catch {
    return false;
  }
}

async function mutate(action, onSuccess) {
  if (saving.value) return;
  saving.value = true;
  try {
    const res = await action();
    if (res.code === '200') {
      ElMessage.success(t('Saved successfully'));
      if (onSuccess) onSuccess();
    } else {
      ElMessage.warning(res.msg);
    }
    await loadBoard();
  } catch {
    // Network errors are handled by the request interceptor.
  } finally {
    saving.value = false;
  }
}

onMounted(loadEvents);
</script>
