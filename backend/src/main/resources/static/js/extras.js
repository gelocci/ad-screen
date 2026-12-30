// Os serviços à parte: aparecem hachurados para a organização que não contratou.
const Extras = (() => {
  // o mapa ainda não existe: fica hachurado para todo mundo
  const NAMES = { TRAFFIC: 'Trânsito', REVIEWS: 'Avaliações do Google', MAP: 'Mapa' };
  const having = service => (document.getElementById('live')?.dataset[service] || '').split(' ').filter(Boolean);
  const SERVICES = { TRAFFIC: having('roadTraffic'), REVIEWS: having('googleReviews'), PREMIUM: having('premiumAds') };
  const client = document.getElementById('organizationId');
  // o admin da plataforma escolhe o cliente no formulário
  const has = service => !!SERVICES[service] && !!(client && client.value ? SERVICES[service].includes(client.value) : SERVICES[service].length);
  const isLocked = kind => !!NAMES[kind] && !has(kind);

  // box tem um botão ou link para cada conteúdo, e kindOf diz qual é.
  function watch(box, kindOf) {
    const note = document.createElement('p');
    note.className = 'extra-note';
    note.setAttribute('role', 'status');
    note.hidden = true;
    box.after(note);
    const mark = () => {
      note.hidden = true;
      [...box.children].filter(el => NAMES[kindOf(el)]).forEach(el => {
        const locked = isLocked(kindOf(el));
        el.classList.toggle('is-extra', locked);
        el.querySelector('small')?.remove();
        if (!locked) return;
        const tag = document.createElement('small');
        tag.textContent = 'Serviço à parte';
        el.append(tag);
      });
    };
    client?.addEventListener('change', mark);
    box.addEventListener('click', event => {
      const el = [...box.children].find(child => child.contains(event.target));
      note.hidden = true;
      if (!el || !isLocked(kindOf(el))) return;
      event.preventDefault();
      event.stopImmediatePropagation();
      note.innerHTML = '<strong></strong>: serviço à parte. <a href="/contact" target="_blank" rel="noopener">Fale conosco</a>';
      note.firstChild.textContent = NAMES[kindOf(el)];
      note.hidden = false;
    }, true);
    mark();
  }

  return { NAMES, has, isLocked, watch };
})();
