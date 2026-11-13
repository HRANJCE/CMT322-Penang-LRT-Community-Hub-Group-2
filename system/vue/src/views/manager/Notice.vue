<template>
  <div>
    <div class="card manager-toolbar u-mb-xs">
      <el-input v-model="data.title" prefix-icon="Search" class="manager-search-input" :placeholder="t('Search announcement title')">
      </el-input>
      <el-button type="info" plain @click="load">{{t('Search')}}</el-button>
      <el-button type="warning" plain  @click="reset">{{t('Reset')}}</el-button>
    </div>
    <div class="card u-mb-xs">
      <el-button type="primary" plain @click="handleAdd">{{t('Add')}}</el-button>
      <el-button type="danger" plain @click="delBatch">{{t('Delete selected')}}</el-button>
    </div>
    <div class="card u-mb-xs">
      <el-table stripe :data="data.tableData" @selection-change="handleSelectionChange">
        <el-table-column type="selection" width="55" />
        <el-table-column :label="t('Title')" min-width="225">
          <template #default="{row}">{{content(row,'title')}}</template>
        </el-table-column>
        <el-table-column :label="t('Content')" min-width="320">
          <template #default="{row}">{{content(row,'content')}}</template>
        </el-table-column>
        <el-table-column prop="time" :label="t('Published at')" min-width="190" />
        <el-table-column :label="t('Actions')" width="115" fixed="right">
          <template v-slot="scope">
            <el-button type="primary" circle :icon="Edit" @click="handleEdit(scope.row)">
            </el-button>
            <el-button type="danger" circle :icon="Delete" @click="del(scope.row.id)">
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>
    <div class="card" v-if="data.total">
      <el-pagination @current-change="load" background layout="prev, pager, next" :page-size="data.pageSize" v-model:current-page="data.pageNum" :total="data.total" />
    </div>
    <el-dialog class="lrt-spacious-dialog" :title="t('Announcement')" v-model="data.formVisible" width="min(780px,94vw)" destroy-on-close>
      <div class="u-muted-strip">{{t('Content language')}}: {{t(language.locale==='en'?'English version':language.locale==='zh'?'Chinese version':'Malay version')}}</div>
      <el-form ref="form" :model="data.form" label-position="top" class="u-p-20">
        <el-form-item prop="title" :label="t('Title')">
          <el-input v-model="data.form[localKey('title')]" :placeholder="t('Title')">
          </el-input>
        </el-form-item>
        <el-form-item prop="content" :label="t('Content')">
          <el-input type="textarea" :rows="4" v-model="data.form[localKey('content')]" :placeholder="t('Content')">
          </el-input>
        </el-form-item>
      </el-form>
      <template #footer>
        <span class="dialog-footer">
          <el-button @click="data.formVisible = false">{{t('Cancel')}}</el-button>
          <el-button type="primary" @click="save">{{t('Save')}}</el-button>
        </span>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { t, enumLabel, content, displayName } from "@/i18n/index.js";
import { reactive, watch, onMounted } from "vue";
import { useSmartRefresh } from "@/utils/useSmartRefresh.js";
import { autoTranslateRows } from "@/utils/autoTranslate.js";
import { language } from "@/i18n/index.js";
import request from "@/utils/request.js";
import { ElMessage, ElMessageBox } from "element-plus";
import { Delete, Edit } from "@element-plus/icons-vue";

const localKey = (key) => key + (language.locale === 'zh' ? 'Zh' : language.locale === 'ms' ? 'Ms' : '');
const data = reactive({
  formVisible: false,
  form: {},
  tableData: [],
  pageNum: 1,
  pageSize: 10,
  total: 0,
  title: null,
  ids: []
});
const load = async () => {
  const res = await request.get('/notice/selectPage', {
    params: { pageNum: data.pageNum, pageSize: data.pageSize, title: data.title }
  });
  if (res.code === '200') {
    data.tableData = res.data?.list || [];
    void autoTranslateRows(data.tableData, 'notice');
    data.total = res.data?.total;
  }
};
const handleAdd = () => {
  if (language.locale !== 'en') {
    ElMessage.warning(t('Create base first'));
    return;
  }
  data.form = {};
  data.formVisible = true;
};
const handleEdit = (row) => {
  data.form = JSON.parse(JSON.stringify(row));
  data.formVisible = true;
};
const add = () => {
  request.post('/notice/add', data.form).then(res => {
    if (res.code === '200') {
      ElMessage.success(t('Operation successful'));
      data.formVisible = false;
      load();
    }
    else {
      ElMessage.error(res.msg);
    }
  });
};
const update = () => {
  request.put('/notice/update', data.form).then(res => {
    if (res.code === '200') {
      ElMessage.success(t('Operation successful'));
      data.formVisible = false;
      load();
    }
  });
};
const save = () => {
  data.form.id ? update() : add();
};
const del = (id) => {
  ElMessageBox.confirm(t('Delete permanently?'), t('Confirm'), { type: 'warning' }).then(res => {
    request.delete('/notice/delete/' + id).then(res => {
      if (res.code === '200') {
        ElMessage.success(t('Deleted successfully'));
        load();
      }
      else {
        ElMessage.error(res.msg);
      }
    });
  }).catch(err => {
    console.error(err);
  });
};
const delBatch = () => {
  if (!data.ids.length) {
    ElMessage.warning(t('Select data first'));
    return;
  }
  ElMessageBox.confirm(t('Delete permanently?'), t('Confirm'), { type: 'warning' }).then(res => {
    request.delete("/notice/delete/batch", { data: data.ids }).then(res => {
      if (res.code === '200') {
        ElMessage.success(t('Operation successful'));
        load();
      }
      else {
        ElMessage.error(res.msg);
      }
    });
  }).catch(err => {
    console.error(err);
  });
};
const handleSelectionChange = (rows) => {
  data.ids = rows.map(v => v.id);
};
const reset = () => {
  data.title = null;
  load();
};
watch(() => language.locale, () => {
  void autoTranslateRows(data.tableData, 'notice');
});
onMounted(() => {
  void load();
});
useSmartRefresh(load, { intervalMs: 30000, enabled: () => !data.formVisible && data.ids.length === 0 });
</script>