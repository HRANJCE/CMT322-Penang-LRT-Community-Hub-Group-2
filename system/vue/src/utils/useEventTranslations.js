import { computed, ref, watch, onScopeDispose } from 'vue';
import { language } from '@/i18n/index.js';
import request from '@/utils/request.js';

const fields = ['title', 'venue', 'description'];
const idOf = row => Number(row?.eventId ?? row?.id);
const raw = (row, field) => String(row?.[field] ?? '');
const hasLetters = value => /\p{L}/u.test(value);

// Read only. The backend worker generates and saves translations independently of navigation.
export function useEventTranslations(getRows) {
  const snapshot = ref({});
  const failed = ref(false);
  const waiting = ref(false);
  let generation = 0;
  let timer = null;
  let controller = null;
  const rows = computed(() => (getRows() || []).filter(row => Number.isSafeInteger(idOf(row)) && idOf(row) > 0));
  const signature = computed(() => JSON.stringify(rows.value.map(row =>
    [idOf(row), ...fields.map(field => raw(row, field))])));

  function stop() {
    ++generation;
    if (timer !== null) clearTimeout(timer);
    timer = null;
    controller?.abort();
    controller = null;
  }

  function entry(row, field) {
    const value = snapshot.value[idOf(row)]?.[field];
    return value?.original === raw(row, field) ? value : null;
  }

  function eventText(row, field) {
    const value = entry(row, field);
    return value?.state === 'READY' && typeof value.text === 'string' && value.text.trim()
      ? value.text : raw(row, field);
  }

  function translationState(row) {
    const visible = fields.filter(field => hasLetters(raw(row, field)));
    if (!visible.length) return '';
    if (failed.value) return 'failed';
    const entries = visible.map(field => entry(row, field));
    if (entries.some(value => !value)) return waiting.value ? 'pending' : 'failed';
    if (entries.some(value => ['PENDING','RUNNING','RETRY'].includes(value?.state))) return 'pending';
    if (entries.some(value => ['SKIPPED','FAILED'].includes(value?.state))) return 'failed';
    return '';
  }

  async function read(current, locale, attempt = 0, failures = 0) {
    if (current !== generation) return;
    if (document.hidden || navigator.onLine === false) {
      timer = setTimeout(() => void read(current, locale, attempt, failures), 10000);
      return;
    }
    const ids = [...new Set(rows.value.filter(row => fields.some(field => hasLetters(raw(row, field)))).map(idOf))];
    if (!ids.length) {
      waiting.value = false;
      return;
    }
    controller = new AbortController();
    const signal = controller.signal;
    const result = {};
    try {
      // No upload of original text or pass data; only public event IDs and target locale.
      for (let i = 0; i < ids.length; i += 20) {
        const response = await request.get('/lrt/events/public/translations', {
          params: { eventIds: ids.slice(i, i + 20).join(','), locale },
          signal, timeout: 10000, silentSessionCheck: true
        });
        if (current !== generation || locale !== language.locale) return;
        if (response.code !== '200' || !response.data || typeof response.data !== 'object')
          throw new Error('Event translations unavailable');
        Object.assign(result, response.data);
      }
      if (current !== generation || locale !== language.locale) return;
      snapshot.value = result;
      failed.value = false;
      waiting.value = false;
      // Poll only if this page has missing translations currently being generated.
      // Stop when complete, failed, or when the page is left; never hits the upstream translator.
      if (rows.value.some(row => translationState(row) === 'pending')) {
        if (attempt < 36) {
          timer = setTimeout(() => void read(current, locale, attempt + 1), attempt < 5 ? 3000 : 10000);
        } else failed.value = true; // allow a fresh read on refresh rather than polling forever
      }
    } catch {
      if (current !== generation || signal.aborted) return;
      waiting.value = false;
      failed.value = true;
      if (failures < 3)
        timer = setTimeout(() => void read(current, locale, attempt, failures + 1), 10000 * (failures + 1));
    }
  }

  watch([signature, () => language.locale], () => {
    stop();
    snapshot.value = {};
    waiting.value = true;
    failed.value = false;
    void read(generation, language.locale);
  }, { immediate: true });

  onScopeDispose(stop);
  return { eventText, translationState };
}
