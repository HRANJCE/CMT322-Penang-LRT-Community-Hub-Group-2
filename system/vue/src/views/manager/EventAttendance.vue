<template>
  <div class="attendance-page">
    <section class="card attendance-card">
      <h2>{{ t('Event attendance') }}</h2>
      <p class="muted">{{ t(canScan ? 'Scan an attendee’s personal pass to record actual attendance.' : 'Administrators can view attendance records. Assigned staff perform check-in.') }}</p>
      <form class="attendance-controls" @submit.prevent="search">
        <el-input v-model="keyword" maxlength="120" clearable :placeholder="t('Search event title or venue')" />
        <el-button native-type="submit" type="primary">{{ t('Search') }}</el-button>
        <el-button @click="loadEvents">{{ t('Refresh') }}</el-button>
      </form>
      <el-alert v-if="eventError" :title="eventError" type="warning" :closable="false" />
      <div v-loading="loadingEvents" class="attendance-event-list">
        <button v-for="event in events" :key="event.id" type="button" class="attendance-event"
          :class="{ selected: selected?.id === event.id }" :aria-pressed="selected?.id === event.id"
          @click="selectEvent(event)">
          <strong>{{ eventText(event, 'title') }}</strong>
          <span>{{ event.startTime }} – {{ event.endTime }}</span>
          <el-tag :type="event.checkInOpen ? 'success' : 'info'">{{ t(event.checkInOpen ? 'Check-in open' : 'Check-in closed') }}</el-tag>
        </button>
        <el-empty v-if="!events.length && !loadingEvents" :description="t('No matching events')" />
      </div>
      <el-pagination v-if="eventTotal > size" v-model:current-page="eventPage" :total="eventTotal" :page-size="size"
        layout="prev, pager, next" @current-change="loadEvents" />
    </section>

    <section v-if="selected" class="card attendance-card">
      <h3>{{ eventText(selected, 'title') || t('Event attendance') }}</h3>
      <div class="attendance-controls">
        <el-button v-if="canScan && summary" type="primary" :disabled="busy" @click="cameraVisible = true">{{ t('Scan QR code') }}</el-button>
        <el-button v-if="canScan && summary" :disabled="busy" @click="imagePicker?.click()">{{ t('Scan QR image') }}</el-button>
        <input v-if="canScan && summary" ref="imagePicker" type="file" accept="image/*" hidden @change="readImage" />
        <el-button @click="loadRoster">{{ t('Refresh') }}</el-button>
      </div>
      <form v-if="canScan && summary" class="attendance-controls" @submit.prevent="submitManual">
        <el-input v-model="manualCode" maxlength="73" :placeholder="t('Enter personal pass code')" autocomplete="off" />
        <el-button native-type="submit" type="primary" :disabled="busy || !manualCode.trim()">{{ t('Check in') }}</el-button>
      </form>
      <el-alert v-if="scanNotice" :title="scanNotice" :type="noticeType" :closable="false" show-icon />
      <div v-if="receipt" class="attendance-receipt">
        <strong>{{ receipt.name || receipt.username }}</strong>
        <span>{{ t('Check-in time') }}: {{ receipt.checkedInAt }}</span>
      </div>
      <div v-if="summary" class="attendance-counts">
        <div><span>{{ t('Registered for event') }}</span><strong>{{ summary.registeredCount }}</strong></div>
        <div><span>{{ t('Actual attendance') }}</span><strong>{{ summary.checkedInCount }}</strong></div>
        <div><span>{{ t('Not checked in') }}</span><strong>{{ Math.max(0, Number(summary.registeredCount) - Number(summary.checkedInCount)) }}</strong></div>
      </div>
      <el-alert v-if="rosterError" :title="rosterError" type="warning" :closable="false" />
      <h3>{{ t('Attendance records') }}</h3>
      <el-table class="attendance-desktop" v-loading="loadingRoster" :data="roster" stripe>
        <el-table-column prop="username" :label="t('Username')" min-width="140" />
        <el-table-column prop="name" :label="t('Name')" min-width="140" />
        <el-table-column :label="t('Status')" min-width="140">
          <template #default="{ row }"><el-tag :type="row.checkedInAt ? 'success' : 'info'">{{ t(statusKey(row)) }}</el-tag></template>
        </el-table-column>
        <el-table-column :label="t('Check-in time')" min-width="180">
          <template #default="{ row }">{{ row.checkedInAt || '—' }}</template>
        </el-table-column>
        <el-table-column :label="t('Checked in by')" min-width="150">
          <template #default="{ row }">{{ actorLabel(row) }}</template>
        </el-table-column>
      </el-table>
      <div class="attendance-mobile" v-loading="loadingRoster">
        <article v-for="row in roster" :key="row.registrationId" class="attendance-record">
          <strong>{{ row.name || row.username }}</strong>
          <span>{{ row.username }}</span>
          <el-tag :type="row.checkedInAt ? 'success' : 'info'">{{ t(statusKey(row)) }}</el-tag>
          <span>{{ t('Check-in time') }}: {{ row.checkedInAt || '—' }}</span>
          <span>{{ t('Checked in by') }}: {{ actorLabel(row) }}</span>
        </article>
        <el-empty v-if="!roster.length && !loadingRoster" :description="t('No data')" />
      </div>
      <el-pagination v-if="summary?.total > size" v-model:current-page="rosterPage" :total="Number(summary.total)"
        :page-size="size" layout="prev, pager, next" @current-change="loadRoster" />
    </section>

    <el-dialog v-if="canScan" v-model="cameraVisible" :title="t('Scan QR code')" width="min(560px,94vw)" append-to-body
      @opened="startCamera" @close="stopCamera">
      <p>{{ t('Point the camera at the personal QR code.') }}</p>
      <video ref="video" class="attendance-video" autoplay muted playsinline />
      <el-alert v-if="cameraError" :title="cameraError" type="warning" :closable="false" />
      <div class="attendance-controls">
        <el-button @click="startCamera">{{ t('Restart camera') }}</el-button>
        <el-button @click="cameraVisible = false">{{ t('Close') }}</el-button>
      </div>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, onMounted, onBeforeUnmount } from 'vue';
