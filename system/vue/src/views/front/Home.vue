<template>
  <div class="portal-home">
    <section class="portal-hero">
      <div class="portal-hero-video" aria-hidden="true">
        <video
          ref="heroVideo"
          class="portal-hero-video-media"
          :src="penangHeroVideo"
          :poster="penangHeroPoster"
          :autoplay="autoStartHeroVideo"
          :preload="autoStartHeroVideo ? 'metadata' : 'none'"
          muted
          loop
          playsinline
          disablepictureinpicture
          @play="handleHeroVideoPlay"
          @pause="handleHeroVideoPause"
          @error="heroVideoFailed = true"
        ></video>
      </div>
      <div class="portal-hero-tint" aria-hidden="true"></div>
      <div class="lrt-container portal-hero-inner">
        <div class="portal-copy">
          <div class="portal-eyebrow">{{ t('CONSTRUCTION COMMUNITY PORTAL') }}</div>
          <h1>
            {{ t('Stay informed.') }}
            <br>
            <em>{{ t('Stay connected.') }}</em>
          </h1>
          <p>{{ t('Find road access information and construction updates. Raise concerns and track responses in one place.') }}</p>
          <div class="transit-search" role="search">
            <form class="transit-search-form" @submit.prevent="runSearch">
              <el-icon class="transit-search-symbol"><Search /></el-icon>
              <input
                v-model="searchQuery"
                type="search"
                :aria-label="t('Search public construction information')"
                :placeholder="t('Search public construction information')"
                maxlength="120"
                @input="searchExpanded = Boolean(searchQuery.trim())"
                @keydown.esc="closeSearch"
              >
              <button type="submit">{{ t('Search') }}</button>
            </form>
            <div v-if="searchExpanded" class="transit-search-results" role="region" :aria-label="t('Search results')">
              <div class="transit-search-results-heading">
                <strong>{{ t('Search results') }} · {{ searchResults.length }}</strong>
                <button type="button" @click="closeSearch" :aria-label="t('Close')"><el-icon><Close /></el-icon></button>
              </div>
              <div v-if="searchResults.length" class="transit-search-list">
                <button
                  v-for="(result, index) in searchResults"
                  :key="`${result.kind}-${result.id}-${index}`"
                  type="button"
                  class="transit-search-result"
                  @click="openSearchResult(result)"
                >
                  <span class="transit-result-type">{{ t(result.kind) }}</span>
                  <span class="transit-result-name">{{ result.title }}</span>
                  <span class="transit-result-more">›</span>
                </button>
              </div>
              <p v-else class="transit-search-empty">{{ t('No public information matched your search') }}</p>
              <small>{{ t('Only public construction updates, notices, stations and public map reports are searchable here.') }}</small>
            </div>
          </div>
          <div class="portal-note">{{ t('ⓘ Simulation project for CMT322 — sample updates are not live traffic advisories.') }}</div>
        </div>
        <div class="portal-metrics">
          <div class="portal-metric">
            <b>{{ ongoingCount }}</b>
            <span>{{ t('Construction Updates') }}</span>
          </div>
          <div class="portal-metric">
            <b>{{ noticeCount }}</b>
            <span>{{ t('Announcements') }}</span>
          </div>
          <div class="portal-metric">
            <b>{{ markerCount }}</b>
            <span>{{ t('Interactive community map') }}</span>
          </div>
        </div>
      </div>
    <div class="portal-hero-shortcuts" :aria-label="t('Quick services')">
      <div class="lrt-container">
        <div class="portal-quick-grid">
          <button type="button" class="portal-quick-item" @click="router.push('/front/feedback')">
            <span class="portal-quick-icon feedback"><el-icon><ChatDotRound /></el-icon></span>
            <div>
              <b>{{ t('Submit Feedback') }}</b>
              <small>{{ t('Community feedback') }}</small>
            </div>
          </button>
          <button type="button" class="portal-quick-item" @click="router.push('/front/my-feedback')">
            <span class="portal-quick-icon track"><el-icon><Tickets /></el-icon></span>
            <div>
              <b>{{ t('My Feedback') }}</b>
              <small>{{ t('Case tracking') }}</small>
            </div>
          </button>
          <button type="button" class="portal-quick-item" @click="router.push('/front/construction')">
            <span class="portal-quick-icon construction"><el-icon><Guide /></el-icon></span>
            <div>
              <b>{{ t('Construction Updates') }}</b>
              <small>{{ t('Construction notices') }}</small>
            </div>
          </button>
          <button type="button" class="portal-quick-item" @click="openNotifications">
            <span class="portal-quick-icon notice"><el-icon><Bell /></el-icon></span>
            <div>
              <b>{{ t('Notifications') }}</b>
              <small>{{ t('View notifications') }}</small>
            </div>
          </button>
        </div>
      </div>
    </div>

      <button
        v-if="!heroVideoFailed"
        type="button"
        class="portal-video-toggle"
        :aria-label="heroVideoIsPlaying ? t('Pause background video') : t('Play background video')"
        :title="heroVideoIsPlaying ? t('Pause background video') : t('Play background video')"
        @click="toggleHeroVideo"
      >
        <span class="portal-video-toggle-icon" aria-hidden="true">{{ heroVideoIsPlaying ? 'Ⅱ' : '▶' }}</span>
        <span>{{ heroVideoIsPlaying ? t('Pause background video') : t('Play background video') }}</span>
      </button>
    </section>

    <section class="lrt-container lrt-section portal-home-section">
      <div class="portal-section-head">
        <div>
          <span class="portal-kicker">{{ t('AT A GLANCE') }}</span>
          <h2>{{ t('Information that matters') }}</h2>
          <p>{{ t('A single place for local construction awareness') }}</p>
        </div>
        <el-button plain size="small" @click="mapOnLeft = !mapOnLeft">
          {{ t('Swap map and route positions') }}
        </el-button>
      </div>

      <div class="portal-map-grid" :class="{ 'portal-map-swapped': !mapOnLeft }">
        <article class="portal-panel portal-map-card">
          <header class="portal-panel-head">
            <div>
              <strong>{{ t('Interactive community map') }}</strong>
              <small>{{ t('Map locations & affected areas') }}</small>
            </div>
            <router-link class="portal-head-link" to="/front/feedback">{{ t('Submit Feedback') }}</router-link>
          </header>
          <div class="portal-map-body">
            <LrtMap v-model="chosenPin" :markers="publicPins" mode="browse" height="360px" compact :focus-marker-id="focusedPublicMarkerId" @report="reportAt" />
          </div>
          <footer class="portal-panel-foot">
            <div>
              <b>{{ t('Community information & feedback') }}</b>
              <span>{{ markerCount }} {{ t('markers') }}</span>
            </div>
            <router-link class="portal-foot-link" to="/front/feedback">{{ t('Report a concern') }}</router-link>
          </footer>
        </article>

        <article class="portal-panel portal-route-card">
          <header class="portal-panel-head">
            <div>
              <strong>{{ t('Construction Overview Map') }}</strong>
              <small>{{ t('Penang Mutiara Line route reference') }}</small>
            </div>
            <span class="portal-route-badge">{{ t('Route') }}</span>
          </header>
          <div class="portal-route-body">
            <StationRouteMap :selected-code="selectedStationCode" @select="openStation" />
          </div>
          <footer class="portal-panel-foot">
            <div>
              <b>{{ t('Penang Mutiara Line') }}</b>
              <span>{{ t('Station corridor reference') }}</span>
            </div>
            <router-link class="portal-foot-link" to="/front/construction">{{ t('Construction updates') }}</router-link>
          </footer>
        </article>
      </div>

      <el-drawer
        v-model="stationDrawerOpen"
        :title="t('Station information and feedback')"
        size="min(460px, 100%)"
        append-to-body
        class="station-detail-drawer"
      >
        <template v-if="selectedStation">
          <div class="station-info-header">
            <span class="station-info-code">{{ selectedStation.code }}</span>
            <div>
              <h3>{{ stationName(selectedStation, language.locale) }}</h3>
              <small>{{ t('Penang Mutiara Line') }}</small>
            </div>
          </div>

          <div class="station-wheel" role="group" :aria-label="t('Station quick actions')">
            <div class="station-wheel-center" aria-hidden="true">
              <el-icon><Guide /></el-icon>
              <strong>{{ selectedStation.code }}</strong>
            </div>
            <button type="button" class="station-wheel-action wheel-info" :class="{ active: stationPanel === 'info' }" @click="stationPanel = 'info'">
              <el-icon><InfoFilled /></el-icon><span>{{ t('Station basics') }}</span>
            </button>
            <button type="button" class="station-wheel-action wheel-reports" :class="{ active: stationPanel === 'reports' }" @click="stationPanel = 'reports'">
              <el-icon><ChatLineSquare /></el-icon><span>{{ t('Public station feedback') }}</span>
            </button>
            <button type="button" class="station-wheel-action wheel-submit" @click="reportAtStation">
              <el-icon><EditPen /></el-icon><span>{{ t('Submit feedback') }}</span>
            </button>
            <button type="button" class="station-wheel-action wheel-construction" @click="router.push('/front/construction'); stationDrawerOpen = false">
              <el-icon><Guide /></el-icon><span>{{ t('Construction updates') }}</span>
            </button>
          </div>

          <div v-show="stationPanel === 'info'" class="station-wheel-content">
            <p class="station-info-text">
              {{ t('This planned light rail station serves the surrounding area. Exact map coordinates will be added later.') }}
            </p>
          <p class="station-info-text">
            <strong>{{ t('Nearby area') }}:</strong>
            {{ selectedStation.nearby[language.locale] }}
          </p>
          <el-tag :type="selectedStation.type === 'provisional' ? 'warning' : 'info'">
            {{ t(selectedStation.type === 'provisional' ? 'Provisional station' : 'Planned station') }}
          </el-tag>
          </div>

          <div v-show="stationPanel === 'reports'" class="station-wheel-content">
          <el-alert v-if="stationError" :title="stationError" type="warning" show-icon :closable="false" class="u-mt-16" />
          <div v-loading="stationLoading" class="station-feedback-section">
            <div class="station-summary">
              <div>
                <strong>{{ stationData.total }}</strong>
                <span>{{ t('Related reports') }}</span>
              </div>
              <div>
                <strong>{{ stationData.openCount }}</strong>
                <span>{{ t('Unresolved reports') }}</span>
              </div>
              <div>
                <strong>{{ stationData.publicCount }}</strong>
                <span>{{ t('Public reports') }}</span>
              </div>
            </div>

            <h3>{{ t('Public station feedback') }}</h3>
            <div v-if="stationData.publicCases.length" class="station-case-list">
              <article v-for="report in stationData.publicCases" :key="report.id" class="station-case">
                <b>{{ report.privacyProtected && report.displayTitle ? t('Original text (privacy protected): {text}', { text: report.displayTitle }) : (report.displayTitle || t('Translation unavailable')) }}</b>
                <div class="station-case-meta">
                  <span>#{{ report.id }}</span>
                  <span>{{ enumLabel(report.category) }}</span>
                  <el-tag size="small" :type="report.status === 'RESOLVED' || report.status === 'CLOSED' ? 'success' : 'warning'">
                    {{ enumLabel(report.status) }}
                  </el-tag>
                  <time>{{ report.createdAt }}</time>
                </div>
              </article>
            </div>
            <div v-else-if="!stationLoading && !stationError" class="station-detail-empty">
              {{ t('No publicly shared feedback for this station yet.') }}
            </div>
          </div>

          <p class="station-share-note">
            {{ t('Private feedback content is not published. Only reports explicitly shared with this station appear above.') }}
          </p>
          </div>
          <div class="station-detail-actions">
            <el-button type="primary" @click="reportAtStation">{{ t('Submit feedback for this station') }}</el-button>
            <el-button @click="stationDrawerOpen = false">{{ t('Close') }}</el-button>
          </div>
        </template>
      </el-drawer>
    </section>

    <section class="lrt-container lrt-section portal-home-section portal-info-grid">
      <article class="portal-info-card">
        <header class="portal-info-head">
          <div>
            <span class="portal-kicker">{{ t('Construction notices') }}</span>
            <h3>{{ t('Construction updates') }}</h3>
          </div>
          <router-link class="portal-head-link" to="/front/construction">{{ t('View all updates →') }}</router-link>
        </header>
        <el-alert v-if="error" :title="error" type="warning" show-icon :closable="false" class="portal-inline-alert" />
        <div v-if="updates.length" class="portal-update-list">
          <article v-for="c in updates.slice(0, 4)" :key="c.id" class="portal-update-row">
            <div class="portal-update-top">
              <span class="portal-update-tag">{{ enumLabel(c.impactType) }}</span>
              <el-tag size="small" :type="c.status === 'ONGOING' ? 'warning' : 'info'">{{ enumLabel(c.status) }}</el-tag>
            </div>
            <h4>{{ content(c, 'title') }}</h4>
            <p>{{ content(c, 'details') }}</p>
            <div class="portal-update-meta">
              <span>📍 {{ content(c, 'zone') }} · {{ content(c, 'roadName') }}</span>
              <span>🗓 {{ c.startTime }} — {{ c.endTime }}</span>
            </div>
          </article>
        </div>
        <el-empty v-else-if="!error" :description="t('No updates published yet')" />
      </article>

      <article id="portalCommunityBoard" class="portal-info-card">
        <header class="portal-info-head">
          <div>
            <span class="portal-kicker">{{ t('COMMUNITY BOARD') }}</span>
            <h3>{{ t('Announcements') }}</h3>
          </div>
        </header>
        <div v-if="notices.length" class="portal-notice-list">
          <div v-for="n in visibleNotices" :key="n.id" class="portal-notice-row" :class="{ 'is-search-match': highlightedNoticeId === n.id }">
            <span class="portal-notice-dot"></span>
            <div class="portal-notice-copy">
              <b>{{ content(n, 'title') }}</b>
              <p>{{ content(n, 'content') }}</p>
            </div>
            <time>{{ n.time }}</time>
          </div>
        </div>
        <el-empty v-else :description="t('No announcements yet')" />
      </article>
    </section>
  </div>
