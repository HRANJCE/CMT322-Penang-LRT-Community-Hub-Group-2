import axios from 'axios';
import { ElMessage } from 'element-plus';
import router from '@/router/index.js';
import { language, t, apiMessage } from '@/i18n/index.js';
import { getSessionUser, removeSessionUser } from '@/utils/authSession.js';
import { errorKey, transportErrorKey, safeEndpoint } from '@/utils/requestErrors.js';

const request = axios.create({ baseURL: import.meta.env.VITE_BASE_URL, timeout: 30000 });
const publicPaths = new Set([
  '/login', '/register', '/auth/password-reset/send-code', '/auth/password-reset/verify', '/auth/password-reset/confirm',
  '/lrt/construction/list', '/notice/selectAll', '/notice/selectPage', '/lrt/map/public',
  '/lrt/translation/public', '/lrt/translation/public-pins',
  '/lrt/events/public/list', '/lrt/events/public/translations'
]);

const recentErrors = new Map();

function isSilent(config = {}) {
  return config.silentError || config.silentSessionCheck;
}

function notifyError(message, config, force = false) {
  if ((!force && isSilent(config)) || !message)
    return;

  const now = Date.now();
  for (const [key, time] of recentErrors)
    if (now - time > 5000)
      recentErrors.delete(key);

  if (recentErrors.has(message))
    return;
  recentErrors.set(message, now);
  ElMessage.error(message);
}

function pathOf(config = {}) {
  return String(config.url || '').split(/[?#]/, 1)[0];
}

function isPublic(config = {}) {
  const path = pathOf(config);
  return publicPaths.has(path) || ['/notice/selectById/', '/files/download/',
    '/lrt/construction/detail/', '/lrt/stations/public/', '/lrt/map/public/'].some(prefix => path.startsWith(prefix));
}

function isStaleSession(config = {}) {
  const sentToken = config.headers?.get?.('token') || config.headers?.token;
  return Boolean(sentToken && sentToken !== getSessionUser().token);
}

function expireSession(config = {}) {
  const sentToken = config.headers?.get?.('token') || config.headers?.token;
  if (!sentToken || sentToken !== getSessionUser().token || isPublic(config))
    return false;

  removeSessionUser();
  notifyError(t('Session expired'), config, true);
  if (router.currentRoute.value.path !== '/login')
    void router.replace('/login');
  return true;
}

function report(code, config, errorId) {
  // A stable reference helps match F12 to backend logs without exposing SQL, tokens or input.
  console.warn('[LRT API]', String(config?.method || 'get').toUpperCase(),
    safeEndpoint(config), String(code), errorId || '');
}

function formatEnvelope(res, config) {
  res.code = /^\d{3,4}$/.test(String(res.code)) ? String(res.code) : '500';
  const validId = typeof res.errorId === 'string' && /^[0-9a-f-]{36}$/i.test(res.errorId) ? res.errorId : '';
  res.msg = apiMessage(res.msg, res.code);

  if (res.code !== '200') {
    report(res.code, config, validId);
    if (validId)
      res.msg += ' [' + t('Error reference') + ': ' + validId + ']';
    if (res.code === '401')
      expireSession(config);
  }
  return res;
}

async function readJsonBlob(data) {
  if (!(data instanceof Blob) || !data.type.toLowerCase().includes('json'))
    return data;
  try {
    return JSON.parse(await data.text());
  }
  catch {
    return data;
  }
}

function rejectResponse(message, config, code) {
  notifyError(message, config);
  const error = new Error(message);
  error.code = code;
  error.userMessage = message;
  return Promise.reject(error);
}

request.interceptors.request.use(config => {
  if (config.data instanceof FormData)
    config.headers.delete('Content-Type');
  else if (config.data != null)
    config.headers.set('Content-Type', 'application/json;charset=utf-8');

  config.headers.set('X-Language', language.locale === 'zh' ? 'zh-CN' : language.locale === 'ms' ? 'ms-MY' : 'en-US');
  const user = getSessionUser();
  // Public endpoints and sign-in never carry an old session.
  if (!isPublic(config) && user.token)
    config.headers.set('token', user.token);
  else
    config.headers.delete('token');

  return config;
});

request.interceptors.response.use(async response => {
  const config = response.config;
  if (isStaleSession(config))
    return Promise.reject(new axios.CanceledError('Session changed'));
  let res = response.data;

  if (config.responseType === 'blob') {
    res = await readJsonBlob(res);
    if (isStaleSession(config))
      return Promise.reject(new axios.CanceledError('Session changed'));
    if (res instanceof Blob) {
      if (res.type.toLowerCase().includes('json'))
        return rejectResponse(t('Unexpected server response'), config, 'ERR_RESPONSE_FORMAT');
      return res;
    }

    if (res && typeof res === 'object' && 'code' in res) {
      res = formatEnvelope(res, config);
      if (config.handleJsonBlob)
        return res;

      // Image callers expect binary data, never a JSON error disguised as a Blob.
      return rejectResponse(res.msg, { ...config, silentError: isSilent(config) || res.code === '401' }, res.code);
    }
    return rejectResponse(t('Unexpected server response'), config, 'ERR_RESPONSE_FORMAT');
  }

  if (res && typeof res === 'object' && 'code' in res)
    return formatEnvelope(res, config);

  report('ERR_RESPONSE_FORMAT', config);
  return rejectResponse(t('Unexpected server response'), config, 'ERR_RESPONSE_FORMAT');
}, async error => {
  const config = error.config || {};
  let sameOrigin = false;
  try { sameOrigin = new URL(request.getUri(config), window.location.href).origin === window.location.origin; } catch { }
  const key = transportErrorKey(error, typeof navigator === 'undefined' || navigator.onLine, sameOrigin);
  if (!key)
    return Promise.reject(error);
  if (isStaleSession(config))
    return Promise.reject(new axios.CanceledError('Session changed'));

  const status = error.response?.status;
  const body = await readJsonBlob(error.response?.data);
  if (isStaleSession(config))
    return Promise.reject(new axios.CanceledError('Session changed'));
  let message = t(key);
  let expired = false;

  if (body && typeof body === 'object' && 'code' in body && String(body.code) !== '200') {
    // HTTP error bodies may still contain our normal, localized business envelope.
    const sameSession = !isStaleSession(config) && Boolean(config.headers?.get?.('token') || config.headers?.token);
    message = formatEnvelope(body, config).msg;
    expired = sameSession && String(body.code) === '401' && !getSessionUser().token;
  }
  else if (status === 401 && !isPublic(config)) {
    expired = expireSession(config);
  }

  if (!expired)
    notifyError(message, config);
  report(status || error.code || 'ERR_REQUEST', config);
  error.userMessage = message || t(errorKey(status));
  return Promise.reject(error);
});

export default request;
