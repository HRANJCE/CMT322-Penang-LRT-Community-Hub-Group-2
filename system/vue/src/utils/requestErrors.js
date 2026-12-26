// Keep diagnostics free of request bodies, query parameters, tokens and personal data.
export function errorKey(code) {
  return ({
    '400': 'Invalid request', '401': 'Session expired', '403': 'Permission denied',
    '404': 'Resource not found', '405': 'Request method not allowed',
    '408': 'Request timed out', '409': 'Data conflict', '413': 'Upload too large',
    '415': 'Unsupported request format', '422': 'Invalid request',
    '429': 'Too many requests', '500': 'Server error', '502': 'Bad gateway',
    '503': 'Service temporarily unavailable', '504': 'Gateway timed out',
    '4001': 'Required parameter missing', '5001': 'Username already exists',
    '5002': 'Session expired', '5003': 'Incorrect username or password',
    '5004': 'Account not found', '5005': 'Old password incorrect'
  })[String(code)] || 'Request failed';
}

export function transportErrorKey(error, online = true, sameOrigin = false) {
  if (error?.code === 'ERR_CANCELED' || error?.name === 'CanceledError')
    return '';
  const status = error?.response?.status;
  if (status)
    return status === 404 ? 'API endpoint not found' : errorKey(status);

  if (['ECONNABORTED', 'ETIMEDOUT'].includes(error?.code))
    return 'Request timed out';
  if (online === false)
    return 'Device is offline';
  if (error?.code === 'ERR_NETWORK' || error?.request)
    return sameOrigin ? 'Same-origin network error' : 'Network or CORS error';

  return 'Request could not be created';
}

export function safeEndpoint(config = {}) {
  // Never print arbitrary path parameters (filenames, reset codes, user input).
  const known = /^(?:\/)(?:lrt|auth|files|notice|admin|staff|account|notifications|login|register|updatePassword)(?:\/|$)/;
  const path = String(config.url || '').split(/[?#]/, 1)[0];
  if (!known.test(path))
    return '[other endpoint]';
  const segments = new Set([
    '', 'lrt', 'auth', 'files', 'notice', 'admin', 'staff', 'account', 'notifications',
    'login', 'register', 'updatePassword', 'password-reset', 'send-code', 'verify', 'confirm', 'session',
    'status', 'activity', 'logout', 'profile', 'feedback', 'construction', 'events', 'public',
    'list', 'translations', 'translation', 'public-pins', 'map', 'stations', 'analytics',
    'management', 'overview', 'export', 'csv', 'pdf', 'attendance', 'registration', 'logistics',
    'mine', 'detail', 'attachments', 'stats', 'audit', 'selectAll', 'selectPage', 'selectById',
    'add', 'update', 'delete', 'upload', 'avatar', 'download', 'pending', 'expired',
    'read', 'read-all', 'unread', 'committee', 'tasks'
  ]);
  return path.split('/').map(part => segments.has(part) ? part : ':id').join('/');
}