</template>

<script setup>
import { t, enumLabel, content, language } from "@/i18n/index.js";
import { autoTranslateRows } from '@/utils/autoTranslate.js';
import { ref, onMounted, onBeforeUnmount, watch, computed } from 'vue';
import StationRouteMap from '@/components/StationRouteMap.vue';
import penangHeroVideo from '@/assets/penang-hero-city.mp4';
import penangHeroPoster from '@/assets/penang-hero-poster.jpg';
import { stationByCode, stationName, mutiaraStations } from '@/data/mutiaraStations.js';
import { useSmartRefresh } from '@/utils/useSmartRefresh.js';
import { useRouter } from 'vue-router';
import { getSessionUser } from '@/utils/authSession.js';
import request from '@/utils/request.js';
import LrtMap from '@/components/LrtMap.vue';
import { Bell, ChatDotRound, Guide, Tickets, Search, Close, InfoFilled, ChatLineSquare, EditPen } from '@element-plus/icons-vue';

// Use a local, silent video so background playback does not depend on external services.
// Respect reduced-motion and data-saving preferences; visitors may always play manually.
const heroVideo = ref(null);
const heroVideoIsPlaying = ref(false);
const heroVideoFailed = ref(false);
const autoStartHeroVideo = typeof window !== 'undefined'
  && !window.matchMedia('(prefers-reduced-motion: reduce)').matches
  && !window.navigator.connection?.saveData;
