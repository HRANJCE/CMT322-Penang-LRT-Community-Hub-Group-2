import { reactive, computed, watch } from 'vue';
import en from 'element-plus/es/locale/lang/en';
import zhCn from 'element-plus/es/locale/lang/zh-cn';
import ms from 'element-plus/es/locale/lang/ms';
import messages from './messages.json';
import { errorKey } from '@/utils/requestErrors.js';

const KEY = 'lrt322-language';
const valid = ['en', 'zh', 'ms'];
const stored = (() => {
  try {
    return localStorage.getItem(KEY);
  }
  catch {
    return null;
  }
})();
export const language = reactive({ locale: valid.includes(stored) ? stored : 'en' });
const malay = {
  ...ms,
  el: {
    ...ms.el,
    breadcrumb: { ...ms.el.breadcrumb, label: 'Laluan navigasi' },
    messagebox: { ...ms.el.messagebox, confirm: 'Sahkan', cancel: 'Batal', error: 'Masukan tidak sah' },
    table: {
      ...ms.el.table, confirmFilter: 'Sahkan', resetFilter: 'Tetapkan semula', selectAllLabel: 'Pilih semua baris',
      selectRowLabel: 'Pilih baris ini', expandRowLabel: 'Kembangkan baris ini', collapseRowLabel: 'Tutup baris ini',
      sortLabel: 'Susun mengikut {column}', filterLabel: 'Tapis mengikut {column}'
    },
    tag: { ...ms.el.tag, close: 'Tutup label ini' },
    tour: { ...ms.el.tour, close: 'Tutup panduan ini' },
    popconfirm: { ...ms.el.popconfirm, cancelButtonText: 'Tidak' },
    image: { ...ms.el.image, error: 'Gagal' },
    dropdown: { ...ms.el.dropdown, toggleDropdown: 'Tukar pilihan' },
    inputOTP: { ...ms.el.inputOTP, groupLabel: 'Input kata laluan sekali guna', defaultLabel: 'Masukkan aksara {index}' }
  }
};
export const elementLocale = computed(() => ({ en, zh: zhCn, ms: malay })[language.locale]);
export function setLanguage(next) {
  if (!valid.includes(next) || next === language.locale)
    return;
  // OpenFreeMap uses a persistent MapLibre map; switching UI language does not
  // reload the page or discard an unsaved feedback pin.
  language.locale = next;
  try {
    localStorage.setItem(KEY, next);
  }
  catch { }
}
export function t(key, args = {}) {
  // No silent English fallback on Chinese/Malay pages.
  let value = messages[key]?.[language.locale];
  if (value == null)
    value = language.locale === 'en' ? String(key) : '';
  return value.replace(/\{(\w+)\}/g, (_, name) => String(args[name] ?? ''));
}
const enums = {
  ADMIN: 'Administrator', STAFF: 'Staff', USER: 'User', RESIDENT: 'Resident', COMMUTER: 'Commuter', BUSINESS: 'Business owner',
  LANE_RESTRICTION: 'Lane restriction', ROAD_CLOSURE: 'Road closure', PEDESTRIAN_ACCESS: 'Pedestrian access', GENERAL: 'General',
  ROAD_ACCESS: 'Road access / traffic', PEDESTRIAN: 'Pedestrian access', NOISE: 'Construction noise', BUSINESS_ACCESS: 'Business premises access', SAFETY: 'Safety concern', OTHER: 'Other',
  PLANNED: 'Planned', ONGOING: 'Ongoing', COMPLETED: 'Completed',
  SUBMITTED: 'Case submitted', UNDER_REVIEW: 'Under review', IN_PROGRESS: 'In progress', PENDING_APPROVAL: 'Pending administrator approval', RESOLVED: 'Resolved', CLOSED: 'Closed',
  NOT_REQUESTED: 'Not requested', PENDING: 'Pending public review', APPROVED: 'Approved for public display', REJECTED: 'Public sharing rejected',
  OFFICIAL: 'Official response', MAP_REPLY_PUBLISH: 'Public reply published', MAP_REPLY_HIDE: 'Public reply hidden',
  MAP_DETAILS_REQUEST: 'Map details awaiting review', MAP_DETAILS_APPROVE: 'Map details published', MAP_DETAILS_HIDE: 'Map details hidden',
  SUBMIT: 'SUBMIT', REPLY: 'REPLY', ASSIGN: 'ASSIGN', CLAIM: 'CLAIM', PUBLICATION: 'PUBLICATION', CONFIRM: 'CONFIRM', APPROVE: 'APPROVE', REJECT: 'REJECT', STATUS: 'STATUS', REQUEST_APPROVAL: 'REQUEST_APPROVAL'
};
export const enumLabel = (key) => key == null ? '' : t(enums[String(key)] || 'Other');
export function displayName(account) {
  if (!account)
    return '';
  const name = String(account.name || account.username || '');
  if (account.role === 'ADMIN' && (name === '管理员' || name === 'Administrator' || name === 'admin'))
    return t('Administrator');
  // Names are user-provided. Don't assume their language or alter identities.
  return name;
}
// Prefer verified translations and preserve protected original text for missing fields.

