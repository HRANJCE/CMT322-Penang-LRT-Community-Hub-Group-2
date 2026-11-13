// OpenFreeMap public tiles + MapLibre GL JS. No API key or local map server.
// Pinned version: avoid introducing an npm install step into this project.
const VERSION = '4.7.1';
const JS_URL = `https://cdn.jsdelivr.net/npm/maplibre-gl@${VERSION}/dist/maplibre-gl.js`;
const CSS_URL = `https://cdn.jsdelivr.net/npm/maplibre-gl@${VERSION}/dist/maplibre-gl.css`;
let pending = null;
export function loadOpenFreeMap() {
  if (typeof window === 'undefined')
    return Promise.reject(new Error('BROWSER_REQUIRED'));
  if (window.maplibregl?.Map)
    return Promise.resolve(window.maplibregl);
  if (pending)
    return pending;
  pending = new Promise((resolve, reject) => {
    if (!document.querySelector('link[data-lrt322-openfreemap]')) {
      const css = document.createElement('link');
      css.rel = 'stylesheet';
      css.href = CSS_URL;
      css.dataset.lrt322Openfreemap = 'true';
      css.onerror = () => {
        css.href = `https://unpkg.com/maplibre-gl@${VERSION}/dist/maplibre-gl.css`;
      };
      document.head.appendChild(css);
    }
    const sources = [JS_URL, `https://unpkg.com/maplibre-gl@${VERSION}/dist/maplibre-gl.js`];
    let attempt = 0;
    const loadNext = () => {
      if (window.maplibregl?.Map) {
        resolve(window.maplibregl);
        return;
      }
      if (attempt >= sources.length) {
        reject(new Error('MAPLIBRE_UNAVAILABLE'));
        return;
      }
      const script = document.createElement('script');
      script.src = sources[attempt++];
      script.async = true;
      script.dataset.lrt322Openfreemap = 'true';
      const timer = window.setTimeout(() => {
        script.remove();
        loadNext();
      }, 15000);
      script.onload = () => {
        window.clearTimeout(timer);
        if (window.maplibregl?.Map)
          resolve(window.maplibregl);
        else
          loadNext();
      };
      script.onerror = () => {
        window.clearTimeout(timer);
        script.remove();
        loadNext();
      };
      document.head.appendChild(script);
    };
    loadNext();
  }).catch(err => {
    pending = null;
    throw err;
  });
  return pending;
}
export const OPENFREEMAP_STYLES = Object.freeze({
  liberty: 'https://tiles.openfreemap.org/styles/liberty',
  bright: 'https://tiles.openfreemap.org/styles/bright',
  positron: 'https://tiles.openfreemap.org/styles/positron',
  dark: 'https://tiles.openfreemap.org/styles/dark'
});
