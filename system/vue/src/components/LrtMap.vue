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
  </div>
</template>

<script setup>
import { ref, onMounted, onBeforeUnmount, watch, nextTick } from 'vue';
import { t, enumLabel, content, language } from '@/i18n/index.js';
import { loadOpenFreeMap, OPENFREEMAP_STYLES } from '@/utils/openFreeMapLoader.js';
import { validPoint, lngLat, pointFromLngLat } from '@/utils/mapCoordinates.js';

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
let resizeObserver = null;
let active = true;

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

function popupContent(item) {
  const pane = document.createElement('div');
  pane.className = 'lrt-map-popup';
  const title = document.createElement('b');
  title.textContent = `${t('Case #')}${item.id} · ${props.mode === 'read' ? (item.title ?? '') : content(item, 'title')}`;
  pane.appendChild(title);
  const state = document.createElement('p');
  state.textContent = `${enumLabel(item.category)} · ${enumLabel(item.status)}`;
  pane.appendChild(state);
  const location = document.createElement('small');
  location.textContent = props.mode === 'read' ? (item.location ?? '') : content(item, 'location');
  pane.appendChild(location);
  return pane;
}

function showDetails(marker, item) {
  if (!popup || !map)
    return;
  popup.setDOMContent(popupContent(item)).setLngLat(marker.getLngLat()).addTo(map);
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
    marker.getElement().addEventListener('mouseenter', () => showDetails(marker, item));
    publicMarkers.push(marker);
    publicMarkerLookup.set(String(item.id), marker);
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
    popup = new maplibre.Popup({ closeButton: true, maxWidth: '290px', offset: 20 });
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
  rebuildPins();
  focusPublicMarker();
  if (props.mode === 'read' && map && !validPoint(props.modelValue)) {
    const first = props.markers.find(validPoint);
    if (first)
      map.jumpTo({ center: lngLat(first), zoom: 15 });
  }
}, { deep: true });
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
  resizeObserver?.disconnect();
  popup?.remove();
  clearPins();
  selectedMarker?.remove();
  selectedMarker = null;
  map?.remove();
  map = null;
});
</script>
