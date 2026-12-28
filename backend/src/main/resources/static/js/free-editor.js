/*
 * O formato livre: arrastar, mudar o tamanho e trocar as peças em cima da prévia. Quem desenha é o ad.js.
 * Uma peça tem os campos de AdArt.Piece. Em photo vai a chave da foto, e em photos fica o endereço e o arquivo dela.
 */
const FreeEditor = (function () {
  const COLORS = ['#12123a', '#ffffff', '#ffd21a', '#ff8a00', '#d8141c', '#6a1fe0', '#0a4fe0', '#0b7a3c', '#ffe1c2', '#cdeee9'];
  const HEIGHT = 56.25;
  const MAX_PIECES = 30;
  const MAX_PHOTOS = 6;
  const live = document.getElementById('live');
  const layer = document.getElementById('free-layer');
  const panel = document.getElementById('free-panel');
  const photos = new Map(); // chave -> { url, file }: sem file, a foto já está guardada
  let art = { background: '#0a4fe0', pieces: [] };
  let selected = -1;
  let history = [];
  let active = false;
  let keys = 0;
  let shrink; // vem do ad-form.js

  const find = id => panel.querySelector('#' + id);
  const round = n => Math.round(n * 100) / 100;
  const clamp = (n, min, max) => Math.min(max, Math.max(min, n));

  function toAd() {
    return {
      format: 'FREE', background: art.background, ink: '#12123a', items: [],
      art: { ...art, pieces: art.pieces.map(p => p.kind === 'PHOTO' ? { ...p, photo: photos.get(p.photo)?.url } : p) }
    };
  }

  // ── Desenho ──

  const drawn = i => live.querySelectorAll('.ad-piece')[i];

  function draw() {
    Ad.preview(live, toAd());
    layer.innerHTML = '';
    art.pieces.forEach((piece, i) => {
      const frame = document.createElement('div');
      frame.className = 'free-frame' + (i === selected ? ' is-selected' : '');
      frame.dataset.piece = i;
      if (i === selected) {
        const sides = piece.kind === 'TEXT' ? ['e', 'se'] : ['e', 's', 'se'];
        sides.forEach(side => {
          const handle = document.createElement('span');
          handle.className = 'free-handle free-' + side;
          handle.dataset.side = side;
          frame.append(handle);
        });
      }
      layer.append(frame);
      place(i);
    });
    showPanel();
  }

  function heightOf(i) {
    return art.pieces[i].kind === 'TEXT' ? drawn(i).offsetHeight / live.clientWidth * 100 : art.pieces[i].h;
  }

  // Durante o arraste só muda a posição, sem desenhar tudo de novo.
  function place(i) {
    const piece = art.pieces[i];
    Ad.placePiece(drawn(i), piece);
    const frame = layer.children[i];
    frame.style.left = piece.x + '%';
    frame.style.top = piece.y / HEIGHT * 100 + '%';
    frame.style.width = piece.w + '%';
    frame.style.height = heightOf(i) / HEIGHT * 100 + '%';
    frame.classList.toggle('is-short', frame.offsetHeight < 40); // separa as bolinhas
  }

  // ── Dentro da tela ──

  const inside = (start, size, screen) => size >= screen ? (screen - size) / 2 : clamp(start, 0, screen - size);

  // Coloca a peça inteira na tela, com o meio dela o mais perto possível de x e y. Se não couber, ela diminui.
  function fit(i, x, y) {
    const piece = art.pieces[i];
    if (piece.kind === 'TEXT') {
      const words = drawn(i).firstChild;
      words.style.overflowWrap = words.style.wordWrap = 'normal'; // para medir, sem quebrar palavra no meio
      for (let turn = 0; turn < 40; turn++) {
        place(i);
        const wide = words.scrollWidth > drawn(i).clientWidth + 1; // uma palavra não cabe na largura
        if (!wide && piece.w <= 100 && heightOf(i) <= HEIGHT) break;
        if (piece.w < 100) piece.w = Math.min(100, piece.w * 1.1);
        else {
          piece.w = 100;
          piece.size *= 0.95;
        }
      }
      words.style.overflowWrap = words.style.wordWrap = '';
      piece.w = round(piece.w);
      piece.size = round(piece.size);
    } else {
      const scale = Math.min(1, 100 / piece.w, HEIGHT / piece.h);
      piece.w = round(piece.w * scale);
      piece.h = round(piece.h * scale);
    }
    place(i);
    const height = heightOf(i);
    piece.x = round(inside(x - piece.w / 2, piece.w, 100));
    piece.y = round(inside(y - height / 2, height, HEIGHT));
    place(i);
  }

  const middle = i => [art.pieces[i].x + art.pieces[i].w / 2, art.pieces[i].y + heightOf(i) / 2];

  function isOut(i) {
    const { x, y, w } = art.pieces[i];
    return x < -0.1 || y < -0.1 || x + w > 100.1 || y + heightOf(i) > HEIGHT + 0.1;
  }

  // A peça escolhida vai para o meio. Sem nenhuma escolhida, as que saíram da tela voltam.
  function center() {
    change(() => {
      if (selected >= 0) return fit(selected, 50, HEIGHT / 2);
      art.pieces.forEach((piece, i) => { if (isOut(i)) fit(i, ...middle(i)); });
    });
  }

  // ── Histórico ──

  function remember() {
    const now = JSON.stringify(art);
    if (history.at(-1) !== now) history.push(now);
    if (history.length > 60) history.shift();
  }

  // Muda o desenho e guarda como estava antes, para o Desfazer.
  function change(edit) {
    remember();
    edit();
    draw();
  }

  function undo() {
    if (!history.length) return;
    art = JSON.parse(history.pop());
    selected = -1;
    draw();
  }

  // ── Arrastar e mudar o tamanho ──

  let drag = null;

  layer.addEventListener('pointerdown', event => {
    const frame = event.target.closest('.free-frame');
    const index = frame ? Number(frame.dataset.piece) : -1;
    const side = event.target.dataset.side;
    if (index !== selected) {
      selected = index;
      draw();
    }
    layer.focus({ preventScroll: true });
    if (index < 0) return;
    event.preventDefault();
    layer.setPointerCapture(event.pointerId);
    drag = {
      side, x: event.clientX, y: event.clientY, from: { ...art.pieces[index] }, height: heightOf(index),
      before: JSON.stringify(art), moved: false
    };
  });

  layer.addEventListener('pointermove', event => {
    if (!drag) return;
    const unit = live.clientWidth / 100;
    const dx = (event.clientX - drag.x) / unit;
    const dy = (event.clientY - drag.y) / unit;
    if (!drag.moved && Math.hypot(event.clientX - drag.x, event.clientY - drag.y) < 4) return;
    drag.moved = true;
    const piece = art.pieces[selected];
    if (drag.side) resize(piece, drag, dx, dy);
    else move(piece, drag, dx, dy);
    place(selected);
  });

  function endDrag() {
    if (!drag) return;
    if (drag.moved) history.push(drag.before);
    drag = null;
    showGuides([], []);
    draw();
  }
  layer.addEventListener('pointerup', endDrag);
  layer.addEventListener('pointercancel', endDrag);

  function resize(piece, { side, from, height }, dx, dy) {
    if (side === 'e') {
      piece.w = round(clamp(from.w + dx, 3, 120));
    } else if (side === 's') {
      piece.h = round(clamp(from.h + dy, 1, 100));
    } else {
      // no canto, a peça cresce inteira, sem mudar a proporção
      const smallest = from.kind === 'TEXT' ? 1.5 / from.size : Math.max(3 / from.w, 1 / from.h);
      const largest = from.kind === 'TEXT' ? 40 / from.size : 120 / from.w;
      // e para na borda da tela, se estava dentro dela
      const room = [(100 - from.x) / from.w, (HEIGHT - from.y) / height].filter(n => n >= 1);
      const scale = clamp(Math.max((from.w + dx) / from.w, (height + dy) / height), smallest, Math.min(largest, ...room));
      piece.w = round(from.w * scale);
      if (from.kind === 'TEXT') piece.size = round(from.size * scale);
      else piece.h = round(from.h * scale);
    }
  }

  // Gruda no centro e nas bordas da tela, e nas margens de 5.
  function move(piece, { from, height }, dx, dy) {
    const snap = (start, size, stops) => {
      for (const stop of stops) {
        for (const part of [0, 0.5, 1]) {
          if (Math.abs(start + size * part - stop) < 0.8 && (part !== 0.5 || stop === stops[0])) {
            return [stop - size * part, [stop]];
          }
        }
      }
      return [start, []];
    };
    const [x, vertical] = snap(from.x + dx, from.w, [50, 0, 5, 95, 100]);
    const [y, horizontal] = snap(from.y + dy, height, [HEIGHT / 2, 0, 5, HEIGHT - 5, HEIGHT]);
    piece.x = round(clamp(x, 3 - from.w, 97));
    piece.y = round(clamp(y, 3 - height, HEIGHT - 3));
    showGuides(vertical, horizontal);
  }

  function showGuides(vertical, horizontal) {
    layer.querySelectorAll('.free-guide').forEach(g => g.remove());
    const guide = (className, property, value) => {
      const line = document.createElement('i');
      line.className = 'free-guide ' + className;
      line.style[property] = value + '%';
      layer.append(line);
    };
    vertical.forEach(x => guide('is-vertical', 'left', x));
    horizontal.forEach(y => guide('is-horizontal', 'top', y / HEIGHT * 100));
  }

  layer.addEventListener('keydown', event => {
    if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === 'z') {
      event.preventDefault();
      return undo();
    }
    if (selected < 0) return;
    const steps = { ArrowLeft: [-1, 0], ArrowRight: [1, 0], ArrowUp: [0, -1], ArrowDown: [0, 1] }[event.key];
    if (steps) {
      event.preventDefault();
      change(() => {
        const piece = art.pieces[selected];
        piece.x = round(clamp(piece.x + steps[0], 3 - piece.w, 97));
        piece.y = round(clamp(piece.y + steps[1], -50, HEIGHT - 3));
      });
    } else if (event.key === 'Delete' || event.key === 'Backspace') {
      event.preventDefault();
      remove();
    } else if (event.key === 'Escape') {
      selected = -1;
      draw();
    }
  });

  // ── Peças ──

  function add(piece) {
    if (art.pieces.length >= MAX_PIECES) return say(`O anúncio pode ter até ${MAX_PIECES} peças.`);
    change(() => {
      art.pieces.push({ x: 0, y: 0, w: 10, h: 0, text: null, size: 0, bold: false, align: 'LEFT', color: null, round: 0, photo: null, ...piece });
      selected = art.pieces.length - 1;
    });
  }

  function remove() {
    change(() => {
      art.pieces.splice(selected, 1);
      selected = -1;
    });
  }

  function say(text) {
    find('free-message').textContent = text;
  }

  const usedPhotos = () => new Set(art.pieces.map(p => p.photo).filter(Boolean));

  async function storePhoto(source) {
    const file = await shrink(source, 1400, 800 * 1024);
    const key = 'new-' + ++keys;
    photos.set(key, { url: URL.createObjectURL(file), file });
    return key;
  }

  async function sizeOf(url) {
    const img = new Image();
    img.src = url;
    await img.decode();
    return img.naturalWidth / img.naturalHeight;
  }

  let replacing = false;
  find('free-file').addEventListener('change', async event => {
    const source = event.target.files[0];
    event.target.value = '';
    if (!source) return;
    const target = replacing ? art.pieces[selected] : null;
    if (!target && usedPhotos().size >= MAX_PHOTOS) return say(`O anúncio pode ter até ${MAX_PHOTOS} fotos.`);
    try {
      const key = await storePhoto(source);
      if (target) return change(() => { target.photo = key; });
      const ratio = await sizeOf(photos.get(key).url);
      const h = Math.min(36, 44 / ratio);
      add({ kind: 'PHOTO', photo: key, w: round(h * ratio), h: round(h), x: round(50 - h * ratio / 2), y: round((HEIGHT - h) / 2) });
    } catch (e) {
      say('Não consegui abrir esta foto. Use JPG ou PNG.');
    }
  });

  // ── Painel ──

  function swatches(box, pick) {
    COLORS.forEach(color => {
      const button = document.createElement('button');
      button.type = 'button';
      button.style.background = color;
      button.dataset.color = color;
      button.setAttribute('aria-label', 'Cor ' + color);
      button.addEventListener('click', () => pick(color));
      box.append(button);
    });
    const any = document.createElement('input');
    any.type = 'color';
    any.setAttribute('aria-label', 'Outra cor');
    any.addEventListener('change', () => pick(any.value));
    box.append(any);
  }

  function markSwatch(box, color) {
    box.querySelectorAll('button').forEach(b => b.setAttribute('aria-pressed', String(b.dataset.color === color)));
    box.querySelector('input').value = color || '#000000';
  }

  const ink = () => ['#ffffff', '#ffd21a', '#ff8a00', '#ffe1c2', '#cdeee9'].includes(art.background) ? '#12123a' : '#ffffff';
  const current = () => art.pieces[selected];
  const click = (id, action) => find(id).addEventListener('click', () => { say(''); action(); });

  swatches(find('free-background'), color => change(() => { art.background = color; }));
  swatches(find('free-color'), color => change(() => { current().color = color; }));
  click('free-add-text', () => {
    add({ kind: 'TEXT', text: 'Escreva aqui', size: 6, bold: true, w: 50, x: 25, y: 24, align: 'CENTER', color: ink() });
    find('free-text').focus();
    find('free-text').select();
  });
  click('free-add-photo', () => { replacing = false; find('free-file').click(); });
  click('free-add-box', () => add({ kind: 'BOX', x: 35, y: 18, w: 30, h: 20, round: 2, color: art.background === '#ffd21a' ? '#d8141c' : '#ffd21a' }));
  click('free-undo', undo);
  click('free-center', center);
  click('free-replace', () => { replacing = true; find('free-file').click(); });
  click('free-delete', remove);
  click('free-copy', () => add({ ...current(), x: current().x + 3, y: current().y + 3 }));
  click('free-front', () => change(() => { art.pieces.push(...art.pieces.splice(selected, 1)); selected = art.pieces.length - 1; }));
  click('free-back', () => change(() => { art.pieces.unshift(...art.pieces.splice(selected, 1)); selected = 0; }));
  click('free-bold', () => change(() => { current().bold = !current().bold; }));
  panel.querySelectorAll('[data-align]').forEach(button => button.addEventListener('click',
    () => change(() => { current().align = button.dataset.align; })));

  // Digitar e puxar a barra contam como uma mudança só, até a pessoa sair do campo.
  function field(id, write) {
    let before = null;
    let start = null; // como a peça estava antes de a pessoa mexer no campo
    find(id).addEventListener('input', event => {
      if (!before) {
        before = JSON.stringify(art);
        start = { w: current().w, middle: middle(selected), out: isOut(selected) };
      }
      write(current(), event.target.value, start);
      draw();
    });
    find(id).addEventListener('change', () => {
      if (before) history.push(before);
      before = null;
      showPanel();
    });
  }
  field('free-text', (piece, value, { out }) => {
    piece.text = value;
    draw();
    if (!out && isOut(selected)) fit(selected, ...middle(selected));
  });
  // o texto cresce para todos os lados e não sai da tela
  field('free-size', (piece, value, start) => {
    piece.size = Number(value);
    piece.w = start.w;
    fit(selected, ...start.middle);
  });
  field('free-round', (piece, value) => { piece.round = Number(value); });

  function showPanel() {
    const piece = current();
    find('free-undo').disabled = !history.length;
    find('free-hint').hidden = !!piece;
    find('free-piece').hidden = !piece;
    markSwatch(find('free-background'), art.background);
    if (!piece) return;
    const text = piece.kind === 'TEXT';
    find('free-text-fields').hidden = !text;
    find('free-color-field').hidden = piece.kind === 'PHOTO';
    find('free-round-field').hidden = text;
    find('free-replace').hidden = piece.kind !== 'PHOTO';
    markSwatch(find('free-color'), piece.color);
    if (text) {
      if (find('free-text').value !== piece.text) find('free-text').value = piece.text;
      find('free-size').value = piece.size;
      find('free-bold').setAttribute('aria-pressed', String(piece.bold));
      panel.querySelectorAll('[data-align]').forEach(b => b.setAttribute('aria-pressed', String(b.dataset.align === piece.align)));
    } else {
      find('free-round').value = Math.min(30, piece.round);
    }
  }

  // ── Transformar um anúncio pronto em peças ──

  // Lê o anúncio desenhado e devolve as peças, no lugar em que estão. As fotos vêm com o endereço em url.
  function read(root) {
    const base = root.getBoundingClientRect();
    const unit = base.width / 100;
    const pieces = [];
    const hex = color => '#' + color.match(/\d+/g).slice(0, 3).map(n => Number(n).toString(16).padStart(2, '0')).join('');
    const boxOf = rect => ({
      x: round((rect.left - base.left) / unit), y: round((rect.top - base.top) / unit),
      w: round(rect.width / unit), h: round(rect.height / unit)
    });
    function textOf(el, content, style) {
      const range = document.createRange();
      range.selectNodeContents(el);
      const lines = range.getClientRects();
      const all = boxOf(range.getBoundingClientRect());
      const size = parseFloat(style.fontSize) / unit;
      const several = all.h > size * 1.7;
      const align = { center: 'CENTER', right: 'RIGHT' }[style.textAlign] || 'LEFT';
      // folga, para a quebra das linhas não mudar
      const slack = several ? size * 0.4 : size * 0.4 + all.w * 0.08;
      const w = (several ? boxOf(el.getBoundingClientRect()).w : all.w) + slack;
      const left = several ? boxOf(el.getBoundingClientRect()).x : all.x;
      const middle = (lines[0].top + lines[0].height / 2 - base.top) / unit;
      pieces.push({
        kind: 'TEXT', text: content, size: round(clamp(size, 1.2, 40)), bold: Number(style.fontWeight) >= 600, align,
        color: hex(style.color), w: round(w), x: round(left - slack * { LEFT: 0, CENTER: 0.5, RIGHT: 1 }[align]), y: round(middle - size * 0.55)
      });
    }
    (function walk(el) {
      const style = getComputedStyle(el);
      const rect = boxOf(el.getBoundingClientRect());
      const image = style.backgroundImage.match(/^url\("(.*)"\)$/);
      const corner = Math.min(parseFloat(style.borderTopLeftRadius) / unit || 0, rect.w / 2, rect.h / 2);
      if (image && !image[1].endsWith('.svg')) pieces.push({ kind: 'PHOTO', ...rect, round: round(corner), url: image[1] });
      if (el !== root && !/, 0\)$/.test(style.backgroundColor)) {
        pieces.push({ kind: 'BOX', ...rect, round: round(corner), color: hex(style.backgroundColor) });
      }
      if (el.classList.contains('ad-price')) { // o preço gigante vira um texto só, fácil de mudar
        const content = 'R$ ' + el.textContent.slice(2);
        const size = round(Math.min(rect.h * 0.8, rect.w / (content.length * 0.58)));
        return pieces.push({ kind: 'TEXT', text: content, size, bold: true, align: 'LEFT', color: hex(style.color),
          x: rect.x, w: round(rect.w + size * 0.5), y: round(rect.y + (rect.h - size * 1.1) / 2) });
      }
      [...el.childNodes].forEach(node => {
        if (node.nodeType === 1 && node.namespaceURI.endsWith('xhtml')) return walk(node);
        if (node.nodeType !== 3 || !node.textContent.trim()) return;
        const holder = document.createElement('span');
        el.replaceChild(holder, node);
        holder.append(node);
        if (el.children.length === 1) textOf(el, node.textContent.trim(), style);
        else textOf(holder, node.textContent.trim(), style);
      });
    })(root);
    return { background: hex(getComputedStyle(root).backgroundColor), pieces };
  }

  // Coloca um desenho pronto no editor. Cada peça de foto traz em url o endereço da figura.
  async function load(source) {
    const byUrl = {};
    await Promise.all([...new Set(source.pieces.map(p => p.url).filter(Boolean))].map(async url => {
      byUrl[url] = await storePhoto(await (await fetch(url)).blob());
    }));
    history = [];
    selected = -1;
    art = {
      background: source.background,
      pieces: source.pieces.map(({ url, ...p }) => ({
        h: 0, text: null, size: 0, bold: false, align: 'LEFT', color: null, round: 0, ...p, photo: url ? byUrl[url] : p.photo || null
      }))
    };
  }

  function open(saved, base) {
    saved.pieces.forEach(p => {
      if (p.photo && !photos.has(p.photo)) photos.set(p.photo, { url: base + p.photo });
    });
    art = saved;
  }

  /** Mostra ou esconde o editor. Devolve false quando o formato não é o livre. */
  function show(on) {
    active = on;
    layer.hidden = panel.hidden = !on;
    document.getElementById('editor').classList.toggle('is-free', on);
    if (on) draw();
    return on;
  }

  // Antes de enviar o formulário: o desenho em JSON e as fotos novas que ele usa.
  function prepare(form) {
    form.querySelectorAll('[data-free]').forEach(el => el.remove());
    if (!active) return true;
    art.pieces = art.pieces.filter(p => p.kind !== 'TEXT' || p.text.trim());
    selected = -1;
    draw();
    if (!art.pieces.length) {
      say('Coloque pelo menos um texto ou uma foto.');
      panel.scrollIntoView({ block: 'center' });
      return false;
    }
    const input = (name, type) => {
      const el = document.createElement('input');
      el.type = type;
      el.name = name;
      el.hidden = true;
      el.dataset.free = '';
      form.append(el);
      return el;
    };
    input('art', 'hidden').value = JSON.stringify(art);
    usedPhotos().forEach(key => {
      const { file } = photos.get(key);
      if (!file) return;
      input('photoKeys', 'hidden').value = key;
      const transfer = new DataTransfer();
      transfer.items.add(file);
      input('photos', 'file').files = transfer.files;
    });
    return true;
  }

  return { init: tools => { shrink = tools.shrink; }, show, load, open, read, prepare };
})();
