import axios from 'axios';
import { ElMessage } from 'element-plus';
import router from '@/router/index.js';
import { language, t, apiMessage } from '@/i18n/index.js';
import { getSessionUser, removeSessionUser } from '@/utils/authSession.js';

const request = axios.create({ baseURL: import.meta.env.VITE_BASE_URL, timeout: 30000 });
request.interceptors.request.use(config => {
  if (config.data instanceof FormData)
    delete config.headers['Content-Type'];
  else
    config.headers['Content-Type'] = 'application/json;charset=utf-8';
  config.headers['X-Language'] = language.locale === 'zh' ? 'zh-CN' : language.locale === 'ms' ? 'ms-MY' : 'en-US';
  const user = getSessionUser();
  // 登录请求不携带旧账号的令牌，避免失败登录影响当前会话。
  if (config.url !== '/login' && user.token)
    config.headers.token = user.token;
  return config;
});
request.interceptors.response.use(async response => {
  let res = response.data;
  if (response.config.responseType === 'blob') {
    // Downloads may return the normal JSON error envelope.
    if (!response.config.handleJsonBlob || !(res instanceof Blob)
      || !res.type.toLowerCase().includes('application/json')) {
      return res;
    }
    try {
      res = JSON.parse(await res.text());
    } catch {
      return res;
    }
  }
  if (res && typeof res === 'object' && 'code' in res) {
    res.msg = apiMessage(res.msg, res.code);
    if (String(res.code) === '401' && response.config.url !== '/login') {
      // 只处理属于当前会话的过期响应；忽略切换账号前的迟到响应。
      const sentToken = response.config.headers?.get?.('token') || response.config.headers?.token;
      if (sentToken && sentToken === getSessionUser().token) {
        removeSessionUser();
        ElMessage.error(t('Session expired'));
        if (router.currentRoute.value.path !== '/login')
          router.push('/login');
      }
    }
  }
  return res;
}, error => {
  const status = error.response?.status;
  if (!error.config?.silentSessionCheck)
    ElMessage.error(t(status === 404 ? 'API endpoint not found' : status >= 500 ? 'Server error' : 'Network error'));
  return Promise.reject(error);
});
export default request;
