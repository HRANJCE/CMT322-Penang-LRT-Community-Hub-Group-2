<template>
  <div class="lrt-container lrt-section personal-center">
    <nav class="card personal-center-nav" :aria-label="t('My Profile')">
      <RouterLink to="/front/person" exact-active-class="personal-center-active">
        <el-icon><User /></el-icon><span>{{ t('Personal information') }}</span>
      </RouterLink>
      <RouterLink to="/front/person/activities" exact-active-class="personal-center-active">
        <el-icon><Calendar /></el-icon><span>{{ t('My events') }}</span>
      </RouterLink>
    </nav>
    <div class="personal-center-content"><RouterView /></div>
  </div>
</template>
<script setup>
import { t } from '@/i18n/index.js';
</script>
