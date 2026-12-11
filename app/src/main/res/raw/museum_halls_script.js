'use strict';
function renderMuseum(m) {
  const previous = document.activeElement.id;
  applyMuseumTheme(m);
  document.title = $('title').textContent = m.title;
  $('open').textContent = m.open;
  $('back').textContent = m.back;
  document.body.classList.toggle('pad', m.controller);
  document.body.classList.toggle('hall-index', m.index);
  $('tools').hidden = m.index || m.editing;
  $('search').querySelector('span').textContent = m.query || m.search;
  $('search').setAttribute('aria-label', m.query ? m.search+' · '+m.query : m.search);
  $('clear').hidden = !m.query;
  $('clear').textContent = m.clear;
  $('empty').hidden = m.cards.length !== 0;
  $('empty').textContent = m.empty;
  const cards = $('cards');
  cards.classList.toggle('timeline', !!m.timeline);
  cards.replaceChildren();
  for (const model of m.cards) {
    const card = destination(model.id), art = el('div'), text = el('div');
    art.className = 'display'; text.className = 'caption';
    if (m.timeline) {
      art.append(picture(model.deviceArt));
      text.append(el('strong',model.title),el('small',model.device));
      card.setAttribute('aria-label',model.title+' · '+model.device+' · '+model.count.toLocaleString(m.lang));
    } else if (m.index) {
      for (const id of model.art) art.append(picture(id));
      text.append(el('strong',model.title),el('span',model.count.toLocaleString(m.lang)));
    } else {
      art.append(picture(model.art),el('small',model.year));
      text.append(el('strong',model.title),el('small',model.detail));
    }
    card.append(art,text); cards.append(card);
  }
  if (!m.editing && (m.controller || m.focus)) {
    const selected = $(m.focus || previous);
    const target = !m.focusResults && selected?.offsetWidth ? selected : (cards.firstElementChild || $('search'));
    returnTarget = target.id; selectItem(target);
  }
}
