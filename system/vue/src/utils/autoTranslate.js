import request from '@/utils/request.js';
import { isNumericText, language } from '@/i18n/index.js';

const fields = {
  notice: ['title', 'content'],
  construction: ['title', 'zone', 'roadName', 'details', 'alternateRoute'],
  pin: ['title', 'location']
};
const locales = ['en', 'zh', 'ms'];
const inFlight = new Map();
const recent = new Map();

function rowKey(row, type) {
  return JSON.stringify([row.id, ...fields[type].map(field =>
    [row[field], row[field + 'Zh'], row[field + 'Ms'], row[field + 'En']]), row.contentLang]);
}

function readTranslations(type, locale, rows) {
  const key = JSON.stringify([type, locale, rows.map(row => rowKey(row, type))]);
  const saved = recent.get(key);
  if (saved && saved.expires > Date.now())
    return Promise.resolve(saved.response);
  if (inFlight.has(key))
    return inFlight.get(key);

  const endpoint = type === 'pin' ? '/lrt/translation/public-pins' : '/lrt/translation/public';
  const pending = request.get(endpoint, {
    params: { ...(type === 'pin' ? {} : { type }), locale, ids: rows.map(row => row.id).join(',') },
    timeout: 10000, silentError: true
  }).then(response => {
    // Never persist public content to browser storage. Brief caching avoids repeated
    // polling of the same database records during automatic refresh.
    const suffix = locale === 'zh' ? 'Zh' : locale === 'ms' ? 'Ms' : 'En';
    const complete = response.code === '200' && rows.every(row =>
      fields[type].every(field => {
        const needed = type === 'pin' ? needsTranslation(row, field, locale)
          : needsOfficialTranslation(row, field, locale, suffix);
        return !needed || Boolean(String(response.data?.[row.id]?.[type === 'pin' ? field : field + suffix] || '').trim());
      }));
    recent.set(key, { response, expires: Date.now() + (complete ? 120000 : 3000) });
    while (recent.size > 120)
      recent.delete(recent.keys().next().value);
    return response;
  }).catch(() => {
    const response = { code: '503', data: {} };
    recent.set(key, { response, expires: Date.now() + 5000 });
    while (recent.size > 120)
      recent.delete(recent.keys().next().value);
    return response;
  }).finally(() => inFlight.delete(key));

  inFlight.set(key, pending);
  return pending;
}

function authored(row, field) {
  const raw = String(row?.[field] || '');
  if (/[\u3400-\u9fff]/.test(raw))
    return 'zh';
  const value = row?.[field === 'staffReply' ? 'replyLang' : field === 'note' ? 'noteLang' : 'contentLang'];
  return locales.includes(value) ? value : 'en';
}

function needsTranslation(row, field, locale) {
  return !!String(row?.[field] || '').trim() &&
    !String(row?.__translations?.[locale]?.[field] || '').trim();
}

function needsOfficialTranslation(row, field, locale, suffix) {
  const raw = row?.[field];
  return !!String(raw ?? '').trim() && !isNumericText(raw) &&
    !String(row[field + suffix] || '').trim();
}

function writeTranslation(row, locale, field, value) {
  if (!String(value || '').trim())
    return;
  if (!row.__translations)
    row.__translations = {};
  if (!row.__translations[locale])
    row.__translations[locale] = {};
  row.__translations[locale][field] = String(value);
}

function markState(row, locale, value) {
  if (!row.__translationState)
    row.__translationState = {};
  row.__translationState[locale] = value;
}

// Official content and approved map pins can be translated automatically.
export async function autoTranslateRows(rows, type) {
  const locale = language.locale;
  if (type !== 'pin' || !Array.isArray(rows) || !rows.length)
    return;
  const suffix = locale === 'zh' ? 'Zh' : locale === 'ms' ? 'Ms' : 'En';
  const needed = rows.filter(row => {
    if (!Number.isSafeInteger(Number(row?.id)) || Number(row.id) <= 0)
      return false;
    return fields[type].some(field => type === 'pin'
      ? needsTranslation(row, field, locale)
      : needsOfficialTranslation(row, field, locale, suffix));
  });
  for (let i = 0; i < needed.length; i += 10) {
    if (locale !== language.locale)
      return;
    const chunk = needed.slice(i, i + 10);
    const sourceKeys = chunk.map(row => rowKey(row, type));
    chunk.forEach(row => markState(row, locale, 'loading'));
    try {
      const r = await readTranslations(type, locale, chunk);
      for (const [index, row] of chunk.entries()) {
        if (sourceKeys[index] !== rowKey(row, type)) continue;
        const values = r.code === '200' ? r.data?.[String(row.id)] || {} : {};
        for (const field of fields[type]) {
          if (type === 'pin')
            writeTranslation(row, locale, field, values[field]);
          else if (needsOfficialTranslation(row, field, locale, suffix) &&
            String(values[field + suffix] || '').trim())
            row[field + suffix] = values[field + suffix];
        }
        const failed = fields[type].some(field => type === 'pin'
          ? needsTranslation(row, field, locale)
          : needsOfficialTranslation(row, field, locale, suffix));
        markState(row, locale, failed ? (type === 'pin' ? 'private' : 'failed') : 'complete');
      }
    }
    catch {
      chunk.forEach(row => markState(row, locale, type === 'pin' ? 'private' : 'failed'));
    }
  }
}
