// Ativar com o QR code: a TV sai da lista quando o celular confirma. Sem nenhuma esperando, volta para as TVs.
setInterval(async () => {
  if (document.hidden) return;
  try {
    const answer = await fetch(location.pathname + location.search, { credentials: 'same-origin' });
    if (answer.redirected && new URL(answer.url).pathname.endsWith('/screens')) return location.assign(answer.url);
    if (!answer.ok || answer.redirected) return;
    const page = new DOMParser().parseFromString(await answer.text(), 'text/html');
    const fresh = page.getElementById('waiting');
    const list = document.getElementById('waiting');
    if (fresh && fresh.innerHTML !== list.innerHTML) list.innerHTML = fresh.innerHTML;
  } catch { /* sem internet: tenta de novo na próxima */ }
}, 4000);
