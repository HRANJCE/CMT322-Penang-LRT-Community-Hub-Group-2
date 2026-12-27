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
    <div v-if="listError" class="u-my-16">
      <el-alert :title="listError" type="warning" :closable="false" />
      <el-button link type="primary" @click="load()">{{ t('Retry loading') }}</el-button>
    </div>
    <el-empty v-if="!records.length&&!loading&&!listError" :description="t('No cases found')" />
  </div>
  <el-dialog class="lrt-spacious-dialog" v-model="visible" :close-on-click-modal="!saving" :close-on-press-escape="!saving" :show-close="!saving" :title="t('Case #')+selected?.id" width="min(780px,94vw)">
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
      <div v-if="staffError">
        <el-alert :title="staffError" type="warning" :closable="false" />
        <el-button link type="primary" @click="loadStaff">{{ t('Retry loading') }}</el-button>
      </div>
      <el-select :disabled="saving || !staffLoaded || staffLoading" v-model="assignedStaff" clearable :placeholder="t('Choose staff account')" class="u-full-width">
        <el-option v-for="member in staffAccounts" :key="member.id" :label="member.name || member.username" :value="member.id" />
      </el-select>
      <el-button class="u-mt-12" :loading="saving" :disabled="!staffLoaded || staffLoading" @click="assignCase">{{ t('Save assignment') }}</el-button>
    </div>
    <div v-if="canClaim" class="u-my-16">
      <el-button type="primary" :loading="saving" @click="claimCase">{{ t('Claim and review case') }}</el-button>
    </div>
    <el-form v-if="nextStatuses.length" label-position="top">
      <el-form-item :label="t('Update status')">
        <el-select :disabled="saving" v-model="status" class="u-full-width">
          <el-option v-for="s in nextStatuses" :key="s" :label="enumLabel(s)" :value="s" />
        </el-select>
      </el-form-item>
      <el-form-item :label="t('Response to resident')">
        <el-input :disabled="saving" v-model="reply" type="textarea" :rows="4" maxlength="5000" show-word-limit />
        <p class="muted">{{ t('Private translation notice') }}</p>
        <el-checkbox v-if="isAdmin && selected?.mapDetailState === 'MAP_DETAILS_APPROVE' && selected.publicationStatus === 'APPROVED'"
          v-model="publishMapReply" :disabled="saving">{{ t('Publish this response on the public map') }}</el-checkbox>
      </el-form-item>
    </el-form>
    <div v-if="isAdmin && selected?.publicationStatus === 'PENDING'" class="u-my-16">
      <el-divider />
      <h3>{{ t('Public sharing review') }}</h3>
      <p class="muted">{{ t('Review title, location and coordinates before publishing to public pages.') }}</p>
      <el-radio-group :disabled="saving" v-model="publicationDecision">
        <el-radio value="APPROVED">{{ t('Approve public sharing') }}</el-radio>
        <el-radio value="REJECTED">{{ t('Reject public sharing') }}</el-radio>
      </el-radio-group>
      <div v-if="publicationDecision === 'APPROVED' && selected?.mapDetailState === 'MAP_DETAILS_REQUEST' && Number(selected.showOnMap) === 1" class="u-my-16">
        <p class="muted">{{ t('Map detail review notice') }}</p>
        <el-checkbox v-model="publishInitialDetails" :disabled="saving">{{ t('Publish map details and current response') }}</el-checkbox>
      </div>
      <el-input :disabled="saving" v-model="publicationNote" type="textarea" :rows="2" maxlength="5000"
        :placeholder="t('Review reason')" class="u-mt-12" />
      <el-button type="primary" plain :loading="saving" class="u-mt-12" @click="savePublication">
        {{ t('Save public sharing decision') }}
      </el-button>
    </div>
    <div v-if="isAdmin && selected && Number(selected.showOnMap) === 1 && selected.publicationStatus === 'APPROVED'" class="u-my-16">
      <el-divider/>
      <h3>{{ t('Public map details') }}</h3>
      <p>{{ t('Public sharing review') }}: {{ enumLabel(selected.mapDetailState || 'NOT_REQUESTED') }}</p>
      <p class="muted">{{ t('Map detail review notice') }}</p>
      <el-button v-if="['MAP_DETAILS_REQUEST','MAP_DETAILS_APPROVE'].includes(selected.mapDetailState)"
        type="primary" plain :loading="saving" @click="approveMapDetails(true)">{{ t(selected.mapDetailState === 'MAP_DETAILS_APPROVE' ? 'Update published official response' : 'Publish map details and current response') }}</el-button>
      <el-button v-if="['MAP_DETAILS_REQUEST','MAP_DETAILS_APPROVE'].includes(selected.mapDetailState)"
        plain :loading="saving" @click="approveMapDetails(false)">{{ t('Hide public map details') }}</el-button>
      <div v-if="canManageMapReplies" class="u-my-16">
        <h3>{{ t('Public reply history') }}</h3>
        <p class="muted">{{ t('Public reply review notice') }}</p>
        <p v-if="mapReplyStateLoading" class="muted">{{ t('Loading') }}</p>
        <div v-else-if="mapReplyStateError">
          <el-alert :title="mapReplyStateError" type="warning" :closable="false" />
          <el-button link type="primary" @click="loadHistory">{{ t('Retry loading') }}</el-button>
        </div>
        <template v-else>
          <p>{{ t('Public replies: {count}', {count: publicReplyIds.size}) }}</p>
          <el-button type="primary" :loading="saving" :disabled="historyLoading || !officialReplies.some(h => !publicReplyIds.has(Number(h.id)))"
            @click="setMapReplies(officialReplies.filter(h => !publicReplyIds.has(Number(h.id))).map(h => h.id), true)">
            {{ t('Publish all official responses') }}
          </el-button>
          <el-button plain :loading="saving" :disabled="!publicReplyIds.size"
            @click="setMapReplies([...publicReplyIds], false)">{{ t('Hide all public responses') }}</el-button>
        </template>
      </div>
    </div>
    <el-divider/>
    <h3>{{ t('Latest official response') }}</h3>
    <FeedbackTranslationText v-if="selected?.staffReply" :key="selected.id + '-reply'" :raw="selected.staffReply" :entry="entry('field','staffReply',selected.staffReply)" />
    <p v-else class="muted">{{ t('No staff response yet') }}</p>
    <el-divider/>
    <h3>{{t('History')}}</h3>
    <p v-if="historyLoading" class="muted">{{ t('Loading') }}</p>
    <div v-if="historyError">
      <el-alert :title="historyError" type="warning" :closable="false" />
      <el-button link type="primary" @click="loadHistory()">{{ t('Retry loading') }}</el-button>
    </div>
    <el-timeline>
      <el-timeline-item v-for="h in history" :key="h.id" :timestamp="h.createdAt">
        <b>{{enumLabel(h.newStatus)}}</b> · {{enumLabel(h.operatorRole)}} #{{h.operatorId || '—'}} · {{enumLabel(h.actionType)}} <el-tag v-if="Number(h.attachmentCount) > 0" size="small" type="info">{{ t('Attachments') }}: {{ h.attachmentCount }}</el-tag><div v-if="h.note && !['MAP_REPLY_PUBLISH','MAP_REPLY_HIDE'].includes(h.actionType)">
          <span v-if="isInitialFeedbackHistory(h)">{{ t('Feedback received for review') }}</span>
          <FeedbackTranslationText v-else-if="isReplyHistory(h)" :raw="h.note" :entry="entry('history',String(h.id),h.note)" />
          <span v-else>{{ h.note }}</span>
        </div>
        <div v-if="canManageMapReplies && !mapReplyStateLoading && !mapReplyStateError && (isOfficialMapReply(h) || publicReplyIds.has(Number(h.id)))" class="u-my-16">
          <el-tag v-if="publicReplyIds.has(Number(h.id))" type="success" size="small">{{ t('Public reply') }}</el-tag>
          <el-tag v-else type="info" size="small">{{ t('Not published') }}</el-tag>
          <el-button v-if="publicReplyIds.has(Number(h.id))" link type="danger" :disabled="saving" @click="setMapReplies([h.id], false)">{{ t('Hide this response') }}</el-button>
          <el-button v-else link type="primary" :disabled="saving" @click="setMapReplies([h.id], true)">{{ t('Publish this response') }}</el-button>
        </div>
      </el-timeline-item>
    </el-timeline>
    <template #footer>
      <el-button :disabled="saving" @click="visible=false">{{t('Cancel')}}</el-button>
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
const staffAccounts = ref([]), assignedStaff = ref(null), staffLoaded = ref(false), staffLoading = ref(false), staffError = ref('');
const publicationDecision = ref('APPROVED'), publicationNote = ref(''), publishMapReply = ref(false), publishInitialDetails = ref(false);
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

