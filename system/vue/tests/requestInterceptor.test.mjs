// Run: node --experimental-vm-modules --test tests/requestInterceptor.test.mjs
import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs/promises';
import vm from 'node:vm';
import axios from 'axios';
import * as errorHelpers from '../src/utils/requestErrors.js';

async function setup() {
  let user = { token: 'current-test-token' };
  let removed = 0;
  const notices = [];
  const routes = [];
  const context = vm.createContext({
    Blob, FormData, navigator: { onLine: true }, console: { warn() {} }
  });
  const modules = {
    axios: { default: axios },
    'element-plus': { ElMessage: { error: message => notices.push(message) } },
    '@/router/index.js': { default: { currentRoute: { value: { path: '/manager/home' } },
      replace: path => routes.push(path) } },
    '@/i18n/index.js': { language: { locale: 'en' }, t: key => key,
      apiMessage: (message, code) => message || errorHelpers.errorKey(code) },
    '@/utils/authSession.js': { getSessionUser: () => user,
      removeSessionUser: () => { removed++; user = {}; } },
    '@/utils/requestErrors.js': errorHelpers
  };
  const source = await fs.readFile(new URL('../src/utils/request.js', import.meta.url), 'utf8');
  const mod = new vm.SourceTextModule(source, {
    context, initializeImportMeta: meta => { meta.env = { VITE_BASE_URL: 'http://localhost:9095' }; }
  });
  await mod.link(specifier => {
    const exports = modules[specifier];
    return new vm.SyntheticModule(Object.keys(exports), function () {
      for (const [key, value] of Object.entries(exports)) this.setExport(key, value);
    }, { context });
  });
  await mod.evaluate();
  return {
    request: mod.namespace.default, notices, routes, get removed() { return removed; },
    changeSession: () => { user = { token: 'new-test-token' }; }
  };
}

const reply = (data, status = 200) => async config => ({ data, status, statusText: 'test', headers: {}, config });
const rejected = (status, data = {}) => async config => {
  throw new axios.AxiosError('test', 'ERR_BAD_RESPONSE', config, {}, { status, data, config });
};

test('public requests omit old JWT and normal response code stays compatible', async () => {
  const env = await setup();
  const result = await env.request.get('/lrt/events/public/list', {
    adapter: async config => {
      assert.equal(config.headers.get('token'), undefined);
      return { data: { code: 200, msg: 'OK' }, status: 200, headers: {}, config };
    }
  });
  assert.equal(result.code, '200');
  assert.equal(env.removed, 0);
});

test('current session 401 redirects, but 403 or database error never logs out', async () => {
  const env = await setup();
  await env.request.get('/account/profile', { adapter: reply({ code: '403', msg: 'Permission denied' }) });
  await env.request.get('/account/profile', { adapter: reply({ code: '503', msg: 'Database connection unavailable' }) });
  assert.equal(env.removed, 0);
  await env.request.get('/account/profile', { adapter: reply({ code: '401', msg: 'Session expired' }) });
  assert.equal(env.removed, 1);
  assert.deepEqual(env.routes, ['/login']);
});

test('old response cannot end a newer session', async () => {
  const env = await setup();
  await assert.rejects(env.request.get('/account/profile', {
    adapter: async config => {
      env.changeSession();
      return { data: { code: '401' }, status: 200, headers: {}, config };
    }
  }), error => error.code === 'ERR_CANCELED');
  assert.equal(env.removed, 0);
  assert.equal(env.notices.length, 0);
});

test('HTTP errors use specific messages and cancellation stays quiet', async () => {
  const env = await setup();
  await assert.rejects(env.request.get('/account/profile', { adapter: rejected(403) }),
    error => error.userMessage === 'Permission denied');
  assert.deepEqual(env.notices, ['Permission denied']);
  await assert.rejects(env.request.get('/account/profile', { adapter: rejected(503), silentError: true }));
  assert.equal(env.notices.length, 1);
  await assert.rejects(env.request.get('/account/profile', {
    adapter: async config => { throw new axios.CanceledError('stop', config); }
  }));
  assert.equal(env.notices.length, 1);
});

test('JSON error blobs are not treated as private images; export contract retained', async () => {
  const env = await setup();
  const blob = new Blob([JSON.stringify({ code: '403', msg: 'Permission denied' })], { type: 'application/json' });
  await assert.rejects(env.request.get('/files/feedback/1', {
    responseType: 'blob', adapter: reply(blob)
  }), error => error.userMessage === 'Permission denied');
  const res = await env.request.get('/lrt/events/analytics/export/pdf', {
    responseType: 'blob', handleJsonBlob: true, adapter: reply(blob)
  });
  assert.equal(res.code, '403');

  const image = new Blob(['image'], { type: 'image/png' });
  assert.equal(await env.request.get('/files/feedback/1', {
    responseType: 'blob', adapter: reply(image)
  }), image);
});
