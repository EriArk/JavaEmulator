'use strict';
let returnTarget;
function restoreTourFocus() {
  const target = document.getElementById(returnTarget);
  if (target && document.body.classList.contains('pad') && !document.hidden) selectItem(target);
}
window.addEventListener('focus', () => requestAnimationFrame(restoreTourFocus));
document.addEventListener('visibilitychange', () => {
  if (!document.hidden) requestAnimationFrame(restoreTourFocus);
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
function renderMuseum(m) {
  const previous = document.activeElement.id;
  returnTarget = m.focus || previous || returnTarget;
  applyMuseumTheme(m);
  document.title = $('title').textContent = m.title;
  $('open').textContent = m.open;
  $('back').textContent = m.back;
  $('covers').replaceChildren();
  $('stops').replaceChildren();
  document.body.classList.toggle('itinerary', !m.index);
  document.body.classList.toggle('pad', m.controller);
  for (const tour of m.covers) {
    const card = m.index ? destination(tour.id) : el('div');
    card.className = 'tour';
    const cover = el('div'); cover.className = 'plate';
    const backdrop = picture(tour.cover); backdrop.className = 'backdrop'; cover.append(backdrop);
    if (tour.devices.length) {
      const group = el('div'); group.className = 'objects';
      for (const id of tour.devices) group.append(picture(id));
      cover.append(group);
    }
    const caption = el('div'); caption.className = 'caption';
    const count = el('span',tour.seen+' / '+tour.count);
    count.setAttribute('aria-label',m.visited+' '+count.textContent);
    caption.append(el('h2',tour.title),count);
    const meter = el('div'); meter.className = 'meter'; meter.setAttribute('aria-hidden','true');
    for (let i=0;i<tour.count;i++) meter.append(el(i<tour.seen?'b':'i'));
    card.append(cover,caption,meter); $('covers').append(card);
  }
  for (const stop of m.stops) {
    const a = destination(stop.id), li = el('li'), copy = el('div');
    copy.append(el('strong',stop.title),el('small',stop.detail));
    a.append(picture(stop.art),copy); li.append(a); $('stops').append(li);
  }
  if (m.controller || m.focus) {
    const target = $(returnTarget) || document.querySelector('a[href]');
    if (target) selectItem(target);
  }
}
