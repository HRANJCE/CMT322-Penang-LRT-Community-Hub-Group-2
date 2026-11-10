<template>
  <div class="lrt-map-shell" :class="{ 'lrt-map-expanded': expanded, 'lrt-map-compact': compact }">
    <div class="lrt-map-toolbar">
      <div class="lrt-map-title">
        <span class="lrt-map-pulse"></span>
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
import { loadOpenFreeMap, OPENFREEMAP_STYLES } from '@/utils/openFreeMapLoader.js'
import { validPoint, lngLat, pointFromLngLat } from '@/utils/mapCoordinates.js'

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
const styleName = ref('liberty')
const PENANG = { latitude: 5.366, longitude: 100.300 }
const MAP_SESSION_KEY = 'lrt322-openfreemap-style'

let maplibre = null
let map = null
let selectedMarker = null
let publicMarkers = []
let popup = null
let resizeObserver = null
let active = true

function pointText(point) {
  return `${Number(point.latitude).toFixed(5)}, ${Number(point.longitude).toFixed(5)}`
}
function centerPenang() {
  map?.flyTo({ center: lngLat(PENANG), zoom: 12 })
}
function toggleExpanded() {
  expanded.value = !expanded.value
  nextTick(() => map?.resize())
}
function pinElement(color, selected = false) {
  const pin = document.createElement('div')
  pin.className = selected ? 'lrt-selected-pin' : 'lrt-public-pin'
  pin.style.backgroundColor = color
  pin.style.width = selected ? '21px' : '18px'
  pin.style.height = selected ? '21px' : '18px'
  pin.style.border = '3px solid white'
  pin.style.borderRadius = '50% 50% 50% 0'
  pin.style.transform = 'rotate(-45deg)'
  pin.style.boxShadow = '0 2px 8px #18394b77'
  pin.style.cursor = selected ? 'grab' : 'pointer'
  return pin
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
  popup.setDOMContent(popupContent(item)).setLngLat(marker.getLngLat()).addTo(map)
}
function clearPins() {
  popup?.remove()
  for (const marker of publicMarkers) marker.remove()
  publicMarkers = []
}
function rebuildPins() {
  if (!map || !maplibre) return
  clearPins()
  for (const item of props.markers) {
    if (!validPoint(item)) continue
    const done = item.status === 'RESOLVED' || item.status === 'CLOSED'
    const marker = new maplibre.Marker({ element: pinElement(done ? '#148f72' : '#e87435'), anchor: 'bottom' })
      .setLngLat(lngLat(item)).addTo(map)
    marker.getElement().title = `${t('Case #')}${item.id}`
    marker.getElement().addEventListener('click', ev => { ev.stopPropagation(); showDetails(marker, item) })
    marker.getElement().addEventListener('mouseenter', () => showDetails(marker, item))
    publicMarkers.push(marker)
  }
}
function drawSelected() {
  if (!map || !maplibre) return
  if (!validPoint(props.modelValue)) {
    selectedMarker?.remove()
    selectedMarker = null
    return
  }
  if (selectedMarker) {
    selectedMarker.setLngLat(lngLat(props.modelValue))
    return
  }
  selectedMarker = new maplibre.Marker({
    element: pinElement('#176fa2', true),
    anchor: 'bottom', draggable: props.mode !== 'read'
  }).setLngLat(lngLat(props.modelValue)).addTo(map)
  selectedMarker.getElement().title = t('Selected coordinates')
  if (props.mode !== 'read') {
    selectedMarker.on('dragend', () => {
      const point = pointFromLngLat(selectedMarker.getLngLat())
      if (point) emit('update:modelValue', point)
    })
  }
}
async function init() {
  try {
    maplibre = await loadOpenFreeMap()
    if (!active || !mapEl.value) return
    try {
      const stored = localStorage.getItem(MAP_SESSION_KEY)
      if (OPENFREEMAP_STYLES[stored]) styleName.value = stored
    } catch {}
    map = new maplibre.Map({
      container: mapEl.value,
      style: OPENFREEMAP_STYLES[styleName.value],
      center: lngLat(PENANG), zoom: 12,
      attributionControl: true, dragRotate: false, pitchWithRotate: false
    })
    map.addControl(new maplibre.NavigationControl({ showCompass: false }), 'bottom-right')
    popup = new maplibre.Popup({ closeButton: true, maxWidth: '290px', offset: 20 })
    map.on('error', event => {
      // Network errors can also be transient tile errors; only show a blocking error
      // if the base style never finished loading.
      if (loading.value && active) error.value = t('Map could not load. Check connection.')
      console.warn('OpenFreeMap:', event?.error || event)
    })
    map.once('load', () => {
      if (!active) return
      loading.value = false
      error.value = ''
      rebuildPins()
      drawSelected()
      if (validPoint(props.modelValue)) {
        map.jumpTo({ center: lngLat(props.modelValue), zoom: 15 })
      } else if (props.mode === 'read') {
        const first = props.markers.find(validPoint)
        if (first) map.jumpTo({ center: lngLat(first), zoom: 15 })
      }
      map.resize()
    })
    if (props.mode !== 'read') {
      map.on('click', event => {
        const point = pointFromLngLat(event.lngLat)
        if (point) emit('update:modelValue', point)
      })
    }
    if (typeof ResizeObserver !== 'undefined') {
      resizeObserver = new ResizeObserver(() => map?.resize())
      resizeObserver.observe(mapEl.value)
    }
  } catch (err) {
    if (!active) return
    loading.value = false
    error.value = t('Map could not load. Check connection.')
    console.error('OpenFreeMap initialization failed:', err)
  }
}
watch(styleName, next => {
  if (!OPENFREEMAP_STYLES[next]) return
  try { localStorage.setItem(MAP_SESSION_KEY, next) } catch {}
  if (map) map.setStyle(OPENFREEMAP_STYLES[next])
  // MapLibre markers are DOM overlays and remain at their coordinates after setStyle.
})
watch(() => props.markers, () => {
  rebuildPins()
  if (props.mode === 'read' && map && !validPoint(props.modelValue)) {
    const first = props.markers.find(validPoint)
    if (first) map.jumpTo({ center: lngLat(first), zoom: 15 })
  }
}, { deep: true })
watch(() => props.modelValue, drawSelected, { deep: true })
watch(() => language.locale, () => {
  rebuildPins()
  if (selectedMarker) selectedMarker.getElement().title = t('Selected coordinates')
  if (error.value) error.value = t('Map could not load. Check connection.')
})
onMounted(init)
onBeforeUnmount(() => {
  active = false
  resizeObserver?.disconnect()
  popup?.remove()
  clearPins()
  selectedMarker?.remove()
  selectedMarker = null
  map?.remove()
  map = null
})
</script>

