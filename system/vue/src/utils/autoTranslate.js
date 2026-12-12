import request from '@/utils/request.js';
import { language } from '@/i18n/index.js';

const fields = {
  notice: ['title', 'content'],
  construction: ['title', 'zone', 'roadName', 'details', 'alternateRoute'],
  pin: ['title', 'location']
};
function markState(row, locale, value) {
  if (!row.__translationState)
    row.__translationState = {};
  row.__translationState[locale] = value;
}

// Only official notices and construction records use external translation.
export async function autoTranslateRows(rows, type) {
  const locale = language.locale;
  if (!fields[type] || !Array.isArray(rows) || !rows.length)
    return;
  if (type === 'pin') {
    rows.forEach(row => markState(row, locale, 'private'));
    return;
  }
  const suffix = locale === 'zh' ? 'Zh' : 'Ms';
  const needed = rows.filter(row => {
    if (!Number.isInteger(Number(row?.id)))
      return false;
    return fields[type].some(field => locale !== 'en' && row[field] && !String(row[field + suffix] || '').trim());
  });
  const endpoint = '/lrt/translation/public';
  for (let i = 0; i < needed.length; i += 10) {
    if (locale !== language.locale)
      return;
    const chunk = needed.slice(i, i + 10);
    chunk.forEach(row => markState(row, locale, 'loading'));
    try {
      const r = await request.get(endpoint, { params: { type, locale, ids: chunk.map(x => x.id).join(',') }, timeout: 150000 });
      if (locale !== language.locale)
        return;
      for (const row of chunk) {
        const values = r.code === '200' ? r.data?.[String(row.id)] || {} : {};
        for (const field of fields[type]) {
          if (!String(row[field + suffix] || '').trim() && String(values[field + suffix] || '').trim())
            row[field + suffix] = values[field + suffix];
        }
        const failed = fields[type].some(field => locale !== 'en' && row[field] && !String(row[field + suffix] || '').trim());
        markState(row, locale, failed ? 'failed' : 'complete');
      }
    }
    catch {
      chunk.forEach(row => markState(row, locale, 'failed'));
    }
  }
}
// Resident feedback and history remain local, including approved map entries.
export async function autoTranslateFeedbackRows(rows, historiesById = null) {
  const locale = language.locale;
  if (!Array.isArray(rows))
    return;
  for (const row of rows) {
    markState(row, locale, 'private');
    const history = historiesById?.[String(row.id)] || [];
    history.forEach(item => markState(item, locale, 'private'));
  }
}
