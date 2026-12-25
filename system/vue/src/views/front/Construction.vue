<template>
<div class="lrt-container lrt-section">
    <div class="page-hero">
      <span class="lrt-kicker">{{t('PUBLIC INFORMATION')}}</span>
      <h1>{{t('Construction Updates')}}</h1>
      <p>{{t('Search by area or road to understand potential construction impacts. All demo records are illustrative.')}}</p>
    </div>
    <div class="filter-panel">
      <el-input v-model="keyword" :placeholder="t('Search notices or roads')" clearable @keyup.enter="load()" class="u-max-w-360" />
      <el-input v-model="zone" :placeholder="t('Area e.g. Bayan Lepas')" clearable @keyup.enter="load()" class="u-max-w-270" />
      <el-button type="primary" @click="load()">{{t('Search')}}</el-button>
      <el-button @click="keyword='';zone='';load()">{{t('Reset')}}</el-button>
    </div>
    <el-alert v-if="error" :title="error" type="warning" :closable="false" show-icon class="u-mb-16" />
    <div v-loading="loading" class="lrt-list">
      <article v-for="u in items" :key="u.id" class="update-row">
        <div class="update-overview">
          <span class="lrt-tag">{{enumLabel(u.impactType)}}</span>
          <el-tag :type="u.status==='ONGOING'?'warning':u.status==='COMPLETED'?'success':'info'">{{enumLabel(u.status)}}</el-tag>
        </div>
        <h2>{{content(u,'title')}}</h2>
        <p>{{content(u,'details')}}</p>
        <div class="update-meta">
          <span>📍 {{content(u,'zone')}} · {{content(u,'roadName')}}</span>
          <span>🗓 {{u.startTime}} – {{u.endTime}}</span>
        </div>
        <p v-if="u.alternateRoute" class="alt-route">{{t('Access guidance: ')}} {{content(u,'alternateRoute')}}</p>
        <el-button type="primary" link @click="$router.push({path:'/front/feedback',query:{constructionId:u.id}})">{{t('Report an issue related to this update →')}}</el-button>
      </article>
      <el-empty v-if="!items.length&&!loading" :description="t('No matching updates')"/>
    </div>
  </div>
</template>
<script setup>
import { onScopeDispose } from 'vue';
import { t, enumLabel, content, displayName, language } from "@/i18n/index.js";
import { autoTranslateRows } from '@/utils/autoTranslate.js';
import { ref, onMounted, watch } from 'vue';
import { useRoute } from 'vue-router';
import request from '@/utils/request.js';
import { useSmartRefresh } from '@/utils/useSmartRefresh.js';

const route = useRoute();
const keyword = ref(typeof route.query.keyword === 'string' ? route.query.keyword.slice(0, 120) : '');
const zone = ref('');
const items = ref([]);
const loading = ref(false);
const error = ref('');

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
  if (!silent) {
    loading.value = true;
    error.value = '';
  }
  try {
    let r = await request.get('/lrt/construction/list', { params: { keyword: keyword.value, zone: zone.value }, silentError: silent, signal: loadController.signal });
    if (sequence !== loadSequence) return;
    if (r.code === '200') {
      items.value = r.data || [];
      error.value = '';
      void autoTranslateRows(items.value, 'construction');
    }
    else if (!silent)
      error.value = r.msg;
  }
  catch (e) {
    if (!silent && sequence === loadSequence)
      error.value = e.userMessage || t('Unable to load construction updates');
  }
  finally {
    if (!silent && sequence === loadSequence)
      loading.value = false;
  }
}
watch(() => language.locale, () => {
  void autoTranslateRows(items.value, 'construction');
});
onMounted(() => load());
watch(() => route.query.keyword, value => {
  keyword.value = typeof value === 'string' ? value.slice(0, 120) : '';
  void load();
});
useSmartRefresh(() => load(true), { intervalMs: 30000 });
</script>
