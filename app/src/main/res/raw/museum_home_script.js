'use strict';
function icon(name) {
  const ns = 'http://www.w3.org/2000/svg';
  const svg = document.createElementNS(ns, 'svg'), use = document.createElementNS(ns, 'use');
  use.setAttribute('href', '#' + name); svg.setAttribute('aria-hidden', 'true'); svg.append(use); return svg;
}
const dockObserver = new ResizeObserver(entries => {
  document.documentElement.style.setProperty('--dock-height', entries[0].target.offsetHeight+'px');
});
function renderMuseum(m) {
  for (const id of ['halls','feature','explore','dock']) $(id).textContent = '';
  $('feature').hidden = !m.feature;
  applyMuseumTheme(m);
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
document.addEventListener('click', event => {
  const a = event.target.closest('a');
  if (a && a.dataset.route === 'home') { event.preventDefault(); selectItem($('hero')); window.scrollTo(0,0); }
});
