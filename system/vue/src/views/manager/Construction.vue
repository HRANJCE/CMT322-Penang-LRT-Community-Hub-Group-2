<template>
  <div class="card u-p-22">
    <div class="mgr-page-head">
      <div>
        <h2>{{t('Construction Updates')}}</h2>
        <p class="muted">{{t('Publish road, pedestrian, and access-related information.')}}</p>
      </div>
      <el-button type="primary" @click="add">{{t('+ Add update')}}</el-button>
    </div>
    <el-table :data="records" stripe v-loading="loading">
      <el-table-column  :label="t('Title')" min-width="220">
        <template #default="{row}">{{content(row,'title')}}</template>
      </el-table-column>
      <el-table-column  :label="t('Area')" min-width="130">
        <template #default="{row}">{{content(row,'zone')}}</template>
      </el-table-column>
      <el-table-column  :label="t('Road')" min-width="150">
        <template #default="{row}">{{content(row,'roadName')}}</template>
      </el-table-column>
      <el-table-column  :label="t('Status')" width="115">
        <template #default="{row}">{{enumLabel(row.status)}}</template>
      </el-table-column>
      <el-table-column :label="t('Actions')" width="155" fixed="right">
        <template #default="{row}">
          <el-button type="primary" link @click="edit(row)">{{t('Edit')}}</el-button>
          <el-button type="danger" link @click="remove(row)">{{t('Delete')}}</el-button>
        </template>
      </el-table-column>
    </el-table>
    <el-empty v-if="!records.length&&!loading" :description="t('No construction records')"/>
  </div>
  <el-dialog class="lrt-spacious-dialog" v-model="visible" :title="form.id?t('Edit construction update'):t('New construction update')" width="min(780px,94vw)" destroy-on-close>
    <div class="u-muted-note">{{t('Content language')}}: {{t(language.locale==='en'?'English version':language.locale==='zh'?'Chinese version':'Malay version')}}</div>
    <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
      <el-form-item :label="t('Title')" :prop="language.locale==='en'?'title':undefined">
        <el-input v-model="form[localKey('title')]" maxlength="180"/>
      </el-form-item>
      <el-row :gutter="14">
        <el-col :xs="24" :sm="12">
          <el-form-item :label="t('Area')" :prop="language.locale==='en'?'zone':undefined">
            <el-input v-model="form[localKey('zone')]"/>
          </el-form-item>
        </el-col>
        <el-col :xs="24" :sm="12">
          <el-form-item :label="t('Road / Location')" :prop="language.locale==='en'?'roadName':undefined">
            <el-input v-model="form[localKey('roadName')]"/>
          </el-form-item>
        </el-col>
      </el-row>
      <el-row :gutter="14">
        <el-col :xs="24" :sm="12">
          <el-form-item :label="t('Impact type')" prop="impactType">
            <el-select v-model="form.impactType" class="u-full-width">
              <el-option v-for="s in types" :key="s" :value="s" :label="enumLabel(s)"/>
            </el-select>
          </el-form-item>
        </el-col>
        <el-col :xs="24" :sm="12">
          <el-form-item :label="t('Status')" prop="status">
            <el-select v-model="form.status" class="u-full-width">
              <el-option v-for="s in ['PLANNED','ONGOING','COMPLETED']" :key="s" :label="enumLabel(s)" :value="s"/>
            </el-select>
          </el-form-item>
        </el-col>
      </el-row>
      <el-row :gutter="14">
        <el-col :xs="24" :sm="12">
          <el-form-item :label="t('Start time')" prop="startTime">
            <el-date-picker v-model="form.startTime" type="datetime" value-format="YYYY-MM-DD HH:mm:ss" class="u-full-width" />
          </el-form-item>
        </el-col>
        <el-col :xs="24" :sm="12">
          <el-form-item :label="t('End time')" prop="endTime">
            <el-date-picker v-model="form.endTime" type="datetime" value-format="YYYY-MM-DD HH:mm:ss" class="u-full-width" />
          </el-form-item>
        </el-col>
      </el-row>
      <el-form-item :label="t('Description')" :prop="language.locale==='en'?'details':undefined">
        <el-input v-model="form[localKey('details')]" type="textarea" :rows="4"/>
      </el-form-item>
      <el-form-item :label="t('Access guidance / Alternative route')">
        <el-input v-model="form[localKey('alternateRoute')]" type="textarea" :rows="2"/>
      </el-form-item>
      <el-alert :title="t('This is a classroom simulation. Do not publish unverified real-world traffic advisories.')" type="warning" show-icon :closable="false"/>
    </el-form>
    <template #footer>
      <el-button @click="visible=false">{{t('Cancel')}}</el-button>
      <el-button type="primary" :loading="saving" @click="save">{{t('Save')}}</el-button>
    </template>
  </el-dialog>
