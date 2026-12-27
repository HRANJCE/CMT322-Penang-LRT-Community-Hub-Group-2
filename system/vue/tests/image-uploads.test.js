import assert from 'node:assert/strict';
import test from 'node:test';
import { avatarSource, submittedAttachmentIds, postImage, validateImageFile, recordImageFailure, clearImageFailure } from '../src/utils/imageUploads.js';
import { transportErrorKey } from '../src/utils/requestErrors.js';

test('upload promise preserves ID and submit rejects missing or duplicate IDs', async () => {
  const file = new File(['image'], 'test.png', { type: 'image/png' });
  let requests = 0;
  const request = { post: async (path, data) => {
    requests++;
    assert.equal(path, '/files/upload/feedback');
    assert.equal(data.get('file').name, 'test.png');
    return { code: '200', data: { id: 42, name: 'test.png' } };
  }};
  const response = await postImage(request, '/files/upload/feedback', file);
  assert.equal(requests, 1);
  assert.deepEqual(submittedAttachmentIds([{status: 'success', response}]), [42]);
  assert.throws(() => submittedAttachmentIds([{status: 'success'}]));
  assert.throws(() => submittedAttachmentIds([{status: 'ready', response}]));
  assert.throws(() => submittedAttachmentIds([{status: 'success', response}, {status: 'success', response}]));
  assert.deepEqual(submittedAttachmentIds([]), []);
});
test('upload business failure rejects', async () => {
  await assert.rejects(postImage({ post: async () => ({code: '403', msg: 'Denied'}) },
    '/files/upload/feedback', new File(['x'], 'x.png', {type: 'image/png'})), /Denied/);
});
test('legacy avatar references are resolved by the active API', () => {
  assert.equal(avatarSource('http://localhost:9090/files/download/a.png'), '/api/files/download/a.png');
  assert.equal(avatarSource('/files/download/a.png'), '/api/files/download/a.png');
  assert.equal(avatarSource('/files/download/a.png', 'http://localhost:9095'), 'http://localhost:9095/files/download/a.png');
  assert.equal(avatarSource('/files/download/%E6%9F%B4%E7%8A%AC.jpeg'), '/api/files/download/%E6%9F%B4%E7%8A%AC.jpeg');
  for (const invalid of ['/files/download/..', '/files/download/%2Fetc', 'https://example.com/a.png', '/files/feedback/5'])
    assert.equal(avatarSource(invalid), '');
});
test('image limits and network errors', () => {
  assert.equal(validateImageFile({name:'a.png', type:'image/png', size:1}), '');
  assert.ok(validateImageFile({name:'a.exe', type:'application/octet-stream', size:1}));
  assert.ok(validateImageFile({name:'a.png', type:'image/png', size:0}));
  assert.equal(transportErrorKey({code:'ERR_NETWORK'}, true, true), 'Same-origin network error');
  assert.equal(transportErrorKey({code:'ERR_NETWORK'}, true, false), 'Network or CORS error');
  assert.equal(transportErrorKey({code:'ERR_CANCELED'}, true, true), '');
  assert.equal(transportErrorKey({response:{status:403}}, true, true), 'Permission denied');
});

test('a failed upload removed by Element Plus still blocks submission until retried or explicitly removed', () => {
  const file = { name: 'evidence.png', size: 500 };
  let failures = recordImageFailure([], file, 'Disconnected');
  assert.equal(failures.length, 1);
  assert.throws(() => submittedAttachmentIds([], failures));
  failures = recordImageFailure(failures, file, 'Retry failed');
  assert.equal(failures.length, 1);
  assert.equal(failures[0].message, 'Retry failed');
  assert.throws(() => submittedAttachmentIds([], clearImageFailure(failures, {name:'evidence.png',size:501})));
  failures = clearImageFailure(failures, file);
  assert.deepEqual(submittedAttachmentIds([{status:'success',response:{id:7}}], failures), [7]);
});