import { useRoute } from 'vue-router';
import { getSessionUser } from '@/utils/authSession.js';
import jsQR from 'jsqr';
import { t } from '@/i18n/index.js';
import request from '@/utils/request.js';
import { useEventTranslations } from '@/utils/useEventTranslations.js';
import { isValidEventPassCode } from '@/utils/eventRegistration.js';

const size = 10;
const canScan = getSessionUser().role === 'STAFF';
const route = useRoute();
const keyword = ref('');
const eventPage = ref(1);
const events = ref([]);
const eventTotal = ref(0);
const eventError = ref('');
const loadingEvents = ref(false);
const selected = ref(null);
const { eventText } = useEventTranslations(() => [...events.value, ...(selected.value ? [selected.value] : [])]);
const rosterPage = ref(1);
const roster = ref([]);
const summary = ref(null);
const rosterError = ref('');
const loadingRoster = ref(false);
const busy = ref(false);
const scanNotice = ref('');
const noticeType = ref('warning');
const receipt = ref(null);
const manualCode = ref('');
const cameraVisible = ref(false);
const cameraError = ref('');
const video = ref(null);
const imagePicker = ref(null);
let stream = null;
let timer = null;
let cameraSeq = 0;
let eventSeq = 0;
let rosterSeq = 0;
let selectionSeq = 0;
let disposed = false;
const canvas = document.createElement('canvas');
const context = canvas.getContext('2d', { willReadFrequently: true });
const statusKey = row => row.checkedInAt ? 'Checked in' : row.registrationStatus === 'CANCELLED' ? 'Registration cancelled' : 'Not checked in';
const actorLabel = row => row.checkedInBy ? `${t(row.checkedInByRole === 'ADMIN' ? 'Administrator' : 'Staff')} #${row.checkedInBy}` : '—';

function search() {
  eventPage.value = 1;
  void loadEvents();
}

async function loadEvents() {
  const seq = ++eventSeq;
  loadingEvents.value = true;
  eventError.value = '';
  try {
    const res = await request.get('/lrt/events/attendance/events', { params: { keyword: keyword.value.trim(), pageNum: eventPage.value, pageSize: size } });
    if (seq !== eventSeq || disposed) return;
    if (res.code !== '200') {
      eventError.value = res.msg;
      events.value = [];
      eventTotal.value = 0;
      return;
    }
    events.value = res.data.list;
    eventTotal.value = Number(res.data.total);
    const fresh = events.value.find(e => e.id === selected.value?.id);
    if (fresh) selected.value = fresh;
  } catch {
    if (seq === eventSeq) eventError.value = t('Unable to load events');
  } finally {
    if (seq === eventSeq) loadingEvents.value = false;
  }
}

function selectEvent(event) {
  if (selected.value?.id === event.id) return;
  ++selectionSeq;
  ++rosterSeq;
  cameraVisible.value = false;
  stopCamera();
  selected.value = event;
  rosterPage.value = 1;
  roster.value = [];
  summary.value = null;
  scanNotice.value = '';
  receipt.value = null;
  manualCode.value = '';
  void loadRoster();
}

async function loadRoster() {
  const id = selected.value?.id;
  if (!id) return;
  const seq = ++rosterSeq;
  loadingRoster.value = true;
  rosterError.value = '';
  try {
    const res = await request.get(`/lrt/events/attendance/roster/${id}`, { params: { pageNum: rosterPage.value, pageSize: size } });
    if (seq !== rosterSeq || disposed) return;
    if (res.code !== '200') {
      rosterError.value = res.msg;
      roster.value = [];
      summary.value = null;
      return;
    }
    roster.value = res.data.list;
    summary.value = res.data.summary;
    if (res.data.event) selected.value = { ...selected.value, ...res.data.event };
  } catch {
    if (seq === rosterSeq) {
      rosterError.value = t('Unable to load attendance');
      roster.value = [];
      summary.value = null;
    }
  } finally {
    if (seq === rosterSeq) loadingRoster.value = false;
  }
}

