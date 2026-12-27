// Menu TVs: o filtro, o número na tela e a lista que se atualiza sozinha.
(function () {
  const list = document.getElementById('tv-list');
  const filter = document.getElementById('tv-filter');
  let group = '';

  const identifying = document.getElementById('identifying');
  if (identifying) {
    setTimeout(() => {
      identifying.remove();
      document.querySelectorAll('.is-identifying').forEach(el => el.classList.remove('is-identifying'));
    }, 20000);
  }
  if (!list) return;

  function show() {
    if (!filter) return;
    const chosen = filter.querySelector('[data-group="' + group + '"]');
    if (!chosen) group = ''; // não sobrou nenhuma nesse grupo
    filter.querySelectorAll('button').forEach(b => b.setAttribute('aria-pressed', b.dataset.group === group));
    list.querySelectorAll('.tv-card').forEach(card => { card.hidden = group !== '' && card.dataset.group !== group; });
  }

  if (filter) {
    filter.addEventListener('click', e => {
      const button = e.target.closest('button');
      if (!button) return;
      group = button.dataset.group;
      show();
      window.dispatchEvent(new Event('resize')); // as prévias que estavam escondidas não têm tamanho
    });
  }

  let last = '';
  async function refresh() {
    // dentro da troca, o foco e as instruções abertas se perderiam
    if (document.hidden || list.contains(document.activeElement) || list.querySelector('details[open]')) return;
    const answer = await fetch(location.pathname, { credentials: 'same-origin' });
    if (!answer.ok || answer.redirected) return;
    const page = new DOMParser().parseFromString(await answer.text(), 'text/html');
    const fresh = page.getElementById('tv-list');
    if (!fresh || fresh.innerHTML === last) return;
    last = fresh.innerHTML;
    list.innerHTML = last;
    const buttons = page.getElementById('tv-filter');
    if (filter && buttons) filter.innerHTML = buttons.innerHTML;
    show();
    window.dispatchEvent(new Event('resize')); // desenha as prévias
  }
  setInterval(() => refresh().catch(() => { /* sem internet: tenta de novo na próxima */ }), 5000);
})();
