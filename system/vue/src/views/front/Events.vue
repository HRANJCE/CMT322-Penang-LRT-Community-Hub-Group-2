<template>
  <div class="lrt-container lrt-section">
    <div class="page-hero">
      <span class="lrt-kicker">{{ t('PUBLIC INFORMATION') }}</span>
      <h1>{{ t('Community events') }}</h1>
      <p>{{ t('Browse published community events and their schedules.') }}</p>
      <p>{{ t('Event times use Malaysia time. Event content is shown as published.') }}</p>
    </div>
    <div class="filter-panel">
      <el-input v-model="keyword" class="u-max-w-360" maxlength="120" clearable
        :placeholder="t('Search event title or venue')" @keyup.enter="search" />
      <el-button type="primary" @click="search">{{ t('Search') }}</el-button>
      <el-button @click="reset">{{ t('Reset') }}</el-button>
    </div>
    <el-alert v-if="error" :title="error" type="warning" :closable="false" class="u-mb-16" />
    <div v-loading="loading" class="lrt-list">
      <article v-for="event in items" :key="event.id" class="update-row">
        <h2>{{ event.title }}</h2>
        <div class="update-meta">
          <span>{{ t('Location') }}: {{ event.venue }}</span>
          <span>{{ event.startTime }} – {{ event.endTime }}</span>
        </div>
        <p class="event-description">{{ event.description }}</p>
      </article>
      <el-empty v-if="!items.length && !loading && !error" :description="t('No matching events')" />
    </div>
    <el-pagination v-if="total > pageSize" v-model:current-page="pageNum" :page-size="pageSize"
      :total="total" layout="prev, pager, next" background @current-change="load" />
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue';
import { t } from '@/i18n/index.js';
import request from '@/utils/request.js';

const keyword = ref('');
const items = ref([]);
const pageNum = ref(1);
const pageSize = 10;
const total = ref(0);
const loading = ref(false);
const error = ref('');
let loadId = 0;

async function load() {
  const id = ++loadId;
  loading.value = true;
  error.value = '';
  try {
    const res = await request.get('/lrt/events/public/list', {
      params: { keyword: keyword.value.trim(), pageNum: pageNum.value, pageSize }
    });
    if (id !== loadId) return;
    if (res.code === '200') {
      items.value = res.data.list;
      total.value = res.data.total;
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
  search();
}

onMounted(load);
</script>
