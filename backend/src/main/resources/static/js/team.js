// Menu Usuários: a confirmação antes de excluir e o botão de copiar o link.
document.addEventListener('click', e => {
  const ask = e.target.closest('[data-ask]');
  if (ask) {
    const box = document.getElementById(ask.getAttribute('aria-controls'));
    box.hidden = !box.hidden;
    ask.setAttribute('aria-expanded', !box.hidden);
    if (!box.hidden) box.querySelector('[data-cancel]').focus();
    return;
  }
  const cancel = e.target.closest('[data-cancel]');
  if (cancel) {
    const box = cancel.closest('.team-ask');
    const opener = document.querySelector('[aria-controls="' + box.id + '"]');
    box.hidden = true;
    opener.setAttribute('aria-expanded', false);
    opener.focus();
    return;
  }
  const copy = e.target.closest('[data-copy]');
  if (copy) {
    const link = document.getElementById(copy.dataset.copy);
    link.select();
    navigator.clipboard.writeText(link.value).then(() => { copy.textContent = 'Link copiado'; }, () => {});
  }
});
