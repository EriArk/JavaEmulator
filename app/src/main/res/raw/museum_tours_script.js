'use strict';
function renderMuseum(m) {
  returnTarget = m.focus || document.activeElement.id || returnTarget;
  applyMuseumTheme(m);
  document.title = $('title').textContent = m.title;
  $('open').textContent = m.open;
  $('back').textContent = m.back;
  $('covers').replaceChildren();
  $('stops').replaceChildren();
  $('reader').replaceChildren();
  $('reader').hidden = !m.reading;
  $('content').hidden = !!m.reading;
  document.body.classList.toggle('itinerary', !!m.itinerary);
  document.body.classList.toggle('pad', m.controller);
  document.body.classList.toggle('light-print', !m.dark);
  if (m.reading) {
    const story = showcase(m);
    if (m.sourcesLabel) {
      const sources = destination('sources');
      sources.textContent = m.sourcesLabel;
      story.append(sources);
    }
    const nav = el('nav');
    for (const dir of ['previous','next']) {
      if (!m[dir]) continue;
      const a = destination(dir);
      const hint = el('kbd',dir === 'previous' ? 'L1' : 'R1');
      a.append(hint,el('span',m[dir]));
      nav.append(a);
    }
    if (m.returnLabel) {
      const exit = destination('return-museum');
      exit.textContent = m.returnLabel;
      nav.append(exit);
    }
    story.append(nav);
  } else {
    for (const tour of m.covers) {
      const card = m.itinerary ? el('div') : destination(tour.id);
      card.className = 'tour';
      const cover = tourArt(tour);
      const caption = el('div'); caption.className = 'caption';
      caption.append(el('h2',tour.title)); card.append(cover, caption);
      if (tour.seen !== undefined) {
        const count = el('span',tour.seen+' / '+tour.count);
        count.setAttribute('aria-label',m.visited+' '+count.textContent);
        const meter = el('div'); meter.className = 'meter'; meter.setAttribute('aria-hidden','true');
        for (let i=0;i<tour.count;i++) meter.append(el(i<tour.seen?'b':'i'));
        const progress = el('div'); progress.className = 'progress';
        progress.append(meter, count); card.append(progress);
      }
      if (m.itinerary && m.last) {
        const resume = link('resume', m.last, m.resume+' ›');
        resume.href = 'open/'+encodeURIComponent(m.last)+'?focus=resume';
        card.append(resume);
      }
      $('covers').append(card);
    }
    for (const stop of m.stops) {
      const a = destination(stop.id), li = el('li');
      const pin = el('i', stop.seen ? '✓' : stop.number);
      pin.setAttribute('aria-hidden','true');
      a.setAttribute('aria-label',stop.number+'. '+stop.title+(stop.seen?', '+m.visited:''));
      a.classList.toggle('visited',stop.seen);
      a.append(pin,picture(stop.art),el('strong',stop.title));
      if (stop.id === m.last) a.setAttribute('aria-current','step');
      li.append(a); $('stops').append(li);
    }
  }
  if (m.controller || m.focus) {
    const target = $(m.itinerary && !m.reading && m.last ? m.last : returnTarget) || document.querySelector('a[href]');
    if (target) selectItem(target);
  }
}

function showcase(m) {
  const print = el('div');
  print.className = m.guide ? 'showcase guided' : 'showcase';
  print.dataset.step = m.step;
  print.dataset.count = m.devices.length;
  print.classList.toggle('left', !!m.guideLeft);
  print.append(museumScene(m.scene, m.step));
  for (const device of m.devices) {
    const link = destination(device.id);
    const label = el('span', device.title);
    link.append(picture(device.art),label);
    print.append(link);
  }
  if (m.guide) {
    const guide = picture(m.guide);
    guide.className = 'host';
    const stage = el('div');
    stage.className = 'guide-stage';
    stage.append(guide);
    print.append(stage);
  }
  const copy = el('div'), track = el('div');
  copy.className = 'copy';
  track.className = 'track';
  track.append(el('span',m.position));
  for (let i=1;i<=m.total;i++) track.append(el(i<=m.step?'b':'i'));
  copy.append(track,el('h2',m.heading),el('p',m.narration));
  $('reader').append(print,copy);
  return copy;
}

function turnPage(direction) {
  if (!$('reader').hidden)
    $(direction < 0 ? 'previous' : 'next')?.click();
}

let start;
const reader = $('reader');
reader.addEventListener('touchstart', e => {
  start = e.touches.length === 1 ? e.touches[0] : null;
}, {passive:true});
reader.addEventListener('touchcancel', () => { start = null; });
reader.addEventListener('touchend', e => {
  if (!start) return;
  const dx = e.changedTouches[0].clientX - start.clientX, dy = e.changedTouches[0].clientY - start.clientY;
  start = null;
  if (Math.abs(dx) > Math.max(48, Math.abs(dy)*2)) {
    if (e.cancelable) e.preventDefault();
    turnPage(dx < 0 ? 1 : -1);
  }
});
