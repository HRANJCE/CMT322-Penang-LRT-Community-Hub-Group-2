import request from '@/utils/request.js';
import { isNumericText, language } from '@/i18n/index.js';

const fields = {
  notice: ['title', 'content'],
  construction: ['title', 'zone', 'roadName', 'details', 'alternateRoute'],
  pin: ['title', 'location']
};
const locales = ['en', 'zh', 'ms'];

function authored(row, field) {
  const raw = String(row?.[field] || '');
  if (/[\u3400-\u9fff]/.test(raw))
    return 'zh';
  const value = row?.[field === 'staffReply' ? 'replyLang' : field === 'note' ? 'noteLang' : 'contentLang'];
  return locales.includes(value) ? value : 'en';
}

function needsTranslation(row, field, locale) {
  return !!String(row?.[field] || '').trim() && authored(row, field) !== locale &&
    !String(row?.__translations?.[locale]?.[field] || '').trim();
}

function needsOfficialTranslation(row, field, locale, suffix) {
  const raw = row?.[field];
  return locale !== 'en' && !!String(raw ?? '').trim() && !isNumericText(raw) &&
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
  if (!fields[type] || !Array.isArray(rows) || !rows.length)
    return;
  const suffix = locale === 'zh' ? 'Zh' : 'Ms';
  const needed = rows.filter(row => {
    if (!Number.isInteger(Number(row?.id)))
      return false;
    return fields[type].some(field => type === 'pin'
      ? needsTranslation(row, field, locale)
      : needsOfficialTranslation(row, field, locale, suffix));
  });
  const endpoint = type === 'pin' ? '/lrt/translation/public-pins' : '/lrt/translation/public';
  for (let i = 0; i < needed.length; i += 10) {
    if (locale !== language.locale)
      return;
    const chunk = needed.slice(i, i + 10);
    chunk.forEach(row => markState(row, locale, 'loading'));
    try {
      const r = await request.get(endpoint, { params: { ...(type === 'pin' ? {} : { type }), locale, ids: chunk.map(x => x.id).join(',') }, timeout: 150000 });
      if (locale !== language.locale)
        return;
      for (const row of chunk) {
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