<style scoped>
.lrt-map-shell{position:relative;border-radius:18px;overflow:hidden;background:#e9f3f7;border:1px solid #d7e6ee;box-shadow:0 15px 45px rgba(7,36,58,.15);isolation:isolate;color:#1a3450}
.lrt-map-toolbar{height:47px;padding:0 13px;background:#fff;display:flex;align-items:center;justify-content:space-between;gap:8px;position:relative;z-index:2}
.lrt-map-title{min-width:0;display:flex;align-items:center;gap:7px;font-size:12px;font-weight:750}
.lrt-map-title small{color:#7290a3;font-size:10px;white-space:nowrap}
.lrt-map-pulse{display:inline-block;width:7px;height:7px;border-radius:50%;background:#0e99b1;flex:none}
.lrt-map-buttons{display:flex;gap:6px;align-items:center}
.lrt-map-style{font-size:11px;padding:4px 7px;max-width:118px;border:1px solid #d9e3eb;background:#fff;border-radius:7px;color:#14587d;height:29px;cursor:pointer}
.lrt-map-tool{border:1px solid #d9e3eb;background:white;border-radius:7px;min-width:29px;height:29px;padding:0 7px;font-size:18px;cursor:pointer;color:#14587d;display:flex;align-items:center;justify-content:center}
.lrt-map-tool:hover{background:#ebf7fd}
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
@media(max-width:720px){.lrt-map-title small{display:none}.lrt-map-style{max-width:88px}.lrt-map-expanded{inset:2vh 2vw!important}.lrt-map-bottom{font-size:10px;white-space:normal}}
</style>
