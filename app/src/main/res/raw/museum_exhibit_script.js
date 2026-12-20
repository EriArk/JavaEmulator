'use strict';
const byId = id => document.getElementById(id);
const tabs = ['overview','history','gallery','games'];
const symbols = {
  overview:'M3 9 12 4 21 9H3Zm2 11h14M7 12v5m5-5v5m5-5v5',
  history:'M12 6C9 4 5 4 2 5v14c3-1 7-1 10 1 3-2 7-2 10-1V5c-3-1-7-1-10 1Zm0 0v14',
  gallery:'M3 4h18v16H3z M4 17l5-6 4 4 3-3 5 5 M16 8h.1',
  games:'M8 6h8c3 0 4 2 5 8 1 5-2 6-5 2l-1-1H9l-1 1c-3 4-6 3-5-2 1-6 2-8 5-8Z M6 11h5m-2.5-2.5v5m7.5-3h.1m2 2h.1'
};
function openSection(section) {
  const longForm = byId('reading').childElementCount > 0;
  byId('historyDevice').hidden = section === 'overview';
  byId('historyHeadline').hidden = byId('article').hidden = longForm;
  for (const id of tabs) {
    byId(id+'Pane').hidden = id !== section && !(id === 'history' && longForm && section === 'overview');
    const tab = byId(id);
    if (!tab) continue;
    if (id === section) tab.setAttribute('aria-current','page'); else tab.removeAttribute('aria-current');
  }
  window.scrollTo(0,0);
  if (document.body.classList.contains('pad')) byId(section).focus({preventScroll:true});
}
function renderMuseum(m) {
  document.documentElement.dataset.lighting = m.lighting;
  document.documentElement.lang = m.lang;
  document.documentElement.style.colorScheme = m.dark ? 'dark' : 'light';
  for (const key of ['bg','surface','ink','dim','accent','on-accent'])
    document.documentElement.style.setProperty('--'+key,m[key]);
  document.title = m.device;
  byId('gamesDevice').textContent = m.device;
  document.body.classList.toggle('native-bars', m.nativeBars);
  document.querySelector('header').hidden = !!m.nativeBars;
  byId('gameStatus').textContent = m.waiting;
  restoreGame = m.controller && m.section === 'games' ? m.focus : null;
  for (const id of ['exhibit','device','headline','article','sources','credit'])
    byId(id).textContent = m[id];
  byId('intro').textContent = m.article;
  byId('illustration').textContent = m.illustration;
  byId('about').textContent = m.aboutEdition;
  byId('label-refs').textContent = m.sources;
  const reading = byId('reading');
  reading.textContent = '';
  for (const [index,part] of (m.reading || []).entries()) {
    const chapter = document.createElement('section');
    if (part.group) {
      const group = document.createElement('p');
      group.className = 'group'; group.textContent = part.group;
      chapter.append(group);
    }
    const h = document.createElement('h3');
    h.textContent = part.heading;
    chapter.append(h);
    for (const text of part.paragraphs) {
      const p = document.createElement('p');
      p.textContent = text; chapter.append(p);
    }
    const link = document.createElement('a');
    link.id = 'refs-' + index;
    link.className = 'citation';
    link.href = 'open/' + link.id + '?focus=' + link.id;
    link.textContent = m.sources;
    link.setAttribute('aria-label', m.sources + ' · ' + part.heading);
    chapter.append(link); reading.append(chapter);
  }
  byId('historyDevice').textContent = byId('galleryDevice').textContent = m.device;
  byId('historyHeadline').textContent = m.headline;
  byId('metadata').textContent = [m.year,m.maker,m.country].filter(Boolean).join(' · ');
  byId('note').hidden = !m.note;
  byId('note').textContent = m.note || '';
  byId('note-refs').hidden = !m.noteReferences;
  byId('note-refs').textContent = m.noteReferences || '';
  for (const img of [byId('deviceImage'),byId('fullImage')]) {
    img.parentElement.hidden = !m.art;
    if (m.art) { img.src = 'art/'+m.art; img.alt = m.device; }
  }
  byId('archivePhoto').hidden = !m.photo;
  if (m.photo) {
    byId('photoImage').src = 'museum-photos/' + m.photo.file;
    byId('photoImage').alt = m.device;
    byId('photoSource').textContent = m.photograph + ' · ' + m.photo.author + ' · ' + m.photo.license;
  }
  byId('facts').textContent = '';
  for (const [name,value] of m.facts) {
    const group = document.createElement('div'), term = document.createElement('dt'), desc = document.createElement('dd');
    term.textContent = name; desc.textContent = value;
    group.append(term,desc); byId('facts').append(group);
  }
  const nav = byId('sections');
  nav.textContent = '';
  for (const id of tabs) {
    if ((id === 'games' && !m.hasGames) || (id === 'gallery' && !m.art)) continue;
    const a = document.createElement('a'), caption = document.createElement('span');
    a.id = id; a.href = 'open/'+id+'?focus='+id; caption.textContent = m[id];
    const ns = 'http://www.w3.org/2000/svg', svg = document.createElementNS(ns,'svg'), path = document.createElementNS(ns,'path');
    svg.setAttribute('aria-hidden','true'); svg.setAttribute('viewBox','0 0 24 24');
    path.setAttribute('d',symbols[id]); svg.append(path); a.append(svg,caption); nav.append(a);
  }
  document.body.classList.toggle('pad',m.controller);
  openSection(byId(m.section) ? m.section : 'overview');
  if (m.controller && m.focus && byId(m.focus)?.offsetWidth) byId(m.focus).focus({preventScroll:true});
  requestAnimationFrame(() => {
    if (m.openNote) byId('note').scrollIntoView({block:'center'});
    else if (m.scroll > 0) window.scrollTo(0,m.scroll);
  });
}
function museumKey(key) {
  document.body.classList.add('pad');
  const nav = [...byId('sections').children], active = document.activeElement;
  const current = document.querySelector('[aria-current="page"]');
  if (!active.matches('a')) { current.focus({preventScroll:true}); if (key === 'open') return; }
  const focused = document.activeElement;
  if (key === 'open') { focused.click(); return; }
  if (current.id === 'games' && gameKey(focused,key)) return;
  if (key === 'left' || key === 'right') {
    const index = nav.indexOf(focused);
    nav[index < 0 ? nav.indexOf(current) : Math.max(0,Math.min(nav.length-1,index+(key==='left'?-1:1)))].focus({preventScroll:true});
    return;
  }
  const down = key === 'down', before = scrollY;
  const topBar = document.body.classList.contains('native-bars');
  const height = document.querySelector('footer').offsetHeight;
  const top = topBar ? height : 0, bottom = innerHeight - (topBar ? 0 : height);
  const links = [...document.querySelectorAll('article:not([hidden]) .citation')].filter(a=>a.offsetWidth);
  const sequence = down ? links : links.reverse();
  const i = sequence.indexOf(focused);
  const visible = a => {
    const rect = a.getBoundingClientRect();
    return rect.top >= top && rect.bottom <= bottom;
  };
  // Never jump over unread paragraphs, or past a chapter's references.
  const next = sequence.slice(i + 1).find(visible);
  if (next) { next.focus({preventScroll:true}); return; }
  window.scrollBy(0,(down ? 1 : -1) * Math.max(40,(bottom-top)*.48));
  if (Math.abs(scrollY - before) > 1) {
    if (i >= 0 && !visible(focused)) current.focus({preventScroll:true});
    return;
  }
  if (!down && !before && i >= 0) current.focus({preventScroll:true});
  else if (document.body.classList.contains('native-bars'))
    location.href = 'open/' + (down ? 'dock' : 'toolbar') + '?focus=' + focused.id;
  else current.focus({preventScroll:true});
}
new ResizeObserver(entries => document.documentElement.style.setProperty('--dock-height',entries[0].target.offsetHeight+'px')).observe(document.querySelector('footer'));
document.addEventListener('pointerdown',()=>document.body.classList.remove('pad'),{passive:true});

