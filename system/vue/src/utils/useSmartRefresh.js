import { onMounted, onBeforeUnmount } from 'vue';

// Refresh *data*, never window.location.reload(): preserve scroll, filters, and forms.
// Background tabs, open editors and active text inputs are not interrupted.
export function useSmartRefresh(refresh, options = {}) {
  const intervalMs = Math.max(10000, options.intervalMs ?? 30000);
  const enabled = options.enabled ?? (() => true);
  let timer = null;
  let inFlight = false;
  let disposed = false;
  let lastStarted = 0;
  const isEditing = () => {
    const el = document.activeElement;
    return el && el !== document.body && el !== document.documentElement &&
      el.matches?.('input:not([readonly]):not([disabled]), textarea:not([readonly]):not([disabled]), [contenteditable="true"], [role="textbox"]');
  };
  async function tick(fromTimer = false) {
    if (disposed || inFlight || document.hidden || navigator.onLine === false || !enabled())
      return;
    if (options.pauseWhileEditing !== false && isEditing())
      return;
    if (!fromTimer && Date.now() - lastStarted < 8000)
      return;
    lastStarted = Date.now();
    inFlight = true;
    try {
      await refresh();
    }
    catch { /* A temporary network failure keeps existing data visible. */ }
    finally {
      inFlight = false;
    }
  }
  const resume = () => {
    if (!document.hidden)
      void tick();
  };
  onMounted(() => {
    disposed = false;
    // Most pages load immediately on mount. Avoid a second load on the first focus event.
    lastStarted = Date.now();
    timer = window.setInterval(() => {
      void tick(true);
    }, intervalMs + Math.floor(Math.random() * 3000));
    document.addEventListener('visibilitychange', resume);
    window.addEventListener('focus', resume);
    window.addEventListener('online', resume);
  });
  onBeforeUnmount(() => {
    disposed = true;
    if (timer !== null)
      window.clearInterval(timer);
    document.removeEventListener('visibilitychange', resume);
    window.removeEventListener('focus', resume);
    window.removeEventListener('online', resume);
  });
}
