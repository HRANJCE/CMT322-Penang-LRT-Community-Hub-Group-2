<template>
  <div class="lrt-auth-page">
    <div class="lrt-auth-box u-text-center">
      <div class="auth-lang">
        <LanguageSwitcher/>
      </div>
      <h1>404</h1>
      <p>{{t('Page not found')}}</p>
      <router-link to="/front/home">{{t('Return home')}}</router-link>
    </div>
  </div>
</template>
<script setup>
import { t } from '@/i18n/index.js';
import LanguageSwitcher from '@/components/LanguageSwitcher.vue';

</script>
