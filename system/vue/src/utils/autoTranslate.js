import request from '@/utils/request.js'
import { language } from '@/i18n/index.js'

const fields = {
  notice: ['title', 'content'],
  construction: ['title', 'zone', 'roadName', 'details', 'alternateRoute']
}

// Hydrates existing Vue reactive rows in the background. Manual translations remain authoritative.
export async function autoTranslateRows(rows, type) {
  const locale = language.locale
  if (locale === 'en' || !fields[type] || !Array.isArray(rows) || !rows.length) return
  const suffix = locale === 'zh' ? 'Zh' : 'Ms'
  const needed = rows.filter(row => Number.isInteger(Number(row?.id)) && fields[type].some(field =>
    row[field] && !String(row[field + suffix] || '').trim()))
  for (let i = 0; i < needed.length; i += 10) {
    if (locale !== language.locale) return
    const chunk = needed.slice(i, i + 10)
    try {
      const response = await request.get('/lrt/translation/public', {
        params: { type, locale, ids: chunk.map(row => row.id).join(',') },
        timeout: 150000
      })
      if (response.code !== '200' || locale !== language.locale) return
      for (const row of chunk) {
        const translated = response.data?.[String(row.id)]
        if (!translated) continue
        for (const field of fields[type]) {
          const key = field + suffix
          // Never overwrite the admin's manually authored text.
          if (!String(row[key] || '').trim() && String(translated[key] || '').trim()) {
            row[key] = translated[key]
          }
        }
      }
    } catch {
      // Content() already renders an appropriate language-specific placeholder.
      return
    }
  }
}
