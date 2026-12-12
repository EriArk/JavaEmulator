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
  document.body.classList.toggle('japan', !!m.showcase);
  if (m.reading) {
    const story = m.showcase ? showcase(m) : $('reader');
    if (!m.showcase) {
      if (m.guide) {
        const guide = picture(m.guide); guide.className = 'reader-guide'; story.append(guide);
      }
      story.append(el('small', m.position), el('h2', m.heading), el('p', m.narration));
      const devices = el('div'); devices.className = 'device-links';
      for (const device of m.devices) {
        const a = destination(device.id);
        a.append(picture(device.art), el('span', device.title)); devices.append(a);
      }
      story.append(devices);
    }
    if (m.sourcesLabel) {
      const sources = destination('sources');
      sources.textContent = m.sourcesLabel;
      story.append(sources);
    }
    const nav = el('nav');
    for (const dir of ['previous','next']) {
      if (!m[dir]) continue;
      const a = destination(dir);
      if (m.showcase) {
        const hint = el('kbd',dir === 'previous' ? 'L1' : 'R1');
        a.append(hint,el('span',m[dir]));
      } else a.textContent = dir === 'previous' ? '‹ '+m[dir] : m[dir]+' ›';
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
      if (m.showcase) {
        const pin = el('i', stop.seen ? '✓' : stop.number);
        pin.setAttribute('aria-hidden','true');
        a.setAttribute('aria-label',stop.number+'. '+stop.title+(stop.seen?', '+m.visited:''));
        a.classList.toggle('visited',stop.seen);
        a.append(pin,picture(stop.art),el('strong',stop.title));
      } else a.append(picture(stop.art),el('strong',stop.number+'. '+stop.title));
      if (!m.showcase && stop.seen) { const mark = el('span','✓'); mark.setAttribute('aria-label', m.visited); a.append(mark); }
      if (stop.id === m.last) a.setAttribute('aria-current','step');
      li.append(a); $('stops').append(li);
    }
  }
  if (m.controller || m.focus) {
    const target = $(m.itinerary && !m.reading && m.last ? m.last : returnTarget) || document.querySelector('a[href]');
    if (target) selectItem(target);
  }
}

// Japan's six stops share a landscape, from morning through night.
function showcase(m) {
  const print = el('div');
  print.className = m.guide ? 'showcase guided' : 'showcase';
  print.dataset.step = m.step;
  print.append($('japan-scene').content.cloneNode(true));
  for (const device of m.devices) {
    const link = destination(device.id);
    const label = el('span', device.title);
    link.append(picture(device.art),label);
    print.append(link);
  }
  if (m.guide) {
    const guide = picture(m.guide);
    guide.className = 'host';
    print.append(guide);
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
  if (document.body.classList.contains('japan') && !$('reader').hidden)
    $(direction < 0 ? 'previous' : 'next')?.click();
}

let start;
const reader = $('reader');
reader.addEventListener('touchstart', e => {
  start = e.touches.length === 1 ? e.touches[0] : null;
}, {passive:true});
reader.addEventListener('touchcancel', () => { start = null; });
reader.addEventListener('touchend', e => {
  if (!start || !document.body.classList.contains('japan')) return;
  const dx = e.changedTouches[0].clientX - start.clientX, dy = e.changedTouches[0].clientY - start.clientY;
  start = null;
  if (Math.abs(dx) > Math.max(48, Math.abs(dy)*2)) {
    if (e.cancelable) e.preventDefault();
    turnPage(dx < 0 ? 1 : -1);
  }
});
