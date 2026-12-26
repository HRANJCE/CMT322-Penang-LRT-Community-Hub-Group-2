<template>
  <div class="card u-p-22">
    <div class="mgr-page-head">
      <div>
        <h2>{{t('Community Feedback')}}</h2>
        <p class="muted">{{t('Review reports, respond and track case progress.')}}</p>
      </div>
      <div >
        <el-button v-if="isAdmin" @click="cleanupOldImages">{{ t('Remove expired pending images') }}</el-button>
        <el-button @click="load()">{{t('Refresh')}}</el-button>
      </div>
    </div>
    <div class="case-filters">
      <el-input v-model="filters.keyword" clearable :placeholder="t('Search issue, location or resident')" @keyup.enter="search" />
      <el-select v-model="filters.status" clearable :placeholder="t('Status')">
        <el-option v-for="s in statuses" :key="s" :value="s" :label="enumLabel(s)" />
      </el-select>
      <el-select v-model="filters.category" clearable :placeholder="t('Category')">
        <el-option v-for="c in categories" :key="c" :value="c" :label="enumLabel(c)" />
      </el-select>
      <el-button type="primary" @click="search">{{t('Search')}}</el-button>
      <el-button @click="clear">{{t('Reset')}}</el-button>
    </div>
    <el-table :data="records" stripe v-loading="loading">
      <el-table-column prop="id" :label="t('Case')" width="75"/>
      <el-table-column :label="t('Reporter')" min-width="130">
        <template #default="{row}">{{row.reporter}}</template>
      </el-table-column>
      <el-table-column :label="t('Issue')" min-width="190">
        <template #default="{row}">{{row.title}}</template>
      </el-table-column>
      <el-table-column :label="t('Location')" min-width="140">
        <template #default="{row}">{{row.location}}</template>
      </el-table-column>
      <el-table-column :label="t('Related station')" min-width="120">
        <template #default="{row}">
          <span>{{ row.stationCode ? `${row.stationCode} · ${stationName(stationByCode(row.stationCode), language.locale)}` : '—' }}</span>
        </template>
      </el-table-column>
      <el-table-column :label="t('Status')" min-width="130">
        <template #default="{row}">
          <el-tag :type="['RESOLVED','CLOSED'].includes(row.status)?'success':'warning'">{{enumLabel(row.status)}}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="attachmentCount" :label="t('Attachments')" width="110"/>
      <el-table-column :label="t('Assigned staff')" min-width="120">
        <template #default="{row}">{{ staffName(row.assignedStaffId) }}</template>
      </el-table-column>
      <el-table-column :label="t('Public sharing review')" min-width="130">
        <template #default="{row}">{{ enumLabel(row.publicationStatus) }}</template>
      </el-table-column>
      <el-table-column :label="t('Action')" width="110">
        <template #default="{row}">
          <el-button link type="primary" @click="open(row)">{{t('Process')}}</el-button>
        </template>
      </el-table-column>
    </el-table>
    <el-pagination background layout="total, sizes, prev, pager, next" :total="total" v-model:current-page="pageNum" v-model:page-size="pageSize" :page-sizes="[10,20,50]" @current-change="load()" @size-change="search" class="u-mt-18" />
    <el-empty v-if="!records.length&&!loading" :description="t('No cases found')" />
  </div>
  <el-dialog class="lrt-spacious-dialog" v-model="visible" :title="t('Case #')+selected?.id" width="min(780px,94vw)">
    <div v-if="selected" class="u-mb-18">
        <h3>{{ t('Issue title') }}</h3>
        <FeedbackTranslationText :key="selected.id + '-title'" :raw="selected.title" :entry="entry('field','title',selected.title)" />
        <p class="muted">{{ t('User') }} #{{ selected.userId }} · {{ t('Location') }} · {{ selected.createdAt }}</p>
        <FeedbackTranslationText :key="selected.id + '-location'" :raw="selected.location" :entry="entry('field','location',selected.location)" />
        <h3>{{ t('Description') }}</h3>
        <FeedbackTranslationText :key="selected.id + '-description'" :raw="selected.description" :entry="entry('field','description',selected.description)" />
      </div>
    <AttachmentGallery v-if="visible && selected" :feedback-id="Number(selected.id)" :history="history" :revision="selected.version" />
    <div v-if="selected?.latitude!=null&&selected?.longitude!=null" class="u-my-16">
      <h3>{{t('Reported location')}}</h3>
      <LrtMap mode="read" :markers="[selected]" height="210px" />
    </div>
    <el-divider/>
    <el-alert :closable="false" type="info" class="u-mb-18"
      :title="t('Staff handle assigned cases; administrators approve results and public sharing.')" />
    <p class="muted">{{ t('Assigned staff') }}: {{ staffName(selected?.assignedStaffId) }} · {{ t('Case version') }}: {{ selected?.version }}</p>
    <div v-if="isAdmin && !['RESOLVED','CLOSED'].includes(selected?.status)" class="u-my-16">
      <h3>{{ t('Assign staff') }}</h3>
      <el-select v-model="assignedStaff" clearable :placeholder="t('Choose staff account')" class="u-full-width">
        <el-option v-for="member in staffAccounts" :key="member.id" :label="member.name || member.username" :value="member.id" />
      </el-select>
      <el-button class="u-mt-12" :loading="saving" @click="assignCase">{{ t('Save assignment') }}</el-button>
    </div>
    <div v-if="canClaim" class="u-my-16">
      <el-button type="primary" :loading="saving" @click="claimCase">{{ t('Claim and review case') }}</el-button>
    </div>
    <el-form v-if="nextStatuses.length" label-position="top">
      <el-form-item :label="t('Update status')">
        <el-select v-model="status" class="u-full-width">
          <el-option v-for="s in nextStatuses" :key="s" :label="enumLabel(s)" :value="s" />
        </el-select>
      </el-form-item>
      <el-form-item :label="t('Response to resident')">
        <el-input v-model="reply" type="textarea" :rows="4" maxlength="5000" show-word-limit />
        <p class="muted">{{ t('Private translation notice') }}</p>
      </el-form-item>
    </el-form>
    <div v-if="isAdmin && selected?.publicationStatus === 'PENDING'" class="u-my-16">
      <el-divider />
      <h3>{{ t('Public sharing review') }}</h3>
      <p class="muted">{{ t('Review title, location and coordinates before publishing to public pages.') }}</p>
      <el-radio-group v-model="publicationDecision">
        <el-radio value="APPROVED">{{ t('Approve public sharing') }}</el-radio>
        <el-radio value="REJECTED">{{ t('Reject public sharing') }}</el-radio>
      </el-radio-group>
      <el-input v-model="publicationNote" type="textarea" :rows="2" maxlength="5000"
        :placeholder="t('Review reason')" class="u-mt-12" />
      <el-button type="primary" plain :loading="saving" class="u-mt-12" @click="savePublication">
        {{ t('Save public sharing decision') }}
      </el-button>
    </div>
    <el-divider/>
    <h3>{{ t('Latest official response') }}</h3>
    <FeedbackTranslationText v-if="selected?.staffReply" :key="selected.id + '-reply'" :raw="selected.staffReply" :entry="entry('field','staffReply',selected.staffReply)" />
    <p v-else class="muted">{{ t('No staff response yet') }}</p>
    <el-divider/>
    <h3>{{t('History')}}</h3>
    <el-timeline>
      <el-timeline-item v-for="h in history" :key="h.id" :timestamp="h.createdAt">
        <b>{{enumLabel(h.newStatus)}}</b> · {{enumLabel(h.operatorRole)}} #{{h.operatorId || '—'}} · {{enumLabel(h.actionType)}} <el-tag v-if="Number(h.attachmentCount) > 0" size="small" type="info">{{ t('Attachments') }}: {{ h.attachmentCount }}</el-tag><div v-if="h.note">
          <span v-if="isInitialFeedbackHistory(h)">{{ t('Feedback received for review') }}</span>
          <FeedbackTranslationText v-else-if="isReplyHistory(h)" :raw="h.note" :entry="entry('history',String(h.id),h.note)" />
          <span v-else>{{ h.note }}</span>
        </div>
      </el-timeline-item>
    </el-timeline>
    <template #footer>
      <el-button @click="visible=false">{{t('Cancel')}}</el-button>
      <el-button v-if="nextStatuses.length" type="primary" :disabled="!status" :loading="saving" @click="save">{{t('Save response')}}</el-button>
    </template>
  </el-dialog>
