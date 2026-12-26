<template>
  <div class="manager-account-page">
    <div class="card manager-account-intro">
      <h2>{{ title }}</h2>
      <p>{{ t(role === 'STAFF' ? 'Manage staff accounts separately from administrators.' : 'Manage administrator accounts separately from staff.') }}</p>
    </div>

    <div class="card manager-toolbar u-mb-xs">
      <el-input
        v-model="searchName"
        prefix-icon="Search"
        class="manager-search-input"
        :placeholder="t('Search by name')"
        clearable
        @keyup.enter="load"
      />
      <el-button type="info" plain @click="load">{{ t('Search') }}</el-button>
      <el-button type="warning" plain @click="reset">{{ t('Reset') }}</el-button>
    </div>

    <div class="card u-mb-xs manager-account-actions">
      <el-button type="primary" plain @click="handleAdd">
        {{ t(role === 'STAFF' ? 'Add staff' : 'Add administrator') }}
      </el-button>
      <el-button type="danger" plain :disabled="!selectedIds.length" @click="deleteBatch">
        {{ t('Batch delete') }}
      </el-button>
    </div>

    <div class="card u-mb-xs">
      <el-table
        v-loading="loading"
        stripe
        row-key="id"
        :data="rows"
        @selection-change="handleSelectionChange"
      >
        <el-table-column type="selection" width="55" />
        <el-table-column prop="username" :label="t('Username')" min-width="150" />
        <el-table-column prop="avatar" :label="t('Avatar')" width="100">
          <template #default="{ row }">
            <el-image
              v-if="imageSource(row.avatar)"
              :src="imageSource(row.avatar)"
              :preview-src-list="[imageSource(row.avatar)]"
              preview-teleported
              class="u-avatar-small"
            />
          </template>
        </el-table-column>
        <el-table-column :label="t('Name')" min-width="150">
          <template #default="{ row }">{{ displayName(row) }}</template>
        </el-table-column>
        <el-table-column prop="phone" :label="t('Phone')" min-width="150" />
        <el-table-column prop="email" :label="t('Email')" min-width="220" />
        <el-table-column :label="t('Actions')" width="125" fixed="right">
          <template #default="{ row }">
            <el-button type="primary" circle :icon="Edit" @click="handleEdit(row)" />
            <el-button type="danger" circle :icon="Delete" @click="deleteOne(row.id)" />
          </template>
        </el-table-column>
      </el-table>
    </div>

    <div v-if="total" class="card">
      <el-pagination
        v-model:current-page="pageNum"
        background
        layout="prev, pager, next"
        :page-size="pageSize"
        :total="total"
        @current-change="load"
      />
    </div>

    <el-dialog
      v-model="dialogVisible"
      class="lrt-spacious-dialog"
      :title="t(role === 'STAFF' ? 'Staff account details' : 'Administrator account details')"
      width="min(780px,94vw)"
      destroy-on-close
    >
      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        label-position="top"
        class="u-p-20"
      >
        <el-form-item prop="username" :label="t('Username')">
          <el-input
            v-model="form.username"
            :disabled="Boolean(form.id)"
            maxlength="80"
            :placeholder="t('Enter username')"
          />
          <small class="manager-account-hint">
            {{ t(form.id ? 'Username cannot be changed after creation.' : 'Chinese and punctuation are supported in usernames and names.') }}
          </small>
        </el-form-item>

        <el-form-item v-if="!form.id" prop="password" :label="t('Initial password')">
          <el-input
            v-model="form.password"
            type="password"
            show-password
            maxlength="72"
            autocomplete="new-password"
            :placeholder="t('At least 8 characters')"
          />
        </el-form-item>

        <el-form-item prop="name" :label="t('Name')">
          <el-input v-model="form.name" maxlength="80" :placeholder="t('Enter name')" />
        </el-form-item>

        <el-form-item prop="phone" :label="t('Phone')">
          <el-input v-model="form.phone" maxlength="32" :placeholder="t('Phone')" />
        </el-form-item>

        <el-form-item prop="email" :label="t('Email')">
          <el-input v-model="form.email" maxlength="120" :placeholder="t('Email')" />
        </el-form-item>

        <el-form-item :label="t('Avatar')">
          <el-upload
            :http-request="uploadAvatar"
            :before-upload="beforeImage"
            :disabled="saving || uploading"
            :show-file-list="false"
            accept="image/png,image/jpeg,image/webp"
          >
            <el-button type="primary" plain>{{ t('Upload avatar') }}</el-button>
          </el-upload>
          <el-image v-if="imageSource(form.avatar)" :src="imageSource(form.avatar)" class="u-avatar-small" />
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="dialogVisible = false">{{ t('Cancel') }}</el-button>
        <el-button type="primary" :loading="saving" :disabled="uploading" @click="save">{{ t('Confirm') }}</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onScopeDispose } from 'vue';
