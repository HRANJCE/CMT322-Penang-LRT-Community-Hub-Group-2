<template>
  <el-select :model-value="language.locale" @change="setLanguage" class="lrt-language-select"
    :aria-label="t('Change language')" :title="t('Change language')" size="default">
    <el-option value="en" :label="t('English')" />
    <el-option value="zh" :label="t('Chinese')" />
    <el-option value="ms" :label="t('Malay')" />
  </el-select>
</template>
<script setup>
import { language, setLanguage, t } from '@/i18n/index.js'
</script>
<style scoped>
.lrt-language-select { width: 132px; min-width: 110px; }
</style>
