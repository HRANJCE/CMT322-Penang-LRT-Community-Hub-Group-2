<template>
  <div>
    <div class="card manager-toolbar u-mb-xs">
      <el-input v-model="data.name" prefix-icon="Search" class="manager-search-input" :placeholder="t('Search by name')">
      </el-input>
      <el-button type="info" plain @click="load">{{t('Search')}}</el-button>
      <el-button type="warning" plain  @click="reset">{{t('Reset')}}</el-button>
    </div>
    <div class="card u-mb-xs">
      <el-button type="primary" plain @click="handleAdd">{{t('Add')}}</el-button>
      <el-button type="danger" plain @click="delBatch">{{t('Batch delete')}}</el-button>
    </div>
    <div class="card u-mb-xs">
      <el-table stripe :data="data.tableData" @selection-change="handleSelectionChange">
        <el-table-column type="selection" width="55" />
        <el-table-column prop="username" :label="t('Username')" min-width="145" />
        <el-table-column prop="avatar" :label="t('Avatar')" width="94">
          <template v-slot="scope">
            <el-image v-if="scope.row.avatar"
                      :src="scope.row.avatar" :preview-src-list="[scope.row.avatar]" preview-teleported class="u-avatar-small">
            </el-image>
          </template>
        </el-table-column>
        <el-table-column :label="t('Name')" min-width="160">
          <template #default="{row}">{{displayName(row)}}</template>
        </el-table-column>
        <el-table-column :label="t('Role')" min-width="145">
          <template #default="{row}">{{enumLabel(row.role)}}</template>
        </el-table-column>
        <el-table-column prop="phone" :label="t('Phone')" min-width="140" />
        <el-table-column prop="email" :label="t('Email')" min-width="220" />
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
    <el-dialog class="lrt-spacious-dialog" :title="t('Administrator information')" v-model="data.formVisible" width="min(780px,94vw)" destroy-on-close>
      <el-form ref="form" :model="data.form" label-position="top" class="u-p-20">
        <el-form-item v-if="!data.form.id" :label="t('Role')">
          <el-select v-model="data.form.role">
            <el-option :label="t('Administrator')" value="ADMIN"/>
            <el-option :label="t('Staff')" value="STAFF"/>
          </el-select>
        </el-form-item>
        <el-form-item prop="username" :label="t('Username')">
          <el-input v-model="data.form.username" :placeholder="t('Enter username')">
          </el-input>
        </el-form-item>
        <el-form-item v-if="!data.form.id" prop="password" :label="t('Initial password')">
          <el-input v-model="data.form.password" type="password" show-password :placeholder="t('At least 8 characters')" />
        </el-form-item>
        <el-form-item prop="avatar" :label="t('Avatar')">
          <el-upload
              :action="baseUrl + '/files/upload'"
              :headers="uploadHeaders"
              :on-success="handleFileUpload"
              list-type="picture"
              >
            <el-button type="primary">{{t('Upload avatar')}}</el-button>
          </el-upload>
        </el-form-item>
        <el-form-item prop="name" :label="t('Name')">
          <el-input v-model="data.form.name" :placeholder="t('Enter name')">
          </el-input>
        </el-form-item>
        <el-form-item prop="phone" :label="t('Phone')">
          <el-input v-model="data.form.phone" :placeholder="t('Phone')">
          </el-input>
        </el-form-item>
        <el-form-item prop="email" :label="t('Email')">
          <el-input v-model="data.form.email" :placeholder="t('Email')">
          </el-input>
        </el-form-item>
      </el-form>
      <template #footer>
        <span class="dialog-footer">
          <el-button @click="data.formVisible = false">{{t('Cancel')}}</el-button>
          <el-button type="primary" @click="save">{{t('Confirm')}}</el-button>
        </span>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { t, enumLabel, content, displayName } from "@/i18n/index.js";
import { reactive, onMounted } from "vue";
import { useSmartRefresh } from "@/utils/useSmartRefresh.js";
import request from "@/utils/request.js";
import { ElMessage, ElMessageBox } from "element-plus";
import { Delete, Edit } from "@element-plus/icons-vue";
import { getSessionUser } from "@/utils/authSession.js";

const baseUrl = import.meta.env.VITE_BASE_URL;
const uploadHeaders = { token: getSessionUser().token || '' };
const data = reactive({
  formVisible: false,
  form: {},
  tableData: [],
  pageNum: 1,
  pageSize: 10,
  total: 0,
  name: null,
  ids: []
});
const load = async () => {
  return request.get('/admin/selectPage', {
    params: {
      pageNum: data.pageNum,
      pageSize: data.pageSize,
      name: data.name
    }
  }).then(res => {
    if (res.code === '200') {
      data.tableData = res.data?.list || [];
      data.total = res.data?.total;
    }
  });
};
const handleAdd = () => {
  data.form = { role: 'STAFF' };
  data.formVisible = true;
};
const handleEdit = (row) => {
  data.form = JSON.parse(JSON.stringify(row));
  data.formVisible = true;
};
const add = () => {
  request.post('/admin/add', data.form).then(res => {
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
  request.put('/admin/update', data.form).then(res => {
    if (res.code === '200') {
      ElMessage.success(t('Operation successful'));
      data.formVisible = false;
      load();
    }
  });
};
const save = () => {
  const email = String(data.form.email || '').trim();
  const phone = String(data.form.phone || '').trim();
  if (!/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(email) || !/^[0-9()+.\s-]{6,32}$/.test(phone) || phone.replace(/\D/g, '').length < 6) {
    ElMessage.warning(t('Enter a valid email and phone'));
    return;
  }
  data.form.id ? update() : add();
};
const del = (id) => {
  ElMessageBox.confirm(t('Delete permanently?'), t('Confirm'), { type: 'warning' }).then(res => {
    request.delete('/admin/delete/' + id).then(res => {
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
    request.delete("/admin/delete/batch", { data: data.ids }).then(res => {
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
const handleFileUpload = (res) => {
  data.form.avatar = res.data;
};
const reset = () => {
  data.name = null;
  load();
};
onMounted(() => {
  void load();
});
useSmartRefresh(load, { intervalMs: 30000, enabled: () => !data.formVisible && data.ids.length === 0 });
</script>