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
          :disabled="busy" @click="selectEvent(event)">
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
        <el-button v-if="canScan && summary" type="primary" :disabled="busy || imageBusy" @click="openScanner">{{ t('Scan QR code') }}</el-button>
        <el-button v-if="canScan && summary" :disabled="busy || imageBusy" @click="openPhotoPicker">{{ t('Scan QR image') }}</el-button>
        <input v-if="canScan && summary" ref="imagePicker" type="file" accept="image/*" hidden @change="readImage" />
        <el-button @click="loadRoster">{{ t('Refresh') }}</el-button>
      </div>
      <form v-if="canScan && summary" class="attendance-controls" @submit.prevent="submitManual">
        <el-input v-model="manualCode" maxlength="73" :placeholder="t('Enter personal pass code')" autocomplete="off" />
        <el-button native-type="submit" type="primary" :disabled="busy || imageBusy || !manualCode.trim()">{{ t('Check in') }}</el-button>
      </form>
      <el-alert v-if="scanNotice" :title="scanNotice" :type="noticeType" :closable="false" show-icon />
      <AttendanceQrResult :result="scanResult" />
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
      <p>{{ t('Point the camera at a QR code. Keep the whole code in view.') }}</p>
      <video v-show="cameraActive" ref="video" class="attendance-video" autoplay muted playsinline />
      <p v-if="cameraStarting" role="status">{{ t('Requesting camera access…') }}</p>
      <p v-if="cameraActive" role="status">{{ t('Scanning live') }} · {{ cameraFrames }} {{ t('frames analysed') }} · {{ cameraResolution }}</p>
      <p v-if="cameraActive && cameraFrames > 0 && !scanResult">{{ t('No QR decoded yet. Move closer, hold steady and avoid reflections.') }}</p>
      <AttendanceQrResult :result="scanResult" />
      <el-alert v-if="cameraError" :title="cameraError" type="warning" :closable="false" />
      <div class="attendance-controls">
        <el-button type="primary" :disabled="cameraStarting" @click="startCamera">{{ t(cameraActive ? 'Restart camera' : 'Enable camera') }}</el-button>
        <el-button @click="openPhotoPicker">{{ t('Scan QR image') }}</el-button>
        <el-button @click="cameraVisible = false">{{ t('Close') }}</el-button>
      </div>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, onMounted, onBeforeUnmount } from 'vue';
import { useRoute } from 'vue-router';
import { getSessionUser } from '@/utils/authSession.js';
import { createQrDecoder } from '@/utils/qrScanner.js';
import AttendanceQrResult from '@/components/AttendanceQrResult.vue';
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
const scanResult = ref(null);
const imageBusy = ref(false);
const cameraFrames = ref(0);
const cameraResolution = ref('');
let imageSeq = 0;
const cameraStarting = ref(false);
const cameraActive = ref(false);
let photoSelection = null;
let stream = null;
let timer = null;
let cameraSeq = 0;
let eventSeq = 0;
let rosterSeq = 0;
let selectionSeq = 0;
let disposed = false;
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
  if (busy.value || selected.value?.id === event.id) return;
  ++selectionSeq;
  ++rosterSeq;
  photoSelection = null;
  ++imageSeq;
  imageBusy.value = false;
  scanResult.value = null;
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
      // Keep the last successful roster if a refresh fails.
      return;
    }
    roster.value = res.data.list;
    summary.value = res.data.summary;
    if (res.data.event) selected.value = { ...selected.value, ...res.data.event };
  } catch {
    if (seq === rosterSeq) {
      rosterError.value = t('Unable to load attendance');
      // Keep the last successful roster if a refresh fails.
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
    notice(t('Invalid pass format. Expected LRT-PASS followed by 64 lowercase hexadecimal characters.'));
    return;
  }
  const eventId = selected.value.id;
  const seq = selectionSeq;
  busy.value = true;
  scanNotice.value = '';
  receipt.value = null;
  try {
    notice(t('Valid pass format. Verifying attendance with the server…'), 'info');
    const res = await request.post(`/lrt/events/attendance/check-in/${eventId}`, { passCode: code }, { silentError: true });
    if (seq !== selectionSeq || disposed) return;
    if (res.code !== '200') {
      notice(t('Server rejected check-in:') + ' ' + (res.msg || res.code), 'error');
      return;
    }
    receipt.value = res.data;
    notice(t(res.data.alreadyCheckedIn ? 'Already checked in' : 'Check-in successful'), res.data.alreadyCheckedIn ? 'warning' : 'success');
    manualCode.value = '';
    rosterPage.value = 1;
    await loadRoster();
  } catch (error) {
    if (seq === selectionSeq && !disposed) notice(t('Check-in could not be confirmed:') + ' ' + (error?.userMessage || t('Unable to check in')), 'error');
  } finally {
    busy.value = false;
  }
}