import { computed, reactive, ref, watch, onMounted } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { Delete, Edit } from '@element-plus/icons-vue';
import { t, displayName } from '@/i18n/index.js';
import request from '@/utils/request.js';
import { avatarSource, validateImageFile, postImage } from '@/utils/imageUploads.js';
import { useSmartRefresh } from '@/utils/useSmartRefresh.js';

const props = defineProps({
  role: {
    type: String,
    required: true,
    validator: value => ['ADMIN', 'STAFF'].includes(value)
  }
});

const title = computed(() => t(props.role === 'STAFF' ? 'Staff management' : 'Administrators'));
const apiBase = computed(() => props.role === 'STAFF' ? '/staff' : '/admin');
const imageSource = value => avatarSource(value, import.meta.env.VITE_BASE_URL);
const uploading = ref(false);
let formGeneration = 0;

const rows = ref([]);
const total = ref(0);
const pageNum = ref(1);
const pageSize = 10;
const searchName = ref('');
const selectedIds = ref([]);
const loading = ref(false);
const saving = ref(false);
const dialogVisible = ref(false);
const formRef = ref(null);
const form = reactive({
  id: null,
  username: '',
  password: '',
  name: '',
  phone: '',
  email: '',
  avatar: ''
});

function validPersonText(value, min, max) {
  const text = String(value || '').trim();
  const length = Array.from(text).length;
  return length >= min && length <= max && !/[\u0000-\u001f\u007f-\u009f]/.test(text);
}

function requireText(min, max) {
  return (_rule, value, callback) => {
    if (validPersonText(value, min, max)) {
      callback();
    } else {
      callback(new Error(t('Enter a valid account name.')));
    }
  };
}

const rules = computed(() => ({
  username: [
    { validator: requireText(1, 80), trigger: 'blur' }
  ],
  name: [
    { validator: requireText(1, 80), trigger: 'blur' }
  ],
  password: [
    {
      validator: (_rule, value, callback) => {
        if (form.id || (typeof value === 'string' && value.length >= 8 && value.length <= 72)) {
          callback();
        } else {
          callback(new Error(t('Password must contain 8–72 characters.')));
        }
      },
      trigger: 'blur'
    }
  ],
  email: [
    {
      validator: (_rule, value, callback) => {
        if (/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(String(value || '').trim())) {
          callback();
        } else {
          callback(new Error(t('Enter a valid email')));
        }
      },
      trigger: 'blur'
    }
  ],
  phone: [
    {
      validator: (_rule, value, callback) => {
        const phone = String(value || '').trim();
        if (/^[0-9()+.\s-]{6,32}$/.test(phone) && /^\d{6,20}$/.test(phone.replace(/\D/g, ''))) {
          callback();
        } else {
          callback(new Error(t('Enter a valid phone')));
        }
      },
      trigger: 'blur'
    }
  ]
}));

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
    const result = await request.get(`${apiBase.value}/selectPage`, {
      params: {
        name: searchName.value,
        pageNum: pageNum.value,
        pageSize
      }, silentError: silent, signal: loadController.signal
    });
    if (sequence !== loadSequence) return;
    if (result.code === '200') {
      rows.value = result.data?.list || [];
      total.value = result.data?.total || 0;
      selectedIds.value = [];
    } else if (!silent) {
      ElMessage.error(result.msg || t('Request failed'));
    }
  } catch {
    // The shared request interceptor already reports foreground failures.
  } finally {
    if (sequence === loadSequence) loading.value = false;
  }
}

