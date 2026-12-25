import request from '@/utils/request.js';
import { getSessionUser, removeSessionUser } from '@/utils/authSession.js';
import { ElMessage } from 'element-plus';
import { t } from '@/i18n/index.js';

const activityInterval = 10000;
const statusInterval = 15000;
let logoutToken = null;
let started = false;

export function startSessionActivity() {
  if (started)
    return;
  started = true;

  let currentToken = null;
  let pendingActivity = 0;
  let lastActivity = 0;
  let lastStatus = 0;
  let inFlight = false;
  let lastInput = 0;

  function syncToken() {
    const token = getSessionUser().token || null;
    if (token !== currentToken) {
      currentToken = token;
      pendingActivity = 0;
      lastActivity = 0;
      lastStatus = 0;
    }
    return token;
  }

  async function checkSession() {
    const token = syncToken();
    if (!token || inFlight || logoutToken === token || document.hidden || navigator.onLine === false)
      return;
    const now = Date.now();
    // Do not renew a session using an old interaction after sleep or a network delay.
    if (pendingActivity && now - pendingActivity > statusInterval)
      pendingActivity = 0;
    const activity = pendingActivity && now - lastActivity >= activityInterval;
    if (!activity && now - lastStatus < statusInterval)
      return;
    inFlight = true;
    lastStatus = now;
    if (activity) {
      pendingActivity = 0;
      lastActivity = now;
    }
    try {
      if (activity)
        await request.post('/auth/session/activity', null, { silentSessionCheck: true, timeout: 8000 });
      else
        await request.get('/auth/session/status', { silentSessionCheck: true, timeout: 8000 });
    }
    catch { /* Retry the status check, not old user activity. */ }
    finally {
      inFlight = false;
    }
  }

  function onActivity(event) {
    if (!event.isTrusted || document.hidden)
      return;
    const now = Date.now();
    // Pointer movement can fire hundreds of times per second. Only record recent activity.
    if (now - lastInput < 500)
      return;
    lastInput = now;
    if (!syncToken() || logoutToken === currentToken)
      return;
    pendingActivity = now;
  }

  for (const name of ['pointerdown', 'pointermove', 'keydown', 'wheel', 'touchstart'])
    window.addEventListener(name, onActivity, { passive: true });
  document.addEventListener('visibilitychange', () => {
    if (document.hidden)
      pendingActivity = 0;
    else
      void checkSession();
  });
  window.addEventListener('online', () => void checkSession());
  window.setInterval(checkSession, 5000);
  void checkSession();
}

export async function logoutSession() {
  const token = getSessionUser().token;
  if (!token)
    return true;
  if (logoutToken === token)
    return false;
  logoutToken = token;
  try {
    const result = await request.post('/auth/session/logout');
    if (String(result.code) !== '200' && String(result.code) !== '401') {
      ElMessage.error(result.msg || t('Request failed'));
      return false;
    }
    if (getSessionUser().token === token)
      removeSessionUser();
    return !getSessionUser().token;
  }
  catch {
    // Keep the local session so a failed server logout can be retried.
    return false;
  }
  finally {
    if (logoutToken === token)
      logoutToken = null;
  }
}