let resumeHeroVideoOnReturn = false;

function handleHeroVideoPlay() {
  heroVideoIsPlaying.value = true;
}

function handleHeroVideoPause() {
  heroVideoIsPlaying.value = false;
}

async function toggleHeroVideo() {
  const video = heroVideo.value;
  if (!video) {
    return;
  }

  resumeHeroVideoOnReturn = false;

  if (video.paused) {
    try {
      await video.play();
    } catch {
      heroVideoIsPlaying.value = false;
    }
  } else {
    video.pause();
  }
}

// A background tab should not keep decoding a decorative video.
function handleHeroPageVisibility() {
  const video = heroVideo.value;
  if (!video) {
    return;
  }

  if (document.hidden) {
    resumeHeroVideoOnReturn = !video.paused;
    if (resumeHeroVideoOnReturn) {
      video.pause();
    }
  } else if (resumeHeroVideoOnReturn) {
    resumeHeroVideoOnReturn = false;
    void video.play().catch(() => {
      heroVideoIsPlaying.value = false;
    });
  }
}

const updates = ref([]);
const notices = ref([]);
const error = ref('');
const publicPins = ref([]);
const chosenPin = ref(null);
const focusedPublicMarkerId = ref(null);
const router = useRouter();
const mapOnLeft = ref(true);
const selectedStationCode = ref('');
const stationDrawerOpen = ref(false);
const stationPanel = ref('info');
const stationLoading = ref(false);
const stationError = ref('');
const stationData = ref({ total: 0, openCount: 0, publicCount: 0, publicCases: [] });
const selectedStation = computed(() => stationByCode(selectedStationCode.value));
let stationRequestId = 0;

