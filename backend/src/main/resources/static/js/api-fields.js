/* Buscar os campos de uma API e colocá-los em um texto. Usam o editor livre e a aparência da TV. */
const ApiFields = (function () {
  const known = {}; // endereço -> { campo: valor }

  // Devolve o que deu errado, ou nada.
  async function find(address, url) {
    if (!address) return 'Escreva o endereço da API.';
    let answer;
    try {
      answer = await fetch(url, { method: 'POST', body: new URLSearchParams({ address }) });
      const fields = await answer.json();
      if (!answer.ok) return fields.error || 'Não consegui ler esse endereço.';
      known[address] = fields;
      return '';
    } catch (e) {
      return 'Não consegui ler esse endereço. Tente de novo.';
    }
  }

  // Um botão por campo, com o valor de agora. Tocar coloca {campo} onde está o cursor do texto.
  // input: onde se escreve. fresh: o texto ainda é o de exemplo, e sai para o campo entrar. write recebe o texto novo.
  function show(box, address, input, fresh, write) {
    const fields = Object.entries(known[address] || {}).slice(0, 100);
    box.replaceChildren(...fields.map(([name, value]) => {
      const el = document.createElement('button');
      const now = document.createElement('small');
      const word = `{${name}}`;
      el.type = 'button';
      el.className = 'btn btn-sm btn-secondary';
      el.setAttribute('aria-pressed', String(input().value.includes(word)));
      now.textContent = value;
      el.append(name, now);
      el.addEventListener('mousedown', event => event.preventDefault()); // o cursor fica no texto
      el.addEventListener('click', () => {
        const words = input();
        const [from, to] = fresh() ? [0, words.value.length] : [words.selectionStart, words.selectionEnd];
        const text = words.value.slice(0, from) + word + words.value.slice(to);
        if (text.length > words.maxLength) return;
        words.value = text;
        words.focus();
        words.setSelectionRange(from + word.length, from + word.length);
        write(text);
      });
      return el;
    }));
    return fields.length > 0;
  }

  return { known, find, show };
})();
