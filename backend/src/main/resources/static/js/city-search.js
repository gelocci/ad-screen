// Sugere cidades enquanto a pessoa digita no campo #city.
(function () {
  const field = document.getElementById('city');
  if (!field) return;
  let search;
  field.addEventListener('input', () => {
    clearTimeout(search);
    search = setTimeout(async () => {
      const answer = await fetch(field.dataset.search + '?q=' + encodeURIComponent(field.value));
      if (!answer.ok) return;
      field.list.replaceChildren(...(await answer.json()).map(name => new Option('', name)));
    }, 200);
  });
})();
