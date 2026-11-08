import { reactive, computed, watch } from 'vue'
import en from 'element-plus/es/locale/lang/en'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import ms from 'element-plus/es/locale/lang/ms'
import messages from './messages.json'

const KEY = 'lrt322-language'
const valid = ['en', 'zh', 'ms']
const stored = (() => { try { return localStorage.getItem(KEY) } catch { return null } })()
export const language = reactive({ locale: valid.includes(stored) ? stored : 'en' })
const malay = {
  ...ms,
  el: {
    ...ms.el,
    breadcrumb: { ...ms.el.breadcrumb, label: 'Laluan navigasi' },
    messagebox: { ...ms.el.messagebox, confirm: 'Sahkan', cancel: 'Batal', error: 'Masukan tidak sah' },
    table: { ...ms.el.table, confirmFilter: 'Sahkan', resetFilter: 'Tetapkan semula', selectAllLabel:'Pilih semua baris',
      selectRowLabel:'Pilih baris ini',expandRowLabel:'Kembangkan baris ini',collapseRowLabel:'Tutup baris ini',
      sortLabel:'Susun mengikut {column}',filterLabel:'Tapis mengikut {column}' },
    tag: { ...ms.el.tag, close:'Tutup label ini' },
    tour: { ...ms.el.tour, close:'Tutup panduan ini' },
    popconfirm: { ...ms.el.popconfirm, cancelButtonText:'Tidak' },
    image: { ...ms.el.image, error:'Gagal' },
    dropdown: { ...ms.el.dropdown, toggleDropdown:'Tukar pilihan' },
    inputOTP: { ...ms.el.inputOTP, groupLabel:'Input kata laluan sekali guna', defaultLabel:'Masukkan aksara {index}' }
  }
}
export const elementLocale = computed(() => ({ en, zh: zhCn, ms: malay })[language.locale])

export function setLanguage(next) {
  if (!valid.includes(next) || next === language.locale) return

  // Google Maps JS API selects the native map-label language when its script loads.
  // A 2D Google map cannot switch its built-in labels by changing Vue text alone.
  const visibleGoogleMap = typeof document !== 'undefined' &&
    !!document.querySelector('.lrt-map-shell')
  if (visibleGoogleMap && typeof window !== 'undefined') {
    window.dispatchEvent(new Event('lrt322:before-map-locale-reload'))
  }

  language.locale = next
  try { localStorage.setItem(KEY, next) } catch {}
  if (visibleGoogleMap) window.location.reload()
}
export function t(key, args = {}) {
  // No silent English fallback on Chinese/Malay pages.
  let value = messages[key]?.[language.locale]
  if (value == null) value = language.locale === 'en' ? String(key) : ({zh:'该语言版本暂不可用',ms:'Terjemahan belum tersedia'}[language.locale])
  return value.replace(/\{(\w+)\}/g, (_, name) => String(args[name] ?? ''))
}

const enums = {
  ADMIN: 'Administrator', STAFF: 'Staff', USER: 'User', RESIDENT: 'Resident', COMMUTER: 'Commuter', BUSINESS: 'Business owner',
  LANE_RESTRICTION: 'Lane restriction', ROAD_CLOSURE: 'Road closure', PEDESTRIAN_ACCESS: 'Pedestrian access', GENERAL: 'General',
  ROAD_ACCESS: 'Road access / traffic', PEDESTRIAN: 'Pedestrian access', NOISE: 'Construction noise', BUSINESS_ACCESS: 'Business premises access', SAFETY: 'Safety concern', OTHER: 'Other',
  PLANNED: 'Planned', ONGOING: 'Ongoing', COMPLETED: 'Completed',
  SUBMITTED: 'Case submitted', UNDER_REVIEW: 'Under review', IN_PROGRESS: 'In progress', RESOLVED: 'Resolved', CLOSED: 'Closed'
}
export const enumLabel = (key) => key == null ? '' : t(enums[String(key)] || 'Other')
export function displayName(account) {
  if (!account) return ''
  const name = String(account.name || account.username || '')
  if (account.role === 'ADMIN' && (name === '管理员' || name === 'Administrator' || name === 'admin')) return t('Administrator')
  // Names are user-provided. Don't assume their language or alter identities.
  return name
}

// Database content is NOT machine-translated. Only a version explicitly authored
// for the selected locale is shown; otherwise a locale-specific placeholder appears.
export function content(row, field) {
  if (!row) return ''
  const loc = language.locale
  if (['title', 'details', 'zone', 'roadName', 'alternateRoute', 'content'].includes(field) &&
       ('titleZh' in row || 'contentZh' in row || 'titleMs' in row || 'contentMs' in row)) {
    const suffix = loc === 'zh' ? 'Zh' : 'Ms'
    const raw = loc === 'en' ? row[field] : row[field + suffix]
    if (!raw || (loc !== 'zh' && /[\u3400-\u9fff]/.test(String(raw)))) return t('Translation unavailable')
    return String(raw)
  }
  const raw = row[field]
  if (raw == null || raw === '') return ''
  const authored = row[field === 'staffReply' ? 'replyLang' : 'contentLang'] || row.noteLang || 'en'
  if (authored !== loc) return t(field === 'staffReply' ? 'Response unavailable' : 'Translation unavailable')
  if (loc !== 'zh' && /[\u3400-\u9fff]/.test(String(raw))) return t('Translation unavailable')
  return String(raw)
}

const apiMessages = {
  'Please sign in first': 'Session expired', 'Invalid or expired session': 'Session expired',
  'Administrator permission required':'Request failed','Please use a community account':'Please log in as a community user',
  'Community account required':'Please log in as a community user',
  'Please complete valid feedback details':'Request failed', 'Invalid construction ID':'Request failed',
  'Construction item not found':'Request failed', 'Feedback not found':'Request failed',
  'Not your feedback':'Request failed','Select status and provide a response':'Please provide a reply',
  'Invalid type or status':'Request failed','Text is too long':'Request failed',
  'End time must follow start time':'Request failed','Invalid date time':'Request failed',
  '请求成功':'Request successful', '系统异常':'Server error',
  '操作成功':'Operation successful', '保存成功':'Saved successfully',
}
export function apiMessage(msg, code) {
  if (code === '200') return t('Request successful')
  const raw = String(msg || '')
  const matched = apiMessages[raw] || (raw.startsWith('Missing field:') || raw === 'Missing id' ? 'Request failed' : null)
  if (matched) return t(matched)
  // Avoid returning untranslated server strings, stack traces, etc. to the UI.
  return t('Request failed')
}

const htmlLang = { en:'en', zh:'zh-CN', ms:'ms' }
watch(() => language.locale, (loc) => {
  if (typeof document !== 'undefined') {
    document.documentElement.lang = htmlLang[loc]
    document.title = t('LRT Community Hub')
  }
}, { immediate: true })