</template>
<script setup>
import { onScopeDispose } from 'vue';
import { t, enumLabel, language } from '@/i18n/index.js';
import { reactive, ref, computed, onMounted, onUnmounted } from 'vue';
import { useRoute } from 'vue-router';
import LrtMap from '@/components/LrtMap.vue';
import { stationByCode, stationName } from '@/data/mutiaraStations.js';
import AttachmentGallery from '@/components/AttachmentGallery.vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import request from '@/utils/request.js';
import { getSessionUser } from '@/utils/authSession.js';
import FeedbackTranslationText from '@/components/FeedbackTranslationText.vue';
import { useFeedbackTranslations, isInitialFeedbackHistory, isReplyHistory } from '@/utils/useFeedbackTranslations.js';
import { useSmartRefresh } from '@/utils/useSmartRefresh.js';

const route = useRoute(), filters = reactive({ keyword: '', status: '', category: '' });
const records = ref([]), loading = ref(false), total = ref(0), pageNum = ref(1), pageSize = ref(10);
const selected = ref(null), visible = ref(false), saving = ref(false), status = ref(''), reply = ref(''), history = ref([]);
const { entry } = useFeedbackTranslations(selected, visible);
const statuses = ['SUBMITTED', 'UNDER_REVIEW', 'IN_PROGRESS', 'PENDING_APPROVAL', 'RESOLVED', 'CLOSED'];
const isAdmin = computed(() => getSessionUser().role === 'ADMIN');
const staffAccounts = ref([]), assignedStaff = ref(null);
const publicationDecision = ref('APPROVED'), publicationNote = ref('');
const canClaim = computed(() => selected.value?.status === 'SUBMITTED' &&
  selected.value?.assignedStaffId == null && !isAdmin.value);
