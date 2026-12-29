/*
 * O formato livre: arrastar, mudar o tamanho e trocar as peças em cima da prévia. Quem desenha é o ad.js.
 * Uma peça tem os campos de AdArt.Piece. Em photo e photos dela vão as chaves, e no mapa photos, o endereço e o arquivo de cada uma.
 */
const FreeEditor = (function () {
  const COLORS = ['#12123a', '#ffffff', '#ffd21a', '#ff8a00', '#d8141c', '#6a1fe0', '#0a4fe0', '#0b7a3c', '#ffe1c2', '#cdeee9'];
  const LONG = 100;
  const SHORT = 56.25;
  let WIDTH = LONG; // na TV em pé, os dois trocam
  let HEIGHT = SHORT;
  const MAX_PIECES = 30;
  const MAX_PHOTOS = 12;
  const live = document.getElementById('live');
  const layer = document.getElementById('free-layer');
  const panel = document.getElementById('free-panel');
  const photos = new Map(); // chave -> { url, file }: sem file, a foto já está guardada
  let art = { background: '#0a4fe0', pieces: [] };
  let twin = null; // { now, other }: enquanto o desenho for now, virar a TV mostra other
  let selected = -1;
  let history = [];
  let active = false;
  let keys = 0;
  let shrink; // os três vêm do ad-form.js
  let needSeconds;
  let givenSeconds; // quanto o anúncio fica na TV, se a tela já pergunta

  const find = id => document.getElementById(id);
  const round = n => Math.round(n * 100) / 100;
  const clamp = (n, min, max) => Math.min(max, Math.max(min, n));

  const isTall = () => HEIGHT > WIDTH;

  function toAd() {
    return {
      format: 'FREE', standing: isTall(), background: art.background, ink: '#12123a', items: [],
      art: { ...art, pieces: art.pieces.map(p => p.kind === 'PHOTO' ? { ...p, photo: photos.get(p.photo)?.url, photos: p.photos && p.photos.map(key => photos.get(key)?.url) } : p).map(timed) }
    };
  }

  // ── Aparecer e sumir ──

  // Editando, tudo fica parado e à vista. all: o anúncio inteiro, como na TV. Senão, só o efeito de uma peça.
  let playing = null;
  let playTimer;
  const seconds = () => Math.max(givenSeconds() || 10, longestRound());

  function timed(piece, i) {
    if (playing?.all) return piece;
    const mine = playing && playing.index === i;
    return { ...piece, arrive: mine && playing.part === 'arrive' ? piece.arrive : null, arriveAt: 0.1,
      leave: mine && playing.part === 'leave' ? piece.leave : null, leaveAt: 0.5,
      crooked: mine && playing.part === 'straight' ? piece.crooked : 0, straightAt: 0.6 };
  }

  function play(what, time) {
    clearTimeout(playTimer);
    playing = what;
    Ad.preview(live, toAd());
    layer.classList.add('is-playing');
    find('free-play').classList.add('is-on');
    playTimer = setTimeout(draw, time * 1000);
  }

  function stop() {
    playing = null;
    clearTimeout(playTimer);
    layer.classList.remove('is-playing');
    find('free-play').classList.remove('is-on');
  }

  // ── A telinha ──

  // Quando a tela sai da vista, ela continua à mostra em tamanho pequeno: embaixo do formulário,
  // ou no alto quando a página é uma coluna só. Ela só encolhe, sem ser redesenhada, para o efeito não recomeçar.
  const holder = document.getElementById('free-holder');
  const float = document.getElementById('free-float');
  const stage = layer.parentNode;

  function dock() {
    if (!float.classList.contains('is-mini')) return;
    float.classList.remove('is-mini', 'is-bar');
    float.style.cssText = holder.style.height = '';
    document.getElementById('free-enlarge').hidden = true;
  }

  function follow() {
    const mini = float.classList.contains('is-mini');
    const menu = document.querySelector('.admin-sidebar').getBoundingClientRect();
    const place = holder.getBoundingClientRect();
    const form = document.getElementById('ad-form').getBoundingClientRect();
    const bar = Math.abs(form.left - place.left) < 1; // o formulário fica embaixo da tela, e não ao lado
    const top = bar ? menu.bottom : 0;
    const height = mini ? parseFloat(float.style.getPropertyValue('--height')) : stage.offsetHeight;
    if (!active || place.top + height * 0.6 > top || panel.getBoundingClientRect().bottom < top + 200) return dock();
    if (!mini) {
      const width = stage.offsetWidth;
      holder.style.height = holder.offsetHeight + 'px';
      const scale = Math.min(1, (bar ? window.innerWidth * 0.6 : form.width - 22) / width, (bar ? 150 : window.innerHeight * 0.5) / height);
      float.style.setProperty('--width', width + 'px');
      float.style.setProperty('--height', height + 'px');
      float.style.setProperty('--scale', scale);
      float.classList.add('is-mini');
      float.classList.toggle('is-bar', bar);
      document.getElementById('free-enlarge').hidden = false;
    }
    float.style.left = bar ? 0 : form.left + 'px';
    float.style.top = bar ? top + 'px' : Math.min(window.innerHeight - float.offsetHeight - 16, Math.max(16, form.bottom + 16)) + 'px';
  }

  window.addEventListener('scroll', follow, { passive: true });
  document.getElementById('free-enlarge').addEventListener('click', () => holder.scrollIntoView({ block: 'center', behavior: 'smooth' }));

  // ── Desenho ──

  const drawn = i => live.querySelectorAll('.ad-piece')[i];

  function draw() {
    stop();
    Ad.preview(live, toAd());
    layer.innerHTML = '';
    let grips = null;
    art.pieces.forEach((piece, i) => {
      const frame = document.createElement('div');
      frame.className = 'free-frame' + (i === selected ? ' is-selected' : '');
      frame.dataset.piece = i;
      if (i === selected) {
        grips = document.createElement('div');
        grips.className = 'free-grips';
        grips.dataset.piece = i;
        const sides = piece.kind === 'TEXT' ? ['e', 'se'] : ['e', 's', 'se'];
        sides.forEach(side => {
          const handle = document.createElement('span');
          handle.className = 'free-handle free-' + side;
          handle.dataset.side = side;
          grips.append(handle);
        });
        const turn = document.createElement('span');
        turn.className = 'free-handle free-tilt';
        turn.dataset.side = 'tilt';
        turn.textContent = '↻';
        grips.append(turn);
      }
      layer.append(frame);
      place(i);
    });
    if (grips) {
      layer.append(grips);
      place(selected);
    }
    showPanel();
    needSeconds(longestRound());
  }

  // Quanto o quadro mais demorado leva para mostrar todas as fotos.
  // o anúncio dura uma volta do quadro de fotos e até a última peça aparecer ou sumir
  const longestRound = () => Math.max(0, ...art.pieces.map(p => Math.max(p.photos ? p.photos.length * p.photoSeconds : 0,
    p.arrive ? Math.ceil(p.arriveAt + 1) : 0, p.leave ? Math.ceil(p.leaveAt + 1) : 0,
    p.crooked ? Math.ceil(p.straightAt + p.straightSeconds) : 0)));

  function heightOf(i) {
    return art.pieces[i].kind === 'TEXT' ? drawn(i).offsetHeight / live.clientWidth * WIDTH : art.pieces[i].h;
  }

  // Durante o arraste só muda a posição, sem desenhar tudo de novo.
  function place(i) {
    const piece = art.pieces[i];
    Ad.placePiece(drawn(i), piece);
    const frame = layer.children[i];
    frame.style.left = piece.x / WIDTH * 100 + '%';
    frame.style.top = piece.y / HEIGHT * 100 + '%';
    frame.style.width = piece.w / WIDTH * 100 + '%';
    frame.style.height = heightOf(i) / HEIGHT * 100 + '%';
    frame.style.transform = piece.tilt ? `rotate(${piece.tilt}deg)` : '';
    const grips = i === selected && layer.querySelector('.free-grips');
    if (!grips) return;
    grips.style.cssText = frame.style.cssText;
    grips.classList.toggle('is-short', frame.offsetHeight < 40); // separa as bolinhas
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
        if (!wide && piece.w <= WIDTH && heightOf(i) <= HEIGHT) break;
        if (piece.w < WIDTH) piece.w = Math.min(WIDTH, piece.w * 1.1);
        else {
          piece.w = WIDTH;
          piece.size *= 0.95;
        }
      }
      words.style.overflowWrap = words.style.wordWrap = '';
      piece.w = round(piece.w);
      piece.size = round(piece.size);
    } else {
      const scale = Math.min(1, WIDTH / piece.w, HEIGHT / piece.h);
      piece.w = round(piece.w * scale);
      piece.h = round(piece.h * scale);
    }
    place(i);
    const height = heightOf(i);
    piece.x = round(inside(x - piece.w / 2, piece.w, WIDTH));
    piece.y = round(inside(y - height / 2, height, HEIGHT));
    place(i);
  }

  const middle = i => [art.pieces[i].x + art.pieces[i].w / 2, art.pieces[i].y + heightOf(i) / 2];

  function isOut(i) {
    const { x, y, w } = art.pieces[i];
    return x < -0.1 || y < -0.1 || x + w > WIDTH + 0.1 || y + heightOf(i) > HEIGHT + 0.1;
  }

  // A peça escolhida vai para o meio. Sem nenhuma escolhida, as que saíram da tela voltam.
  function center() {
    change(() => {
      if (selected >= 0) return fit(selected, WIDTH / 2, HEIGHT / 2);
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
    if (playing) draw(); // as medidas vêm das peças paradas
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
    const frame = event.target.closest('.free-frame, .free-grips');
    const index = frame ? Number(frame.dataset.piece) : -1;
    const side = event.target.dataset.side;
    if (index !== selected || playing) {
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
    const unit = live.clientWidth / WIDTH;
    const dx = (event.clientX - drag.x) / unit;
    const dy = (event.clientY - drag.y) / unit;
    if (!drag.moved && Math.hypot(event.clientX - drag.x, event.clientY - drag.y) < 4) return;
    drag.moved = true;
    live.classList.add('is-dragging'); // parada, para acertar o lugar
    const piece = art.pieces[selected];
    if (drag.side === 'tilt') tilt(piece, event);
    else if (drag.side) {
      const [alongX, alongY] = rotate(dx, dy, -(piece.tilt || 0)); // na direção da peça
      resize(piece, drag, alongX, alongY);
      place(selected);
      keepCorner(piece, drag);
    } else move(piece, drag, dx, dy);
    place(selected);
  });

  function endDrag() {
    if (!drag) return;
    if (drag.moved) history.push(drag.before);
    drag = null;
    live.classList.remove('is-dragging');
    showGuides([], []);
    draw();
  }
  layer.addEventListener('pointerup', endDrag);
  layer.addEventListener('pointercancel', endDrag);

  function rotate(x, y, degrees) {
    const turn = degrees * Math.PI / 180;
    return [x * Math.cos(turn) - y * Math.sin(turn), x * Math.sin(turn) + y * Math.cos(turn)];
  }

  // A peça gira pelo meio. Ao mudar o tamanho, o canto de cima à esquerda fica onde estava.
  function keepCorner(piece, { from, height }) {
    if (!piece.tilt) return;
    const now = heightOf(selected);
    const [x0, y0] = rotate(-from.w / 2, -height / 2, piece.tilt);
    const [x1, y1] = rotate(-piece.w / 2, -now / 2, piece.tilt);
    piece.x = round(from.x + from.w / 2 + x0 - x1 - piece.w / 2);
    piece.y = round(from.y + height / 2 + y0 - y1 - now / 2);
  }

  // A bolinha de inclinar fica no canto de baixo à esquerda.
  function tilt(piece, event) {
    const box = live.getBoundingClientRect();
    const unit = box.width / WIDTH;
    const [x, y] = middle(selected);
    const pointer = Math.atan2(event.clientY - box.top - y * unit, event.clientX - box.left - x * unit);
    const corner = Math.atan2(heightOf(selected) / 2, -piece.w / 2);
    let degrees = Math.round((pointer - corner) * 180 / Math.PI);
    degrees = ((degrees + 180) % 360 + 360) % 360 - 180;
    piece.tilt = Math.abs(degrees) < 3 ? 0 : clamp(degrees, -90, 90);
    showTilt(piece);
  }

  function showTilt(piece) {
    find('free-tilt').value = piece.tilt || 0;
    find('free-tilt-now').textContent = (piece.tilt || 0) + '°';
  }

  function resize(piece, { side, from, height }, dx, dy) {
    if (side === 'e') {
      piece.w = round(clamp(from.w + dx, 3, WIDTH * 1.2));
    } else if (side === 's') {
      piece.h = round(clamp(from.h + dy, 1, HEIGHT * 1.2));
    } else {
      // no canto, a peça cresce inteira, sem mudar a proporção
      const smallest = from.kind === 'TEXT' ? 1.5 / from.size : Math.max(3 / from.w, 1 / from.h);
      const largest = from.kind === 'TEXT' ? 40 / from.size : WIDTH * 1.2 / from.w;
      // e para na borda da tela, se estava dentro dela
      const room = [(WIDTH - from.x) / from.w, (HEIGHT - from.y) / height].filter(n => n >= 1);
      const scale = clamp(Math.max((from.w + dx) / from.w, (height + dy) / height), smallest, Math.min(largest, ...room));
      piece.w = round(from.w * scale);
      if (from.kind === 'TEXT') piece.size = round(from.size * scale);
      else piece.h = round(from.h * scale);
    }
  }

  // Gruda no centro e nas bordas da tela, nas margens de 5 e nas linhas das réguas.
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
    const [x, vertical] = snap(from.x + dx, from.w, [WIDTH / 2, 0, 5, WIDTH - 5, WIDTH, ...linesUpTo(WIDTH)]);
    const [y, horizontal] = snap(from.y + dy, height, [HEIGHT / 2, 0, 5, HEIGHT - 5, HEIGHT, ...linesUpTo(HEIGHT)]);
    piece.x = round(clamp(x, 3 - from.w, WIDTH - 3));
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
    vertical.forEach(x => guide('is-vertical', 'left', x / WIDTH * 100));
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
        piece.x = round(clamp(piece.x + steps[0], 3 - piece.w, WIDTH - 3));
        piece.y = round(clamp(piece.y + steps[1], 3 - heightOf(selected), HEIGHT - 3));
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
      art.pieces.push({ x: 0, y: 0, w: 10, h: 0, text: null, size: 0, bold: false, align: 'LEFT', color: null, round: 0, photo: null, shape: null, motion: null, underline: false, strike: null, strikeColor: null, outline: false, shadow: false, edgeColor: null, ink: null, speed: null, photos: null, enter: null, photoSeconds: 0, tilt: 0, arrive: null, arriveAt: 0, leave: null, leaveAt: 0, crooked: 0, straightAt: 0, straightSeconds: 1, ...piece });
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

  const usedPhotos = () => new Set(art.pieces.flatMap(p => p.photos || [p.photo]).filter(Boolean));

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
      if (target) return change(() => { target.photo = key; if (target.photos) target.photos = [key, ...target.photos.slice(1)]; });
      const ratio = await sizeOf(photos.get(key).url);
      const h = Math.min(36, WIDTH * 0.44 / ratio);
      add({ kind: 'PHOTO', photo: key, w: round(h * ratio), h: round(h), x: round((WIDTH - h * ratio) / 2), y: round((HEIGHT - h) / 2) });
    } catch (e) {
      say('Não consegui abrir esta foto. Use JPG ou PNG.');
    }
  });

  // ── Quadro que troca de foto ──

  // Uma foto vira quadro quando ganha a segunda. Sem peça escolhida, as fotos viram um quadro novo.
  let filling = null;
  find('free-files').addEventListener('change', async event => {
    const sources = [...event.target.files];
    event.target.value = '';
    if (!sources.length) return;
    const room = MAX_PHOTOS - usedPhotos().size;
    if (room <= 0) return say(`O anúncio pode ter até ${MAX_PHOTOS} fotos.`);
    if (sources.length > room) say(`O anúncio pode ter até ${MAX_PHOTOS} fotos.`);
    try {
      const keys = [];
      for (const source of sources.slice(0, room)) keys.push(await storePhoto(source));
      if (filling) return change(() => setPhotos(filling, [...(filling.photos || [filling.photo]), ...keys]));
      add({ kind: 'PHOTO', photo: keys[0], w: 36, h: 36, x: round((WIDTH - 36) / 2), y: round((HEIGHT - 36) / 2), round: 2 });
      setPhotos(current(), keys);
      draw();
    } catch (e) {
      say('Não consegui abrir esta foto. Use JPG ou PNG.');
    }
  });

  function setPhotos(piece, keys) {
    piece.photo = keys[0];
    piece.photos = keys.length > 1 ? keys : null;
    piece.enter = piece.enter || 'SLIDE';
    piece.photoSeconds = piece.photoSeconds || 3;
  }

  function showPhotos(piece) {
    const keys = piece.photos || [piece.photo];
    const list = find('free-photos');
    list.replaceChildren(...keys.map((key, i) => {
      const thumb = document.createElement('div');
      thumb.className = 'free-thumb';
      thumb.style.backgroundImage = `url("${photos.get(key).url}")`;
      if (keys.length > 1) {
        const drop = document.createElement('button');
        drop.type = 'button';
        drop.textContent = '×';
        drop.setAttribute('aria-label', `Tirar a foto ${i + 1}`);
        drop.addEventListener('click', () => change(() => setPhotos(current(), keys.filter((k, n) => n !== i))));
        thumb.append(drop);
      }
      return thumb;
    }));
    const more = document.createElement('button');
    more.type = 'button';
    more.className = 'free-more';
    more.textContent = '+ Foto';
    more.addEventListener('click', () => { filling = current(); find('free-files').click(); });
    list.append(more);
    find('free-turn').hidden = !piece.photos;
    find('free-turn-round').textContent = `Uma volta leva ${keys.length * piece.photoSeconds} s`;
    panel.querySelectorAll('[data-enter]').forEach(b => b.setAttribute('aria-pressed', String(b.dataset.enter === piece.enter)));
    panel.querySelectorAll('[data-every]').forEach(b => b.setAttribute('aria-pressed', String(Number(b.dataset.every) === piece.photoSeconds)));
  }
  panel.querySelectorAll('[data-enter]').forEach(b => b.addEventListener('click', () => change(() => { current().enter = b.dataset.enter; })));
  panel.querySelectorAll('[data-every]').forEach(b => b.addEventListener('click', () => change(() => { current().photoSeconds = Number(b.dataset.every); })));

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
    add({ kind: 'TEXT', text: 'Escreva aqui', size: 6, bold: true, w: 50, x: round((WIDTH - 50) / 2), y: round(HEIGHT / 2 - 4), align: 'CENTER', color: ink() });
    find('free-text').focus();
    find('free-text').select();
  });
  click('free-add-band', () => {
    add({ kind: 'BAND', text: 'Só hoje!', x: 0, y: 0, w: WIDTH, h: 7, color: '#d8141c', ink: '#ffffff', speed: 'NORMAL' });
    find('free-text').focus();
    find('free-text').select();
  });
  swatches(find('free-ink'), color => change(() => { current().ink = color; }));
  swatches(find('free-strike-color'), color => change(() => { current().strikeColor = color; }));
  swatches(find('free-edge-color'), color => change(() => { current().edgeColor = color; }));
  click('free-strike', () => change(() => {
    current().strike = current().strike ? null : 'SLANTED';
    current().strikeColor = current().strikeColor || '#d8141c';
  }));
  ['underline', 'outline', 'shadow'].forEach(name => click('free-' + name, () => change(() => {
    current()[name] = !current()[name];
    current().edgeColor = current().edgeColor || Ad.ink(current().color); // que apareça em volta da letra
  })));
  panel.querySelectorAll('[data-strike]').forEach(b => b.addEventListener('click', () => change(() => { current().strike = b.dataset.strike; })));
  panel.querySelectorAll('[data-speed]').forEach(b => b.addEventListener('click', () => change(() => { current().speed = b.dataset.speed || null; })));
  click('free-add-turn', () => { filling = null; find('free-files').click(); });
  click('free-add-photo', () => { replacing = false; find('free-file').click(); });

  // Cada forma do painel. O quadrado e a linha são caixas de cor; as outras, os desenhos do ad.js.
  const FIGURES = [
    ['Quadrado', 'BOX', 24, 24, 2], ['Círculo', 'CIRCLE', 24, 24], ['Triângulo', 'TRIANGLE', 26, 23], ['Estrela', 'STAR', 26, 26], ['Coração', 'HEART', 26, 24],
    ['Seta', 'ARROW', 28, 20], ['Balão', 'BALLOON', 30, 26], ['Selo', 'SEAL', 26, 26], ['Linha', 'BOX', 40, 1, 0.5]];
  FIGURES.forEach(([label, name, w, h, corner]) => {
    const button = document.createElement('button');
    button.type = 'button';
    button.className = 'free-figure';
    button.innerHTML = name !== 'BOX' ? Ad.shapeSvg(name)
      : `<svg viewBox="0 0 100 100" aria-hidden="true"><rect fill="currentColor" ${h === 1 ? 'y="44" width="100" height="12" rx="6"' : 'x="4" y="4" width="92" height="92" rx="8"'}/></svg>`;
    button.append(label);
    button.addEventListener('click', () => {
      say('');
      add({ x: round((WIDTH - w) / 2), y: round((HEIGHT - h) / 2), w, h, color: art.background === '#ffd21a' ? '#d8141c' : '#ffd21a',
        ...(name === 'BOX' ? { kind: 'BOX', round: corner } : { kind: 'SHAPE', shape: name }) });
    });
    find('free-figures').append(button);
  });

  // ── Réguas ──

  // step: a distância entre as linhas. A escolha fica guardada neste navegador.
  let rulers = { on: false, step: 10 };
  try {
    rulers = { ...rulers, ...JSON.parse(localStorage.getItem('free-rulers')) };
  } catch (e) { /* sem acesso ao navegador, começam escondidas */ }

  function linesUpTo(size) {
    const lines = [];
    for (let at = rulers.step; rulers.on && at < size; at += rulers.step) lines.push(at);
    return lines;
  }

  function drawRulers() {
    stage.querySelectorAll('.free-ruler, .free-lines').forEach(el => el.remove());
    stage.classList.toggle('has-rulers', active && rulers.on);
    if (!active || !rulers.on) return;
    const grid = document.createElement('div');
    grid.className = 'free-lines';
    const line = (className, property, at, size) => {
      const el = document.createElement('i');
      el.className = className;
      el.style[property] = at / size * 100 + '%';
      grid.append(el);
    };
    linesUpTo(WIDTH).forEach(x => line('is-vertical', 'left', x, WIDTH));
    linesUpTo(HEIGHT).forEach(y => line('is-horizontal', 'top', y, HEIGHT));
    line('is-vertical is-middle', 'left', 1, 2);
    line('is-horizontal is-middle', 'top', 1, 2);
    layer.before(grid);
    [['is-top', 'left', WIDTH], ['is-side', 'top', HEIGHT]].forEach(([side, property, size]) => {
      const ruler = document.createElement('div');
      ruler.className = 'free-ruler ' + side;
      ruler.setAttribute('aria-hidden', 'true');
      for (let at = 0; at < size; at += 10) {
        const mark = document.createElement('span');
        mark.textContent = at;
        mark.style[property] = at / size * 100 + '%';
        ruler.append(mark);
      }
      stage.append(ruler);
    });
  }

  function chooseRulers(choice) {
    rulers = { ...rulers, ...choice };
    try {
      localStorage.setItem('free-rulers', JSON.stringify(rulers));
    } catch (e) { /* vale só enquanto a página estiver aberta */ }
    dock();
    drawRulers();
    draw(); // a coluna do desenho pode ter mudado de largura
    follow();
  }
  panel.querySelectorAll('[data-rulers]').forEach(b => b.addEventListener('click', () => chooseRulers({ on: b.dataset.rulers === 'on' })));
  panel.querySelectorAll('[data-step]').forEach(b => b.addEventListener('click', () => chooseRulers({ step: Number(b.dataset.step) })));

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

  // Os movimentos, com os nomes de AdArt.Motion
  [['Parado', ''], ['Pulsar', 'PULSE'], ['Balançar', 'SWING'], ['Flutuar', 'FLOAT'], ['Girar', 'SPIN'], ['Entrar de lado', 'SLIDE']].forEach(([label, name]) => {
    const button = document.createElement('button');
    button.type = 'button';
    button.className = 'free-figure';
    button.dataset.motion = name;
    button.innerHTML = '<span class="free-motion"><i' + (name ? ` class="ad-motion-${name.toLowerCase()}"` : '') + '></i></span>';
    button.append(label);
    button.addEventListener('click', () => change(() => { current().motion = name || null; }));
    find('free-motions').append(button);
  });

  const COME = [['Direto', ''], ['Cair', 'DROP'], ['Subir', 'RISE'], ['Da esquerda', 'LEFT'], ['Da direita', 'RIGHT'], ['De fora da tela', 'NEAR'],
    ['Do fundo', 'FAR'], ['Explodir', 'BURST'], ['Carimbo', 'STAMP'], ['Girar', 'SPIN'], ['Virar', 'FLIP'], ['Letra por letra', 'LETTERS'], ['Suave', 'FADE']];
  const GO = [['Não some', ''], ['Cair', 'DROP'], ['Subir', 'RISE'], ['Para a esquerda', 'LEFT'], ['Para a direita', 'RIGHT'], ['Para fora da tela', 'NEAR'],
    ['Para o fundo', 'FAR'], ['Explodir', 'BURST'], ['Girar', 'SPIN'], ['Virar', 'FLIP'], ['Suave', 'FADE']];
  function effects(part, list) {
    list.forEach(([label, name]) => {
      const button = document.createElement('button');
      button.type = 'button';
      button.className = 'free-figure';
      button.dataset[part] = name;
      const sample = { LETTERS: 'letter' }[name] || (part === 'leave' && name === 'BURST' ? 'near' : name.toLowerCase());
      button.innerHTML = '<span class="free-effect"><b' + (name ? ` style="animation: ad-${part === 'arrive' ? 'come' : 'go'}-${sample} 1.8s ease-out infinite"` : '') + '><i></i></b></span>';
      button.append(label);
      button.addEventListener('click', () => {
        change(() => {
          const piece = current();
          if (name && part === 'leave') piece.arriveAt = Math.min(piece.arriveAt, 57.5);
          if (name && !piece[part] && part === 'leave') piece.leaveAt = Math.max(piece.arriveAt + 1.5, seconds() - 2);
          if (name && !piece[part] && part === 'arrive') piece.arriveAt = 0.5; // depois da troca de anúncio
          piece[part] = name || null;
          if (part === 'arrive' && !name) piece.arriveAt = 0;
        });
        if (name) play({ part, index: selected }, 2.4);
      });
      find('free-' + part).append(button);
    });
  }
  let tab = 'arrive';
  panel.querySelectorAll('[data-open]').forEach(b => b.addEventListener('click', () => { tab = b.dataset.open; showPanel(); }));
  effects('arrive', COME);
  effects('leave', GO);
  find('free-play').addEventListener('click', () => playing ? draw() : play({ all: true }, seconds()));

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
  field('free-arrive-at', (piece, value) => {
    piece.arriveAt = Math.min(Number(value), piece.leave ? 57.5 : 59);
    piece.leaveAt = Math.max(piece.leaveAt, piece.arriveAt + 1.5);
  });
  field('free-leave-at', (piece, value) => { piece.leaveAt = Math.max(Number(value), piece.arriveAt + 1.5); });
  field('free-crooked', (piece, value) => {
    if (!piece.crooked && !piece.straightAt) piece.straightAt = piece.arrive ? round(piece.arriveAt + 1) : 1;
    piece.straightSeconds = piece.straightSeconds || 1; // guardada reta, a peça volta sem duração
    piece.crooked = Math.abs(value) < 3 ? 0 : Number(value);
  });
  click('free-uncrook', () => change(() => { Object.assign(current(), { crooked: 0, straightAt: 0, straightSeconds: 1 }); }));
  field('free-straight-at', (piece, value) => { piece.straightAt = Math.min(Number(value), round(60 - piece.straightSeconds)); });
  field('free-straight-for', (piece, value) => {
    piece.straightSeconds = Number(value);
    piece.straightAt = Math.min(piece.straightAt, round(60 - piece.straightSeconds));
  });
  ['free-crooked', 'free-straight-for'].forEach(id => find(id).addEventListener('input', () => {
    if (current().crooked) play({ part: 'straight', index: selected }, 1.2 + current().straightSeconds);
  }));
  field('free-tilt', (piece, value) => { piece.tilt = Number(value); });
  click('free-straight', () => change(() => { current().tilt = 0; }));
  field('free-round', (piece, value) => { piece.round = Number(value); });

  function showPanel() {
    const piece = current();
    find('free-undo').disabled = !history.length;
    find('free-hint').hidden = !!piece;
    find('free-piece').hidden = !piece;
    markSwatch(find('free-background'), art.background);
    panel.querySelectorAll('[data-rulers]').forEach(b => b.setAttribute('aria-pressed', String((b.dataset.rulers === 'on') === rulers.on)));
    panel.querySelectorAll('[data-step]').forEach(b => b.setAttribute('aria-pressed', String(Number(b.dataset.step) === rulers.step)));
    find('free-steps').hidden = !rulers.on;
    if (!piece) return;
    const text = piece.kind === 'TEXT';
    const band = piece.kind === 'BAND';
    find('free-text-fields').hidden = !text && !band;
    find('free-size-row').hidden = find('free-style-row').hidden = find('free-align-row').hidden = !text;
    find('free-band-hint').hidden = find('free-ink-field').hidden = find('free-speed-field').hidden = !band;
    find('free-strike-field').hidden = !text || !piece.strike;
    find('free-edge-field').hidden = !text || !(piece.outline || piece.shadow);
    find('free-color-label').textContent = band ? 'Cor da faixa' : 'Cor';
    if (band) {
      if (find('free-text').value !== piece.text) find('free-text').value = piece.text;
      markSwatch(find('free-ink'), piece.ink);
      panel.querySelectorAll('[data-speed]').forEach(b => b.setAttribute('aria-pressed', String(b.dataset.speed === (piece.speed || ''))));
    }
    find('free-color-field').hidden = piece.kind === 'PHOTO';
    find('free-round-field').hidden = text || piece.kind === 'SHAPE' || band;
    panel.querySelectorAll('[data-motion]').forEach(b => b.setAttribute('aria-pressed', String(b.dataset.motion === (piece.motion || ''))));
    find('free-photos-field').hidden = piece.kind !== 'PHOTO';
    if (piece.kind === 'PHOTO') showPhotos(piece);
    find('free-replace').hidden = piece.kind !== 'PHOTO' || !!piece.photos;
    const open = piece.kind === 'BAND' && tab === 'motion' ? 'arrive' : tab; // a faixa já tem a velocidade
    panel.querySelectorAll('[data-tab]').forEach(el => { el.hidden = el.dataset.tab !== open; });
    panel.querySelectorAll('[data-open]').forEach(b => {
      b.setAttribute('aria-pressed', String(b.dataset.open === open));
      b.hidden = piece.kind === 'BAND' && b.dataset.open === 'motion';
    });
    ['arrive', 'leave'].forEach(part => {
      panel.querySelectorAll(`[data-${part}]`).forEach(b => {
        b.setAttribute('aria-pressed', String(b.dataset[part] === (piece[part] || '')));
        b.hidden = b.dataset[part] === 'LETTERS' && piece.kind !== 'TEXT';
      });
      const at = piece[part + 'At'];
      find(`free-${part}-at-row`).hidden = !piece[part];
      find(`free-${part}-at`).max = Math.max(givenSeconds() || 31, longestRound()) - 1;
      find(`free-${part}-at`).value = at;
      find(`free-${part}-moment`).textContent = at ? `aos ${String(at).replace('.', ',')} s` : 'no começo';
    });
    const crooked = piece.crooked || 0;
    find('free-crooked').value = crooked;
    find('free-crooked-now').textContent = crooked + '°';
    ['free-straight-at', 'free-straight-for', 'free-uncrook'].forEach(id => { find(id).disabled = !crooked; });
    find('free-straight-at').max = find('free-arrive-at').max;
    find('free-straight-at').value = piece.straightAt || 0;
    find('free-straight-moment').textContent = piece.straightAt ? `aos ${String(piece.straightAt).replace('.', ',')} s` : 'no começo';
    find('free-straight-for').value = piece.straightSeconds || 1;
    find('free-straight-time').textContent = String(piece.straightSeconds || 1).replace('.', ',') + ' s';
    showTilt(piece);
    markSwatch(find('free-color'), piece.color);
    if (text) {
      if (find('free-text').value !== piece.text) find('free-text').value = piece.text;
      find('free-size').value = piece.size;
      ['bold', 'underline', 'outline', 'shadow', 'strike'].forEach(name => find('free-' + name).setAttribute('aria-pressed', String(!!piece[name])));
      markSwatch(find('free-strike-color'), piece.strikeColor);
      markSwatch(find('free-edge-color'), piece.edgeColor);
      panel.querySelectorAll('[data-strike]').forEach(b => b.setAttribute('aria-pressed', String(b.dataset.strike === piece.strike)));
      panel.querySelectorAll('[data-align]').forEach(b => b.setAttribute('aria-pressed', String(b.dataset.align === piece.align)));
    } else if (!band) {
      find('free-round').value = Math.min(30, piece.round);
    }
  }

  // ── Transformar um anúncio pronto em peças ──

  // Lê o anúncio desenhado e devolve as peças, no lugar em que estão. As fotos vêm com o endereço em url.
  function read(root) {
    const base = root.getBoundingClientRect();
    const unit = base.width / Math.min(LONG, LONG * base.width / base.height);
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
      if (image && !/^data:|\.svg$/.test(image[1])) pieces.push({ kind: 'PHOTO', ...rect, round: round(corner), url: image[1] });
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
  // other: o mesmo desenho para a TV na outra posição, se houver.
  async function load(source, standing, other) {
    const byUrl = {};
    await Promise.all([...new Set([...source.pieces, ...(other ? other.pieces : [])].map(p => p.url).filter(Boolean))].map(async url => {
      byUrl[url] = await storePhoto(await (await fetch(url)).blob());
    }));
    history = [];
    selected = -1;
    const ready = design => ({
      background: design.background,
      pieces: design.pieces.map(({ url, ...p }) => ({
        h: 0, text: null, size: 0, bold: false, align: 'LEFT', color: null, round: 0, shape: null, motion: null, underline: false, strike: null, strikeColor: null, outline: false, shadow: false, edgeColor: null, ink: null, speed: null, photos: null, enter: null, photoSeconds: 0, tilt: 0, arrive: null, arriveAt: 0, leave: null, leaveAt: 0, crooked: 0, straightAt: 0, straightSeconds: 1, ...p, photo: url ? byUrl[url] : p.photo || null
      }))
    });
    art = ready(source);
    twin = other ? { now: JSON.stringify(art), other: JSON.stringify(ready(other)) } : null;
    setSize(standing);
  }

  function setSize(standing) {
    [WIDTH, HEIGHT] = standing ? [SHORT, LONG] : [LONG, SHORT];
  }

  // Passa o desenho para a TV na outra posição: tudo encolhe por igual e se espalha pela tela nova.
  function turn(standing) {
    const before = JSON.stringify(art);
    if (twin && twin.now === before) {
      art = JSON.parse(twin.other);
      setSize(standing);
    } else {
      Ad.preview(live, toAd()); // para medir a altura dos textos
      const scale = SHORT / LONG;
      const [oldWidth, oldHeight] = [WIDTH, HEIGHT];
      const places = art.pieces.map((piece, i) => {
        const [x, y] = middle(i);
        return { x: x / oldWidth, y: y / oldHeight, wide: piece.kind !== 'TEXT' && piece.w >= oldWidth * 0.98, high: piece.kind !== 'TEXT' && piece.h >= oldHeight * 0.98,
          edge: piece.kind !== 'BAND' ? null : piece.y <= 0.1 ? 'TOP' : piece.y + piece.h >= oldHeight - 0.1 ? 'BOTTOM' : null };
      });
      setSize(standing);
      art.pieces.forEach((piece, i) => {
        piece.w = places[i].wide ? WIDTH : round(piece.w * scale);
        piece.h = places[i].high ? HEIGHT : piece.kind === 'BAND' ? piece.h : round(piece.h * scale); // a faixa fica da mesma altura
        piece.size = round(piece.size && Math.max(1.5, piece.size * scale));
        piece.round = round(piece.round * scale);
      });
      Ad.preview(live, toAd());
      art.pieces.forEach((piece, i) => {
        fitQuietly(i, places[i].x * WIDTH, places[i].y * HEIGHT);
        if (places[i].edge) piece.y = places[i].edge === 'TOP' ? 0 : round(HEIGHT - piece.h);
      });
    }
    twin = { now: JSON.stringify(art), other: before };
    selected = -1;
    history = []; // o que veio antes era da outra posição
  }

  // Sem a moldura da peça, que ainda não existe.
  function fitQuietly(i, x, y) {
    const piece = art.pieces[i];
    Ad.placePiece(drawn(i), piece);
    piece.x = round(inside(x - piece.w / 2, piece.w, WIDTH));
    piece.y = round(inside(y - heightOf(i) / 2, heightOf(i), HEIGHT));
  }

  function open(saved, base, standing) {
    setSize(standing);
    saved.pieces.forEach(p => {
      (p.photos || [p.photo]).forEach(key => { if (key && !photos.has(key)) photos.set(key, { url: base + key }); });
    });
    art = saved;
  }

  /** Mostra ou esconde o editor. Devolve false quando o formato não é o livre. */
  function show(on, standing) {
    stop();
    dock();
    active = on;
    if (on && standing !== isTall()) turn(standing);
    layer.hidden = panel.hidden = find('free-play').hidden = !on;
    document.getElementById('editor').classList.toggle('is-free', on);
    drawRulers();
    if (on) draw();
    follow();
    return on;
  }

  // Antes de enviar o formulário: o desenho em JSON e as fotos novas que ele usa.
  function prepare(form) {
    form.querySelectorAll('[data-free]').forEach(el => el.remove());
    if (!active) return true;
    art.pieces = art.pieces.filter(p => !['TEXT', 'BAND'].includes(p.kind) || p.text.trim());
    selected = -1;
    draw();
    if (!art.pieces.length) {
      say('Coloque pelo menos um texto ou uma foto.');
      panel.scrollIntoView({ block: 'center' });
      return false;
    }
    if (longestRound() > 60) {
      say('Uma volta do quadro pode levar até 60 segundos. Tire uma foto ou diminua o tempo.');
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

  return { init: tools => { ({ shrink, needSeconds, givenSeconds } = tools); }, show, load, open, read, prepare };
})();
