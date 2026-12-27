<template>
  <div class="lrt-map-shell" :class="{ 'lrt-map-expanded': expanded, 'lrt-map-compact': compact }">
    <div class="lrt-map-toolbar">
      <div class="lrt-map-title">
        <span class="lrt-map-pulse">
        </span>
        <span>{{ t('Interactive community map') }}</span>
        <small v-if="mode === 'browse'">{{ t('Published reports') }}: {{ markers.length }}</small>
      </div>
      <div class="lrt-map-buttons">
        <select v-model="styleName" class="lrt-map-style" :aria-label="t('Map style')" :title="t('Map style')">
          <option value="liberty">{{ t('Map style: Liberty') }}</option>
          <option value="bright">{{ t('Map style: Bright') }}</option>
          <option value="positron">{{ t('Map style: Positron') }}</option>
          <option value="dark">{{ t('Map style: Dark') }}</option>
        </select>
        <button type="button" class="lrt-map-tool" :title="t('Center on Penang')"
          :aria-label="t('Center on Penang')" @click="centerPenang">◎</button>
        <button type="button" class="lrt-map-tool"
          :title="expanded ? t('Close expanded map') : t('Expand map')"
          :aria-label="expanded ? t('Close expanded map') : t('Expand map')"
          @click="toggleExpanded">{{ expanded ? '↙' : '⤢' }}</button>
      </div>
    </div>
    <div ref="mapEl" class="lrt-map-canvas"
      :style="{ height: expanded ? 'calc(100% - 47px)' : height }"
      :aria-label="t('Interactive community map')">
    </div>
    <div v-if="loading || error" class="lrt-map-message">{{ error || t('Loading map') }}</div>
    <div class="lrt-map-bottom" v-if="!loading && !error && mode !== 'read'">
      <span v-if="validPoint(modelValue)">{{ pointText(modelValue) }}</span>
      <span v-else>{{ t('Click the map to place a pin') }}</span>
      <button v-if="validPoint(modelValue) && mode === 'browse'" type="button"
        @click="$emit('report', modelValue)">{{ t('Report here') }}</button>
      <button v-if="validPoint(modelValue) && mode === 'pick'" type="button"
        @click="$emit('update:modelValue', null)">{{ t('Remove pin') }}</button>
    </div>
    <PublicMapCaseDialog v-if="mode === 'browse'" v-model="fullCaseVisible" :item="fullCaseItem"
      :detail="fullCaseData" :state="fullCaseState" @retry="loadFullCase()" />
  </div>
</template>

<script setup>
import { ref, onMounted, onBeforeUnmount, watch, nextTick } from 'vue';
import { t, enumLabel, content, language } from '@/i18n/index.js';
import { loadOpenFreeMap, OPENFREEMAP_STYLES } from '@/utils/openFreeMapLoader.js';
import { validPoint, lngLat, pointFromLngLat } from '@/utils/mapCoordinates.js';
import request from '@/utils/request.js';
import { publicMapPopup } from '@/utils/publicMapPopup.js';
import PublicMapCaseDialog from '@/components/PublicMapCaseDialog.vue';

const props = defineProps({
  mode: { type: String, default: 'browse' },
  markers: { type: Array, default: () => [] },
  modelValue: { type: Object, default: null },
  height: { type: String, default: '285px' },
  compact: { type: Boolean, default: false },
  focusMarkerId: { type: [Number, String], default: null }
});
const emit = defineEmits(['update:modelValue', 'report']);
const mapEl = ref(null);
const expanded = ref(false);
const loading = ref(true);
const error = ref('');
const styleName = ref('liberty');
const PENANG = { latitude: 5.366, longitude: 100.300 };
const MAP_SESSION_KEY = 'lrt322-openfreemap-style';
let maplibre = null;
let map = null;
let selectedMarker = null;
let publicMarkers = [];
let publicMarkerLookup = new Map();
let popup = null;
let openMarkerId = null;
let detailSequence = 0;
let resizeObserver = null;
let active = true;
const fullCaseVisible = ref(false);
const fullCaseItem = ref(null);
const fullCaseData = ref(null);
const fullCaseState = ref('summary');
let fullCaseSequence = 0;
let fullCaseController = null;

function openFullCase(item) {
  fullCaseItem.value = item;
  fullCaseData.value = null;
  fullCaseVisible.value = true;
  void loadFullCase();
}

async function loadFullCase() {
  const id = Number(fullCaseItem.value?.id);
  const sequence = ++fullCaseSequence;
  fullCaseController?.abort();
  fullCaseController = null;
  if (!id || !fullCaseVisible.value || !Number(fullCaseItem.value?.detailsPublished)) {
    fullCaseData.value = null;
    fullCaseState.value = fullCaseItem.value?.detailsPublished == null ? 'incompatible' : 'summary';
    return;
  }
  const controller = new AbortController();
  fullCaseController = controller;
  if (!fullCaseData.value) fullCaseState.value = 'loading';
  try {
    const r = await request.get(`/lrt/map/public/${id}/timeline`, {silentError: true, signal: controller.signal});
    if (sequence !== fullCaseSequence || !fullCaseVisible.value || !active) return;
    if (r.code === '200' && r.data) {
      fullCaseData.value = r.data;
      fullCaseState.value = 'ready';
    } else {
      fullCaseData.value = null;
      fullCaseState.value = String(r.code) === '404' ? 'summary' : 'error';
    }
  } catch {
    if (sequence !== fullCaseSequence || !fullCaseVisible.value || !active) return;
    fullCaseData.value = null;
    fullCaseState.value = 'error';
  }
}