const nextStatuses = computed(() => {
  const row = selected.value;
  if (!row) return [];
  const staffId = Number(getSessionUser().id);
  if (!isAdmin.value && (!row.assignedStaffId || Number(row.assignedStaffId) !== staffId)) return [];
  const workflow = {
    SUBMITTED: ['UNDER_REVIEW'],
    UNDER_REVIEW: ['IN_PROGRESS'],
    IN_PROGRESS: ['PENDING_APPROVAL'],
    PENDING_APPROVAL: isAdmin.value ? ['RESOLVED', 'IN_PROGRESS'] : [],
    RESOLVED: isAdmin.value ? ['CLOSED'] : []
  };
  return workflow[row.status] || [];
});
function staffName(id) {
  if (id == null) return t('Unassigned');
  const member = staffAccounts.value.find(item => Number(item.id) === Number(id));
  return member ? (member.name || member.username) : `#${id}`;
}
const categories = ['ROAD_ACCESS', 'PEDESTRIAN', 'NOISE', 'BUSINESS_ACCESS', 'SAFETY', 'OTHER'];

async function cleanupOldImages() {
  try {
    await ElMessageBox.confirm(t('Remove images uploaded over 24 hours ago but never submitted?'),
      t('Confirm'), { type: 'warning' });
  } catch {
    return;
  }
  const response = await request.delete('/files/feedback/pending/expired');
  if (response.code === '200') {
    ElMessage.success(t('Expired images removed: {count}', { count: response.data?.deleted || 0 }));
  } else {
    ElMessage.error(response.msg);
  }
}

let loadSequence = 0;
let loadController = null;

onScopeDispose(() => {
  loadSequence++;
  loadController?.abort();
});

