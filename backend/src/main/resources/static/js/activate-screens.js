// Ativar TVs: o resumo acompanha as TVs marcadas. Os valores vêm prontos do servidor, um para cada quantidade.
(function () {
  const form = document.getElementById('activate');
  const button = document.getElementById('confirm');
  const payment = document.getElementById('payment');

  function put(id, text) {
    const place = document.getElementById(id);
    if (place) place.textContent = text;
  }

  function update() {
    const count = form.querySelectorAll('[name=screens]:checked').length;
    const step = window.STEPS[count];
    const paying = step.buys && !!payment;
    const forbidden = step.buys && form.dataset.mayBuy !== 'true';
    put('after', 'Com ' + step.screens + (step.screens === 1 ? ' TV' : ' TVs'));
    put('monthly', step.monthly + ' por mês');
    put('now', step.now);
    if (payment) payment.hidden = payment.disabled = !paying;
    document.getElementById('ask').hidden = !forbidden;
    button.disabled = count === 0 || forbidden;
    button.textContent = count === 0 ? 'Escolha uma TV'
      : (paying ? 'Pagar e ativar ' : 'Ativar ') + (count === 1 ? 'a TV' : 'as ' + count + ' TVs');
  }

  form.addEventListener('change', update);
  form.addEventListener('submit', () => { button.disabled = true; });
  window.addEventListener('pageshow', update); // ao voltar, o navegador devolve as marcas que estavam na página
  update();
})();