watch(fullCaseVisible, shown => {
  if (!shown) {
    fullCaseSequence++;
    fullCaseController?.abort();
    fullCaseData.value = null;
    fullCaseItem.value = null;
  }
});

function pointText(point) {
  return `${Number(point.latitude).toFixed(5)}, ${Number(point.longitude).toFixed(5)}`;
}

function centerPenang() {
  map?.flyTo({ center: lngLat(PENANG), zoom: 12 });
}

function toggleExpanded() {
  expanded.value = !expanded.value;
  nextTick(() => map?.resize());
}

function pinElement(color, selected = false) {
  const pin = document.createElement('div');
  pin.className = selected ? 'lrt-selected-pin' : 'lrt-public-pin';
  pin.style.backgroundColor = color;
  pin.style.width = selected ? '21px' : '18px';
  pin.style.height = selected ? '21px' : '18px';
  pin.style.border = '3px solid white';
  pin.style.borderRadius = '50% 50% 50% 0';
  pin.style.transform = 'rotate(-45deg)';
  pin.style.boxShadow = '0 2px 8px #18394b77';
  pin.style.cursor = selected ? 'grab' : 'pointer';
  return pin;
}

function showDetails(marker, item) {
  if (!popup || !map) return;
  const sequence = ++detailSequence;
  const id = String(item.id);
  openMarkerId = id;
  const label = field => {
    if (props.mode === 'read') return item[field] ?? '';
    // Keep original text visible while public title/location translation is pending.
    return item.__translations?.[language.locale]?.[field] || item[field] || content(item, field) || '';
  };
  const set = (detail, state) => {
    if (sequence !== detailSequence || openMarkerId !== id || !active) return;
    const pane = publicMapPopup(item, {
      t, enumLabel, label, detail, state, browse: props.mode === 'browse',
      imageUrl: attachmentId => request.getUri({ url: `/files/public-map/${Number(item.id)}/${Number(attachmentId)}` }),
      retry: () => showDetails(marker, item),
      more: () => openFullCase(item)
    });
    popup.setDOMContent(pane).setLngLat(marker.getLngLat());
    if (!popup.isOpen()) popup.addTo(map);
  };
  if (props.mode !== 'browse' || !Number(item.detailsPublished)) {
    set(null, props.mode === 'browse' && item.detailsPublished == null ? 'incompatible' : 'summary');
    return;
  }
  set(null, 'loading');
  request.get(`/lrt/map/public/${Number(item.id)}`, { silentError: true })
    .then(r => r.code === '200' && r.data ? set(r.data, 'ready') : set(null, 'error'))
    .catch(() => set(null, 'error'));
}

function clearPins() {
  popup?.remove();
  for (const marker of publicMarkers)
    marker.remove();
  publicMarkers = [];
  publicMarkerLookup.clear();
}

function rebuildPins() {
  if (!map || !maplibre)
    return;
  const previousOpen = openMarkerId;
  clearPins();
  for (const item of props.markers) {
    if (!validPoint(item))
      continue;
    const done = item.status === 'RESOLVED' || item.status === 'CLOSED';
    const marker = new maplibre.Marker({ element: pinElement(done ? '#148f72' : '#e87435'), anchor: 'bottom' })
      .setLngLat(lngLat(item)).addTo(map);
    marker.getElement().title = `${t('Case #')}${item.id}`;
    marker.getElement().addEventListener('click', ev => {
      ev.stopPropagation();
      showDetails(marker, item);
    });
    marker.getElement().tabIndex = 0;
    marker.getElement().setAttribute('role', 'button');
    marker.getElement().setAttribute('aria-label', marker.getElement().title);
    marker.getElement().addEventListener('keydown', ev => {
      if (ev.key === 'Enter' || ev.key === ' ') {
        ev.preventDefault();
        ev.stopPropagation();
        showDetails(marker, item);
      }
    });
    publicMarkers.push(marker);
    publicMarkerLookup.set(String(item.id), marker);
  }
  if (previousOpen != null) {
    const item = props.markers.find(entry => String(entry.id) === previousOpen);
    const marker = publicMarkerLookup.get(previousOpen);
    if (item && marker) showDetails(marker, item);
  }
}

function focusPublicMarker() {
  if (!map || props.focusMarkerId == null) {
    return;
  }

  const item = props.markers.find(entry => String(entry.id) === String(props.focusMarkerId));
  const marker = publicMarkerLookup.get(String(props.focusMarkerId));
  if (!item || !validPoint(item) || !marker) {
    return;
  }

  map.flyTo({ center: lngLat(item), zoom: 15 });
  showDetails(marker, item);
}

