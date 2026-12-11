'use strict';
function renderMuseum(m) {
  applyMuseumTheme(m);
  for(const key of ['title','platform','author','notice','action']) $(key).textContent=m[key];
  const platform = $('platform');
  if (m.device) {
    platform.href = 'open/device?focus=platform';
    platform.textContent = m.platform === m.device ? m.platform : m.platform+' · '+m.device;
  } else platform.removeAttribute('href');
  $('metadata').textContent=[m.version,m.size,m.license].join(' · ');
  $('description').textContent=m.description || '';
  $('art').src='art/'+m.art;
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
  if(m.controller && !document.activeElement.matches('a[href]'))
    selectItem($(m.focus)?.matches('a[href]') ? $(m.focus) : ($('action').matches('[href]') ? $('action') : $('license')));
}
