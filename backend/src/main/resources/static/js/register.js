// Cadastro: o endereço da organização se forma enquanto a pessoa digita o nome, e a tela diz se está livre.
(function () {
  const address = document.getElementById('address');
  if (!address) return; // ainda não há um endereço por organização
  const company = document.getElementById('organizationName');
  const state = document.getElementById('address-state');
  const ideas = document.getElementById('address-ideas');
  const button = document.getElementById('register');
  const TEXT = {
    EMPTY: ['', 'Ele aparece aqui quando você escreve o nome da empresa.'],
    FREE: ['Está livre.', ' Você e a sua equipe entram por ele.'],
    TAKEN: ['Já é de outra organização.', ' Escreva outro.'],
    MISSING: ['Falta o endereço.', ' Escreva um para continuar.'],
    REFUSED: ['Este nome é reservado para o sistema.', ' Escreva outro.']
  };
  let own = address.value !== ''; // a pessoa escreveu o endereço: o nome da empresa não mexe mais nele
  let last = 0;
  let timer;

  function show(check) {
    // sem nome ainda, o vazio é só o começo
    if (check.state === 'EMPTY' && company.value.trim()) check.state = 'MISSING';
    const strong = document.createElement('strong');
    strong.textContent = TEXT[check.state][0];
    state.className = 'is-' + check.state.toLowerCase();
    state.replaceChildren(strong, check.ideas.length ? ' Escolha um destes ou escreva outro:' : TEXT[check.state][1]);
    ideas.replaceChildren(...check.ideas.map(idea => {
      const pick = document.createElement('button');
      pick.type = 'button';
      pick.textContent = idea;
      pick.addEventListener('click', () => { own = true; address.value = idea; address.focus(); ask(idea, true); });
      return pick;
    }));
    ideas.hidden = check.ideas.length === 0;
    button.disabled = !['EMPTY', 'FREE'].includes(check.state);
  }

  async function ask(text, fill) {
    const mine = ++last;
    try {
      const answer = await fetch('/register/address?text=' + encodeURIComponent(text));
      if (!answer.ok) throw new Error(answer.status);
      const check = await answer.json();
      if (mine !== last) return; // chegou depois de outra tecla
      if (fill) address.value = check.slug;
      show(check);
    } catch (e) {
      // sem resposta, quem confere é o servidor, no envio
      if (mine === last) { state.textContent = ''; ideas.hidden = true; button.disabled = false; }
    }
  }

  function later(text, fill) {
    last++;
    clearTimeout(timer);
    timer = setTimeout(() => ask(text, fill), 250);
  }

  company.addEventListener('input', () => { if (!own) later(company.value, true); });
  address.addEventListener('input', () => {
    // já deixa no formato, sem tirar o hífen que a pessoa acabou de escrever
    const clean = address.value.normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase()
      .replace(/[^a-z0-9]+/g, '-').replace(/^-/, '');
    if (clean !== address.value) address.value = clean;
    own = clean !== '';
    later(clean, false);
  });
  address.addEventListener('blur', () => { address.value = address.value.replace(/-$/, ''); });
  if (own || company.value) ask(own ? address.value : company.value, true);
})();
