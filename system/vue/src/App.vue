<template>
  <el-config-provider :locale="elementLocale">
    <RouterView />
  </el-config-provider>
</template>
<script setup>
import { elementLocale } from '@/i18n/index.js';

</script>
