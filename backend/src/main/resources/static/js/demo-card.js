// Os campos acompanham o cartão de teste escolhido.
(function () {
  const sample = document.getElementById('sample');
  function show() {
    const { digits, expires } = sample.selectedOptions[0].dataset;
    document.getElementById('number').value = '•••• •••• •••• ' + digits;
    document.getElementById('expires').value = expires;
  }
  sample.addEventListener('change', show);
  window.addEventListener('pageshow', show); // ao voltar, o navegador devolve a escolha
})();
