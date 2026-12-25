<template>
  <div class="mgr-dashboard">
    <div class="card u-dashboard-intro">
      <h2>{{t('Community Hub · Overview')}}</h2>
      <p>{{t('Welcome')}} {{displayName(user)}}{{t('Manage construction notices and community feedback.')}}</p>
    </div>
    <div class="stat-cards">
      <div class="card stat-card">
        <small>{{t('Construction notices')}}</small>
        <strong>{{construction.length}}</strong>
        <span>{{t('Published updates')}}</span>
      </div>
      <div class="card stat-card">
        <small>{{t('Feedback received')}}</small>
        <strong>{{stats.totalFeedback??'—'}}</strong>
        <span>{{t('Submitted community cases')}}</span>
      </div>
      <div class="card stat-card">
        <small>{{t('Open cases')}}</small>
        <strong>{{stats.pendingFeedback??'—'}}</strong>
        <span>{{t('Awaiting resolution')}}</span>
      </div>
    </div>
    <EventAnalytics v-if="user.role === 'ADMIN' || user.role === 'STAFF'" />
    <div class="card u-dashboard-recent">
      <h3>{{t('Recent construction updates')}}</h3>
      <el-table :data="construction.slice(0,5)">
        <el-table-column :label="t('Title')">
          <template #default="{row}">{{content(row,'title')}}</template>
        </el-table-column>
        <el-table-column :label="t('Area')">
          <template #default="{row}">{{content(row,'zone')}}</template>
        </el-table-column>
        <el-table-column :label="t('Status')">
          <template #default="{row}">{{enumLabel(row.status)}}</template>
        </el-table-column>
      </el-table>
    </div>
  </div>
</template>
<script setup>
import { t, enumLabel, content, displayName, language } from "@/i18n/index.js";
import { ref, onMounted, watch } from 'vue';
import EventAnalytics from '@/components/EventAnalytics.vue';
import request from '@/utils/request.js';
import { useSmartRefresh } from '@/utils/useSmartRefresh.js';
import { autoTranslateRows } from '@/utils/autoTranslate.js';
import { getSessionUser } from '@/utils/authSession.js';

const user = getSessionUser(), construction = ref([]), stats = ref({});

let dashboardLoading = false;

async function loadDashboard(silent = false) {
  if (dashboardLoading) return;
  dashboardLoading = true;
  try {
    const [a, b] = await Promise.allSettled([
      request.get('/lrt/construction/list', { silentError: silent }),
      request.get('/lrt/feedback/admin/stats', { silentError: silent })
    ]);
    if (a.status === 'fulfilled' && a.value.code === '200') {
      construction.value = a.value.data || [];
      void autoTranslateRows(construction.value.slice(0, 5), 'construction');
    }
    if (b.status === 'fulfilled' && b.value.code === '200')
      stats.value = b.value.data || {};
  }
  finally {
    dashboardLoading = false;
  }
}
onMounted(loadDashboard);
useSmartRefresh(() => loadDashboard(true), { intervalMs: 30000 });
watch(() => language.locale, () => void autoTranslateRows(construction.value.slice(0, 5), 'construction'));
</script>
