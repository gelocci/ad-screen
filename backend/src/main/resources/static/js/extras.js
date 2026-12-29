// Os serviços à parte: aparecem hachurados para a organização que não contratou.
const Extras = (() => {
  // o mapa ainda não existe: fica hachurado para todo mundo
  const NAMES = { TRAFFIC: 'Trânsito', MAP: 'Mapa' };
  const allowed = (document.getElementById('live')?.dataset.roadTraffic || '').split(' ').filter(Boolean);
  const client = document.getElementById('organizationId');
  // o admin da plataforma escolhe o cliente no formulário
  const isLocked = kind => !!NAMES[kind] && !(kind === 'TRAFFIC' && (client && client.value ? allowed.includes(client.value) : allowed.length));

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
      note.innerHTML = '<strong></strong> é um serviço à parte. <a href="/contact" target="_blank" rel="noopener">Fale conosco</a>';
      note.firstChild.textContent = NAMES[kindOf(el)];
      note.hidden = false;
    }, true);
    mark();
  }

  return { NAMES, isLocked, watch };
})();
