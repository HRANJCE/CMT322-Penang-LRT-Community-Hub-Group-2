// Element Plus invokes success/error from the Promise returned by http-request.
export function attachmentId(response) {
  const id = Number(response?.id);
  return Number.isSafeInteger(id) && id > 0 ? id : null;
}

// Keep failed files separate: Element Plus removes rejected items from its file list.
function failureKey(file) {
  const raw = file.raw || file;
  return String(raw.name || '') + ':' + String(raw.size ?? '');
}

export function recordImageFailure(failures, file, message) {
  const key = failureKey(file);
  return [...failures.filter(item => item.key !== key), { key, name: file.name, message }];
}

export function clearImageFailure(failures, file) {
  return failures.filter(item => item.key !== failureKey(file));
}

export function submittedAttachmentIds(files, failures = []) {
  if (failures.length) throw new Error('Image upload failed');
  const ids = files.map(file => file.status === 'success' ? attachmentId(file.response) : null);
  if (ids.some(id => id === null) || new Set(ids).size !== ids.length)
    throw new Error('Image upload failed');
  return ids;
}

export function validateImageFile(file) {
  if (!['image/png', 'image/jpeg', 'image/webp'].includes(file.type) ||
      !/\.(png|jpe?g|webp)$/i.test(file.name))
    return 'Only PNG JPG or WEBP images';
  if (file.size <= 0 || file.size > 5 * 1024 * 1024)
    return 'Image must be under 5 MB';
  return '';
}

export async function postImage(request, path, file) {
  const data = new FormData();
  data.append('file', file);
  const result = await request.post(path, data, { timeout: 60000, silentError: true });
  if (String(result.code) !== '200')
    throw Object.assign(new Error(result.msg || 'Image upload failed'), { userMessage: result.msg });
  return result.data;
}

// Resolve old absolute file URLs against the current API, not the old host.
export function avatarSource(value, apiBase = '/api') {
  if (!value || typeof value !== 'string') return '';
  const match = value.match(/^(?:https?:\/\/[^/?#]+)?(?:\/api)?\/files\/download\/([^/?#]+)$/i);
  if (!match) return '';
  try {
    const name = decodeURIComponent(match[1]);
    if (!name || /[\\/\x00-\x1f]/.test(name) || name.includes('..')) return '';
    return apiBase.replace(/\/$/, '') + '/files/download/' + encodeURIComponent(name);
  } catch { return ''; }
}
