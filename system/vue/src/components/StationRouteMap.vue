<template>
  <Teleport to="body" :disabled="!expanded">
    <div
      v-if="expanded"
      class="station-route-backdrop"
      aria-hidden="true"
      @click="closeExpanded"
    ></div>

    <section
      ref="routePanel"
      class="station-route-widget"
      :class="{ 'station-route-expanded': expanded }"
      :role="expanded ? 'dialog' : undefined"
      :aria-modal="expanded ? 'true' : undefined"
      :aria-label="expanded ? t('Construction Overview Map') : undefined"
      @keydown.esc.stop="closeExpanded"
    >
      <div v-if="expanded" class="station-route-expanded-heading">
        <strong>{{ t('Construction Overview Map') }}</strong>
        <span>{{ t('Choose a station on the diagram to view details and feedback. Zoom or scroll to explore.') }}</span>
      </div>

      <div class="station-route-toolbar">
        <el-select
          :model-value="selectedCode || ''"
          :placeholder="t('Choose a station')"
          filterable
          class="station-route-select"
          @change="selectStation"
        >
          <el-option
            v-for="station in mutiaraStations"
            :key="station.code"
            :value="station.code"
            :label="`${station.code} · ${stationName(station, language.locale)}`"
          />
        </el-select>

        <div class="station-zoom-actions">
          <el-button
            :aria-label="t('Zoom out')"
            :disabled="zoom <= 1"
            @click="setZoom(-0.25)"
          >
            −
          </el-button>
          <span>{{ Math.round(zoom * 100) }}%</span>
          <el-button
            :aria-label="t('Zoom in')"
            :disabled="zoom >= 2.5"
            @click="setZoom(0.25)"
          >
            +
          </el-button>
          <el-button
            class="station-route-expand-button"
            :title="t(expanded ? 'Close expanded map' : 'Expand map')"
            :aria-label="t(expanded ? 'Close expanded map' : 'Expand map')"
            @click="toggleExpanded"
          >
            <el-icon>
              <Close v-if="expanded" />
              <FullScreen v-else />
            </el-icon>
          </el-button>
        </div>
      </div>

      <div
        class="station-route-viewport"
        :aria-label="t('Station route diagram')"
      >
        <div
          class="station-route-canvas"
          :style="{ width: `${zoom * 100}%` }"
        >
          <img
            :src="diagram"
            class="station-route-art"
            :alt="t('Station route diagram')"
            draggable="false"
          />

          <button
            v-for="station in mutiaraStations"
            :key="station.code"
            type="button"
            class="station-route-point"
            :class="{ 'is-selected': selectedCode === station.code }"
            :style="{
              left: `${station.x / 1600 * 100}%`,
              top: `${station.y / 862 * 100}%`
            }"
            :title="`${station.code} · ${stationName(station, language.locale)}`"
            :aria-label="`${t('View station details')} ${station.code} ${stationName(station, language.locale)}`"
            @click="selectStation(station.code)"
          >
            <span class="station-route-point-dot"></span>
          </button>
        </div>
      </div>

      <p class="station-route-hint">
        {{ t('Choose a station on the diagram to view details and feedback. Zoom or scroll to explore.') }}
      </p>
    </section>
  </Teleport>
</template>

<script setup>
import { nextTick, onBeforeUnmount, ref, watch } from 'vue';
import { Close, FullScreen } from '@element-plus/icons-vue';
import { t, language } from '@/i18n/index.js';
import { mutiaraStations, stationName } from '@/data/mutiaraStations.js';
import diagram from '@/assets/mutiara-station-diagram.jpg';

const props = defineProps({
  selectedCode: {
    type: String,
    default: ''
  }
});

const emit = defineEmits(['select']);
const zoom = ref(1);
const expanded = ref(false);
const routePanel = ref(null);

function selectStation(code) {
  emit('select', code);
}

function setZoom(delta) {
  zoom.value = Math.max(1, Math.min(2.5, zoom.value + delta));
}

function toggleExpanded() {
  expanded.value = !expanded.value;

  if (expanded.value) {
    void nextTick(() => {
      routePanel.value?.querySelector('.station-route-expand-button')?.focus();
    });
  }
}

function closeExpanded() {
  if (expanded.value) {
    expanded.value = false;
  }
}

watch(expanded, value => {
  document.body.classList.toggle('station-route-modal-open', value);
});

onBeforeUnmount(() => {
  document.body.classList.remove('station-route-modal-open');
});
</script>