</template>
<script setup>
import { onScopeDispose } from 'vue';
import { t, enumLabel, content, displayName } from "@/i18n/index.js";
import { reactive, ref, onMounted, computed, watch } from 'vue';
import request from '@/utils/request.js';
import { useSmartRefresh } from '@/utils/useSmartRefresh.js';
import { language } from "@/i18n/index.js";
import { ElMessage, ElMessageBox } from 'element-plus';
import { autoTranslateRows } from '@/utils/autoTranslate.js';

const records = ref([]), visible = ref(false), loading = ref(false), saving = ref(false), formRef = ref();
const empty = () => ({ title: '', zone: '', roadName: '', impactType: 'GENERAL', status: 'PLANNED', startTime: '', endTime: '', details: '', alternateRoute: '', titleZh: '', titleMs: '', zoneZh: '', zoneMs: '', roadNameZh: '', roadNameMs: '', detailsZh: '', detailsMs: '', alternateRouteZh: '', alternateRouteMs: '' });
const localKey = (key) => key + (language.locale === 'zh' ? 'Zh' : language.locale === 'ms' ? 'Ms' : '');
const form = reactive(empty()), types = ['LANE_RESTRICTION', 'ROAD_CLOSURE', 'PEDESTRIAN_ACCESS', 'GENERAL'];
const rules = computed(() => Object.fromEntries(['title', 'zone', 'roadName', 'impactType', 'status', 'startTime', 'endTime', 'details'].map(x => [x, [{ required: true, message: t('Required'), trigger: 'change' }]])));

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
    let r = await request.get('/lrt/construction/list', { silentError: silent, signal: loadController.signal });
    if (sequence !== loadSequence) return;
    if (r.code === '200') {
      records.value = r.data || [];
      void autoTranslateRows(records.value, 'construction');
    }
    else if (!silent)
      ElMessage.error(r.msg);
  }
  catch { }
  finally {
    if (!silent && sequence === loadSequence)
      loading.value = false;
  }
}

function add() {
  if (language.locale !== 'en') {
    ElMessage.warning(t('Create base first'));
    return;
  }
  Object.assign(form, empty());
  visible.value = true;
}

function edit(row) {
  Object.assign(form, empty(), row);
  visible.value = true;
}

async function save() {
  if (!await formRef.value.validate().catch(() => false))
    return;
  saving.value = true;
  try {
    const r = form.id ? await request.put('/lrt/construction/admin/update', form) : await request.post('/lrt/construction/admin/add', form);
    if (r.code === '200') {
      visible.value = false;
      ElMessage.success(t('Saved'));
      await load();
    }
    else
      ElMessage.error(r.msg);
  }
  catch { }
  finally {
    saving.value = false;
  }
}

async function remove(row) {
  try {
    await ElMessageBox.confirm(t('Delete this construction update?'), t('Confirm'), { type: 'warning' });
    const r = await request.delete('/lrt/construction/admin/delete/' + row.id);
    if (r.code === '200') {
      ElMessage.success(t('Deleted'));
      load();
    }
    else
      ElMessage.error(r.msg);
  }
  catch { }
}
watch(() => language.locale, () => {
  void autoTranslateRows(records.value, 'construction');
});
onMounted(() => load());
useSmartRefresh(() => load(true), { intervalMs: 30000, enabled: () => !visible.value && !saving.value });
</script>