function notice(message, type = 'warning') {
  scanNotice.value = message;
  noticeType.value = type;
}

async function submitCode(code, expectedSelection = selectionSeq) {
  if (!canScan || !summary.value || !selected.value || busy.value || expectedSelection !== selectionSeq || disposed) return;
  if (!isValidEventPassCode(code)) {
    receipt.value = null;
    notice(t('Invalid event pass'));
    return;
  }
  const eventId = selected.value.id;
  const seq = selectionSeq;
  busy.value = true;
  scanNotice.value = '';
  receipt.value = null;
  try {
    const res = await request.post(`/lrt/events/attendance/check-in/${eventId}`, { passCode: code });
    if (seq !== selectionSeq || disposed) return;
    if (res.code !== '200') {
      notice(res.msg);
      return;
    }
    receipt.value = res.data;
    notice(t(res.data.alreadyCheckedIn ? 'Already checked in' : 'Check-in successful'), res.data.alreadyCheckedIn ? 'warning' : 'success');
    manualCode.value = '';
    rosterPage.value = 1;
    await loadRoster();
  } catch {
    if (seq === selectionSeq) notice(t('Unable to check in'));
  } finally {
    busy.value = false;
  }
}

function submitManual() {
  void submitCode(manualCode.value.trim());
}

function stopCamera() {
  ++cameraSeq;
  if (timer !== null) {
    clearTimeout(timer);
    timer = null;
  }
  if (stream) {
    stream.getTracks().forEach(track => track.stop());
    stream = null;
  }
  if (video.value) video.value.srcObject = null;
}

function decode(source, width, height) {
  if (!context || !width || !height) return null;
  const scale = Math.min(1, 1280 / Math.max(width, height));
  canvas.width = Math.max(1, Math.round(width * scale));
  canvas.height = Math.max(1, Math.round(height * scale));
  context.drawImage(source, 0, 0, canvas.width, canvas.height);
  const pixels = context.getImageData(0, 0, canvas.width, canvas.height);
  return jsQR(pixels.data, pixels.width, pixels.height, { inversionAttempts: 'attemptBoth' })?.data || null;
}

async function startCamera() {
  if (!canScan || !summary.value) return;
  stopCamera();
  cameraError.value = '';
  const seq = cameraSeq;
  const target = selectionSeq;
  if (!window.isSecureContext || !navigator.mediaDevices?.getUserMedia) {
    cameraError.value = t('Camera requires HTTPS or localhost. Use a QR image or pass code instead.');
    return;
  }
  try {
    const media = await navigator.mediaDevices.getUserMedia({ video: { facingMode: { ideal: 'environment' }, width: { ideal: 1280 }, height: { ideal: 720 } }, audio: false });
    if (seq !== cameraSeq || !cameraVisible.value || disposed) {
      media.getTracks().forEach(track => track.stop());
      return;
    }
    stream = media;
    if (!video.value) {
      stopCamera();
      return;
    }
    video.value.srcObject = media;
    await video.value.play();
    function tick() {
      if (seq !== cameraSeq || disposed || !cameraVisible.value) return;
      let code = null;
      try {
        const v = video.value;
        if (v?.readyState >= 2) code = decode(v, v.videoWidth, v.videoHeight);
      } catch { /* try the next video frame */ }
      if (code) {
        cameraVisible.value = false;
        stopCamera();
        void submitCode(code, target);
      } else timer = setTimeout(tick, 250);
    }
    tick();
  } catch {
    if (seq === cameraSeq) {
      stopCamera();
      cameraError.value = t('Camera unavailable. Allow camera access or use a QR image.');
    }
  }
}

async function readImage(event) {
  const file = event.target.files?.[0];
  event.target.value = '';
  if (!canScan || !summary.value || !file || !selected.value || busy.value) return;
  const target = selectionSeq;
  if (file.size > 12 * 1024 * 1024 || !file.type.startsWith('image/')) {
    notice(t('Choose a QR image under 12 MB'));
    return;
  }
  const url = URL.createObjectURL(file);
  try {
    const img = new Image();
    img.src = url;
    await img.decode();
    if (disposed || target !== selectionSeq) return;
    const code = decode(img, img.naturalWidth, img.naturalHeight);
    if (!code) {
      receipt.value = null;
      notice(t('No QR code found in image'));
      return;
    }
    await submitCode(code, target);
  } catch {
    if (target === selectionSeq) notice(t('No QR code found in image'));
  } finally {
    URL.revokeObjectURL(url);
  }
}
onMounted(() => {
  const id = Number(route.query.eventId);
  // The roster endpoint authenticates this ID, even when it is not on the current list page.
  if (Number.isSafeInteger(id) && id > 0 && id <= 2147483647) selectEvent({ id });
  void loadEvents();
});
onBeforeUnmount(() => {
  disposed = true;
  stopCamera();
  ++eventSeq;
  ++rosterSeq;
});
</script>