async function openStation(code) {
  const station = stationByCode(code);
  if (!station) {
    return;
  }

  selectedStationCode.value = station.code;
  stationPanel.value = 'info';
  stationDrawerOpen.value = true;
  await loadStationOverview(station.code);
}

async function loadStationOverview(code) {
  const currentRequest = ++stationRequestId;
  stationLoading.value = true;
  stationError.value = '';
  stationData.value = { total: 0, openCount: 0, publicCount: 0, publicCases: [] };

  try {
    const response = await request.get(`/lrt/stations/public/${code}`, { timeout: 90000 });
    if (currentRequest !== stationRequestId) {
      return;
    }
    if (response.code !== '200') {
      stationError.value = t('Unable to load station feedback. Check the station database setup.');
      return;
    }

    stationData.value = {
      total: Number(response.data?.total || 0),
      openCount: Number(response.data?.openCount || 0),
      publicCount: Number(response.data?.publicCount || 0),
      publicCases: response.data?.publicCases || []
    };
  } catch {
    if (currentRequest === stationRequestId) {
      stationError.value = t('Unable to load station feedback. Check the station database setup.');
    }
  } finally {
    if (currentRequest === stationRequestId) {
      stationLoading.value = false;
    }
  }
}

function reportAtStation() {
  const code = selectedStationCode.value;
  stationDrawerOpen.value = false;
  router.push({ path: '/front/feedback', query: { station: code } });
}


