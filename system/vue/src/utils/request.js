import axios from 'axios'
import { ElMessage } from 'element-plus'
import router from '@/router/index.js'
import { language, t, apiMessage } from '@/i18n/index.js'

const request = axios.create({ baseURL: import.meta.env.VITE_BASE_URL, timeout: 30000 })
request.interceptors.request.use(config => {
  if (config.data instanceof FormData) delete config.headers['Content-Type']
  else config.headers['Content-Type'] = 'application/json;charset=utf-8'
  config.headers['X-Language'] = language.locale === 'zh' ? 'zh-CN' : language.locale === 'ms' ? 'ms-MY' : 'en-US'
  let user = {}; try { user = JSON.parse(localStorage.getItem('xm-user') || '{}') } catch {}
  if (user.token) config.headers.token = user.token
  return config
})
request.interceptors.response.use(response => {
  let res = response.data
  if (response.config.responseType === 'blob') return res
  if (res && typeof res === 'object' && 'code' in res) {
    res.msg = apiMessage(res.msg, res.code)
    if (res.code === '401') {
      localStorage.removeItem('xm-user')
      ElMessage.error(t('Session expired'))
      if (router.currentRoute.value.path !== '/login') router.push('/login')
    }
  }
  return res
}, error => {
  const status = error.response?.status
  ElMessage.error(t(status === 404 ? 'API endpoint not found' : status >= 500 ? 'Server error' : 'Network error'))
  return Promise.reject(error)
})
export default request
