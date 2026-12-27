// O Dashboard se atualiza sozinho, trocando só as partes que mudaram no servidor.
(function () {
  var PARTS = ['dash-counts', 'dash-alerts', 'dash-now', 'dash-ending'];
  var last = {};
  var dialog = document.getElementById('activate');

  document.addEventListener('click', function (e) {
    if (dialog && e.target.closest('[data-activate]')) dialog.showModal();
  });

  // dentro da troca, o foco e as instruções abertas se perderiam
  function busy(part) {
    return part.contains(document.activeElement) || part.querySelector('details[open]');
  }

  function update(html) {
    var page = new DOMParser().parseFromString(html, 'text/html');
    PARTS.forEach(function (id) {
      var part = document.getElementById(id);
      var fresh = page.getElementById(id);
      if (!fresh || last[id] === fresh.innerHTML || busy(part)) return;
      last[id] = fresh.innerHTML;
      part.innerHTML = fresh.innerHTML;
      part.querySelectorAll('.ad-preview[data-ad]').forEach(function (box) {
        Ad.preview(box, JSON.parse(box.dataset.ad), box.dataset.city);
      });
    });
  }

  function refresh() {
    if (document.hidden) return;
    fetch(location.pathname, { credentials: 'same-origin' }).then(function (answer) {
      // a sessão acabou: a resposta é a página de entrada
      return answer.ok && !answer.redirected ? answer.text().then(update) : null;
    }).catch(function () { /* sem internet: tenta de novo na próxima */ });
  }

  setInterval(refresh, 3000);
  document.addEventListener('visibilitychange', refresh);
})();