function safeLanguage(value) {
  return valid.includes(value) ? value : 'en';
}

function validScript(value, locale) {
  return locale === 'zh' || !/[\u3400-\u9fff]/.test(String(value));
}

// Numbers are independent of the selected language.
export function isNumericText(value) {
  return /^[0-9\uFF10-\uFF19]+$/.test(String(value ?? '').trim());
}

function pendingText(row, locale) {
  return t(row?.__translationState?.[locale] === 'failed'
    ? 'Automatic translation failed' : 'Translating content...');
}
export function officialTranslationMissing(row, fields) {
  if (!row) return false;
  const suffix = language.locale === 'zh' ? 'Zh' : language.locale === 'ms' ? 'Ms' : 'En';
  return fields.some(field => {
    const raw = String(row[field] ?? '').trim();
    return raw && /\p{L}/u.test(raw) && !String(row[field + suffix] ?? '').trim();
  });
}
export function content(row, field) {
  if (!row)
    return '';
  const loc = language.locale;
  if (['title', 'details', 'zone', 'roadName', 'alternateRoute', 'content'].includes(field) &&
    ('titleZh' in row || 'contentZh' in row || 'titleMs' in row || 'contentMs' in row)) {
    if (isNumericText(row[field]))
      return String(row[field]);
    const suffix = loc === 'zh' ? 'Zh' : loc === 'ms' ? 'Ms' : 'En';
    const value = row[field + suffix];
    // The base field is the authored original, NOT necessarily English.
    // Display it while the worker is running or if the translation is unavailable.
    return value != null && String(value).trim() ? String(value) : String(row[field] ?? '');
  }
  const raw = row[field];
  if (raw == null || raw === '')
    return '';
  const translated = row.__translations?.[loc]?.[field];
  if (translated && String(translated).trim()) return String(translated);
  return String(raw);
}
const apiMessages = {
  "Attendance database has not been initialized": "Attendance database has not been initialized",
  "Event is not published": "Event is not published",
  "Event check-in is not open": "Event check-in is not open",
  "Pass is not valid for this event": "Pass is not valid for this event",
  "Event attendance access denied": "Event attendance access denied",
  "Checked-in registration cannot be cancelled": "Checked-in registration cannot be cancelled",
  "Invalid event pass": "Invalid event pass",
  "Please log in": "Please log in",

  "Too many events to export. Narrow the filters.": "Too many events to export. Narrow the filters.",
  "Invalid export format": "Invalid export format",
  "Event text is too long for PDF export": "Event text is too long for PDF export",
  "PDF font cannot display all report text. Use CSV or install a Unicode font.": "PDF font cannot display all report text. Use CSV or install a Unicode font.",
  "Invalid analytics date range": "Invalid analytics date range",
  "Event analytics data is incomplete": "Event analytics data is incomplete",
  "Event logistics database has not been initialized": "Event logistics database has not been initialized",
  "Invalid committee or task details": "Invalid committee or task details",
  "Select a valid staff member": "Select a valid staff member",
  "Staff member already belongs to this committee": "Staff member already belongs to this committee",
  "Select a committee member for this event": "Select a committee member for this event",
  "Reassign or remove this member's tasks first": "Reassign or remove this member's tasks first",
  "Event committee access required": "Event committee access required",
  "Invalid task status": "Invalid task status",
  "Invalid task category": "Invalid task category",
  "Invalid task due time": "Invalid task due time",
  "Event task not found": "Event task not found",
  "Only the assigned staff member can update this task": "Only the assigned staff member can update this task",
  "Staff access required": "Staff access required",
  "Remove event committee members before deleting the event": "Remove event committee members before deleting the event",
  "Remove this staff member from event committees before deletion": "Remove this staff member from event committees before deletion",

  'Event registration database has not been initialized': 'Event registration database has not been initialized',
  'Event registration data is incomplete': 'Event registration data is incomplete',
  'Event registration settings were not saved': 'Event registration settings were not saved',
  'Invalid event capacity': 'Invalid event capacity',
  'Registration deadline must not follow event start': 'Registration deadline must not follow event start',
  'Capacity cannot be below current registrations': 'Capacity cannot be below current registrations',
  'Cancel the event instead of returning it to draft': 'Cancel the event instead of returning it to draft',
  'Events with registration records cannot be deleted': 'Events with registration records cannot be deleted',
  'Already registered for this event': 'Already registered for this event',
  'Event registration is closed': 'Event registration is closed',
  'Event is full': 'Event is full',
  'Registration cancellation is closed': 'Registration cancellation is closed',
  'Active registration not found': 'Active registration not found',

  'Invalid event details': 'Invalid event details',
  'Invalid event date': 'Invalid event date',
  'Invalid event status': 'Invalid event status',
  'Invalid event search': 'Invalid event search',
  'Event end must follow start': 'Event end must follow start',
  'Event not found': 'Event not found',
  'Too many sign-in attempts. Try again later.': 'Too many sign-in attempts. Try again later.',
  'Incorrect username or password': 'Incorrect username or password',
  'Invalid username': 'Invalid username',
  '用户名已存在': 'Username already exists',
  'Please sign in first': 'Session expired', 'Invalid or expired session': 'Session expired',
  'Administrator permission required': 'Administrator permission required', 'Please use a community account': 'Please log in as a community user',
  'Community account required': 'Please log in as a community user',
  'Please complete valid feedback details': 'Please complete valid feedback details', 'Invalid construction ID': 'Invalid construction ID',
  'Construction item not found': 'Construction item not found', 'Feedback not found': 'Feedback not found',
  'Not your feedback': 'Not your feedback', 'Select status and provide a response': 'Please provide a reply',
  'Invalid type or status': 'Invalid type or status', 'Text is too long': 'Text is too long',
  'End time must follow start time': 'End time must follow start time', 'Invalid date time': 'Invalid date time',
  'The case changed. Refresh and try again': 'Case changed, refresh and try again',
  'Refresh the case before submitting changes': 'Case changed, refresh and try again',
  'Claim or obtain assignment to this case first': 'Case not assigned to you',
  'A case can have up to 15 images in total': 'Image limit reached',
  '请求成功': 'Request successful', '系统异常': 'Server error',
  '操作成功': 'Operation successful', '保存成功': 'Saved successfully',
  '参数异常': 'Invalid request', '参数缺失': 'Required parameter missing',
  '无效的token': 'Session expired', 'token验证失败，请重新登录': 'Session expired',
  '账号或密码错误': 'Incorrect username or password', '用户不存在': 'Account not found',
  '原密码输入错误': 'Old password incorrect', '用户未登录': 'Session expired',
};
export function apiMessage(msg, code) {
  if (String(code) === '200')
    return t('Request successful');
  const raw = String(msg || '');
  const matched = Object.hasOwn(apiMessages, raw) ? apiMessages[raw] :
    Object.hasOwn(messages, raw) ? raw : raw.startsWith('Missing field:') ? 'Required parameter missing' : null;
  // Unknown server text is never displayed; fall back to its classified code.
  return (matched && t(matched)) || t(errorKey(code));
}
const htmlLang = { en: 'en', zh: 'zh-CN', ms: 'ms' };
watch(() => language.locale, (loc) => {
  if (typeof document !== 'undefined') {
    document.documentElement.lang = htmlLang[loc];
    document.title = t('LRT Community Hub');
  }
}, { immediate: true });