function drawSelected() {
  if (!map || !maplibre)
    return;
  if (!validPoint(props.modelValue)) {
    selectedMarker?.remove();
    selectedMarker = null;
    return;
  }
  if (selectedMarker) {
    selectedMarker.setLngLat(lngLat(props.modelValue));
    return;
  }
  selectedMarker = new maplibre.Marker({
    element: pinElement('#176fa2', true),
    anchor: 'bottom', draggable: props.mode !== 'read'
  }).setLngLat(lngLat(props.modelValue)).addTo(map);
  selectedMarker.getElement().title = t('Selected coordinates');
  if (props.mode !== 'read') {
    selectedMarker.on('dragend', () => {
      const point = pointFromLngLat(selectedMarker.getLngLat());
      if (point)
        emit('update:modelValue', point);
    });
  }
}

async function init() {
  try {
    maplibre = await loadOpenFreeMap();
    if (!active || !mapEl.value)
      return;
    try {
      const stored = localStorage.getItem(MAP_SESSION_KEY);
      if (OPENFREEMAP_STYLES[stored])
        styleName.value = stored;
    }
    catch { }
    map = new maplibre.Map({
      container: mapEl.value,
      style: OPENFREEMAP_STYLES[styleName.value],
      center: lngLat(PENANG), zoom: 12,
      attributionControl: true, dragRotate: false, pitchWithRotate: false
    });
    map.addControl(new maplibre.NavigationControl({ showCompass: false }), 'bottom-right');
    popup = new maplibre.Popup({ closeButton: true, closeOnClick: false, maxWidth: 'min(380px, 82vw)', offset: 20 });
    popup.on('close', () => { openMarkerId = null; detailSequence++; });
    map.on('error', event => {
      // Network errors can also be transient tile errors; only show a blocking error
      // if the base style never finished loading.
      if (loading.value && active)
        error.value = t('Map could not load. Check connection.');
      console.warn('OpenFreeMap:', event?.error || event);
    });
    map.once('load', () => {
      if (!active)
        return;
      loading.value = false;
      error.value = '';
      rebuildPins();
      drawSelected();
      focusPublicMarker();
      if (validPoint(props.modelValue)) {
        map.jumpTo({ center: lngLat(props.modelValue), zoom: 15 });
      }
      else if (props.mode === 'read') {
        const first = props.markers.find(validPoint);
        if (first)
          map.jumpTo({ center: lngLat(first), zoom: 15 });
      }
      map.resize();
    });
    if (props.mode !== 'read') {
      map.on('click', event => {
        popup?.remove();
        const point = pointFromLngLat(event.lngLat);
        if (point)
          emit('update:modelValue', point);
      });
    }
    if (typeof ResizeObserver !== 'undefined') {
      resizeObserver = new ResizeObserver(() => map?.resize());
      resizeObserver.observe(mapEl.value);
    }
  }
  catch (err) {
    if (!active)
      return;
    loading.value = false;
    error.value = t('Map could not load. Check connection.');
    console.error('OpenFreeMap initialization failed:', err);
  }
}
watch(styleName, next => {
  if (!OPENFREEMAP_STYLES[next])
    return;
  try {
    localStorage.setItem(MAP_SESSION_KEY, next);
  }
  catch { }
  if (map)
    map.setStyle(OPENFREEMAP_STYLES[next]);
  // MapLibre markers are DOM overlays and remain at their coordinates after setStyle.
});
watch(() => props.markers, () => {
  if (fullCaseVisible.value) {
    const next = props.markers.find(row => String(row.id) === String(fullCaseItem.value?.id));
    if (!next) fullCaseVisible.value = false;
    else { fullCaseItem.value = next; void loadFullCase(); }
  }
  const focusedWasPresent = publicMarkerLookup.has(String(props.focusMarkerId));
  rebuildPins();
  if (!focusedWasPresent && props.focusMarkerId != null) focusPublicMarker();
  if (props.mode === 'read' && map && !validPoint(props.modelValue)) {
    const first = props.markers.find(validPoint);
    if (first)
      map.jumpTo({ center: lngLat(first), zoom: 15 });
  }
});
watch(() => props.modelValue, drawSelected, { deep: true });
watch(() => props.focusMarkerId, focusPublicMarker);
watch(() => language.locale, () => {
  rebuildPins();
  if (selectedMarker)
    selectedMarker.getElement().title = t('Selected coordinates');
  if (error.value)
    error.value = t('Map could not load. Check connection.');
});
onMounted(init);
onBeforeUnmount(() => {
  active = false;
  fullCaseSequence++;
  fullCaseController?.abort();
  resizeObserver?.disconnect();
  popup?.remove();
  clearPins();
  selectedMarker?.remove();
  selectedMarker = null;
  map?.remove();
  map = null;
});
</script>
