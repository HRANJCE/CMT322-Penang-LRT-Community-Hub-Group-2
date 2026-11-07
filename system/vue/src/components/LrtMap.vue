<template>
  <div class="lrt-map-shell" :class="{ 'lrt-map-expanded': expanded, 'lrt-map-compact': compact }">
    <div class="lrt-map-toolbar">
      <div class="lrt-map-title">
        <span class="lrt-map-pulse"></span>
        <span>{{ t('Interactive community map') }}</span>
        <small v-if="mode === 'browse'">{{ t('Published reports') }}: {{ markers.length }}</small>
      </div>
      <div class="lrt-map-buttons">
        <button v-if="!loading && !error && mode !== 'read'" type="button" class="lrt-map-tool lrt-traffic-tool"
          :class="{ 'traffic-active': trafficOn }"
          :title="trafficOn ? t('Hide traffic') : t('Show traffic')"
          :aria-label="trafficOn ? t('Hide traffic') : t('Show traffic')"
          @click="toggleTraffic">{{ trafficOn ? t('Hide traffic') : t('Show traffic') }}</button>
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
      :aria-label="t('Interactive community map')"></div>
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
import { ref, onMounted, onBeforeUnmount, watch, nextTick } from 'vue'
import { t, enumLabel, content, language } from '@/i18n/index.js'
import { loadGoogleMaps } from '@/utils/googleMapsLoader.js'

const props = defineProps({
  mode: { type: String, default: 'browse' },
  markers: { type: Array, default: () => [] },
  modelValue: { type: Object, default: null },
  height: { type: String, default: '285px' },
  compact: { type: Boolean, default: false }
})
const emit = defineEmits(['update:modelValue', 'report'])
const mapEl = ref(null)
const expanded = ref(false)
const loading = ref(true)
const error = ref('')
const trafficOn = ref(false)
const PENANG = { lat: 5.366, lng: 100.300 }
const MAP_LOCALE_SNAPSHOT = 'lrt322-map-native-language-snapshot'

function saveMapForLanguageChange() {
  if (!map || !active) return
  const center = map.getCenter()
  try {
    sessionStorage.setItem(MAP_LOCALE_SNAPSHOT, JSON.stringify({
      path: window.location.pathname,
      mode: props.mode,
      savedAt: Date.now(),
      center: center ? { lat: center.lat(), lng: center.lng() } : PENANG,
      zoom: map.getZoom(),
      selected: validPoint(props.modelValue) ? { ...coords(props.modelValue) } : null,
      expanded: expanded.value,
      traffic: trafficOn.value
    }))
  } catch {}
}

function restoreMapAfterLanguageChange() {
  try {
    const raw = sessionStorage.getItem(MAP_LOCALE_SNAPSHOT)
    if (!raw) return null
    sessionStorage.removeItem(MAP_LOCALE_SNAPSHOT)
    const state = JSON.parse(raw)
    if (state.path !== window.location.pathname || state.mode !== props.mode ||
        Date.now() - state.savedAt > 120000 ||
        !validPoint({ latitude: state.center?.lat, longitude: state.center?.lng })) return null
    return state
  } catch { return null }
}

let googleMaps = null
let map = null
let selectedMarker = null
let publicMarkers = []
let trafficLayer = null
let popup = null
let resizeObserver = null
let active = true

