'use strict';
function renderMuseum(m) {
  for (const id of ['halls','feature','explore']) $(id).textContent = '';
  $('feature').hidden = !m.feature;
  applyMuseumTheme(m);
  $('guide').hidden = !m.guide;
  if (m.guide) {
    $('guidePortrait').src = 'art/' + m.guide;
    $('guideName').textContent = m.guideLabel;
  }
  document.title = 'AbyssME · ' + m.museum;
  $('exploreTitle').textContent = m.museum;
  renderSlides(m);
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
  for (const a of document.querySelectorAll('a[data-route]')) {
    a.href = 'open/' + encodeURIComponent(a.dataset.route) + '?focus=' + encodeURIComponent(a.id);
  }
  document.body.classList.toggle('pad', m.controller);
  if (m.controller || m.focus) selectItem($(m.focus) || currentSlide());
}

let deck = [], slide = 0, scrollTimer;
function currentSlide() { return $('slides').children[slide]; }
function shiftSlide(delta) {
  if (!deck.length) return;
  const next = (slide + delta + deck.length) % deck.length;
  showSlide(next, true);
}
function showSlide(index, move) {
  const track = $('slides'), hadFocus = track.contains(document.activeElement);
  const changed = slide !== index;
  slide = index;
  for (let i = 0; i < track.children.length; i++) {
    track.children[i].tabIndex = i === slide ? 0 : -1;
    track.children[i].setAttribute('aria-hidden', String(i !== slide));
  }
  if (move) track.scrollLeft = index * track.clientWidth;
  $('slidePosition').textContent = (index + 1) + ' / ' + deck.length;
  $('prevSlide').setAttribute('aria-label','‹ '+deck[(index+deck.length-1)%deck.length].title);
  $('nextSlide').setAttribute('aria-label',deck[(index+1)%deck.length].title+' ›');
  if (hadFocus) currentSlide().focus({preventScroll:true});
  if (changed) location.href = 'open/feature-'+deck[index].id+'?focus='+currentSlide().id;
}
function renderSlides(m) {
  $('slideLabel').textContent = m.tours;
  deck = m.slides;
  const track = $('slides');
  track.textContent = '';
  for (const item of deck) {
    const a = link('hero-'+item.id,item.id);
    a.className = 'hero';
    const copy = el('div'); copy.className = 'hero-copy';
    copy.append(el('small',m.tours),el('strong',item.title));
    a.append(tourArt(item),copy); track.append(a);
  }
  slide = Math.max(0, deck.findIndex(t => t.id === m.featuredId));
  showSlide(slide,true);
  $('prevSlide').onclick = () => shiftSlide(-1);
  $('nextSlide').onclick = () => shiftSlide(1);
}
$('slides').addEventListener('scroll', () => {
  clearTimeout(scrollTimer);
  scrollTimer = setTimeout(() => {
    const track = $('slides');
    if (track.clientWidth && deck.length) showSlide(Math.min(deck.length-1,Math.max(0,Math.round(track.scrollLeft / track.clientWidth))),false);
  }, 90);
},{passive:true});
new ResizeObserver(() => { if (deck.length) $('slides').scrollLeft = slide * $('slides').clientWidth; }).observe($('slides'));
