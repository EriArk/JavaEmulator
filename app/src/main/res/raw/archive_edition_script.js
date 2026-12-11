'use strict';
function renderMuseum(m) {
  applyMuseumTheme(m);
  for(const key of ['title','platform','author','notice','action']) $(key).textContent=m[key];
  $('metadata').textContent=[m.version,m.size,m.license].join(' · ');
  $('description').textContent=m.description || '';
  $('art').src='art/'+m.art;
  $('license').textContent=m.licenseLabel;
  if(m.ready) $('action').href='open/game-action?focus=action';
  else $('action').removeAttribute('href');
  $('license').onclick=e=>{
    e.preventDefault();
    $('notice').hidden=!$('notice').hidden;
    $('license').setAttribute('aria-expanded',String(!$('notice').hidden));
    if(!$('notice').hidden) $('notice').scrollIntoView({block:'nearest'});
  };
  if(m.controller && !document.activeElement.matches('a[href]')) selectItem(document.querySelector('a[href]'));
}
