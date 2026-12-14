'use strict';
const viewer = $('viewer');
let frames = [], frame = -1;

function renderFrames(m) {
  const thumbs = $('thumbs');
  $('gallery').hidden = !m.frames.length;
  $('galleryLabel').textContent = m.galleryLabel;
  $('viewerTitle').textContent = m.title;
  $('dismiss').setAttribute('aria-label', m.close);
  viewer.lang = m.lang;
  if (frames.join('|') !== m.frames.join('|')) {
    frames = m.frames;
    thumbs.textContent = '';
    frames.forEach((src, index) => {
      const a = destination('frame-' + index);
      a.setAttribute('aria-label', m.galleryLabel + ' · ' + (index + 1) + ' / ' + frames.length);
      const img = el('img'); img.alt = '';
      img.onerror = () => {
        a.hidden = true;
        if (![...thumbs.children].some(link => !link.hidden)) $('gallery').hidden = true;
      };
      img.src = src;
      a.append(img); thumbs.append(a);
    });
  }
  showFrame(m.frame);
}

function showFrame(index) {
  if (index < 0 || index >= frames.length) {
    if (viewer.open) {
      viewer.close();
      const previous = $('frame-' + frame);
      if (previous) selectItem(previous);
    }
    frame = -1;
    return;
  }
  frame = index;
  $('frameImage').src = frames[index];
  $('frameImage').alt = $('viewerTitle').textContent + ' · ' + (index + 1);
  $('position').textContent = (index + 1) + ' / ' + frames.length;
  for (const [id, offset] of [['previous', -1], ['next', 1]]) {
    const control = $(id), target = index + offset;
    control.disabled = target < 0 || target >= frames.length;
    control.hidden = frames.length < 2;
    control.setAttribute('aria-label', control.disabled ? control.textContent : $('frame-'+target).getAttribute('aria-label'));
  }
  if (!viewer.open) viewer.showModal();
}

function pageFrame(delta) {
  const next = frame + delta;
  if (next >= 0 && next < frames.length) location.href = 'open/frame-' + next;
}
function closeViewer() { location.href = 'open/close-frame'; }

function editionKey(key) {
  if (!viewer.open) { museumKey(key); return; }
  document.body.classList.add('pad');
  if (key === 'left' || key === 'right') pageFrame(key === 'left' ? -1 : 1);
  else if (key === 'open') closeViewer();
}
$('previous').onclick = () => pageFrame(-1);
$('next').onclick = () => pageFrame(1);
$('dismiss').onclick = closeViewer;
viewer.addEventListener('cancel', e => { e.preventDefault(); closeViewer(); });
let swipe;
const image = $('frameImage');
image.onpointerdown = e => {
  if (!e.isPrimary) return;
  swipe = {x:e.clientX,y:e.clientY};
  image.setPointerCapture(e.pointerId);
};
image.onpointercancel = () => { swipe = null; };
image.onpointerup = e => {
  if (!e.isPrimary || !swipe) return;
  const dx = e.clientX - swipe.x, dy = e.clientY - swipe.y;
  swipe = null;
  if (Math.abs(dx) >= 32 && Math.abs(dx) > Math.abs(dy) * 1.4) pageFrame(dx < 0 ? 1 : -1);
};

function renderMuseum(m) {
  document.body.classList.toggle('native-bars', m.nativeBars);
  applyMuseumTheme(m);
  for(const key of ['title','platform','author','notice','action']) $(key).textContent=m[key];
  const platform = $('platform');
  if (m.device) {
    platform.href = 'open/device?focus=platform';
    platform.textContent = m.platform === m.device ? m.platform : m.platform+' · '+m.device;
  } else platform.removeAttribute('href');
  $('metadata').textContent=[m.version,m.size,m.license].join(' · ');
  $('genres').textContent = '';
  $('genres').append(...(m.genres || []).map(tag => {
    const link = destination('genre-' + tag.id);
    link.textContent = tag.name;
    return link;
  }));
  $('description').textContent=m.description || '';
  $('art').src=m.cover || 'art/'+m.art;
  $('license').textContent=m.licenseLabel;
  if(m.ready) $('action').href='open/game-action?focus=action';
  else $('action').removeAttribute('href');
  $('source').hidden = !m.source;
  if (m.source) {
    $('source').textContent = m.source;
    $('source').href = 'open/source?focus=source';
  }
  $('license').onclick=e=>{
    e.preventDefault();
    $('credits').hidden=!$('credits').hidden;
    $('license').setAttribute('aria-expanded',String(!$('credits').hidden));
    if(!$('credits').hidden) $('credits').scrollIntoView({block:'nearest'});
  };
  renderFrames(m);
  if(!viewer.open && m.controller && (m.ready || !m.available) && !document.activeElement.matches('a[href]'))
    selectItem($(m.focus)?.matches('a[href]') ? $(m.focus) : ($('action').matches('[href]') ? $('action') : $('license')));
}
