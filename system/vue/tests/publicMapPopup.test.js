import test from 'node:test';
import assert from 'node:assert/strict';
import { publicMapPopup } from '../src/utils/publicMapPopup.js';

class Node {
  constructor(tag) { this.tag = tag; this.children = []; this.listeners = {}; }
  append(...children) { this.children.push(...children); }
  replaceChildren(...children) { this.children = children; }
  addEventListener(type, handler) { this.listeners[type] = handler; }
  setAttribute(name, value) { this[name] = value; }
  set innerHTML(_) { throw new Error('Never use HTML for feedback data'); }
}
globalThis.document = { createElement: tag => new Node(tag) };
const all = n => [n, ...n.children.flatMap(all)];
const pin = { id: 8, title: 'Congestion', category: 'ROAD_ACCESS', status: 'UNDER_REVIEW', location: 'Junction' };
const options = { t: text => text, enumLabel: text => text, label: field => pin[field], browse: true, imageUrl: id => '/api/files/public-map/8/' + id };

test('approved details preserve full text, photos and explicitly public reply; untrusted content stays text', () => {
  const pane = publicMapPopup(pin, { ...options, state: 'ready',
    detail: { description: '<script>evil()</script>\nPlease provide an alternate route.', imageIds: [1,2,-3,'bad'], staffReply: 'Checking with project team', publishedAt: '2026-12-27' } });
  const nodes = all(pane);
  assert.ok(nodes.some(n => n.textContent?.includes('<script>evil()</script>')));
  assert.equal(nodes.filter(n => n.tag === 'img').length, 2);
  assert.equal(nodes.filter(n => n.tag === 'a')[0].href, '/api/files/public-map/8/1');
  assert.ok(nodes.some(n => n.textContent === 'Checking with project team'));
  nodes.find(n => n.tag === 'img').listeners.error();
  assert.ok(all(pane).some(n => n.textContent === 'Image unavailable'));
});

test('legacy and private-mode popups never render evidence even if data is supplied', () => {
  for (const extra of [{ state: 'summary' }, { state: 'ready', browse: false }]) {
    const pane = publicMapPopup(pin, { ...options, ...extra, detail: { description: 'secret', imageIds: [1], staffReply: 'secret response' } });
    assert.ok(!all(pane).some(n => n.textContent?.includes('secret') || n.tag === 'img'));
  }
});

test('empty evidence and reply render clear empty states; failed details can retry', () => {
  const nodes = all(publicMapPopup(pin, { ...options, state: 'ready', detail: { description: 'Issue', imageIds: [] } }));
  assert.ok(nodes.some(n => n.textContent === 'No photos attached'));
  assert.ok(nodes.some(n => n.textContent === 'No public response yet'));
  let retried = false;
  const failed = all(publicMapPopup(pin, { ...options, state: 'error', retry: () => { retried = true; } }));
  failed.find(n => n.tag === 'button').listeners.click();
  assert.equal(retried, true);
});


test('show more opens expanded case and shows reply count without leaking private details', () => {
  let opened = false;
  const opts = { ...options, t: (key,args) => args ? key.replace('{count}', args.count) : key,
    more: () => { opened = true; }, state: 'ready',
    detail: { description: 'Congestion', staffReply: 'Latest public reply', replyCount: 3, latestReplyRole: 'STAFF', publishedAt: '2026-12-27' } };
  const nodes = all(publicMapPopup(pin, opts));
  assert.ok(nodes.some(n => n.textContent === 'Public replies: 3'));
  assert.ok(nodes.some(n => n.textContent === 'STAFF · 2026-12-27'));
  const more = nodes.find(n => n.textContent === 'Show more');
  assert.equal(more['aria-haspopup'], 'dialog');
  more.listeners.click();
  assert.equal(opened, true);
  assert.ok(!all(publicMapPopup(pin, { ...opts, browse: false })).some(n => n.textContent === 'Show more'));
});
