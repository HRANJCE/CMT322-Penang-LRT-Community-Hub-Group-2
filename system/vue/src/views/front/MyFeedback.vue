<template>
<div class="lrt-container lrt-section my-feedback-page">
    <div class="page-hero">
      <span class="lrt-kicker">{{t('CASE TRACKING')}}</span>
      <h1>{{t('My Feedback')}}</h1>
      <p>{{t('Follow your submitted concerns and responses from the project team.')}}</p>
    </div>
    <el-button type="primary" @click="$router.push('/front/feedback')" class="u-mb-18">{{t('+ New feedback')}}</el-button>
    <el-table :data="records" v-loading="loading" stripe class="lrt-table">
      <el-table-column prop="id" :label="t('Case #')" width="90"/>
      <el-table-column :label="t('Subject')" min-width="210">
        <template #default="{row}">{{content(row,'title')}}</template>
      </el-table-column>
      <el-table-column :label="t('Category')" min-width="120">
        <template #default="{row}">{{enumLabel(row.category)}}</template>
      </el-table-column>
      <el-table-column prop="createdAt" :label="t('Submitted')" min-width="170"/>
      <el-table-column :label="t('Related station')" min-width="120">
        <template #default="{row}">
          <span>{{ row.stationCode ? `${row.stationCode} · ${stationName(stationByCode(row.stationCode), language.locale)}` : '—' }}</span>
        </template>
      </el-table-column>
      <el-table-column :label="t('Status')" min-width="140">
        <template #default="{row}">
          <el-tag :type="row.status==='RESOLVED'||row.status==='CLOSED'?'success':row.status==='SUBMITTED'?'info':'warning'">{{enumLabel(row.status)}}</el-tag>
        </template>
      </el-table-column>
      <el-table-column :label="t('Details')" width="95">
        <template #default="{row}">
          <el-button link type="primary" @click="open(row)">{{t('View')}}</el-button>
        </template>
      </el-table-column>
    </el-table>
    <el-empty v-if="!records.length&&!loading" :description="t('You have not submitted feedback yet')"/>
    <el-dialog v-model="visible" :title="t('Case #') + selected?.id + ' · ' + content(selected,'title')" width="min(640px,96%)">
      <p class="muted">{{content(selected,'location')}} · {{selected?.createdAt}}</p>
      <p class="u-pre-wrap">{{content(selected,'description')}}</p>
      <div v-if="selected?.latitude != null && selected?.longitude != null" class="lrt-feedback-location-map">
        <h3>{{t('Reported location')}}</h3>
        <LrtMap mode="read" :markers="[selected]" height="220px" />
      </div>
      <AttachmentGallery :feedback-id="selected?.id||0"/>
      <h3>{{t('Latest staff response')}}</h3>
      <p class="response-box">{{selected?.staffReply ? content(selected,'staffReply') : t('No staff response yet')}}</p>
      <h3>{{t('Case history')}}</h3>
      <el-timeline>
        <el-timeline-item v-for="h in history" :key="h.id" :timestamp="h.createdAt">
          <b>{{enumLabel(h.newStatus)}}</b> · {{enumLabel(h.operatorRole)}}<div v-if="h.note" class="muted">{{h.operatorRole==='USER' && h.newStatus==='SUBMITTED' ? t('Feedback received for review') : content(h,'note')}}</div>
        </el-timeline-item>
      </el-timeline>
      <el-divider/>
      <h3>{{t('Add a reply')}}</h3>
      <el-input v-model="reply" type="textarea" :rows="3" maxlength="5000" show-word-limit />
      <el-button type="primary" :loading="saving" @click="sendReply" class="u-mt-12">{{t('Send reply / reopen case')}}</el-button>
    </el-dialog>
  </div>
</template>
<script setup>
import { t, enumLabel, content, displayName, language } from "@/i18n/index.js";
import { ref, onMounted, onUnmounted, watch } from 'vue';
import { useRoute } from 'vue-router';
import AttachmentGallery from '@/components/AttachmentGallery.vue';
import LrtMap from '@/components/LrtMap.vue';
import { stationByCode, stationName } from '@/data/mutiaraStations.js';
import request from '@/utils/request.js';
import { autoTranslateFeedbackRows } from '@/utils/autoTranslate.js';
import { ElMessage } from 'element-plus';
import { useSmartRefresh } from '@/utils/useSmartRefresh.js';

const records = ref([]), loading = ref(false), visible = ref(false), selected = ref(null), history = ref([]), reply = ref(''), saving = ref(false), route = useRoute();

async function load(silent = false) {
  if (!silent)
    loading.value = true;
  try {
    const r = await request.get('/lrt/feedback/mine');
    if (r.code === '200') {
      records.value = r.data || [];
      void autoTranslateFeedbackRows(records.value);
    }
    else if (!silent)
      ElMessage.error(r.msg);
  }
  catch { }
  finally {
    if (!silent)
      loading.value = false;
  }
}

async function open(row) {
  selected.value = row;
  visible.value = true;
  history.value = [];
  try {
    const r = await request.get('/lrt/feedback/history/' + row.id);
    if (r.code === '200') {
      history.value = r.data || [];
      void autoTranslateFeedbackRows([row], { [row.id]: history.value });
    }
  }
  catch { }
}

async function sendReply() {
  if (!reply.value.trim())
    return;
  saving.value = true;
  try {
    const r = await request.put('/lrt/feedback/reply/' + selected.value.id, { reply: reply.value });
    if (r.code === '200') {
      ElMessage.success(t('Reply sent'));
      reply.value = '';
      await load();
      const next = records.value.find(x => x.id === selected.value.id);
      if (next)
        await open(next);
    }
    else
      ElMessage.error(r.msg);
  }
  finally {
    saving.value = false;
  }
}

async function openQuery() {
  const id = Number(route.query.case);
  if (id) {
    const row = records.value.find(x => x.id === id);
    if (row)
      await open(row);
  }
}

async function init() {
  await load();
  await openQuery();
}
watch(() => language.locale, () => {
  void autoTranslateFeedbackRows(records.value);
  if (selected.value && visible.value)
    void autoTranslateFeedbackRows([selected.value], { [selected.value.id]: history.value });
});
onMounted(() => {
  init();
  window.addEventListener('lrt322:notification-visit', openQuery);
});
onUnmounted(() => window.removeEventListener('lrt322:notification-visit', openQuery));
useSmartRefresh(() => load(true), { intervalMs: 30000, enabled: () => !visible.value && !saving.value });
</script>
