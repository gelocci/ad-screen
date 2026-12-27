(() => {
  const $ = id => document.getElementById(id);
  const log = $('log'), text = $('text'), send = $('say').querySelector('button');
  const who = { VISITOR: 'Você', AGENT: 'Agente do AdScreen', HUMAN: 'Pessoa do AdScreen', SYSTEM: 'Aviso' };
  let last = 0, timer, loading = null;

  function showError(message) {
    $('error').textContent = message || '';
    $('error').hidden = !message;
  }

  async function post(path, body = {}) {
    let response;
    try {
      response = await fetch('/contato/' + path, {
        method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body)
      });
    } catch (e) {
      throw new Error('Sem conexão. Confira a internet e tente de novo.');
    }
    if (!response.ok) {
      const problem = await response.json().catch(() => ({}));
      throw new Error(problem.message || 'Não deu certo agora. Tente de novo.');
    }
  }

  function add(message) {
    const line = document.createElement('div');
    line.className = 'chat-line chat-' + message.author.toLowerCase();
    const author = document.createElement('strong');
    author.textContent = who[message.author];
    const body = document.createElement('p');
    body.textContent = message.text;
    line.append(author, body);
    log.append(line);
    last = message.id;
  }

  function show(chat) {
    chat.messages.filter(m => m.id > last).forEach(add);
    log.hidden = last === 0;
    if (chat.messages.length) log.scrollTop = log.scrollHeight;
    $('typing').hidden = !chat.answering;
    send.disabled = chat.answering;
    $('person').hidden = chat.status !== 'AGENT';
    $('restart').hidden = !chat.status;
    $('identity').hidden = chat.hasContact || !['WAITING', 'ANSWERED'].includes(chat.status);
  }

  // uma busca por vez: duas ao mesmo tempo repetiriam mensagens
  function refresh() {
    clearTimeout(timer);
    loading ??= load().finally(() => { loading = null; });
    return loading;
  }

  async function load() {
    let wait = 15000;
    try {
      const response = await fetch('/contato/mensagens?after=' + last);
      if (response.ok) {
        const chat = await response.json();
        show(chat);
        if (!chat.status) return;
        wait = chat.answering ? 1500 : chat.status === 'WAITING' ? 5000 : 15000;
      }
    } catch (e) { /* sem rede: tenta de novo no próximo ciclo */ }
    timer = setTimeout(() => { if (!document.hidden) refresh(); }, wait);
  }

  async function act(work) {
    showError();
    try {
      await work();
    } catch (e) {
      showError(e.message);
    }
    if (loading) await loading; // a busca em andamento pode ter saído antes desta mudança
    await refresh();
  }

  $('say').addEventListener('submit', async event => {
    event.preventDefault();
    if (send.disabled) return;
    send.disabled = true;
    await act(async () => {
      await post('mensagens', { text: text.value });
      text.value = '';
    });
    if ($('typing').hidden) send.disabled = false;
    text.focus();
  });

  text.addEventListener('keydown', event => {
    if (event.key === 'Enter' && !event.shiftKey && !event.isComposing && matchMedia('(hover: hover)').matches) {
      event.preventDefault();
      $('say').requestSubmit();
    }
  });

  $('identity').addEventListener('submit', event => {
    event.preventDefault();
    act(() => post('dados', { name: $('name').value, contact: $('contact').value }));
  });
  $('person').addEventListener('click', () => act(() => post('pessoa')));
  $('restart').addEventListener('click', () => act(async () => {
    await post('nova');
    log.replaceChildren();
    last = 0;
    text.focus();
  }));
  document.addEventListener('visibilitychange', () => { if (!document.hidden) refresh(); });
  refresh();
})();