function validPoint(point) {
  if (!point || point.latitude === '' || point.longitude === '' ||
    point.latitude == null || point.longitude == null) return false
  const lat = Number(point.latitude), lng = Number(point.longitude)
  return Number.isFinite(lat) && Number.isFinite(lng) && Math.abs(lat) <= 90 && Math.abs(lng) <= 180
}
function coords(point) {
  return { lat: Number(point.latitude), lng: Number(point.longitude) }
}
function pointText(point) {
  return `${Number(point.latitude).toFixed(5)}, ${Number(point.longitude).toFixed(5)}`
}
function pickFromPosition(position) {
  if (!position) return null
  const lat = typeof position.lat === 'function' ? position.lat() : Number(position.lat)
  const lng = typeof position.lng === 'function' ? position.lng() : Number(position.lng)
  return validPoint({ latitude: lat, longitude: lng })
    ? { latitude: Number(lat.toFixed(7)), longitude: Number(lng.toFixed(7)) }
    : null
}
function centerPenang() {
  if (map) { map.panTo(PENANG); map.setZoom(12) }
}
function toggleExpanded() {
  expanded.value = !expanded.value
  nextTick(() => {
    if (!map) return
    googleMaps.event.trigger(map, 'resize')
  })
}
function toggleTraffic() {
  if (!map || !trafficLayer) return
  trafficOn.value = !trafficOn.value
  trafficLayer.setMap(trafficOn.value ? map : null)
}
function pinElement(color, glyph = '') {
  return new googleMaps.marker.PinElement({
    background: color, borderColor: '#ffffff', glyphColor: '#ffffff',
    ...(glyph ? { glyphText: glyph } : {}), scale: 1.12
  })
}
function popupContent(item) {
  const pane = document.createElement('div')
  pane.className = 'lrt-map-popup'
  const title = document.createElement('b')
  title.textContent = `${t('Case #')}${item.id} · ${content(item, 'title')}`
  pane.appendChild(title)
  const state = document.createElement('p')
  state.textContent = `${enumLabel(item.category)} · ${enumLabel(item.status)}`
  pane.appendChild(state)
  const location = document.createElement('small')
  location.textContent = content(item, 'location')
  pane.appendChild(location)
  return pane
}
function showDetails(marker, item) {
  if (!popup || !map) return
  popup.setContent(popupContent(item))
  popup.open({ map, anchor: marker, shouldFocus: false })
}
function clearPins() {
  if (popup) popup.close()
  for (const marker of publicMarkers) marker.map = null
  publicMarkers = []
}
function rebuildPins() {
  if (!map || !googleMaps?.marker?.AdvancedMarkerElement) return
  clearPins()
  for (const item of props.markers) {
    if (!validPoint(item)) continue
    const done = item.status === 'RESOLVED' || item.status === 'CLOSED'
    const marker = new googleMaps.marker.AdvancedMarkerElement({
      map, position: coords(item), gmpClickable: true,
      title: `${t('Case #')}${item.id}`
    })
    marker.appendChild(pinElement(done ? '#148f72' : '#e87435'))
    marker.addEventListener('gmp-click', () => showDetails(marker, item))
    marker.addEventListener('mouseenter', () => showDetails(marker, item))
    publicMarkers.push(marker)
  }
}
function drawSelected() {
  if (!map || !googleMaps?.marker?.AdvancedMarkerElement) return
  if (!validPoint(props.modelValue)) {
    if (selectedMarker) { selectedMarker.map = null; selectedMarker = null }
    return
  }
  if (selectedMarker) {
    selectedMarker.position = coords(props.modelValue)
    return
  }
  selectedMarker = new googleMaps.marker.AdvancedMarkerElement({
    map,
    position: coords(props.modelValue),
    gmpDraggable: props.mode !== 'read',
    title: t('Selected coordinates'),
    zIndex: 1000
  })
  selectedMarker.appendChild(pinElement('#176fa2', '●'))
  if (props.mode !== 'read') {
    selectedMarker.addEventListener('gmp-dragend', () => {
      const point = pickFromPosition(selectedMarker.position)
      if (point) emit('update:modelValue', point)
    })
  }
}
async function init() {
  try {
    googleMaps = await loadGoogleMaps(language.locale)
    if (!active || !mapEl.value) return
    const saved = restoreMapAfterLanguageChange()
    if (saved) {
      expanded.value = !!saved.expanded
      trafficOn.value = !!saved.traffic
      if (!validPoint(props.modelValue) && validPoint({
        latitude: saved.selected?.lat, longitude: saved.selected?.lng
      }) && props.mode !== 'read') {
        emit('update:modelValue', {
          latitude: saved.selected.lat, longitude: saved.selected.lng
        })
        await nextTick()
      }
    }
    map = new googleMaps.Map(mapEl.value, {
      center: saved?.center || PENANG, zoom: saved?.zoom ?? 12, mapId: 'DEMO_MAP_ID',
      zoomControl: true, mapTypeControl: false, streetViewControl: false,
      fullscreenControl: false, scaleControl: true, clickableIcons: false,
      gestureHandling: 'greedy', controlSize: 30
    })
    popup = new googleMaps.InfoWindow({ maxWidth: 290, disableAutoPan: false })
    trafficLayer = new googleMaps.TrafficLayer()
    if (trafficOn.value) trafficLayer.setMap(map)
    if (props.mode !== 'read') {
      map.addListener('click', event => {
        const point = pickFromPosition(event.latLng)
        if (point) emit('update:modelValue', point)
      })
    }
    rebuildPins()
    drawSelected()
    if (!saved && validPoint(props.modelValue)) {
      map.setCenter(coords(props.modelValue)); map.setZoom(15)
    } else if (!saved && props.mode === 'read') {
      const first = props.markers.find(validPoint)
      if (first) { map.setCenter(coords(first)); map.setZoom(15) }
    }
    if (typeof ResizeObserver !== 'undefined') {
      resizeObserver = new ResizeObserver(() => {
        if (map) googleMaps.event.trigger(map, 'resize')
      })
      resizeObserver.observe(mapEl.value)
    }
    loading.value = false
  } catch (err) {
    if (!active) return
    loading.value = false
    error.value = err?.message === 'MISSING_GOOGLE_MAPS_KEY'
      ? t('Google Maps key not configured')
      : t('Google Maps unavailable. Check your key and network.')
  }
}
watch(() => props.markers, () => {
  rebuildPins()
  if (props.mode === 'read' && map && !validPoint(props.modelValue)) {
    const first = props.markers.find(validPoint)
    if (first) { map.setCenter(coords(first)); map.setZoom(15) }
  }
}, { deep: true })
watch(() => props.modelValue, drawSelected, { deep: true })
watch(() => language.locale, () => {
  if (map) rebuildPins()
  if (selectedMarker) selectedMarker.title = t('Selected coordinates')
  if (error.value) error.value = import.meta.env.VITE_GOOGLE_MAPS_API_KEY
    ? t('Google Maps unavailable. Check your key and network.')
    : t('Google Maps key not configured')
})
onMounted(() => {
  window.addEventListener('lrt322:before-map-locale-reload', saveMapForLanguageChange)
  init()
})
onBeforeUnmount(() => {
  window.removeEventListener('lrt322:before-map-locale-reload', saveMapForLanguageChange)
  active = false
  resizeObserver?.disconnect()
  popup?.close()
  clearPins()
  if (selectedMarker) selectedMarker.map = null
  if (trafficLayer) trafficLayer.setMap(null)
  if (map && googleMaps?.event) googleMaps.event.clearInstanceListeners(map)
  selectedMarker = null
  map = null
})
</script>

