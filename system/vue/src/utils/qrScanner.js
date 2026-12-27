import jsQR from 'jsqr';

// Decode locally. Never send a camera frame or arbitrary QR contents to the server.
const yieldFrame = () => new Promise(resolve => setTimeout(resolve, 0));
async function boundedNative(operation, timeout = 1200) {
  let timer;
  try {
    return await Promise.race([operation, new Promise((_, reject) => {
      timer = setTimeout(() => reject(new Error('NativeDetectorTimeout')), timeout);
    })]);
  } finally {
    clearTimeout(timer);
  }
}
const full = (w, h, max) => ({ x: 0, y: 0, w, h, max });
function crop(w, h, fx, fy, fraction, max) {
  const cw = Math.max(1, Math.round(w * fraction));
  const ch = Math.max(1, Math.round(h * fraction));
  return { x: Math.round((w - cw) * fx), y: Math.round((h - ch) * fy), w: cw, h: ch, max };
}

export function scanRegions(w, h, live, attempt = 0) {
  if (live) {
    // Rotate through full view, center and higher-detail overlapping regions.
    // One bounded jsQR pass per frame keeps the preview responsive on phones.
    const regions = [
      full(w, h, 1280), crop(w, h, .5, .5, .72, 1440), full(w, h, 1920),
      crop(w, h, 0, 0, .7, 1440), crop(w, h, 1, 0, .7, 1440),
      crop(w, h, 0, 1, .7, 1440), crop(w, h, 1, 1, .7, 1440)
    ];
    return [regions[attempt % regions.length]];
  }
  const regions = [full(w, h, 1280), full(w, h, 2048), crop(w, h, .5, .5, .65, 1800)];
  for (const y of [0, .5, 1]) {
    for (const x of [0, .5, 1]) regions.push(crop(w, h, x, y, .48, 1600));
  }
  const seen = new Set();
  return regions.filter(r => {
    const key = [r.x, r.y, r.w, r.h, Math.min(r.max, Math.max(r.w, r.h))].join(':');
    if (seen.has(key)) return false;
    seen.add(key);
    return true;
  });
}

export function createQrDecoder({
  createCanvas = () => document.createElement('canvas'),
  NativeDetector = globalThis.BarcodeDetector
} = {}) {
  const canvas = createCanvas();
  const context = canvas.getContext('2d', { willReadFrequently: true });
  let detectorPromise;
  let nativeFailed = false;
  async function nativeDetector() {
    if (nativeFailed || typeof NativeDetector !== 'function') return null;
    if (!detectorPromise) detectorPromise = (async () => {
      try {
        if (typeof NativeDetector.getSupportedFormats === 'function' &&
          !(await boundedNative(NativeDetector.getSupportedFormats())).includes('qr_code')) return null;
        return new NativeDetector({ formats: ['qr_code'] });
      } catch {
        return null; // Native acceleration is optional; jsQR remains available.
      }
    })();
    return detectorPromise;
  }
  async function decode(source, width, height, { live = false, attempt = 0, cancelled = () => false, onProgress = () => {} } = {}) {
    if (!context) throw Object.assign(new Error('Canvas unavailable'), { name: 'CanvasUnavailable' });
    if (!width || !height) throw Object.assign(new Error('No readable pixels'), { name: 'NoReadablePixels' });
    const detector = await nativeDetector();
    if (cancelled()) return null;
    if (detector && !nativeFailed) {
      try {
        const results = await boundedNative(detector.detect(source));
        if (cancelled()) return null;
        if (results.length > 1) return { multiple: true, engine: 'BarcodeDetector' };
        if (results.length === 1 && typeof results[0].rawValue === 'string' && results[0].rawValue.length)
          return { raw: results[0].rawValue, engine: 'BarcodeDetector' };
      } catch {
        // Some implementations reject particular image/video sources.
        // Continue with software decoding, not a false "no QR" result.
        nativeFailed = true;
      }
    }
    const regions = scanRegions(width, height, live, attempt);
    for (let index = 0; index < regions.length; index++) {
      if (cancelled()) return null;
      const r = regions[index];
      const scale = Math.min(1, r.max / Math.max(r.w, r.h));
      canvas.width = Math.max(1, Math.round(r.w * scale));
      canvas.height = Math.max(1, Math.round(r.h * scale));
      context.drawImage(source, r.x, r.y, r.w, r.h, 0, 0, canvas.width, canvas.height);
      const pixels = context.getImageData(0, 0, canvas.width, canvas.height);
      const qr = jsQR(pixels.data, pixels.width, pixels.height, { inversionAttempts: 'attemptBoth' });
      onProgress(index + 1, regions.length);
      if (qr) {
        const binary = !qr.data && qr.binaryData?.length
          ? qr.binaryData.map(byte => byte.toString(16).padStart(2, '0')).join(' ') : '';
        return { raw: qr.data || '', binary, engine: 'jsQR' };
      }
      if (!live && index < regions.length - 1) await yieldFrame();
    }
    return null;
  }
  return { decode };
}
