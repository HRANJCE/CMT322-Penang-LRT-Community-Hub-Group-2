// DOM construction rather than innerHTML: feedback, replies and captions are untrusted.
export function publicMapPopup(item, options) {
  const { t, enumLabel, label, detail, state, browse, imageUrl, retry, more } = options;
  const el = (tag, cls, text) => {
    const node = document.createElement(tag);
    if (cls) node.className = cls;
    if (text != null) node.textContent = String(text);
    return node;
  };
  const pane = el('div', 'lrt-map-popup');
  pane.setAttribute('data-map-ui-revision', 'lrt-public-map-v3');
  pane.addEventListener('click', event => event.stopPropagation());
  pane.addEventListener('wheel', event => event.stopPropagation(), { passive: true });
  pane.append(el('b', 'lrt-popup-title', `${t('Case #')}${item.id} · ${label('title')}`));
  pane.append(el('p', 'lrt-popup-meta', `${enumLabel(item.category)} · ${enumLabel(item.status)}`));
  pane.append(el('small', 'lrt-popup-location', label('location')));
  if (!browse) return pane;
  const body = el('div', 'lrt-popup-body');
  pane.append(body);
  const section = (name, value, cls = '') => {
    const block = el('section', 'lrt-popup-section ' + cls);
    block.append(el('h4', '', t(name)));
    if (value != null) block.append(el('div', 'lrt-popup-text', value));
    body.append(block);
    return block;
  };
  if (state === 'summary') {
    body.append(el('div', 'lrt-popup-hint', t('Map details not published')));
    body.append(el('div', 'lrt-popup-hint', t('Public map details require consent and review')));
  } else if (state === 'incompatible') {
    body.append(el('div', 'lrt-popup-hint', t('Map detail service version mismatch')));
  } else if (state === 'loading') {
    body.append(el('div', 'lrt-popup-hint', t('Loading')));
  } else if (state === 'error') {
    body.append(el('div', 'lrt-popup-hint', t('Unable to load public map details')));
    const button = el('button', 'lrt-popup-retry', t('Retry loading'));
    button.type = 'button';
    button.addEventListener('click', retry);
    body.append(button);
  } else if (detail) {
    section('Issue and requested action', detail.description || '—');
    const ids = Array.isArray(detail.imageIds) ? detail.imageIds.filter(id => Number.isSafeInteger(Number(id)) && Number(id) > 0).slice(0, 5) : [];
    const photoSection = section('Reported photos', ids.length ? null : t('No photos attached'));
    if (ids.length) {
      const photos = el('div', 'lrt-popup-photos');
      for (const id of ids) {
        const link = el('a', 'lrt-popup-photo');
        const url = imageUrl(id);
        link.href = url;
        link.target = '_blank';
        link.rel = 'noopener noreferrer';
        link.title = t('Open reported photo');
        const img = el('img');
        img.alt = t('Reported photos');
        img.loading = 'lazy';
        img.decoding = 'async';
        img.addEventListener('error', () => {
          link.replaceChildren(el('span', 'lrt-popup-photo-error', t('Image unavailable')));
        }, { once: true });
        link.append(img);
        img.src = url;
        photos.append(link);
      }
      photoSection.append(photos);
    }
    const response = section('Published official response', detail.staffReply || t('No public response yet'), 'lrt-popup-response');
    if (detail.staffReply) {
      const author = detail.latestReplyRole ? enumLabel(detail.latestReplyRole) : '';
      const when = [author, detail.publishedAt].filter(Boolean).join(' · ');
      if (when) response.append(el('small', '', when));
    }
  }
  if (typeof more === 'function') {
    const actions = el('div', 'lrt-popup-actions');
    if (state === 'ready' && Number.isFinite(Number(detail?.replyCount))) {
      actions.append(el('span', 'lrt-popup-reply-count', t('Public replies: {count}', { count: detail.replyCount })));
    }
    const button = el('button', 'lrt-popup-more', t('Show more'));
    button.type = 'button';
    button.setAttribute('aria-haspopup', 'dialog');
    button.addEventListener('click', more);
    actions.append(button);
    pane.append(actions);
  }
  return pane;
}
