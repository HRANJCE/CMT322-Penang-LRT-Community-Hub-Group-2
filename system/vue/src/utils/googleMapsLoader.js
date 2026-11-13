const CALLBACK = '__lrt322GoogleMapsLoaded__';
let loadingPromise = null;
export function loadGoogleMaps(locale = 'en') {
  const requestedLanguage = locale === 'zh' ? 'zh-CN' : locale === 'ms' ? 'ms' : 'en';
  const key = String(import.meta.env.VITE_GOOGLE_MAPS_API_KEY || '').trim();
  if (!key)
    return Promise.reject(new Error('MISSING_GOOGLE_MAPS_KEY'));
  if (window.google?.maps?.importLibrary) {
    const script = document.querySelector('script[data-lrt322-google-maps-language]');
    const loadedLanguage = script?.dataset.lrt322GoogleMapsLanguage;
    if (loadedLanguage && loadedLanguage !== requestedLanguage) {
      // The API was loaded on an earlier route with a different locale.
      // Reload once so that Google's own map labels use the chosen language.
      window.location.reload();
      return Promise.reject(new Error('GOOGLE_MAPS_RELOADING_FOR_LANGUAGE'));
    }
    return Promise.all([
      window.google.maps.importLibrary('maps'),
      window.google.maps.importLibrary('marker')
    ]).then(() => window.google.maps);
  }
  if (loadingPromise)
    return loadingPromise;
  loadingPromise = new Promise((resolve, reject) => {
    let settled = false;
    const script = document.createElement('script');
    script.dataset.lrt322GoogleMapsLanguage = requestedLanguage;
    const timeout = setTimeout(() => finish(new Error('GOOGLE_MAPS_LOAD_TIMEOUT')), 20000);
    function finish(err) {
      if (settled)
        return;
      settled = true;
      clearTimeout(timeout);
      delete window[CALLBACK];
      if (err)
        reject(err);
      else
        resolve(window.google.maps);
    }
    window[CALLBACK] = async () => {
      try {
        if (!window.google?.maps?.importLibrary)
          throw new Error('GOOGLE_MAPS_NOT_AVAILABLE');
        await Promise.all([
          window.google.maps.importLibrary('maps'),
          window.google.maps.importLibrary('marker')
        ]);
        finish();
      }
      catch (err) {
        finish(err);
      }
    };
    const url = new URL('https://maps.googleapis.com/maps/api/js');
    url.searchParams.set('key', key);
    url.searchParams.set('v', 'weekly');
    url.searchParams.set('callback', CALLBACK);
    url.searchParams.set('loading', 'async');
    url.searchParams.set('libraries', 'maps,marker');
    url.searchParams.set('language', requestedLanguage);
    url.searchParams.set('region', 'MY');
    script.async = true;
    script.src = url.toString();
    script.onerror = () => finish(new Error('GOOGLE_MAPS_SCRIPT_ERROR'));
    document.head.appendChild(script);
  }).catch((err) => {
    loadingPromise = null;
    throw err;
  });
  return loadingPromise;
}
