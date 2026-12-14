'use strict';
const $ = id => document.getElementById(id);
const el = (tag, text) => { const node = document.createElement(tag); if (text) node.textContent = text; return node; };
const link = (id, route, caption) => {
  const a = el('a', caption); a.id = id; a.dataset.route = route; return a;
};
function picture(id) {
  const img = el('img'); img.alt = ''; if (id) img.src = 'art/' + id; return img;
}
// Keep the artwork and optional guide in one 3:2 coordinate system.
function tourArt(item) {
  const art = el('div'), print = el('div');
  art.className = 'tour-art';
  art.setAttribute('aria-hidden', 'true');
  print.className = 'tour-print';
  print.append(picture(item.cover));
  if (item.pose) {
    const guide = picture(item.pose);
    guide.className = 'tour-guide';
    guide.style[item.edge] = '0';
    guide.style.width = item.pose === item.fallback ? '20%' : (item.width / 960 * 100) + '%';
    guide.onerror = () => {
      guide.onerror = () => guide.remove();
      guide.style.width = '20%';
      guide.src = 'art/' + item.fallback;
    };
    print.append(guide);
  }
  art.append(print);
  return art;
}
function applyMuseumTheme(m) {
  document.body.classList.toggle('native-bars', m.nativeBars);
  document.documentElement.dataset.lighting = m.lighting;
  document.documentElement.dataset.oled = String(!!m.oled);
  document.documentElement.lang = m.lang;
  document.documentElement.style.colorScheme = m.dark ? 'dark' : 'light';
  for (const key of ['bg','surface','ink','dim','accent','on-accent'])
    document.documentElement.style.setProperty('--' + key, m[key]);
}
function selectItem(node) {
  node.focus({preventScroll:true});
  if (node.parentElement?.classList.contains('timeline'))
    node.scrollIntoView({block:'nearest',inline:'nearest'});
  if (node.closest('footer')) return;
  const rect = node.getBoundingClientRect(), bottom = (document.querySelector('footer')?.getBoundingClientRect().top ?? innerHeight);
  if (rect.top < 4) window.scrollBy(0, rect.top - 8);
  else if (rect.bottom > bottom - 5) window.scrollBy(0, rect.bottom - bottom + 10);
}
function museumKey(key) {
  document.body.classList.add('pad');
  const current = document.activeElement.closest('a');
  if (!current) {
    const first = document.querySelector('.hero[tabindex="0"]') || [...document.querySelectorAll('a[href]')].find(a => a.offsetWidth);
    if (first) selectItem(first);
    else if (document.body.classList.contains('native-bars')) location.href = key === 'up' ? 'open/toolbar' : 'open/dock';
    return;
  }
  if (key === 'open') { current.click(); return; }
  const horizontal = key === 'left' || key === 'right';
  const sign = key === 'left' || key === 'up' ? -1 : 1;
  const origin = current.getBoundingClientRect();
  const axis = horizontal ? 'x' : 'y', cross = horizontal ? 'y' : 'x';
  const center = r => ({x:r.left+r.width/2, y:r.top+r.height/2});
  const from = center(origin);
  const footerTop = (document.querySelector('footer')?.getBoundingClientRect().top ?? innerHeight);
  const inDock = !!current.closest('footer');
  let best = null, score = Infinity, dock = null, dockDistance = Infinity;
  for (const a of document.querySelectorAll('a[href]')) {
    if (a === current || a.tabIndex < 0) continue;
    const r = a.getBoundingClientRect(), to = center(r);
    if (!r.width || !r.height) continue;
    const targetDock = !!a.closest('footer');
    if (inDock && !targetDock && (key !== 'up' || r.top >= footerTop || r.bottom <= 0)) continue;
    if (!inDock && targetDock) {
      const gap = Math.abs(to.x - from.x);
      if (key === 'down' && gap < dockDistance) { dock = a; dockDistance = gap; }
      continue;
    }
    const advance = (to[axis] - from[axis]) * sign;
    if (advance < 2) continue;
    const overlap = horizontal ? Math.min(origin.bottom,r.bottom)-Math.max(origin.top,r.top)
                               : Math.min(origin.right,r.right)-Math.max(origin.left,r.left);
    const distance = advance + Math.abs(to[cross]-from[cross])*.55 + (overlap <= 0 ? 10000 : 0);
    if (distance < score) { score = distance; best = a; }
  }
  if (current.classList.contains('hero') && horizontal && score >= 10000)
    best = key === 'left' ? null : document.querySelector('#halls a');
  if (best || dock) selectItem(best || dock);
  else if (!horizontal && document.body.classList.contains('native-bars')) {
    const before = scrollY;
    window.scrollBy(0, sign * Math.max(50, innerHeight * .6));
    if (Math.abs(before - scrollY) < 1)
      location.href = 'open/' + (key === 'up' ? 'toolbar' : 'dock') + '?focus=' + encodeURIComponent(current.id);
  }
}
document.addEventListener('pointerdown', () => document.body.classList.remove('pad'), {passive:true});

let returnTarget;
function restoreMuseumFocus() {
  const target = document.getElementById(returnTarget);
  if (target && document.body.classList.contains('pad') && !document.hidden) selectItem(target);
}
window.addEventListener('focus', () => requestAnimationFrame(restoreMuseumFocus));
document.addEventListener('visibilitychange', () => {
  if (!document.hidden) requestAnimationFrame(restoreMuseumFocus);
});
document.addEventListener('click', event => {
  const card = event.target.closest('a');
  if (card) returnTarget = card.id;
});
function destination(id) {
  const a = link(id, id);
  a.href = 'open/'+encodeURIComponent(id)+'?focus='+encodeURIComponent(id);
  return a;
}
