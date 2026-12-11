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
  if (m.reading) {
    const story = $('reader');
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
    if (m.sourcesLabel) {
      const sources = destination('sources');
      sources.textContent = m.sourcesLabel;
      story.append(sources);
    }
    const nav = el('nav');
    for (const dir of ['previous','next']) {
      if (!m[dir]) continue;
      const a = destination(dir);
      a.textContent = dir === 'previous' ? '‹ '+m[dir] : m[dir]+' ›';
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
      const cover = el('div'); cover.className = 'plate';
      const backdrop = picture(tour.cover); backdrop.className = 'backdrop'; cover.append(backdrop);
      const caption = el('div'); caption.className = 'caption';
      caption.append(el('h2',tour.title)); card.append(cover, caption);
      if (tour.seen !== undefined) {
        const count = el('span',tour.seen+' / '+tour.count);
        count.setAttribute('aria-label',m.visited+' '+count.textContent); caption.append(count);
        const meter = el('div'); meter.className = 'meter'; meter.setAttribute('aria-hidden','true');
        for (let i=0;i<tour.count;i++) meter.append(el(i<tour.seen?'b':'i'));
        card.append(meter);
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
      a.append(picture(stop.art),el('strong',stop.number+'. '+stop.title));
      if (stop.seen) { const mark = el('span','✓'); mark.setAttribute('aria-label', m.visited); a.append(mark); }
      if (stop.id === m.last) a.setAttribute('aria-current','step');
      li.append(a); $('stops').append(li);
    }
  }
  if (m.controller || m.focus) {
    const target = $(m.itinerary && !m.reading && m.last ? m.last : returnTarget) || document.querySelector('a[href]');
    if (target) selectItem(target);
  }
}
