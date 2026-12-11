'use strict';
const $ = id => document.getElementById(id);
const el = (tag, text) => { const node = document.createElement(tag); if (text) node.textContent = text; return node; };
const link = (id, route, caption) => {
  const a = el('a', caption); a.id = id; a.dataset.route = route; return a;
};
function icon(name) {
  const ns = 'http://www.w3.org/2000/svg';
  const svg = document.createElementNS(ns, 'svg'), use = document.createElementNS(ns, 'use');
  use.setAttribute('href', '#' + name); svg.setAttribute('aria-hidden', 'true'); svg.append(use); return svg;
}
function picture(id) {
  const img = el('img'); img.alt = ''; if (id) img.src = 'art/' + id; return img;
}
const dockObserver = new ResizeObserver(entries => {
  document.documentElement.style.setProperty('--dock-height', entries[0].target.offsetHeight+'px');
});
function renderMuseum(m) {
  for (const id of ['halls','feature','explore','dock']) $(id).textContent = '';
  $('feature').hidden = !m.feature;
  document.documentElement.lang = m.lang;
  document.documentElement.style.colorScheme = m.dark ? 'dark' : 'light';
  for (const key of ['bg','surface','ink','dim','accent','on-accent'])
    document.documentElement.style.setProperty('--' + key, m[key]);
  document.title = 'AbyssME · ' + m.museum;
  for (const id of ['museum','mode','exploreTitle']) $(id).textContent = m.museum;
  $('library').querySelector('span').textContent = m.library;
  $('hero').querySelector('img').src = 'art/' + m.banner;
  $('hero').querySelector('small').textContent = m.tours;
  $('hero').querySelector('strong').textContent = m.japan;
  $('hallsTitle').textContent = m.hallsTitle; $('allHalls').textContent = m.all;
  for (const hall of m.halls) {
    const a = link(hall.id, hall.id); a.className = 'hall';
    a.append(picture(hall.art), el('span', hall.title)); $('halls').append(a);
  }
  if (m.feature) {
    const a = link('featured', 'featured'); a.className = 'month';
    const copy = el('div'); copy.append(el('strong', m.feature.title), el('small', m.feature.detail));
    a.append(picture(m.feature.art), copy); $('feature').append(el('h2',m.month),a);
  } else $('feature').hidden = true;
  for (const item of m.more) $('explore').append(link('link-' + item.id, item.id, item.title));
  for (const item of m.nav) {
    const a = link('nav-' + item.id, item.id); a.append(icon(item.icon), el('span',item.title)); $('dock').append(a);
  }
  for (const a of document.querySelectorAll('a[data-route]')) {
    a.href = 'open/' + encodeURIComponent(a.dataset.route) + '?focus=' + encodeURIComponent(a.id);
  }
  $('openHint').textContent = m.open; $('backHint').textContent = m.back;
  document.body.classList.toggle('pad', m.controller);
  if (m.controller || m.focus) selectItem($(m.focus) || $('hero'));
  dockObserver.observe(document.querySelector('footer'));
}
function selectItem(node) {
  node.focus({preventScroll:true});
  if (node.closest('footer')) return;
  const rect = node.getBoundingClientRect(), bottom = document.querySelector('footer').getBoundingClientRect().top;
  if (rect.top < 4) window.scrollBy(0, rect.top - 8);
  else if (rect.bottom > bottom - 5) window.scrollBy(0, rect.bottom - bottom + 10);
}
function museumKey(key) {
  document.body.classList.add('pad');
  const current = document.activeElement.closest('a');
  if (!current) { selectItem($('hero')); return; }
  if (key === 'open') { current.click(); return; }
  const horizontal = key === 'left' || key === 'right';
  const sign = key === 'left' || key === 'up' ? -1 : 1;
  const origin = current.getBoundingClientRect();
  const axis = horizontal ? 'x' : 'y', cross = horizontal ? 'y' : 'x';
  const center = r => ({x:r.left+r.width/2, y:r.top+r.height/2});
  const from = center(origin);
  const footerTop = document.querySelector('footer').getBoundingClientRect().top;
  let best = null, score = Infinity;
  for (const a of document.querySelectorAll('a[href]')) {
    if (a === current) continue;
    const r = a.getBoundingClientRect(), to = center(r);
    if (!r.width || !r.height) continue;
    if (current.closest('footer') && !a.closest('footer') && (horizontal || r.top >= footerTop)) continue;
    if (!current.closest('footer') && a.closest('footer') && !horizontal &&
        sign > 0 && window.scrollY + innerHeight < document.documentElement.scrollHeight - 2) continue;
    const advance = (to[axis] - from[axis]) * sign;
    if (advance < 2) continue;
    const overlap = horizontal ? Math.min(origin.bottom,r.bottom)-Math.max(origin.top,r.top)
                               : Math.min(origin.right,r.right)-Math.max(origin.left,r.left);
    const distance = advance + Math.abs(to[cross]-from[cross])*.55 + (overlap <= 0 ? 10000 : 0);
    if (distance < score) { score = distance; best = a; }
  }
  if (best) selectItem(best);
}
document.addEventListener('pointerdown', () => document.body.classList.remove('pad'), {passive:true});
document.addEventListener('click', event => {
  const a = event.target.closest('a');
  if (a && a.dataset.route === 'home') { event.preventDefault(); selectItem($('hero')); window.scrollTo(0,0); }
});
