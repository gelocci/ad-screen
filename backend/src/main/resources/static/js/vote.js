// A página de votar, aberta pelo QR code da TV.
(() => {
  const find = id => document.getElementById(id);
  const base = location.pathname.replace(/\/$/, '');
  let ballot = null;
  let busy = false;

  const say = text => { find('note').textContent = text || ''; };

  function draw() {
    const { question, answers, votes, mine, closed } = ballot;
    find('question').textContent = question;
    if (!mine && !closed) {
      find('answers').replaceChildren(...answers.map(answer => {
        const button = document.createElement('button');
        button.type = 'button';
        button.className = 'answer';
        button.textContent = answer;
        button.disabled = busy;
        button.addEventListener('click', () => vote(answer));
        return button;
      }));
      return;
    }
    const total = answers.reduce((sum, a) => sum + votes[a], 0);
    find('answers').replaceChildren(...answers.map(answer => {
      const share = total ? votes[answer] * 100 / total : 0;
      const row = document.createElement('div');
      row.className = 'result' + (answer === mine ? ' is-mine' : '');
      const line = document.createElement('div');
      line.append(...[answer, Math.round(share) + '%'].map(text => Object.assign(document.createElement('span'), { textContent: text })));
      const bar = Object.assign(document.createElement('span'), { className: 'bar' });
      bar.append(document.createElement('i'));
      bar.firstChild.style.width = share + '%';
      row.append(line, bar);
      return row;
    }));
    say((mine ? 'Voto registrado. ' : 'A enquete acabou. ') + (total === 1 ? '1 voto.' : total + ' votos.'));
  }

  async function ask(path, body) {
    const response = await fetch(base + path, { method: body ? 'POST' : 'GET', body: body && new URLSearchParams(body), cache: 'no-store' });
    if (response.ok) return response.json();
    if (response.status === 410) return location.reload();
    throw Object.assign(new Error([400, 429].includes(response.status) ? await response.text() : ''), { told: true });
  }

  async function load(path, body) {
    if (busy) return;
    busy = true;
    if (ballot) draw();
    let problem = '';
    try {
      ballot = await ask(path, body) || ballot;
    } catch (e) {
      problem = e.told && e.message || 'Sem resposta. Confira a internet e tente de novo.';
      if (e.told && path === '') ballot = await ask('/ballot').catch(() => null) || ballot; // as respostas podem ter mudado
    }
    busy = false;
    if (ballot) draw();
    if (problem) say(problem);
  }

  const vote = answer => { say(); load('', { answer }); };
  load('/ballot');
  setInterval(() => { if (!document.hidden && ballot && ballot.mine) load('/ballot'); }, 10000);
  document.addEventListener('visibilitychange', () => { if (!document.hidden && ballot && ballot.mine) load('/ballot'); });
})();