const historyLoading = ref(false), historyError = ref(''), listError = ref('');
const publicReplyIds = ref(new Set());
const mapReplyStateLoading = ref(false), mapReplyStateError = ref('');
const canManageMapReplies = computed(() => isAdmin.value && Number(selected.value?.showOnMap) === 1
  && selected.value?.publicationStatus === 'APPROVED' && selected.value?.mapDetailState === 'MAP_DETAILS_APPROVE');
function isOfficialMapReply(h) {
  return ['ADMIN','STAFF'].includes(h.operatorRole)
    && ['REPLY','STATUS','REQUEST_APPROVAL','APPROVE','REJECT'].includes(h.actionType)
    && Boolean(String(h.note || '').trim());
}
const officialReplies = computed(() => history.value.filter(isOfficialMapReply));
let historySequence = 0;
let loadSequence = 0;
let loadController = null;

onScopeDispose(() => {
  loadSequence++;
  historySequence++;
  loadController?.abort();
});

async function load(silent = false) {
  silent = silent === true;
  if (silent && loading.value) return false;
  const sequence = ++loadSequence;
  loadController?.abort();
  loadController = new AbortController();
  if (!silent)
    loading.value = true;
  try {
    const r = await request.get('/lrt/feedback/admin/list', { params: { ...filters, pageNum: pageNum.value, pageSize: pageSize.value }, silentError: silent, signal: loadController.signal });
    if (sequence !== loadSequence) return false;
    if (r.code === '200') {
      records.value = r.data?.records || [];
      total.value = r.data?.total || 0;
      listError.value = '';
      return true;
    }
    if (!silent) listError.value = r.msg || t('Unable to load feedback cases');
    return false;
  }
  catch (error) {
    if (!silent && sequence === loadSequence) listError.value = error.userMessage || t('Unable to load feedback cases');
    return false;
  }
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

async function open(row, preserveDraft = false) {
  if (!row || (saving.value && selected.value?.id !== row.id)) return;
  const draft = preserveDraft && selected.value?.id === row.id ? { reply: reply.value, status: status.value, assignedStaff: assignedStaff.value, decision: publicationDecision.value, note: publicationNote.value, publishMapReply: publishMapReply.value, publishInitialDetails: publishInitialDetails.value } : null;
  selected.value = row;
  status.value = '';
  assignedStaff.value = row.assignedStaffId || null;
  reply.value = '';
  publishMapReply.value = false;
  publishInitialDetails.value = false;
  publicationDecision.value = 'APPROVED';
  publicationNote.value = '';
  visible.value = true;
  if (draft) {
    reply.value = draft.reply;
    status.value = nextStatuses.value.includes(draft.status) ? draft.status : '';
    assignedStaff.value = draft.assignedStaff;
    publicationDecision.value = draft.decision;
    publicationNote.value = draft.note;
    publishMapReply.value = draft.publishMapReply;
    publishInitialDetails.value = draft.publishInitialDetails;
  }
  await loadHistory();
}

async function loadHistory() {
  const id = selected.value?.id;
  if (!id || !visible.value) return;
  const sequence = ++historySequence;
  historyLoading.value = true;
  historyError.value = '';
  history.value = [];
  publicReplyIds.value = new Set();
  mapReplyStateError.value = '';
  mapReplyStateLoading.value = canManageMapReplies.value;
  // The public timeline endpoint returns exactly what anonymous visitors can see.
  if (canManageMapReplies.value) {
    request.get('/lrt/map/public/' + id + '/timeline', { silentError: true })
      .then(r => {
        if (sequence !== historySequence || !visible.value) return;
        if (r.code === '200' && Array.isArray(r.data?.replies))
          publicReplyIds.value = new Set(r.data.replies.map(h => Number(h.id)));
        else mapReplyStateError.value = r.msg || t('Unable to load public map details');
      }).catch(error => {
        if (sequence === historySequence) mapReplyStateError.value = error.userMessage || t('Unable to load public map details');
      }).finally(() => { if (sequence === historySequence) mapReplyStateLoading.value = false; });
  }
  try {
    const r = await request.get('/lrt/feedback/history/' + id, { silentError: true });
    if (sequence !== historySequence || !visible.value) return;
    if (r.code === '200') history.value = r.data || [];
    else historyError.value = r.msg || t('Unable to load case history');
  } catch (error) {
    if (sequence === historySequence) historyError.value = error.userMessage || t('Unable to load case history');
  } finally {
    if (sequence === historySequence) historyLoading.value = false;
  }
}

async function save() {
  if (saving.value || !selected.value || !nextStatuses.value.includes(status.value)) return;
  if (!reply.value.trim()) {
    ElMessage.warning(t('Please provide a reply'));
    return;
  }
  saving.value = true;
  try {
    const r = await request.put('/lrt/feedback/admin/status/' + selected.value.id,
      { status: status.value, reply: reply.value, version: selected.value.version, publishMapReply: publishMapReply.value });
    if (r.code === '200') {
      ElMessage.success(t('Case updated'));
      visible.value = false;
      load();
    }
    else {
      ElMessage.error(r.msg);
      if (String(r.code) === '409') await reloadSelected(true);
    }
  }
  catch { /* Request interceptor reports transport failures. */ }
  finally {
    saving.value = false;
  }
}

async function reloadSelected(preserveDraft = false) {
  const id = selected.value?.id;
  if (!await load()) return;
  const fresh = records.value.find(item => item.id === id);
  if (fresh) await open(fresh, preserveDraft);
  else if (id) {
    const r = await request.get('/lrt/feedback/admin/list', { params: { keyword: String(id), pageSize: 10 } });
    const found = r.data?.records?.find(item => item.id === id);
    if (found) await open(found, preserveDraft);
  }
}

async function claimCase() {
  await performAction(`/lrt/feedback/admin/claim/${selected.value.id}`, { version: selected.value.version });
}

async function assignCase() {
  if (!staffLoaded.value || staffLoading.value) return;
  await performAction(`/lrt/feedback/admin/assign/${selected.value.id}`,
    { version: selected.value.version, staffId: assignedStaff.value });
}

async function approveMapDetails(approve) {
  if (saving.value || !selected.value) return;
  const id = selected.value.id;
  try {
    await ElMessageBox.confirm(t(approve ? 'Map detail review notice' : 'Hide public map details notice'),
      t('Public map details'), { type: 'warning' });
  } catch { return; }
  if (selected.value?.id !== id || saving.value) return;
  await performAction('/lrt/feedback/admin/map-details/' + id, { approve, version: selected.value.version });
}

async function setMapReplies(replyIds, publish) {
  if (saving.value || !selected.value || !canManageMapReplies.value || !replyIds.length) return;
  const id = selected.value.id, version = selected.value.version;
  try {
    await ElMessageBox.confirm(t(publish ? 'Confirm publish reviewed responses' : 'Confirm hide public responses',
      {count: replyIds.length}), t('Public reply history'), {type: 'warning'});
  } catch { return; }
  if (selected.value?.id !== id || selected.value?.version !== version || saving.value) return;
  await performAction('/lrt/feedback/admin/map-replies/' + id, { version, publish, replyIds }, true);
}

async function savePublication() {
  if (publicationDecision.value === 'REJECTED' && !publicationNote.value.trim()) {
    ElMessage.warning(t('Review reason required for rejection'));
    return;
  }
  await performAction(`/lrt/feedback/admin/publication/${selected.value.id}`,
    { version: selected.value.version, decision: publicationDecision.value, note: publicationNote.value, approveMapDetails: publicationDecision.value === 'APPROVED' && publishInitialDetails.value });
}

async function performAction(url, data, preserveDraft = false) {
  if (saving.value || !selected.value) return;
  saving.value = true;
  try {
    const r = await request.put(url, data);
    if (r.code === '200') {
      ElMessage.success(t('Case updated'));
      await reloadSelected(preserveDraft);
    } else {
      ElMessage.error(r.msg);
      if (String(r.code) === '409') await reloadSelected(true);
    }
  } catch { /* Request interceptor reports transport failures. */ } finally {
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

async function loadStaff() {
  if (!isAdmin.value || staffLoading.value) return;
  staffLoading.value = true;
  staffLoaded.value = false;
  staffError.value = '';
  try {
    const result = await request.get('/lrt/feedback/admin/staff', { silentError: true });
    if (result.code === '200') {
      staffAccounts.value = result.data || [];
      staffLoaded.value = true;
    } else staffError.value = result.msg || t('Unable to load staff accounts');
  } catch (error) {
    staffError.value = error.userMessage || t('Unable to load staff accounts');
  } finally { staffLoading.value = false; }
}

async function init() {
  if (isAdmin.value) void loadStaff();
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