<style scoped>
.lrt-map-shell{position:relative;border-radius:18px;overflow:hidden;background:#e9f3f7;border:1px solid #d7e6ee;box-shadow:0 15px 45px rgba(7,36,58,.15);isolation:isolate;color:#1a3450}
.lrt-map-toolbar{height:47px;padding:0 13px;background:#fff;display:flex;align-items:center;justify-content:space-between;gap:8px;position:relative;z-index:2}
.lrt-map-title{min-width:0;display:flex;align-items:center;gap:7px;font-size:12px;font-weight:750}
.lrt-map-title small{color:#7290a3;font-size:10px;white-space:nowrap}
.lrt-map-pulse{display:inline-block;width:7px;height:7px;border-radius:50%;background:#0e99b1;flex:none}
.lrt-map-buttons{display:flex;gap:6px}
.lrt-map-tool{border:1px solid #d9e3eb;background:white;border-radius:7px;min-width:29px;height:29px;padding:0 7px;font-size:18px;cursor:pointer;color:#14587d;display:flex;align-items:center;justify-content:center}
.lrt-map-tool:hover{background:#ebf7fd}
.lrt-traffic-tool{font-size:11px;font-weight:600;white-space:nowrap}
.lrt-traffic-tool.traffic-active{background:#167d99;color:white;border-color:#167d99}
.lrt-map-canvas{width:100%;min-height:180px;z-index:1;background:#dde9ef}
.lrt-map-message{position:absolute;inset:47px 0 0;z-index:3;display:flex;align-items:center;justify-content:center;background:#eaf2f6ec;color:#56728b;padding:22px;text-align:center;font-size:13px}
.lrt-map-bottom{position:absolute;bottom:17px;left:50%;transform:translateX(-50%);z-index:2;max-width:96%;border-radius:30px;padding:8px 11px;box-shadow:0 5px 22px #1f405055;background:#fff;display:flex;align-items:center;gap:9px;color:#3a6076;font-size:11px;white-space:nowrap}
.lrt-map-bottom button{border:0;border-radius:22px;padding:6px 10px;background:#126f9d;color:white;cursor:pointer;font-size:11px}
.lrt-map-expanded{position:fixed!important;inset:3vh 3vw!important;z-index:4000!important;border-radius:17px!important;overflow:hidden}
.lrt-map-expanded .lrt-map-toolbar{border-radius:17px 17px 0 0}
.lrt-map-expanded .lrt-map-canvas{height:calc(100% - 47px)!important;border-radius:0 0 17px 17px}
:deep(.lrt-map-popup b){font-size:12px;line-height:1.4;display:block}
:deep(.lrt-map-popup p){font-size:11px;margin:6px 0!important;color:#406175!important}
:deep(.lrt-map-popup small){font-size:10px;color:#667e8b}
@media(max-width:720px){.lrt-map-title small{display:none}.lrt-map-expanded{inset:2vh 2vw!important}.lrt-map-bottom{font-size:10px;white-space:normal}}
</style>
