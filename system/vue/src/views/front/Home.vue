<template>
<div>
    <section class="lrt-hero">
      <div class="lrt-container hero-grid">
        <div>
          <div class="lrt-eyebrow">{{t('CONSTRUCTION COMMUNITY PORTAL')}}</div>
          <h1>{{t('Stay informed.')}}<br>
            <em>{{t('Stay connected.')}}</em>
          </h1>
          <p>{{t('Find road access information and construction updates. Raise concerns and track responses in one place.')}}</p>
          <div class="hero-actions">
            <el-button type="primary" size="large" @click="$router.push('/front/construction')">{{t('Explore updates →')}}</el-button>
            <el-button size="large" plain @click="$router.push('/front/feedback')">{{t('Report a concern')}}</el-button>
          </div>
          <div class="hero-note">{{t('ⓘ Simulation project for CMT322 — sample updates are not live traffic advisories.')}}</div>
        </div>
        <div class="hero-map-panel">
          <LrtMap v-model="chosenPin" :markers="publicPins" mode="browse" height="263px" compact @report="reportAt" />
        </div>
      </div>
    </section>
    <section class="lrt-container lrt-section">
      <div class="section-heading">
        <div>
          <span class="lrt-kicker">{{t('AT A GLANCE')}}</span>
          <h2>{{t('Information that matters')}}</h2>
        </div>
        <span class="muted">{{t('A single place for local construction awareness')}}</span>
      </div>
      <div class="lrt-features">
        <div class="feature-box">
          <span>01</span>
          <h3>{{t('Construction notices')}}</h3>
          <p>{{t('Location, dates, impact type and access guidance in one place.')}}</p>
        </div>
        <div class="feature-box">
          <span>02</span>
          <h3>{{t('Community feedback')}}</h3>
          <p>{{t('Report a construction-related issue and receive a case number.')}}</p>
        </div>
        <div class="feature-box">
          <span>03</span>
          <h3>{{t('Case tracking')}}</h3>
          <p>{{t('Review staff responses and the full status history.')}}</p>
        </div>
      </div>
    </section>
    <section class="lrt-container lrt-section">
      <div class="section-heading">
        <div>
          <span class="lrt-kicker">{{t('LATEST INFORMATION')}}</span>
          <h2>{{t('Construction updates')}}</h2>
        </div>
        <router-link class="lrt-text-link" to="/front/construction">{{t('View all updates →')}}</router-link>
      </div>
      <el-alert v-if="error" :title="error" type="warning" show-icon :closable="false" />
      <div class="lrt-cards">
        <article v-for="c in updates.slice(0,3)" :key="c.id" class="lrt-card">
          <div class="card-top">
            <span class="lrt-tag">{{enumLabel(c.impactType)}}</span>
            <el-tag size="small" :type="c.status==='ONGOING'?'warning':'info'">{{enumLabel(c.status)}}</el-tag>
          </div>
          <h3>{{content(c,'title')}}</h3>
          <p class="muted">{{content(c,'details')}}</p>
          <div class="card-divider">
          </div>
          <p class="card-meta">📍 {{content(c,'zone')}} · {{content(c,'roadName')}}</p>
          <p class="card-meta">🗓 {{c.startTime}} — {{c.endTime}}</p>
        </article>
        <el-empty v-if="!updates.length&&!error" :description="t('No updates published yet')" />
      </div>
    </section>
    <section class="lrt-container lrt-section announcement-section">
      <div class="section-heading">
        <div>
          <span class="lrt-kicker">{{t('COMMUNITY BOARD')}}</span>
          <h2>{{t('Announcements')}}</h2>
        </div>
      </div>
      <div v-if="notices.length" class="notice-list">
        <div v-for="n in notices.slice(0,4)" :key="n.id" class="notice-row">
          <span>●</span>
          <div>
            <b>{{content(n,'title')}}</b>
            <p>{{content(n,'content')}}</p>
          </div>
          <small>{{n.time}}</small>
        </div>
      </div>
      <el-empty v-else :description="t('No announcements yet')" />
    </section>
  </div>
</template>
<script setup>
import { t, enumLabel, content, displayName, language } from "@/i18n/index.js";
import { autoTranslateRows } from '@/utils/autoTranslate.js';
import { ref, onMounted, watch } from 'vue';
import { useSmartRefresh } from '@/utils/useSmartRefresh.js';
import { useRouter } from 'vue-router';
import request from '@/utils/request.js';
import LrtMap from '@/components/LrtMap.vue';

const updates = ref([]), notices = ref([]), error = ref(''), publicPins = ref([]), chosenPin = ref(null);
const router = useRouter();

function reportAt(pin) {
  router.push({ path: '/front/feedback', query: { lat: pin.latitude, lng: pin.longitude } });
}

async function loadHome() {
  // Keep the last good data if the server temporarily becomes unavailable.
  const [construction, announcements, pins] = await Promise.allSettled([
    request.get('/lrt/construction/list'),
    request.get('/notice/selectAll'),
    request.get('/lrt/map/public')
  ]);
  if (construction.status === 'fulfilled' && construction.value.code === '200') {
    updates.value = construction.value.data || [];
    error.value = '';
    void autoTranslateRows(updates.value.slice(0, 3), 'construction');
  }
  else if (!updates.value.length) {
    error.value = t('Unable to load construction updates');
  }
  if (announcements.status === 'fulfilled' && announcements.value.code === '200') {
    notices.value = announcements.value.data || [];
    void autoTranslateRows(notices.value.slice(0, 4), 'notice');
  }
  if (pins.status === 'fulfilled' && pins.value.code === '200') {
    publicPins.value = pins.value.data || [];
    void autoTranslateRows(publicPins.value, 'pin');
  }
}
onMounted(loadHome);
useSmartRefresh(loadHome, { intervalMs: 30000 });
watch(() => language.locale, () => {
  void autoTranslateRows(updates.value.slice(0, 3), 'construction');
  void autoTranslateRows(notices.value.slice(0, 4), 'notice');
  void autoTranslateRows(publicPins.value, 'pin');
});
</script>