function submitManual() {
  scanResult.value = null;
  void submitCode(manualCode.value.trim());
}

function stopCamera() {
  ++cameraSeq;
  cameraActive.value = false;
  cameraStarting.value = false;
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

function liveCameraAvailable() {
  return window.isSecureContext && typeof navigator.mediaDevices?.getUserMedia === 'function';
}

function resetScanResult() {
  scanResult.value = null;
  scanNotice.value = '';
  receipt.value = null;
}

function openScanner() {
  if (!canScan || !summary.value || busy.value || imageBusy.value || disposed) return;
  resetScanResult();
  cameraError.value = '';
  // Always open the LIVE scanner; never silently substitute a photo picker.
  cameraVisible.value = true;
}

function openPhotoPicker() {
  if (!canScan || !summary.value || !selected.value || busy.value || imageBusy.value || disposed) return;
  const input = imagePicker.value;
  if (!input) return;
  photoSelection = selectionSeq;
  cameraVisible.value = false;
  stopCamera();
  input.value = '';
  input.click();
}

function handleDecoded(result, source, target) {
  if (disposed || target !== selectionSeq || !result) return;
  const valid = !result.multiple && isValidEventPassCode(result.raw);
  const previous = scanResult.value;
  if (previous?.raw === result.raw && previous?.binary === result.binary &&
      previous?.multiple === result.multiple && previous?.source === source) return;
  scanResult.value = { ...result, source, valid };
  if (result.multiple) {
    notice(t('Show only one QR code at a time. No check-in was submitted.'));
    return;
  }
  if (!valid) {
    notice(t('Decoded correctly, but not an LRT event pass. No check-in was submitted.'), 'info');
    // Keep the live camera running for the next QR; arbitrary text never goes to the API.
    return;
  }
  if (!summary.value || busy.value) {
    notice(t('Refresh the attendance roster before checking in.'), 'warning');
    return;
  }
  if (source === 'camera') {
    cameraVisible.value = false;
    stopCamera();
  }
  manualCode.value = result.raw;
  void submitCode(result.raw, target);
}

function pauseCameraWhenHidden() {
  if (!cameraVisible.value) return;
  stopCamera();
  cameraError.value = t('Camera paused because the page left the foreground. Enable the camera to continue.');
}

function visibilityChanged() {
  if (document.hidden) pauseCameraWhenHidden();
}

async function startCamera() {
  if (!canScan || !summary.value || !cameraVisible.value || busy.value || imageBusy.value || cameraStarting.value) return;
  if (document.hidden) return;
  stopCamera();
  resetScanResult();
  cameraError.value = '';
  cameraFrames.value = 0;
  cameraResolution.value = '';
  const seq = cameraSeq;
  const target = selectionSeq;
  const cancelled = () => seq !== cameraSeq || disposed || !cameraVisible.value || target !== selectionSeq;
  if (!liveCameraAvailable()) {
    cameraError.value = t(window.isSecureContext
      ? 'This browser does not provide live camera access. Open the page in a supported browser.'
      : 'Browser blocked live camera on this HTTP address. Open the secure HTTPS site to allow camera access.');
    return;
  }
  function fail(message) {
    if (cancelled()) return;
    stopCamera();
    cameraError.value = message;
  }
  try {
    cameraStarting.value = true;
    const media = await navigator.mediaDevices.getUserMedia({
      video: { facingMode: { ideal: 'environment' }, width: { ideal: 1920 }, height: { ideal: 1080 } },
      audio: false
    });
    if (cancelled()) {
      media.getTracks().forEach(track => track.stop());
      return;
    }
    stream = media;
    const v = video.value;
    if (!v) {
      fail(t('Camera preview could not start. Close the scanner and retry.'));
      return;
    }
    media.getVideoTracks().forEach(track => track.addEventListener('ended', () => {
      fail(t('Camera stream ended. Restart the camera.'));
    }, { once: true }));
    v.srcObject = media;
    cameraActive.value = true;
    cameraStarting.value = false;
    // Start playing; a stalled preview is reported separately from a decoding failure.
    Promise.resolve(v.play()).catch(() => fail(t('Camera preview could not start. Close the scanner and retry.')));
    const decoder = createQrDecoder();
    let lastFrameAt = Date.now();
    let lastVideoTime = -1;
    async function tick() {
      if (cancelled()) return;
      if (v.readyState >= 2 && v.videoWidth && v.videoHeight && v.currentTime !== lastVideoTime) {
        lastFrameAt = Date.now();
        lastVideoTime = v.currentTime;
        cameraResolution.value = `${v.videoWidth} × ${v.videoHeight}`;
        try {
          const result = await decoder.decode(v, v.videoWidth, v.videoHeight, {
            live: true, attempt: cameraFrames.value, cancelled
          });
          if (cancelled()) return;
          cameraFrames.value++;
          if (result) handleDecoded(result, 'camera', target);
        } catch (error) {
          fail(t('Camera frame processing failed:') + ' ' + (error?.name || 'Error'));
          return;
        }
      } else if (Date.now() - lastFrameAt > 8000) {
        fail(t('Camera opened but no new video frames arrived. Restart it or close other camera apps.'));
        return;
      }
      if (!cancelled()) timer = setTimeout(tick, 180);
    }
    void tick();
  } catch (error) {
    if (cancelled()) return;
    let message;
    if (error?.name === 'NotAllowedError' || error?.name === 'SecurityError') {
      message = t('Camera access denied. Allow camera access in browser site permissions, then try again.');
    } else if (error?.name === 'NotFoundError' || error?.name === 'OverconstrainedError') {
      message = t('No compatible camera detected. Check the device camera and retry.');
    } else if (error?.name === 'NotReadableError' || error?.name === 'AbortError') {
      message = t('Camera is busy or could not start. Close other camera apps and retry.');
    } else {
      message = t('Camera could not start:') + ' ' + (error?.name || 'Error');
    }
    fail(message);
  }
}

function loadQrImage(url) {
  return new Promise((resolve, reject) => {
    const img = new Image();
    img.onload = () => resolve(img);
    img.onerror = () => reject(new Error('ImageLoadError'));
    img.src = url;
  });
}

async function readImage(event) {
  const file = event.target.files?.[0];
  event.target.value = '';
  const target = photoSelection;
  photoSelection = null;
  if (!canScan || !summary.value || !file || !selected.value || busy.value || imageBusy.value || disposed || target !== selectionSeq) return;
  resetScanResult();
  if (file.size > 25 * 1024 * 1024) {
    notice(t('Image exceeds 25 MB. Choose a smaller image.'));
    return;
  }
  if (file.type && !file.type.startsWith('image/')) {
    notice(t('Selected file is not an image. Choose a PNG or JPEG image.'));
    return;
  }
  const seq = ++imageSeq;
  const cancelled = () => disposed || seq !== imageSeq || target !== selectionSeq;
  imageBusy.value = true;
  notice(t('Reading image…'), 'info');
  const url = URL.createObjectURL(file);
  try {
    let img;
    try {
      img = await loadQrImage(url);
    } catch {
      if (!cancelled()) notice(t('Image could not be opened. Format may be unsupported or the file damaged. Try PNG or JPEG.'), 'error');
      return;
    }
    if (cancelled()) return;
    const w = img.naturalWidth, h = img.naturalHeight;
    if (!w || !h || w * h > 50_000_000) {
      notice(t('Image dimensions are unsupported or exceed 50 megapixels.'));
      return;
    }
    notice(t('Analysing image') + ` ${w} × ${h}…`, 'info');
    const result = await createQrDecoder().decode(img, w, h, {
      cancelled,
      onProgress: (done, total) => {
        if (!cancelled()) notice(t('Analysing image') + ` ${w} × ${h} · ${done}/${total}`, 'info');
      }
    });
    if (cancelled()) return;
    if (result) handleDecoded(result, 'image', target);
    else notice(t('Image loaded, but no readable QR was decoded after full-image and detailed region scans. Use a sharp image with the complete QR and its border.') + ` (${w} × ${h})`);
  } catch (error) {
    if (!cancelled()) notice(t('QR image processing failed:') + ' ' + (error?.name || 'Error'), 'error');
  } finally {
    URL.revokeObjectURL(url);
    if (seq === imageSeq) imageBusy.value = false;
  }
}
onMounted(() => {
  document.addEventListener('visibilitychange', visibilityChanged);
  window.addEventListener('pagehide', pauseCameraWhenHidden);
  const id = Number(route.query.eventId);
  // The roster endpoint authenticates this ID, even when it is not on the current list page.
  if (Number.isSafeInteger(id) && id > 0 && id <= 2147483647) selectEvent({ id });
  void loadEvents();
});
onBeforeUnmount(() => {
  document.removeEventListener('visibilitychange', visibilityChanged);
  window.removeEventListener('pagehide', pauseCameraWhenHidden);
  disposed = true;
  ++imageSeq;
  stopCamera();
  ++eventSeq;
  ++rosterSeq;
});
</script>
