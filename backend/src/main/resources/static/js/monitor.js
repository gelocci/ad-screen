// O botão Testar e as miniaturas das TVs, no painel de quem administra o AdScreen.
(function () {
  const PATIENCE_MS = 20000; // a TV pergunta a cada 4 segundos
  const wait = ms => new Promise(done => setTimeout(done, ms));

  async function test(button) {
    const answer = document.getElementById(button.dataset.answer);
    const say = (text, look) => { answer.textContent = text; answer.className = 'test-answer ' + look; };
    button.disabled = true;
    say('Testando...', '');
    try {
      const url = button.dataset.test;
      const asked = await fetch(url, { method: 'POST', credentials: 'same-origin' });
      if (!asked.ok || asked.redirected) throw new Error();
      const end = Date.now() + PATIENCE_MS;
      let ms = null;
      while (ms === null && Date.now() < end) {
        await wait(500);
        const result = await fetch(url, { credentials: 'same-origin' });
        if (!result.ok || result.redirected) throw new Error();
        ms = (await result.json()).ms;
      }
      if (ms === null) say('Não respondeu', 'is-bad');
      else say('Respondeu em ' + (ms / 1000).toLocaleString('pt-BR', { minimumFractionDigits: 1, maximumFractionDigits: 1 }) + ' s', 'is-good');
    } catch (e) {
      say('Não deu para testar agora', 'is-bad');
    }
    button.disabled = false;
  }

  document.addEventListener('click', e => {
    const button = e.target.closest('[data-test]');
    if (button) test(button);
  });

  // fechada, a miniatura não tem tamanho para ser desenhada
  document.querySelectorAll('.groups details').forEach(group => group.addEventListener('toggle', () => {
    if (!group.open || group.drawn) return;
    group.drawn = true;
    group.querySelectorAll('.ad-preview[data-ad]').forEach(box => Ad.preview(box, JSON.parse(box.dataset.ad), box.dataset.city));
  }));
})();
