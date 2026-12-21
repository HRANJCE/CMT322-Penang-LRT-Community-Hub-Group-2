import request from '@/utils/request.js';
import { ElMessage, ElMessageBox } from 'element-plus';
import { isNumericText, language, t } from '@/i18n/index.js';

const fields = {
  notice: ['title', 'content'],
  construction: ['title', 'zone', 'roadName', 'details', 'alternateRoute'],
  pin: ['title', 'location']
};
const feedbackFields = ['title', 'location', 'description', 'staffReply'];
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
// Private feedback remains local until the user explicitly requests translation.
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

// A confirmation is required for each case and language. The server never receives raw client text.
export async function translateFeedbackCase(row, history = []) {
  if (!row || !Number.isInteger(Number(row.id)))
    return;
  const locale = language.locale;
  try {
    await ElMessageBox.confirm(t('External translation sends screened case text to a third-party service. Confirm only if you have permission to share this case. Names and other personal details may not be detected automatically.'),
      t('External translation'), { type: 'warning', confirmButtonText: t('Confirm'), cancelButtonText: t('Cancel') });
  }
  catch {
    return;
  }
  if (language.locale !== locale)
    return;

  markState(row, locale, 'loading');
  history.forEach(item => markState(item, locale, 'loading'));
  try {
    const response = await request.post('/lrt/translation/feedback', {
      id: row.id, locale, withHistory: true, allowExternal: true
    }, { timeout: 150000 });
    if (language.locale !== locale)
      return;
    const result = response.code === '200' ? response.data : null;
    for (const field of feedbackFields)
      writeTranslation(row, locale, field, result?.fields?.[field]);
    for (const item of history)
      writeTranslation(item, locale, 'note', result?.history?.[String(item.id)]);
    if (!Object.keys(result?.fields || {}).length && !Object.keys(result?.history || {}).length)
      ElMessage.warning(t('Translation unavailable'));
  }
  catch {
    ElMessage.warning(t('Translation unavailable'));
  }
  finally {
    markState(row, locale, 'private');
    history.forEach(item => markState(item, locale, 'private'));
  }
}
