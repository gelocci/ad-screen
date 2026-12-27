// Pagar as TVs: o resumo acompanha as TVs marcadas e o tempo escolhido. Os valores vêm prontos do servidor.
(function () {
  const form = document.getElementById('activate');
  const button = document.getElementById('confirm');
  const payment = document.getElementById('payment');
  const period = document.getElementById('period');

  function put(id, text) {
    const place = document.getElementById(id);
    if (!place) return;
    place.textContent = text || '';
    const row = place.closest('[data-row]');
    if (row) row.hidden = !text;
  }

  function update() {
    const count = form.querySelectorAll('[name=screens]:checked').length;
    const paying = count > 0 && !!payment;
    const forbidden = count > 0 && form.dataset.mayBuy !== 'true';
    if (period) {
      const chosen = form.querySelector('[name=months]:checked');
      const bill = window.STEPS[count].bills[chosen.value];
      put('what', count > 0 ? count + (count === 1 ? ' TV por ' : ' TVs por ') + chosen.dataset.label : null);
      put('full', count > 0 ? bill.full : null);
      put('by-screens', bill.byScreens && '- ' + bill.byScreens);
      put('by-time', bill.byTime && '- ' + bill.byTime);
      put('now', bill.total);
      put('until', count > 0 ? chosen.dataset.until : null);
    }
    if (payment) payment.hidden = payment.disabled = !paying;
    document.getElementById('ask').hidden = !forbidden;
    button.disabled = count === 0 || forbidden;
    button.textContent = count === 0 ? 'Escolha uma TV'
      : paying ? 'Pagar e continuar' : 'Continuar';
  }

  form.addEventListener('change', update);
  form.addEventListener('submit', () => { button.disabled = true; });
  window.addEventListener('pageshow', update); // ao voltar, o navegador devolve as marcas que estavam na página
  update();
})();
