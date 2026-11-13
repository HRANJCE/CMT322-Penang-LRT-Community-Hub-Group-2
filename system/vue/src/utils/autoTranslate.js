import request from '@/utils/request.js';
import { language } from '@/i18n/index.js';

const fields = {
  notice: ['title', 'content'],
  construction: ['title', 'zone', 'roadName', 'details', 'alternateRoute'],
  pin: ['title', 'location']
};
const feedbackFields = ['title', 'location', 'description', 'staffReply'];
const locales = ['en', 'zh', 'ms'];
const authored = (row, field) => {
  const value = row?.[field === 'staffReply' ? 'replyLang' : field === 'note' ? 'noteLang' : 'contentLang'];
  if (/[\u3400-\u9fff]/.test(String(row?.[field] || '')))
    return 'zh';
  return locales.includes(value) ? value : 'en';
};

function missingFeedbackField(row, field, locale) {
  return !!String(row?.[field] || '').trim() && authored(row, field) !== locale &&
    !String(row?.__translations?.[locale]?.[field] || '').trim();
}

function markState(row, locale, value) {
  if (!row.__translationState)
    row.__translationState = {};
  row.__translationState[locale] = value;
}

function writeTranslation(row, locale, field, value) {
  if (!value || !String(value).trim())
    return;
  if (!row.__translations)
    row.__translations = {};
  if (!row.__translations[locale])
    row.__translations[locale] = {};
  row.__translations[locale][field] = String(value);
}
// Public notices and construction are originally English, with optional authored Zh/Ms.
// Public map pins instead use the resident's original contentLang.
export async function autoTranslateRows(rows, type) {
  const locale = language.locale;
  if (!fields[type] || !Array.isArray(rows) || !rows.length)
    return;
  const suffix = locale === 'zh' ? 'Zh' : 'Ms';
  const needed = rows.filter(row => {
    if (!Number.isInteger(Number(row?.id)))
      return false;
    return fields[type].some(field => type === 'pin'
      ? missingFeedbackField(row, field, locale)
      : locale !== 'en' && row[field] && !String(row[field + suffix] || '').trim());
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
          else if (!String(row[field + suffix] || '').trim() && String(values[field + suffix] || '').trim())
            row[field + suffix] = values[field + suffix];
        }
        const failed = fields[type].some(field => type === 'pin'
          ? missingFeedbackField(row, field, locale)
          : locale !== 'en' && row[field] && !String(row[field + suffix] || '').trim());
        markState(row, locale, failed ? 'failed' : 'complete');
      }
    }
    catch {
      chunk.forEach(row => markState(row, locale, 'failed'));
    }
  }
}
// A feedback batch is translated only on the server after JWT and owner/staff checks.
// historiesById is optional; when present it includes notes in the same API call.
export async function autoTranslateFeedbackRows(rows, historiesById = null) {
  const locale = language.locale;
  if (!Array.isArray(rows) || !rows.length)
    return;
  const historyFor = row => historiesById?.[String(row.id)] || [];
  const requires = row => feedbackFields.some(f => missingFeedbackField(row, f, locale)) ||
    historyFor(row).some(h => !(h.operatorRole === 'USER' && h.newStatus === 'SUBMITTED') && missingFeedbackField(h, 'note', locale));
  const needed = rows.filter(row => Number.isInteger(Number(row?.id)) && requires(row));
  for (let i = 0; i < needed.length; i += 10) {
    if (language.locale !== locale)
      return;
    const chunk = needed.slice(i, i + 10);
    chunk.forEach(row => {
      markState(row, locale, 'loading');
      historyFor(row).forEach(h => markState(h, locale, 'loading'));
    });
    try {
      const r = await request.get('/lrt/translation/feedback', {
        params: { ids: chunk.map(x => x.id).join(','), locale, withHistory: historiesById !== null }, timeout: 150000
      });
      if (language.locale !== locale)
        return;
      for (const row of chunk) {
        const result = r.code === '200' ? r.data?.[String(row.id)] : null;
        for (const field of feedbackFields)
          writeTranslation(row, locale, field, result?.fields?.[field]);
        for (const h of historyFor(row)) {
          writeTranslation(h, locale, 'note', result?.history?.[String(h.id)]);
          markState(h, locale, missingFeedbackField(h, 'note', locale) ? 'failed' : 'complete');
        }
        markState(row, locale, feedbackFields.some(f => missingFeedbackField(row, f, locale)) ? 'failed' : 'complete');
      }
    }
    catch {
      chunk.forEach(row => {
        markState(row, locale, 'failed');
        historyFor(row).forEach(h => markState(h, locale, 'failed'));
      });
    }
  }
}