async function load(silent = false) {
  silent = silent === true;
  if (silent && loading.value) return;
  const sequence = ++loadSequence;
  loadController?.abort();
  loadController = new AbortController();
  if (!silent)
    loading.value = true;
  try {
    const r = await request.get('/lrt/feedback/admin/list', { params: { ...filters, pageNum: pageNum.value, pageSize: pageSize.value }, silentError: silent, signal: loadController.signal });
    if (sequence !== loadSequence) return;
    if (r.code === '200') {
      records.value = r.data?.records || [];
      total.value = r.data?.total || 0;
    }
    else if (!silent)
      ElMessage.error(r.msg);
  }
  catch { /* The request interceptor reports foreground failures. */ }
  finally {
    if (!silent && sequence === loadSequence)
      loading.value = false;
  }
}

function search() {
  pageNum.value = 1;
  load();
}

function clear() {
  filters.keyword = '';
  filters.status = '';
  filters.category = '';
  search();
}

async function open(row) {
  selected.value = row;
  status.value = '';
  assignedStaff.value = row.assignedStaffId || null;
  reply.value = '';
  publicationDecision.value = 'APPROVED';
  publicationNote.value = '';
  visible.value = true;
  history.value = [];
  const r = await request.get('/lrt/feedback/history/' + row.id);
  if (selected.value?.id === row.id) history.value = r.code === '200' ? r.data || [] : [];

}

async function save() {
  if (!reply.value.trim()) {
    ElMessage.warning(t('Please provide a reply'));
    return;
  }
  saving.value = true;
  try {
    const r = await request.put('/lrt/feedback/admin/status/' + selected.value.id,
      { status: status.value, reply: reply.value, version: selected.value.version });
    if (r.code === '200') {
      ElMessage.success(t('Case updated'));
      visible.value = false;
      load();
    }
    else {
      ElMessage.error(r.msg);
      if (String(r.code) === '409') await reloadSelected();
    }
  }
  finally {
    saving.value = false;
  }
}

async function reloadSelected() {
  const id = selected.value?.id;
  await load(true);
  const fresh = records.value.find(item => item.id === id);
  if (fresh) await open(fresh);
  else if (id) {
    const r = await request.get('/lrt/feedback/admin/list', { params: { keyword: String(id), pageSize: 10 } });
    const found = r.data?.records?.find(item => item.id === id);
    if (found) await open(found);
  }
}

async function claimCase() {
  await performAction(`/lrt/feedback/admin/claim/${selected.value.id}`, { version: selected.value.version });
}

async function assignCase() {
  await performAction(`/lrt/feedback/admin/assign/${selected.value.id}`,
    { version: selected.value.version, staffId: assignedStaff.value });
}

async function savePublication() {
  if (publicationDecision.value === 'REJECTED' && !publicationNote.value.trim()) {
    ElMessage.warning(t('Review reason required for rejection'));
    return;
  }
  await performAction(`/lrt/feedback/admin/publication/${selected.value.id}`,
    { version: selected.value.version, decision: publicationDecision.value, note: publicationNote.value });
}

async function performAction(url, data) {
  saving.value = true;
  try {
    const r = await request.put(url, data);
    if (r.code === '200') {
      ElMessage.success(t('Case updated'));
      await reloadSelected();
    } else {
      ElMessage.error(r.msg);
      if (String(r.code) === '409') await reloadSelected();
    }
  } finally {
    saving.value = false;
  }
}

async function openQuery() {
  const id = Number(route.query.case);
  if (!id)
    return;
  let row = records.value.find(x => x.id === id);
  if (!row) {
    const r = await request.get('/lrt/feedback/admin/list', { params: { keyword: String(id), pageSize: 10 } });
    row = r.data?.records?.find(x => x.id === id);
  }
  if (row)
    open(row);
}

async function init() {
  if (isAdmin.value) {
    const staffResult = await request.get('/lrt/feedback/admin/staff');
    if (staffResult.code === '200') staffAccounts.value = staffResult.data || [];
  }
  await load();
  await openQuery();
}
onMounted(() => {
  init();
  window.addEventListener('lrt322:notification-visit', openQuery);
});
onUnmounted(() => window.removeEventListener('lrt322:notification-visit', openQuery));
useSmartRefresh(() => load(true), { intervalMs: 30000, enabled: () => !visible.value && !saving.value });
</script>

