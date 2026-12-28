// O Pix na tela: copiar o código e seguir sozinho quando ele é pago ou vence.
(function () {
  const pix = document.getElementById('pix');
  if (!pix) return;
  const code = document.getElementById('code');
  const copy = document.getElementById('copy');

  copy.addEventListener('click', async () => {
    try {
      await navigator.clipboard.writeText(code.value);
    } catch { // navegador antigo ou sem permissão
      code.select();
      if (!document.execCommand('copy')) return; // fica selecionado para a pessoa copiar
    }
    copy.textContent = 'Código copiado';
    setTimeout(() => { copy.textContent = 'Copiar código'; }, 3000);
  });

  async function check() {
    if (document.hidden) return;
    try {
      const answer = await fetch(pix.dataset.waiting, { credentials: 'same-origin' });
      if (answer.ok && !answer.redirected && await answer.json() === false) location.reload();
    } catch { /* sem internet: tenta de novo na próxima */ }
  }
  setInterval(check, 4000);
  document.addEventListener('visibilitychange', check); // voltou do aplicativo do banco
})();