// Only index information intentionally available through public APIs.
// Personal case details are never included in homepage search.
const searchQuery = ref('');
const searchExpanded = ref(false);
const highlightedNoticeId = ref(null);

const searchableEntries = computed(() => {
  const stations = mutiaraStations.map(station => ({
    id: station.code,
    kind: 'Station',
    title: `${station.code} · ${stationName(station, language.locale)}`,
    searchable: [station.code, stationName(station, language.locale), station.nearby[language.locale]].join(' ')
  }));

  const constructions = updates.value.map(item => ({
    id: item.id,
    kind: 'Construction updates',
    title: content(item, 'title'),
    searchable: [content(item, 'title'), content(item, 'details'), content(item, 'zone'), content(item, 'roadName')].join(' '),
    item
  }));

  const announcements = notices.value.map(item => ({
    id: item.id,
    kind: 'Announcements',
    title: content(item, 'title'),
    searchable: [content(item, 'title'), content(item, 'content')].join(' '),
    item
  }));

  const mapReports = publicPins.value.filter(item => item.id && (item.title || item.location)).map(item => ({
    id: item.id,
    kind: 'Public map feedback',
    title: content(item, 'title') || `${t('Case #')}${item.id}`,
    searchable: [content(item, 'title'), content(item, 'location'), String(item.id)].join(' '),
    item
  }));

  return [...stations, ...constructions, ...announcements, ...mapReports];
});

const searchResults = computed(() => {
  const query = searchQuery.value.trim().toLocaleLowerCase();
  if (!query) {
    return [];
  }
  return searchableEntries.value.filter(entry => entry.searchable.toLocaleLowerCase().includes(query)).slice(0, 12);
});

