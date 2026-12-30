// A tela de quem chama as senhas, no celular.
(() => {
  const find = id => document.getElementById(id);
  const base = location.pathname.replace(/\/$/, '');
  const KEY = 'adscreen-desk-' + base.split('/').pop();
  let state = null;
  let desk = 1;
  let busy = false;
  let version = 0; // uma resposta que saiu antes da chamada não volta o número

  try {
    desk = Number(localStorage.getItem(KEY)) || 1;
  } catch (e) { /* sem guardar, começa no primeiro */ }

  const say = text => { find('problem').textContent = text || ''; };

  function draw() {
    const { title, desks, regular, priority, calls } = state;
    if (desk > desks.length) desk = 1;
    find('work').hidden = false;
    find('title').textContent = title;
    find('desks').hidden = desks.length === 1;
    if (find('desks').dataset.names !== desks.join('|')) {
      find('desks').dataset.names = desks.join('|');
      find('desks').replaceChildren(...desks.map((name, i) => {
        const button = document.createElement('button');
        button.type = 'button';
        button.textContent = name;
        button.addEventListener('click', () => {
          desk = i + 1;
          try {
            localStorage.setItem(KEY, desk);
          } catch (e) { /* vale só até fechar */ }
          say();
          draw();
        });
        return button;
      }));
    }
    [...find('desks').children].forEach((b, i) => b.setAttribute('aria-pressed', String(i + 1 === desk)));
    const last = calls.find(c => c.desk === desks[desk - 1]);
    find('last-desk').textContent = 'Última, ' + desks[desk - 1];
    find('last').textContent = last ? last.number : '–';
    find('next').lastElementChild.textContent = regular;
    find('next-priority').hidden = find('priority-field').hidden = !priority;
    find('next-priority').lastElementChild.textContent = priority || '';
    find('priority').disabled = !priority;
    lock(busy);
    find('again').disabled = busy || !last;
  }

  function lock(on) {
    busy = on;
    document.querySelectorAll('.big, .more button, form button').forEach(b => { b.disabled = on; });
  }

  async function ask(path, body) {
    const response = await fetch(base + path, { method: body ? 'POST' : 'GET', body: body && new URLSearchParams(body), cache: 'no-store', signal: AbortSignal.timeout ? AbortSignal.timeout(10000) : undefined });
    if (response.ok) return response.json();
    if (response.status === 410) return location.reload();
    throw new Error(response.status === 400 ? await response.text() : '');
  }

  async function send(path, body) {
    if (busy) return false;
    lock(true);
    version++;
    say();
    let done = false;
    try {
      state = await ask(path, body) || state;
      done = true;
    } catch (e) {
      say(e.name === 'Error' && e.message || 'Sem resposta. Confira a internet e veja na TV se a senha entrou.');
    }
    version++;
    busy = false;
    if (state) draw();
    return done;
  }

  async function refresh() {
    if (busy || document.hidden) return;
    const mine = version;
    try {
      const fresh = await ask('/counter');
      if (!fresh || mine !== version) return;
      if (!state) say();
      state = fresh;
      draw();
    } catch (e) {
      if (!state) say('Sem resposta. Confira a internet.');
    }
  }

  function toggle(button, form, focus) {
    find(button).addEventListener('click', () => {
      const open = find(form).hidden;
      find(form).hidden = !open;
      find(button).setAttribute('aria-expanded', String(open));
      if (!open) return;
      if (form === 'restart') {
        find('regular').value = Number(state.regular.slice(1));
        find('priority').value = Number((state.priority || 'P001').slice(1));
      }
      find(focus).focus();
    });
  }
  toggle('type', 'typed', 'number');
  toggle('change', 'restart', 'regular');

  find('next').addEventListener('click', () => send('/next', { desk }));
  find('next-priority').addEventListener('click', () => send('/next', { desk, priority: true }));
  find('again').addEventListener('click', () => send('/again', { desk }));
  find('typed').addEventListener('submit', async event => {
    event.preventDefault();
    const number = find('number').value.trim();
    if (number && await send('/number', { desk, number })) find('number').value = '';
  });
  find('restart').addEventListener('submit', async event => {
    event.preventDefault();
    if (!await send('/restart', { regular: find('regular').value, priority: find('priority').value || 1 })) return;
    find('restart').hidden = true;
    find('change').setAttribute('aria-expanded', 'false');
  });

  refresh();
  setInterval(refresh, 5000); // as que os outros chamaram
  document.addEventListener('visibilitychange', refresh);
})();
