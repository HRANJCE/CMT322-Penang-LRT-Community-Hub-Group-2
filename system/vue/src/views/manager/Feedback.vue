<template>
  <div class="card u-p-22">
    <div class="mgr-page-head">
      <div>
        <h2>{{t('Community Feedback')}}</h2>
        <p class="muted">{{t('Review reports, respond and track case progress.')}}</p>
      </div>
      <el-button @click="load()">{{t('Refresh')}}</el-button>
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
        <template #default="{row}">{{content(row,'title')}}</template>
      </el-table-column>
      <el-table-column :label="t('Location')" min-width="140">
        <template #default="{row}">{{content(row,'location')}}</template>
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
      <el-table-column :label="t('Action')" width="110">
        <template #default="{row}">
          <el-button link type="primary" @click="open(row)">{{t('Process')}}</el-button>
        </template>
      </el-table-column>
    </el-table>
    <el-pagination background layout="total, sizes, prev, pager, next" :total="total" v-model:current-page="pageNum" v-model:page-size="pageSize" :page-sizes="[10,20,50]" @current-change="load()" @size-change="search" class="u-mt-18" />
    <el-empty v-if="!records.length&&!loading" :description="t('No cases found')" />
  </div>
  <el-dialog class="lrt-spacious-dialog" v-model="visible" :title="t('Case #')+selected?.id+' · '+content(selected,'title')" width="min(780px,94vw)">
    <p class="muted">{{t('User')}} #{{selected?.userId}} · {{content(selected,'location')}} · {{selected?.createdAt}}</p>
    <p class="u-pre-wrap">{{content(selected,'description')}}</p>
    <AttachmentGallery :feedback-id="selected?.id||0" />
    <div v-if="selected?.latitude!=null&&selected?.longitude!=null" class="u-my-16">
      <h3>{{t('Reported location')}}</h3>
      <LrtMap mode="read" :markers="[selected]" height="210px" />
    </div>
    <el-divider/>
    <el-form label-position="top">
      <el-form-item :label="t('Update status')">
        <el-select v-model="status" class="u-full-width">
          <el-option v-for="s in statuses" :key="s" :label="enumLabel(s)" :value="s" />
        </el-select>
      </el-form-item>
      <el-form-item :label="t('Response to resident')">
        <el-input v-model="reply" type="textarea" :rows="4" maxlength="5000" show-word-limit />
      </el-form-item>
    </el-form>
    <el-divider/>
    <h3>{{t('History')}}</h3>
    <el-timeline>
      <el-timeline-item v-for="h in history" :key="h.id" :timestamp="h.createdAt">
        <b>{{enumLabel(h.newStatus)}}</b> · {{enumLabel(h.operatorRole)}}<p v-if="h.note">{{h.operatorRole==='USER'&&h.newStatus==='SUBMITTED'?t('Feedback received for review'):content(h,'note')}}</p>
      </el-timeline-item>
    </el-timeline>
    <template #footer>
      <el-button @click="visible=false">{{t('Cancel')}}</el-button>
      <el-button type="primary" :loading="saving" @click="save">{{t('Save response')}}</el-button>
    </template>
  </el-dialog>
</template>
<script setup>
import { t, enumLabel, content, language } from '@/i18n/index.js';
import { reactive, ref, onMounted, onUnmounted, watch } from 'vue';
import { useRoute } from 'vue-router';
import LrtMap from '@/components/LrtMap.vue';
import { stationByCode, stationName } from '@/data/mutiaraStations.js';
import AttachmentGallery from '@/components/AttachmentGallery.vue';
import { ElMessage } from 'element-plus';
import request from '@/utils/request.js';
import { autoTranslateFeedbackRows } from '@/utils/autoTranslate.js';
import { useSmartRefresh } from '@/utils/useSmartRefresh.js';

const route = useRoute(), filters = reactive({ keyword: '', status: '', category: '' });
const records = ref([]), loading = ref(false), total = ref(0), pageNum = ref(1), pageSize = ref(10);
const selected = ref(null), visible = ref(false), saving = ref(false), status = ref(''), reply = ref(''), history = ref([]);
const statuses = ['SUBMITTED', 'UNDER_REVIEW', 'IN_PROGRESS', 'RESOLVED', 'CLOSED'];
const categories = ['ROAD_ACCESS', 'PEDESTRIAN', 'NOISE', 'BUSINESS_ACCESS', 'SAFETY', 'OTHER'];

async function load(silent = false) {
  if (!silent)
    loading.value = true;
  try {
    const r = await request.get('/lrt/feedback/admin/list', { params: { ...filters, pageNum: pageNum.value, pageSize: pageSize.value } });
    if (r.code === '200') {
      records.value = r.data?.records || [];
      total.value = r.data?.total || 0;
      void autoTranslateFeedbackRows(records.value);
    }
    else if (!silent)
      ElMessage.error(r.msg);
  }
  finally {
    if (!silent)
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
  status.value = row.status;
  reply.value = row.replyLang === language.locale ? (row.staffReply || '') : '';
  visible.value = true;
  const r = await request.get('/lrt/feedback/history/' + row.id);
  history.value = r.code === '200' ? r.data || [] : [];
  void autoTranslateFeedbackRows([row], { [row.id]: history.value });
}

async function save() {
  if (!reply.value.trim()) {
    ElMessage.warning(t('Please provide a reply'));
    return;
  }
  saving.value = true;
  try {
    const r = await request.put('/lrt/feedback/admin/status/' + selected.value.id, { status: status.value, reply: reply.value });
    if (r.code === '200') {
      ElMessage.success(t('Case updated'));
      visible.value = false;
      load();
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