let restoreGame;
function renderGames(rows, status) {
  const list = byId('gameRows');
  const previous = list.contains(document.activeElement) ? document.activeElement.id : restoreGame;
  restoreGame = null;
  byId('gameStatus').textContent = rows.length ? '' : status;
  // Reuse the focused link and its image as queue progress changes.
  const keep = new Set();
  rows.forEach((game,index) => {
    let entry = byId(game.id)?.parentElement;
    if (!entry) {
      entry = document.createElement('div');
      entry.className = 'gameRow';
      const link = document.createElement('a'), action = document.createElement('a');
      link.id = game.id; action.id = 'action-'+game.id;
      for (const a of [link,action]) a.href = 'open/'+a.id+'?focus='+a.id;
      const art = document.createElement('img'), title = document.createElement('span');
      art.alt = ''; art.loading = 'lazy';
      if (game.icon) {
        art.addEventListener('error',()=>{ art.src = 'art/'+game.art; },{once:true});
        art.src = 'icon/'+game.id;
      } else art.src = game.cover || 'art/'+game.art;
      title.append(document.createElement('strong'),document.createElement('small'));
      link.append(art,title); entry.append(link,action);
    }
    const [link,action] = entry.children;
    link.querySelector('strong').textContent = game.title;
    link.querySelector('small').textContent = game.detail || '';
    action.textContent = game.label;
    action.setAttribute('aria-disabled',String(!game.enabled));
    action.setAttribute('aria-label',game.label+' · '+game.title);
    if (list.children[index] !== entry) list.insertBefore(entry,list.children[index] || null);
    keep.add(entry);
  });
  for (const child of [...list.children]) if (!keep.has(child)) child.remove();
  if (previous && !byId('gamesPane').hidden) {
    const dest = byId(previous) || byId('games');
    if (dest !== document.activeElement) dest.focus();
  }
}
function gameKey(focused,key) {
  const list = byId('gameRows'), row = focused.closest('.gameRow');
  let target;
  if (!row) {
    if (document.body.classList.contains('native-bars') && (key === 'up' || !list.firstElementChild)) return false;
    if (key !== 'up' && key !== 'down') return false;
    target = list.firstElementChild?.firstElementChild;
  } else if (key === 'left' || key === 'right') {
    target = row.children[key === 'right' ? 1 : 0];
  } else {
    const next = key === 'up' ? row.previousElementSibling : row.nextElementSibling;
    target = next?.children[row.lastElementChild === focused ? 1 : 0];
  }
  if (target) {
    target.focus({preventScroll:true});
    target.scrollIntoView({block:'nearest'});
  } else if (key === 'down' && document.body.classList.contains('native-bars')) location.href = 'open/dock?focus=games';
  else byId('games').focus({preventScroll:true});
  return true;
}