function reset() {
  searchName.value = '';
  pageNum.value = 1;
  void load();
}

function setForm(account = {}) {
  formGeneration++;
  Object.assign(form, {
    id: account.id || null,
    username: account.username || '',
    password: '',
    name: account.name || '',
    phone: account.phone || '',
    email: account.email || '',
    avatar: account.avatar || ''
  });
  dialogVisible.value = true;
}

function handleAdd() {
  setForm();
}

function handleEdit(account) {
  setForm(account);
}

async function save() {
  if (!await formRef.value?.validate().catch(() => false)) {
    return;
  }

  saving.value = true;
  try {
    const payload = {
      id: form.id,
      username: form.username.trim(),
      name: form.name.trim(),
      phone: form.phone.trim(),
      email: form.email.trim(),
      avatar: form.avatar
    };

    if (!form.id) {
      payload.password = form.password;
    }

    const result = form.id
      ? await request.put(`${apiBase.value}/update`, payload)
      : await request.post(`${apiBase.value}/add`, payload);

    if (result.code === '200') {
      ElMessage.success(t('Operation successful'));
      dialogVisible.value = false;
      await load();
    } else {
      ElMessage.error(result.msg || t('Request failed'));
    }
  } catch {
    // The shared request interceptor already reports network errors.
  } finally {
    saving.value = false;
  }
}

function beforeImage(file) {
  const error = validateImageFile(file);
  if (error) ElMessage.error(t(error));
  return !error && !uploading.value && !saving.value;
}

async function uploadAvatar({ file }) {
  const generation = formGeneration;
  uploading.value = true;
  try {
    const value = await postImage(request, '/files/upload', file);
    if (!imageSource(value)) throw new Error('Invalid avatar path');
    if (dialogVisible.value && generation === formGeneration) form.avatar = value;
    return value;
  } catch (error) {
    ElMessage.error(error.userMessage || t('Image upload failed'));
    throw error;
  } finally {
    uploading.value = false;
  }
}

function handleSelectionChange(selected) {
  selectedIds.value = selected.map(account => account.id);
}

async function confirmDelete() {
  try {
    await ElMessageBox.confirm(t('Delete permanently?'), t('Confirm'), { type: 'warning' });
    return true;
  } catch {
    return false;
  }
}

async function deleteOne(id) {
  if (!await confirmDelete()) {
    return;
  }
  try {
    const result = await request.delete(`${apiBase.value}/delete/${id}`);
    if (result.code === '200') {
      ElMessage.success(t('Deleted successfully'));
      await load();
    } else {
      ElMessage.error(result.msg || t('Request failed'));
    }
  } catch {
    // The shared request interceptor already reports network errors.
  }
}

async function deleteBatch() {
  if (!selectedIds.value.length) {
    ElMessage.warning(t('Select data first'));
    return;
  }
  if (!await confirmDelete()) {
    return;
  }
  try {
    const result = await request.delete(`${apiBase.value}/delete/batch`, {
      data: selectedIds.value
    });
    if (result.code === '200') {
      ElMessage.success(t('Deleted successfully'));
      await load();
    } else {
      ElMessage.error(result.msg || t('Request failed'));
    }
  } catch {
    // The shared request interceptor already reports network errors.
  }
}

watch(() => props.role, () => {
  pageNum.value = 1;
  searchName.value = '';
  rows.value = [];
  selectedIds.value = [];
  void load();
});

onMounted(load);
useSmartRefresh(() => load(true), {
  intervalMs: 30000,
  enabled: () => !dialogVisible.value && !selectedIds.value.length && !loading.value
});
</script>
