import { ref, watch, onBeforeUnmount } from 'vue';
import { language } from '@/i18n/index.js';
import request from '@/utils/request.js';

// One case-scoped, read-only request; opening a translation only changes component state.
// A pending job is refreshed at a bounded interval while the details are open.
export function useFeedbackTranslations(selected, visible) {
  const snapshot = ref(null);
  let timer;
  let controller;
  let generation = 0;
  function stop() {
    generation++;
    if (timer) clearTimeout(timer);
    timer = undefined;
    controller?.abort();
    controller = undefined;
  }
  async function read(id, locale, gen, count = 0) {
    if (gen !== generation || !visible.value) return;
    if (document.hidden || navigator.onLine === false) {
      timer = setTimeout(() => void read(id, locale, gen, count), 10000);
      return;
    }
    controller = new AbortController();
    let needsPoll = false;
    try {
      const r = await request.get('/lrt/translation/feedback', {
        params: { ids: id, locale, withHistory: true },
        timeout: 10000, silentSessionCheck: true, signal: controller.signal
      });
      if (gen !== generation || id !== selected.value?.id || locale !== language.locale) return;
      if (String(r.code) === '200' && r.data?.[String(id)]) {
        snapshot.value = r.data[String(id)];
        const states = [...Object.values(snapshot.value.fieldStates || {}), ...Object.values(snapshot.value.historyStates || {})];
        needsPoll = states.some(s => ['PENDING', 'RUNNING', 'RETRY'].includes(s));
      } else {
        snapshot.value = { unavailable: true };
        needsPoll = ['500', '503', '504', '429'].includes(String(r.code));
      }
    } catch {
      if (gen !== generation) return;
      if (!snapshot.value || snapshot.value.unavailable) snapshot.value = { unavailable: true };
      needsPoll = true;
    }
    // Stop after a bounded period; reopening the details reads the stored result again.
    if (gen === generation && needsPoll && count < 60)
      timer = setTimeout(() => read(id, locale, gen, count + 1), snapshot.value?.unavailable ? 10000 : 4000);
  }
  watch(() => [visible.value, selected.value?.id, selected.value?.version, language.locale],
    ([open, id, , locale]) => {
      stop();
      snapshot.value = null;
      if (open && id) void read(id, locale, generation);
    }, { immediate: true });
  onBeforeUnmount(stop);

  function entry(kind, key, raw) {
    const data = snapshot.value;
    if (!data) return { state: 'PENDING' };
    if (data.unavailable) return { state: 'FAILED' };
    const originals = kind === 'history' ? data.historyOriginals : data.fieldOriginals;
    // A reply changed while the viewer was open: do not combine old original and new translation.
    if (String(originals?.[key] ?? '') !== String(raw ?? '')) return { state: 'FAILED' };
    const states = kind === 'history' ? data.historyStates : data.fieldStates;
    const texts = kind === 'history' ? data.history : data.fields;
    return { state: states?.[key] || 'FAILED', text: texts?.[key] || '' };
  }
  return { entry };
}

// Only the generated submission event is replaced by a localized status label.
// A real reply can have newStatus=SUBMITTED and must NOT be hidden.
export function isInitialFeedbackHistory(h) {
  return h.actionType === 'SUBMIT' ||
    (h.operatorRole === 'USER' && h.oldStatus == null && h.newStatus === 'SUBMITTED');
}
export function isReplyHistory(h) {
  return !isInitialFeedbackHistory(h) &&
    ['REPLY','STATUS','REQUEST_APPROVAL','APPROVE','REJECT'].includes(h.actionType || 'STATUS');
}
