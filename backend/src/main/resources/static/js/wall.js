// Telas do painel de várias TVs: a prévia na parede e a ordem das TVs.
(function () {
  const COLORS = [['#d8141c', '#fff'], ['#0a4fe0', '#fff'], ['#ffd21a', '#12123a'], ['#0b7a3c', '#fff'],
    ['#6a1fe0', '#fff'], ['#ff8a00', '#12123a']]; // as mesmas de Ad.number

  const assemble = document.getElementById('assemble');
  if (assemble) {
    const size = Number(assemble.dataset.size);
    const columns = Number(assemble.dataset.columns);
    const slots = document.getElementById('slots');
    const keys = [...assemble.querySelectorAll('[data-number]')];
    let picks = [];

    const where = i => (size > columns ? (i < columns ? 'de cima, ' : 'de baixo, ') : '')
      + (columns === 2 ? ['à esquerda', 'à direita'] : ['à esquerda', 'no meio', 'à direita'])[i % columns];

    function paint(box, number) {
      [box.style.background, box.style.color] = COLORS[(number - 1) % COLORS.length];
    }

    function draw() {
      slots.replaceChildren(...Array.from({ length: size }, (_, i) => {
        const slot = document.createElement('span');
        if (picks[i]) {
          slot.textContent = picks[i];
          paint(slot, picks[i]);
          const field = document.createElement('input');
          field.type = 'hidden';
          field.name = 'numbers';
          field.value = picks[i];
          slot.append(field);
        } else if (i === picks.length) {
          slot.className = 'is-next';
        }
        return slot;
      }));
      keys.forEach(key => { key.disabled = picks.includes(Number(key.dataset.number)); });
      document.getElementById('question').textContent = picks.length < size
        ? 'Que número aparece na TV ' + where(picks.length) + '?' : 'Tudo certo. Toque em Pronto.';
      document.getElementById('done').disabled = picks.length < size;
    }

    keys.forEach(key => {
      paint(key, Number(key.dataset.number));
      key.addEventListener('click', () => { picks.push(Number(key.dataset.number)); draw(); });
    });
    document.getElementById('restart').addEventListener('click', () => { picks = []; draw(); });
    draw();
  }

  const form = document.getElementById('wall-form');
  const box = document.getElementById('wall-preview');
  if (!form || !box) return;
  const product = (name, price, code, background, ink) => ({ name, price, code, background, ink });
  const price = { format: 'PRICE', title: 'Pão de queijo', subtitle: 'Saindo do forno', price: '12,90', background: '#d8141c', ink: '#ffffff' };
  const showcase = {
    format: 'SHOWCASE', title: '', background: '#0a4fe0', ink: '#ffffff', items: [
      product('Café com leite', '6,50', '12', '#0a4fe0', '#ffffff'), product('Pão na chapa', '7,90', '27', '#ffd21a', '#12123a'),
      product('Fatia de bolo', '9,90', '31', '#0b7a3c', '#ffffff')]
  };
  let qr = null;

  function draw() {
    const shape = form.querySelector('[name=shape]:checked, [name=shape][type=hidden]');
    const { columns, rows, size } = Object.fromEntries(Object.entries(shape.dataset).map(([k, v]) => [k, Number(v)]));
    const standing = shape.value === 'STANDING';
    const oneEach = standing || shape.value === 'ROW';
    form.querySelectorAll('[data-when]').forEach(el => { el.hidden = el.dataset.when !== shape.value; });
    const gap = form.gap ? Number(form.gap.value) : 2;
    const margin = 6;
    const [w, h] = standing ? [56.25, 100] : [100, 56.25];
    const unit = box.clientWidth / (columns * w + (columns - 1) * gap + 2 * margin);
    box.style.height = (rows * h + (rows - 1) * gap + 2 * margin) * unit + 'px';
    box.replaceChildren(...Array.from({ length: size }, (_, position) => {
      const tv = document.createElement('div');
      tv.className = 'wall-tv';
      tv.style.cssText = `left:${(margin + position % columns * (w + gap)) * unit}px;top:${(margin + Math.floor(position / columns) * (h + gap)) * unit}px;` +
        `width:${w * unit}px;height:${h * unit}px;font-size:${unit}px`;
      // na prévia a TV em pé já está virada, então o desenho não gira
      const tile = Ad.tile(oneEach ? showcase : price, Ad.sample(),
        { shape: shape.value, columns, rows, position, gap, text: form.infoText?.value || 'Aponte a câmera', qr });
      if (standing) {
        tile.style.cssText = 'width:56.25em;height:100em';
        tile.firstChild.style.transform = 'none';
      }
      tv.append(tile);
      return tv;
    }));
  }

  let search;
  form.infoLink?.addEventListener('input', loadQr);
  function loadQr() {
    clearTimeout(search);
    search = setTimeout(async () => {
      const answer = await fetch(form.infoLink.dataset.qr + '?link=' + encodeURIComponent(form.infoLink.value));
      qr = answer.status === 200 ? await answer.json() : null;
      draw();
    }, 250);
  }
  if (form.infoLink?.value) loadQr();
  form.addEventListener('input', draw);
  window.addEventListener('resize', draw);
  draw();
  Ad.tickPreviews();
})();
