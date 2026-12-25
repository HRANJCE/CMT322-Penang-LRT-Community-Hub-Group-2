import test from 'node:test';
import assert from 'node:assert/strict';
import { errorKey, transportErrorKey, safeEndpoint } from '../src/utils/requestErrors.js';

test('HTTP error codes remain distinguishable', () => {
  const expected = {
    400: 'Invalid request', 401: 'Session expired', 403: 'Permission denied',
    404: 'API endpoint not found', 409: 'Data conflict', 429: 'Too many requests',
    500: 'Server error', 503: 'Service temporarily unavailable', 504: 'Gateway timed out'
  };
  for (const [status, key] of Object.entries(expected))
    assert.equal(transportErrorKey({ response: { status: Number(status) } }), key);
});

test('cancellation, timeout, offline and network faults are distinct', () => {
  assert.equal(transportErrorKey({ code: 'ERR_CANCELED' }), '');
  assert.equal(transportErrorKey({ code: 'ECONNABORTED' }), 'Request timed out');
  assert.equal(transportErrorKey({ code: 'ETIMEDOUT' }), 'Request timed out');
  assert.equal(transportErrorKey({ code: 'ERR_NETWORK' }, false), 'Device is offline');
  assert.equal(transportErrorKey({ code: 'ERR_NETWORK' }), 'Network or CORS error');
  assert.equal(transportErrorKey({}), 'Request could not be created');
});

test('diagnostics retain useful API names but omit dynamic values and query strings', () => {
  assert.equal(safeEndpoint({ url: '/lrt/events/analytics/overview?keyword=private' }), '/lrt/events/analytics/overview');
  assert.equal(safeEndpoint({ url: '/files/feedback/12345' }), '/files/feedback/:id');
  assert.equal(safeEndpoint({ url: '/lrt/stations/public/PRIVATEPERSON' }), '/lrt/stations/public/:id');
  assert.equal(safeEndpoint({ url: 'https://example.test/private?token=secret' }), '[other endpoint]');
});

test('legacy business codes are not classified as generic server errors', () => {
  assert.equal(errorKey('5001'), 'Username already exists');
  assert.equal(errorKey('5003'), 'Incorrect username or password');
  assert.equal(errorKey('5005'), 'Old password incorrect');
});