function runSearch() {
  searchExpanded.value = Boolean(searchQuery.value.trim());
}

function closeSearch() {
  searchExpanded.value = false;
}

async function openSearchResult(result) {
  closeSearch();
  if (result.kind === 'Station') {
    await openStation(result.id);
    return;
  }
  if (result.kind === 'Construction updates') {
    await router.push({ path: '/front/construction', query: { keyword: searchQuery.value.trim() } });
    return;
  }
  if (result.kind === 'Announcements') {
    highlightedNoticeId.value = result.id;
    const board = document.getElementById('portalCommunityBoard');
    board?.scrollIntoView({ behavior: 'smooth', block: 'start' });
    return;
  }
  if (result.kind === 'Public map feedback') {
    focusedPublicMarkerId.value = result.id;
    document.querySelector('.portal-map-card')?.scrollIntoView({ behavior: 'smooth', block: 'center' });
  }
}

const visibleNotices = computed(() => {
  const latest = notices.value.slice(0, 5);
  if (highlightedNoticeId.value && !latest.some(item => item.id === highlightedNoticeId.value)) {
    const selected = notices.value.find(item => item.id === highlightedNoticeId.value);
    if (selected) {
      return [selected, ...latest.slice(0, 4)];
    }
  }
  return latest;
});

const ongoingCount = computed(() => {
  const count = updates.value.filter(item => item.status === 'ONGOING').length;
  return count || updates.value.length || 0;
});
const noticeCount = computed(() => notices.value.length || 0);
const markerCount = computed(() => publicPins.value.length || 0);

function reportAt(pin) {
  router.push({ path: '/front/feedback', query: { lat: pin.latitude, lng: pin.longitude } });
}

function openNotifications() {
  const user = getSessionUser();

  if (!user?.token) {
    void router.push('/login');
    return;
  }

  window.dispatchEvent(new Event('lrt322:open-notifications'));
}

let homeLoading = false;

async function loadHome(silent = false) {
  if (homeLoading) return;
  homeLoading = true;
  try {
    const [construction, announcements, pins] = await Promise.allSettled([
      request.get('/lrt/construction/list', { silentError: silent }),
      request.get('/notice/selectAll', { silentError: silent }),
      request.get('/lrt/map/public', { silentError: silent })
    ]);

    if (construction.status === 'fulfilled' && construction.value.code === '200') {
      updates.value = construction.value.data || [];
      error.value = '';
      void autoTranslateRows(updates.value.slice(0, 4), 'construction');
    }
    else if (!updates.value.length) {
      error.value = construction.status === 'fulfilled' ? construction.value.msg :
        construction.reason?.userMessage || t('Unable to load construction updates');
    }

    if (announcements.status === 'fulfilled' && announcements.value.code === '200') {
      notices.value = announcements.value.data || [];
      void autoTranslateRows(notices.value.slice(0, 5), 'notice');
    }

    if (pins.status === 'fulfilled' && pins.value.code === '200') {
      publicPins.value = pins.value.data || [];
      void autoTranslateRows(publicPins.value, 'pin');
    }
  }
  finally {
    homeLoading = false;
  }
}

onMounted(() => {
  void loadHome();
  document.addEventListener('visibilitychange', handleHeroPageVisibility);

  const video = heroVideo.value;
  if (video && autoStartHeroVideo) {
    void video.play().catch(() => {
      heroVideoIsPlaying.value = false;
    });
  }
});

onBeforeUnmount(() => {
  document.removeEventListener('visibilitychange', handleHeroPageVisibility);
  heroVideo.value?.pause();
});
useSmartRefresh(() => loadHome(true), { intervalMs: 30000 });
watch(() => language.locale, () => {
  if (selectedStationCode.value && stationDrawerOpen.value) {
    void loadStationOverview(selectedStationCode.value);
  }
  void autoTranslateRows(updates.value.slice(0, 4), 'construction');
  void autoTranslateRows(notices.value.slice(0, 5), 'notice');
  void autoTranslateRows(publicPins.value, 'pin');
});
</script>
