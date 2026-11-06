<template>
  <div style="width: 50%" class="card">
    <el-form ref="formRef" :rules="data.rules" :model="data.user" label-width="80px" style="padding: 20px">
      <el-form-item :label="t('Old password')" prop="password">
        <el-input v-model="data.user.password" :placeholder="t('Original password is required')" show-password></el-input>
      </el-form-item>
      <el-form-item :label="t('New password')" prop="newPassword">
        <el-input v-model="data.user.newPassword" :placeholder="t('New password is required')" show-password></el-input>
      </el-form-item>
      <el-form-item :label="t('Confirm new password')" prop="confirmPassword">
        <el-input v-model="data.user.confirmPassword" :placeholder="t('Please confirm password')" show-password></el-input>
      </el-form-item>
      <div style="text-align: center">
        <el-button type="primary" @click="updatePassword">{{t('Save')}}</el-button>
      </div>
    </el-form>
  </div>
</template>

<script setup>
import { t, enumLabel, content, displayName } from "@/i18n/index.js"

import {reactive, ref} from "vue";
import request from "@/utils/request.js";
import {ElMessage} from "element-plus";
import router from "@/router/index.js";

const formRef = ref()

const validatePass = (rule, value, callback) => {
  if (!value) {
    callback(new Error(t('Please confirm password')))
  } else {
    if (value !== data.user.newPassword) {
      callback(new Error(t('Password confirmation does not match')))
    }
    callback()
  }
}
const data = reactive({
  user: JSON.parse(localStorage.getItem('xm-user') || '{}'),
  rules: {
    password: [
      { required: true, message: t('Original password is required'), trigger: 'blur' },
    ],
    newPassword: [
      { required: true, message: t('New password is required'), trigger: 'blur' },
    ],
    confirmPassword: [
      { validator: validatePass, trigger: 'blur' }
    ]
  }
})

const updatePassword = () => {
  formRef.value.validate(valid => {
    if (valid) {
      request.put('/updatePassword', data.user).then(res => {
        if (res.code === '200') {
          ElMessage.success(t('Saved successfully'))
          logout()
        } else {
          ElMessage.error(res.msg)
        }
      })
    }
  })
}

const logout = () => {
  localStorage.removeItem('xm-user')
  router.push('/login')
}
</script>

<style scoped>

</style>