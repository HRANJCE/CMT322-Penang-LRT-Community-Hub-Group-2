<template>
  <div class="card u-p-24">
    <h2>{{t('Audit log')}}</h2>
    <el-table :data="rows" v-loading="loading" stripe>
      <el-table-column prop="createdAt" :label="t('Time')" min-width="165"/>
      <el-table-column :label="t('Role')" min-width="100">
        <template #default="{row}">{{enumLabel(row.actorRole)}}</template>
      </el-table-column>
      <el-table-column prop="actorId" :label="t('Operator ID')" width="115"/>
      <el-table-column :label="t('Action')" min-width="145">
        <template #default="{row}">{{t(actions[row.action]||'Other')}}</template>
      </el-table-column>
      <el-table-column :label="t('Target')" min-width="140">
        <template #default="{row}">{{t(types[row.targetType]||'Other')}}</template>
      </el-table-column>
      <el-table-column prop="targetId" :label="t('Case')" width="90"/>
      <el-table-column :label="t('Details')" min-width="180">
        <template #default="{row}">{{auditDetails(row.details)}}</template>
      </el-table-column>
    </el-table>
    <el-pagination background layout="total, prev, pager, next" :page-size="20" :total="total" v-model:current-page="page" @current-change="load" class="u-mt-18" />
  </div>
</template>
<script setup>
import { onScopeDispose } from 'vue';
import { ElMessage } from 'element-plus';
import { ref, onMounted } from 'vue';
import request from '@/utils/request.js';
import { useSmartRefresh } from '@/utils/useSmartRefresh.js';
import { t, enumLabel } from '@/i18n/index.js';

const actions = { AVATAR_UPLOAD: 'Avatar uploaded', FEEDBACK_SUBMIT: 'Feedback submitted', FEEDBACK_REPLY: 'Feedback reply', FEEDBACK_STATUS: 'Feedback status updated', PROFILE_UPDATE: 'Profile updated', PASSWORD_CHANGE: 'Password changed', PASSWORD_RESET: 'Password reset', NOTICE_CREATE: 'Announcement created', NOTICE_UPDATE: 'Announcement updated', NOTICE_DELETE: 'Announcement deleted', ACCOUNT_CREATE: 'Account created', ACCOUNT_UPDATE: 'Account updated', ACCOUNT_DELETE: 'Account deleted', CONSTRUCTION_CREATE: 'Construction update created', CONSTRUCTION_UPDATE: 'Construction update updated', CONSTRUCTION_DELETE: 'Construction update deleted', EVENT_CREATE: 'Event created', EVENT_UPDATE: 'Event updated', EVENT_DELETE: 'Event deleted', EVENT_CHECK_IN: 'Event check-in recorded' };
const types = { community_feedback: 'Community feedback', community_user: 'Community user', construction_update: 'Construction update', notice: 'Announcement', admin: 'Administrator account', account: 'Account', community_event: 'Community events' };

function auditDetails(value) {
  const raw = String(value || '');
  if (!raw)
    return '';
  if (['ADMIN', 'STAFF', 'USER'].includes(raw))
    return enumLabel(raw);
  const parts = raw.split(' -> ');
  if (parts.length === 2)
    return parts.map(x => enumLabel(x)).join(' → ');
  return raw;
}
const rows = ref([]), total = ref(0), page = ref(1), loading = ref(false);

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
  if (!silent) loading.value = true;
  try {
    const r = await request.get('/admin/audit', {
      params: { pageNum: page.value, pageSize: 20 }, silentError: silent, signal: loadController.signal
    });
    if (sequence !== loadSequence) return;
    if (r.code === '200') {
      rows.value = r.data.records || [];
      total.value = r.data.total || 0;
    }
    else if (!silent) ElMessage.error(r.msg);
  }
  catch { /* The shared interceptor reports foreground errors. */ }
  finally {
    if (sequence === loadSequence) loading.value = false;
  }
}
onMounted(() => load());
useSmartRefresh(() => load(true), { intervalMs: 30000 });
</script>
