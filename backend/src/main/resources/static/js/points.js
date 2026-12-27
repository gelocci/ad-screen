// Mostra a mensalidade enquanto a pessoa escolhe os pontos. A conta é a mesma de PointPricing.monthlyFor.
(function () {
  const input = document.querySelector('[data-points]');
  if (!input) return;
  const out = document.getElementById('points-total');
  const price = Number(input.dataset.price);
  const every = Number(input.dataset.every);
  const percent = Number(input.dataset.percent);
  const current = Number(input.dataset.current || 0);
  const money = cents => (cents / 100).toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' });

  function refresh() {
    const total = current + (parseInt(input.value, 10) || 0);
    if (!price || total < 1) {
      out.textContent = '';
      return;
    }
    const discount = Math.round((total - total % every) * price * percent / 100);
    out.textContent = 'Mensalidade com ' + total + (total === 1 ? ' ponto: ' : ' pontos: ')
      + money(total * price - discount)
      + (discount ? ', já com ' + money(discount) + ' de desconto.' : '.');
  }

  input.addEventListener('input', refresh);
  refresh();
})();
