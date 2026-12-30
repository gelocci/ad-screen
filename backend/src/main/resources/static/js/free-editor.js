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
  const films = new Map(); // chave -> { clip, file, seconds }: sem file, o vídeo já está guardado
  const photos = new Map(); // chave -> { url, file }: sem file, a foto já está guardada
  const BLANK = { x: 0, y: 0, w: 10, h: 0, text: null, size: 0, bold: false, align: 'LEFT', color: null, round: 0, photo: null, shape: null, motion: null, underline: false, strike: null, strikeColor: null, outline: false, shadow: false, edgeColor: null, ink: null, speed: null, photos: null, video: null, enter: null, photoSeconds: 0, tilt: 0, arrive: null, arriveAt: 0, leave: null, leaveAt: 0, crooked: 0, straightAt: 0, straightSeconds: 1, what: null, count: 0, show: null, until: null, screens: null, api: null, plain: false, veil: 0 };
  let art = { background: '#0a4fe0', pieces: [] };
  let twin = null; // { now, other }: enquanto o desenho for now, virar a TV mostra other
  let selected = -1;
  let history = [];
  let future = []; // o que foi desfeito, para o Refazer
  let origin = { now: JSON.stringify(art), twin: null }; // { now, twin }: o desenho como foi aberto, para o Recomeçar
  let active = false;
  let side = 'add'; // o que o painel mostra: incluir, fundo ou a peça escolhida
  let seen = -1; // a peça que o painel já mostrou
  let closed = false; // o formato fechado: um conteúdo automático na tela toda, só com as opções dele
  let keys = 0;
  let shrink; // estes vêm do ad-form.js
  let checkVideo;
  let needSeconds;
  let content; // a cidade e o que as peças que se atualizam mostram agora: { city, feeds }
  let apiUrl; // onde perguntar os campos de uma API
  let findQr; // busca o QR code de um endereço
  let givenSeconds; // quanto o anúncio fica na TV, se a tela já pergunta

  const find = id => document.getElementById(id);
  const round = n => Math.round(n * 100) / 100;
  const clamp = (n, min, max) => Math.min(max, Math.max(min, n));

  const isTall = () => HEIGHT > WIDTH;

  // Só ao abrir: quem aumenta uma peça até a tela toda continua no formato livre.
  // Atrás do conteúdo pode ter uma imagem ou um vídeo de fundo.
  const isWhole = () => {
    const [last, back] = [art.pieces.at(-1), art.pieces.length === 2 && art.pieces[0]];
    return art.pieces.every(p => p.w >= WIDTH * 0.98 && p.h >= HEIGHT * 0.98) && last?.kind === 'FEED'
      && (art.pieces.length === 1 || !!back && !!last.veil && (back.kind === 'VIDEO' || back.kind === 'PHOTO' && !back.photos));
  };

  function toAd() {
    return {
      format: 'FREE', standing: !inside && isTall(), background: art.background, ink: '#12123a', items: [],
      deep: inside ? HEIGHT : 0, feeds: content().feeds, art: { ...art, pieces: art.pieces.map(timed).map(ready) }
    };
  }

  // A peça como o ad.js espera: com o endereço das fotos, e o quadro parado na tela que está aberta.
  function ready(piece) {
    if (piece.kind === 'PHOTO') return { ...piece, photo: photos.get(piece.photo)?.url, photos: piece.photos && piece.photos.map(key => photos.get(key)?.url) };
    if (piece.kind === 'VIDEO') return { ...piece, clip: films.get(piece.video).clip };
    if (piece.kind !== 'BOARD') return piece;
    return { ...piece, only: playing?.all ? -1 : Math.min(piece.only || 0, piece.screens.length - 1),
      screens: piece.screens.map(s => ({ ...s, pieces: s.pieces.map(p => ready(playing?.all ? p : { ...p, arrive: null, leave: null, crooked: 0 })) })) };
  }

  // O que cada conteúdo automático deixa escolher, além do tempo e da troca.
  const CHOICES = {
    MARKET: [['DOLLAR', 'Dólar'], ['EURO', 'Euro'], ['IBOV', 'Ibovespa'], ['SELIC', 'Selic'], ['IPCA', 'Inflação']],
    HOLIDAYS: [['HOLIDAY', 'Feriados'], ['DATE', 'Datas do comércio']],
    COUNTER: [['DAYS', 'Dias'], ['YEARS', 'Anos']],
    MURAL: [['PHOTO', 'Fotos'], ['TEXT', 'Recados']],
    POLL: [['RESULTS', 'Mostrar o resultado na TV']],
    TICKET: [['OVER', 'Mostrar por cima de qualquer anúncio']],
    BAND: [['TEXT', 'Texto'], ['CLOCK', 'Hora e tempo'], ['NEWS', 'Notícias'], ['MARKET', 'Bolsa e moedas'], ['HOLIDAYS', 'Feriados'], ['BIRTHDAYS', 'Aniversariantes'],
      ['PHRASE', 'Frase do dia'], ['TRIVIA', 'Curiosidade'], ['HISTORY', 'Hoje na história']],
    PHRASE: [['SAYINGS', 'Ditados'], ['MOTIVATION', 'Motivação'], ['AUTHORS', 'Autores'], ['OWN', 'Minhas frases']],
    GOAL: [['MONEY', 'Em reais'], ['NUMBER', 'Em número']],
    RANKING: [['MONEY', 'Em reais'], ['NUMBER', 'Em número']],
    LOTTERY: [['MEGA', 'Mega-Sena'], ['QUINA', 'Quina'], ['LOTOFACIL', 'Lotofácil']],
    QUIZ: [['GENERAL', 'Gerais'], ['BRAZIL', 'Brasil'], ['SPORTS', 'Esportes'], ['FOOD', 'Comida'], ['SCIENCE', 'Ciência'], ['OWN', 'Minhas perguntas']],
    TRIVIA: [['ANIMALS', 'Animais'], ['SCIENCE', 'Ciência'], ['FOOD', 'Comida'], ['BRAZIL', 'Brasil'], ['SPORTS', 'Esportes']]
  };
  const pad = n => String(n).padStart(2, '0');
  const dateIn = days => {
    const date = new Date();
    date.setDate(date.getDate() + days);
    return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
  };
  // Como cada um nasce. Os que têm várias cenas ganham o tempo e a troca.
  const several = { photoSeconds: 4, enter: 'SLIDE' };
  const FEED = {
    NEWS: () => ({ ...several, count: 3, color: '#12123a' }),
    CLOCK: () => ({ color: '#0a4fe0' }),
    MARKET: () => ({ show: ['DOLLAR', 'EURO', 'IBOV', 'SELIC'], color: '#12123a' }),
    HOLIDAYS: () => ({ ...several, count: 3, show: ['HOLIDAY'], color: '#6a1fe0' }),
    BIRTHDAYS: () => ({ ...several, color: '#d8141c' }),
    PHRASE: () => ({ ...several, photoSeconds: 8, count: 1, show: ['SAYINGS', 'MOTIVATION', 'AUTHORS'], color: '#ff8a00' }),
    TRIVIA: () => ({ ...several, photoSeconds: 8, count: 1, show: CHOICES.TRIVIA.map(c => c[0]), color: '#6a1fe0' }),
    HISTORY: () => ({ ...several, photoSeconds: 8, count: 1, color: '#12123a' }),
    QUIZ: () => ({ ...several, photoSeconds: 12, count: 2, show: CHOICES.QUIZ.map(c => c[0]).filter(c => c !== 'OWN'), color: '#6a1fe0' }),
    LOTTERY: () => ({ ...several, photoSeconds: 8, count: 3, show: ['MEGA', 'QUINA', 'LOTOFACIL'], color: '#0b7a3c' }),
    UV: () => ({ color: '#12123a' }),
    SUN: () => ({ color: '#0a4fe0' }),
    GOAL: () => ({ text: 'Vendas do mês|86.400|120.000', show: ['MONEY'], color: '#0a4fe0' }),
    RANKING: () => ({ text: 'Vendas da semana\nAna|42\nBruno|37\nCarla|31\nDiego|28\nElisa|22\nFábio|17', show: ['NUMBER'], color: '#6a1fe0' }),
    MURAL: () => ({ ...several, photoSeconds: 5, count: 3, text: 'Sua foto na TV', show: ['PHOTO', 'TEXT'], color: '#ff8a00' }),
    REVIEWS: () => ({ ...several, photoSeconds: 8, count: 3, text: '|', show: [], color: '#ffd21a' }),
    POLL: () => ({ text: 'Qual sabor novo você quer aqui?\nPistache\nMaracujá\nDoce de leite\nLimão', show: ['RESULTS'], color: '#d8141c' }),
    TICKET: () => ({ text: 'Atendimento\nGuichê|3|P', show: ['OVER'], color: '#0b7a3c' }),
    AGENDA: () => ({ text: 'Agenda de hoje\n08:00|09:00|Reunião de equipe|Sala 2|1234567\n10:00|11:30|Treinamento de vendas|Auditório|1234567\n12:00|13:00|Almoço||1234567\n14:00|15:00|Visita do fornecedor|Recepção|1234567\n16:30|17:30|Fechamento do dia|Sala 1|1234567', color: '#0a4fe0' }),
    PRICES: () => ({ ...several, photoSeconds: 8, text: 'Cardápio\nCafé expresso|7,00|Bebidas\nCappuccino|12,00|Bebidas\nSuco de laranja|11,00|Bebidas\nPão de queijo|8,50|Salgados\nMisto quente|16,00|Salgados\nBolo do dia|14,00|Doces\nBrigadeiro|5,00|Doces', color: '#12123a' }),
    TRAFFIC: () => ({ text: 'Zona Sul|Copacabana\nCentro|Praça Mauá\nZona Norte|Tijuca', color: '#12123a' }),
    QR: () => ({ text: 'www.sualoja.com.br', color: '#ffffff' }),
    COUNTDOWN: () => ({ text: 'Faltam', until: dateIn(7) + 'T18:00', color: '#ff8a00' }),
    COUNTER: () => ({ text: 'sem acidentes', until: dateIn(-30), show: ['DAYS'], color: '#0b7a3c' })
  };
  const LABELS = { NEWS: 'Notícias', CLOCK: 'Hora e tempo', MARKET: 'Bolsa e moedas', HOLIDAYS: 'Feriados', BIRTHDAYS: 'Aniversariantes', PHRASE: 'Frase do dia', TRIVIA: 'Curiosidade', HISTORY: 'Hoje na história', QUIZ: 'Quiz', LOTTERY: 'Loterias', UV: 'Índice UV', SUN: 'Nascer e pôr do sol', GOAL: 'Meta', RANKING: 'Ranking', PRICES: 'Cardápio e preços', AGENDA: 'Agenda do dia', TICKET: 'Chamada de senha', POLL: 'Enquete', REVIEWS: 'Avaliações do Google', MURAL: 'Fotos e recados', QR: 'QR code', COUNTDOWN: 'Contagem regressiva', COUNTER: 'Contador', TRAFFIC: Extras.NAMES.TRAFFIC, MAP: Extras.NAMES.MAP };
  Object.entries(LABELS).forEach(([what, label]) => {
    const el = document.createElement('button');
    el.type = 'button';
    el.className = 'free-figure';
    el.dataset.feed = what;
    el.innerHTML = FormatIcons(what);
    el.append(label);
    find('free-feeds').append(el);
  });
  const fromApi = document.createElement('button');
  fromApi.type = 'button';
  fromApi.className = 'free-figure';
  fromApi.innerHTML = FormatIcons('API');
  fromApi.append('Texto por API');
  find('free-feeds').append(fromApi);

  Extras.watch(find('free-feeds'), el => el.dataset.feed);

  // ── O quadro com telas ──

  // Dentro de uma tela, o editor é o mesmo, só que art é a tela. O anúncio espera em inside.
  let inside = null; // { ad, board, screen, history, width, height, before }

  const freshScreen = background => ({ background, seconds: 6, pieces: [{ ...BLANK, kind: 'TEXT', text: 'Escreva aqui', size: 8, bold: true, align: 'CENTER', color: Ad.ink(background), x: 5, y: 20, w: 90 }] });

  function enter(index, at) {
    if (inside) leave();
    const board = art.pieces[index];
    inside = { ad: art, board, index, screen: at, history, width: WIDTH, height: HEIGHT, before: JSON.stringify(art), origin: JSON.stringify(board.screens[at]) };
    board.only = at;
    art = board.screens[at];
    HEIGHT = round(100 * board.h / board.w);
    WIDTH = 100;
    reopen();
  }

  function leave() {
    const { ad, index, before, width, height } = inside;
    history = inside.history;
    if (JSON.stringify(ad) !== before) history.push(before);
    [art, WIDTH, HEIGHT, inside] = [ad, width, height, null];
    reopen(index);
  }

  function reopen(index = -1) {
    if (inside) history = [];
    future = [];
    selected = index;
    say('');
    dock();
    live.style.paddingTop = inside ? HEIGHT + '%' : '';
    stage.style.maxWidth = inside && HEIGHT > 60 ? 6000 / HEIGHT + '%' : '';
    drawRulers();
    draw();
    showPath();
    follow();
  }

  function button(label, act, pressed, title) {
    const el = document.createElement('button');
    el.type = 'button';
    el.className = 'btn btn-sm btn-secondary';
    el.textContent = label;
    if (pressed !== undefined) el.setAttribute('aria-pressed', String(pressed));
    if (title) el.setAttribute('aria-label', title);
    el.addEventListener('click', act);
    return el;
  }

  // O caminho de volta, em cima da tela.
  function showPath() {
    const path = find('free-path');
    path.hidden = !inside;
    if (!inside) return;
    const { index, screen, board } = inside;
    path.replaceChildren(button('← Voltar ao anúncio', leave),
      ...board.screens.map((s, i) => button('Tela ' + (i + 1), () => { leave(); enter(index, i); }, i === screen)));
  }

  function showScreens(board) {
    const deep = 100 * board.h / board.w;
    const box = find('free-screens');
    box.replaceChildren(...board.screens.map((screen, i) => {
      const card = document.createElement('div');
      card.className = 'free-screen';
      const small = document.createElement('div');
      small.className = 'ad-preview';
      small.style.height = Math.min(150, 1.5 * deep) + 'px';
      small.style.width = Math.min(150, 15000 / deep) + 'px';
      small.addEventListener('click', () => enter(selected, i));
      const row = document.createElement('div');
      row.className = 'free-row';
      const edit = act => () => change(() => act(current().screens));
      row.append(button('Editar', () => enter(selected, i)));
      if (i) row.append(button('←', edit(all => all.splice(i - 1, 0, ...all.splice(i, 1))), undefined, `Passar a tela ${i + 1} antes`));
      if (board.screens.length > 1) row.append(button('×', edit(all => all.splice(i, 1)), undefined, `Excluir a tela ${i + 1}`));
      const time = document.createElement('div');
      time.className = 'free-row';
      const label = document.createElement('span');
      label.textContent = screen.seconds + ' s';
      const step = by => edit(all => { all[i].seconds = clamp(all[i].seconds + by, Math.max(3, lasts(all[i].pieces)), 60); });
      time.append(button('−', step(-1), undefined, `Diminuir o tempo da tela ${i + 1}`), label, button('+', step(1), undefined, `Aumentar o tempo da tela ${i + 1}`));
      card.append(small, row, time);
      return card;
    }));
    if (board.screens.length < 8) {
      const more = button('+ Tela', () => {
        change(() => { current().screens.push(freshScreen(current().screens.at(-1).background)); });
        enter(selected, current().screens.length - 1);
      });
      more.className = 'free-more';
      box.append(more);
    }
    board.screens.forEach((screen, i) => Ad.preview(box.children[i].firstChild, { format: 'FREE', deep, feeds: content().feeds, background: screen.background, ink: '#12123a', items: [],
      art: { ...screen, pieces: screen.pieces.map(ready) } }, content().city));
    find('free-board-round').textContent = `Uma volta leva ${board.screens.reduce((sum, s) => sum + s.seconds, 0)} s`;
  }

  // O quadro mudou de proporção: o que está nas telas se espalha pelo espaço novo.
  function reshape(board, before) {
    const [old, deep] = [before.h / before.w * 100, board.h / board.w * 100];
    const grow = deep / old;
    if (Math.abs(grow - 1) < 0.01) return;
    const scale = Math.min(1, grow);
    board.screens.flatMap(s => s.pieces).forEach(p => {
      const [wide, high] = [p.w >= 98, p.h >= old * 0.98];
      const bottom = p.y + p.h >= old - 0.5;
      const height = p.kind === 'TEXT' ? p.size * 1.1 : p.h;
      const middle = p.y + height / 2;
      if (!wide) { p.x = round(p.x + p.w * (1 - scale) / 2); p.w = round(p.w * scale); }
      p.size = round(p.size * scale);
      if (p.kind === 'BAND') { p.y = p.y < 0.5 ? 0 : bottom ? round(deep - p.h) : round(middle * grow - p.h / 2); return; }
      if (high) { p.h = round(deep); return; }
      if (p.kind === 'FEED') { p.y = round(p.y * grow); p.h = round(p.h * grow); return; }
      p.h = round(p.h * scale);
      p.y = round(middle * grow - height * scale / 2);
    });
  }

  // ── Aparecer e sumir ──

  // Editando, tudo fica parado e à vista. all: o anúncio inteiro, como na TV. Senão, só o efeito de uma peça.
  let playing = null;
  let playTimer;
  const seconds = () => inside ? art.seconds : Math.max(givenSeconds() || 10, longestRound());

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
    if (what.all) films.forEach(film => { film.clip.currentTime = 0; });
    Ad.preview(live, toAd(), content().city);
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

  const drawn = i => live.querySelector('.ad-free-box').children[i].querySelector('.ad-piece'); // as telas do quadro também têm peças

  function draw() {
    stop();
    if (closed) selected = art.pieces.length - 1;
    layer.hidden = closed;
    if (closed === stage.classList.contains('has-rulers')) drawRulers();
    Ad.preview(live, toAd(), content().city);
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
        const sides = piece.kind === 'TEXT' ? ['e', 'w', 'nw', 'ne', 'sw', 'se'] : ['n', 'e', 's', 'w', 'nw', 'ne', 'sw', 'se'];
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
    markRulers();
    showPanel();
    if (inside) art.seconds = Math.max(art.seconds, longestRound());
    else needSeconds(longestRound());
    find('free-empty').hidden = !!art.pieces.length;
    find('free-screen-seconds').hidden = !inside;
    find('free-add-board').hidden = find('free-add-video').hidden = !!inside;
    if (inside) find('free-screen-time').textContent = art.seconds + ' s';
  }

  // Quanto o quadro mais demorado leva para mostrar todas as fotos.
  // o anúncio dura uma volta do quadro de fotos e até a última peça aparecer ou sumir
  const longestRound = () => lasts(art.pieces);
  const lasts = pieces => Math.max(0, ...pieces.map(p => Math.max(p.photos ? p.photos.length * p.photoSeconds : 0, p.kind === 'VIDEO' ? films.get(p.video).seconds : 0,
    p.count * p.photoSeconds, p.what === 'PRICES' ? Math.min(60, Ad.pages(p, content().feeds) * p.photoSeconds) : 0, p.kind === 'BOARD' ? p.screens.reduce((sum, s) => sum + s.seconds, 0) : 0,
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
    grips.classList.toggle('is-short', frame.offsetHeight < 48); // separa as bolinhas
    grips.classList.toggle('is-narrow', frame.offsetWidth < 48);
    // a de inclinar fica por cima. Sem lugar, por baixo, e na peça que toma a tela toda, dentro dela
    const unit = live.clientWidth / WIDTH;
    grips.classList.toggle('is-under', piece.y * unit < 44 && (HEIGHT - piece.y - heightOf(i)) * unit >= 44);
    grips.classList.toggle('is-inside', piece.y * unit < 44 && (HEIGHT - piece.y - heightOf(i)) * unit < 44);
    markRulers();
  }

  // ── Dentro da tela ──

  const within = (start, size, screen) => size >= screen ? (screen - size) / 2 : clamp(start, 0, screen - size);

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
    piece.x = round(within(x - piece.w / 2, piece.w, WIDTH));
    piece.y = round(within(y - height / 2, height, HEIGHT));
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
    if (history.at(-1) !== now) keep(now);
  }

  function keep(before) {
    history.push(before);
    future = [];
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
    travel(history, future);
  }

  function redo() {
    travel(future, history);
  }

  function travel(from, to) {
    if (!from.length) return;
    to.push(JSON.stringify(art));
    restore(from.pop());
    draw();
  }

  function restore(design) {
    if (inside) Object.assign(art, { figure: null }, JSON.parse(design)); // a tela continua sendo a do quadro
    else art = JSON.parse(design);
    selected = -1;
  }

  // Volta a como o anúncio foi aberto. O Desfazer traz de volta o que havia.
  const first = () => inside ? inside.origin : origin.now;
  function restart() {
    if (JSON.stringify(art) !== first()) change(() => restore(first()));
  }

  // ── Arrastar e mudar o tamanho ──

  let drag = null;

  layer.addEventListener('pointerdown', event => {
    const frame = event.target.closest('.free-frame, .free-grips');
    const index = frame ? Number(frame.dataset.piece) : -1;
    const side = event.target.dataset.side;
    if (index !== selected || playing) {
      selected = index;
      seen = -1;
      draw();
    } else if (index >= 0) {
      seen = -1; // tocou nela de novo: volta para as opções dela
      showPanel();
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
      resize(piece, drag, ...snapSide(drag, alongX, alongY));
      place(selected);
      keepCorner(piece, drag);
    } else move(piece, drag, dx, dy);
    place(selected);
  });

  let tapped = { index: -1, at: 0 };

  function endDrag() {
    if (!drag) return;
    const twice = !drag.moved && !drag.side && tapped.index === selected && Date.now() - tapped.at < 400; // o toque duplo abre a tela do quadro
    tapped = { index: drag.moved ? -1 : selected, at: Date.now() };
    if (drag.moved) {
      keep(drag.before);
      if (current().kind === 'BOARD') reshape(current(), drag.from);
    }
    drag = null;
    live.classList.remove('is-dragging');
    showGuides([], []);
    draw();
    if (twice && current().kind === 'BOARD') enter(selected, Math.min(current().only || 0, current().screens.length - 1));
  }
  layer.addEventListener('pointerup', endDrag);
  layer.addEventListener('pointercancel', endDrag);

  function rotate(x, y, degrees) {
    const turn = degrees * Math.PI / 180;
    return [x * Math.cos(turn) - y * Math.sin(turn), x * Math.sin(turn) + y * Math.cos(turn)];
  }

  // A peça gira pelo meio. Ao mudar o tamanho, o canto oposto ao que a pessoa puxa fica onde estava.
  function keepCorner(piece, { side, from, height }) {
    const [alongX, alongY] = pulled(side).map(n => n || 1);
    const now = heightOf(selected);
    const [x0, y0] = rotate(-alongX * from.w / 2, -alongY * height / 2, piece.tilt || 0);
    const [x1, y1] = rotate(-alongX * piece.w / 2, -alongY * now / 2, piece.tilt || 0);
    piece.x = round(from.x + from.w / 2 + x0 - x1 - piece.w / 2);
    piece.y = round(from.y + height / 2 + y0 - y1 - now / 2);
  }

  // Quanto a mão girou em volta do meio da peça, desde que pegou a bolinha.
  function tilt(piece, event) {
    const box = live.getBoundingClientRect();
    const unit = box.width / WIDTH;
    const [x, y] = middle(selected);
    const angle = (clientX, clientY) => Math.atan2(clientY - box.top - y * unit, clientX - box.left - x * unit);
    let degrees = Math.round((drag.from.tilt || 0) + (angle(event.clientX, event.clientY) - angle(drag.x, drag.y)) * 180 / Math.PI);
    degrees = ((degrees + 180) % 360 + 360) % 360 - 180;
    piece.tilt = Math.abs(degrees) < 3 ? 0 : clamp(degrees, -90, 90);
    showTilt(piece);
  }

  function showTilt(piece) {
    find('free-tilt').value = piece.tilt || 0;
    find('free-tilt-now').textContent = (piece.tilt || 0) + '°';
  }

  // side: os lados que a pessoa puxa, como em 'n', 'se' ou 'w'. O lado oposto fica onde estava.
  const pulled = side => [side.includes('e') ? 1 : side.includes('w') ? -1 : 0, side.includes('s') ? 1 : side.includes('n') ? -1 : 0];

  function resize(piece, { side, from, height }, dx, dy) {
    const [alongX, alongY] = pulled(side);
    dx *= alongX;
    dy *= alongY;
    if (!alongY) {
      piece.w = round(clamp(from.w + dx, 3, WIDTH * 1.2));
    } else if (!alongX) {
      piece.h = round(clamp(from.h + dy, 1, HEIGHT * 1.2));
    } else {
      // no canto, a peça cresce inteira, sem mudar a proporção
      const smallest = from.kind === 'TEXT' ? 1.5 / from.size : Math.max(3 / from.w, 1 / from.h);
      const largest = from.kind === 'TEXT' ? 40 / from.size : WIDTH * 1.2 / from.w;
      // e para na borda da tela, se estava dentro dela
      const room = [(alongX > 0 ? WIDTH - from.x : from.x + from.w) / from.w, (alongY > 0 ? HEIGHT - from.y : from.y + height) / height].filter(n => n >= 1);
      const scale = clamp(Math.max((from.w + dx) / from.w, (height + dy) / height), smallest, Math.min(largest, ...room));
      piece.w = round(from.w * scale);
      if (from.kind === 'TEXT') piece.size = round(from.size * scale);
      else piece.h = round(from.h * scale);
    }
  }

  // Quanto falta para o lado puxado encostar em uma borda, no meio ou em uma linha das réguas.
  function snapSide({ side, from, height }, dx, dy) {
    const [alongX, alongY] = pulled(side);
    if (from.tilt || alongX && alongY) return [dx, dy];
    const [at, size] = alongX ? [(alongX > 0 ? from.x + from.w : from.x) + dx, WIDTH] : [(alongY > 0 ? from.y + height : from.y) + dy, HEIGHT];
    const stop = [0, size, size / 2, 5, size - 5, ...linesUpTo(size)].find(line => Math.abs(line - at) < 0.8);
    showGuides(alongX && stop !== undefined ? [stop] : [], alongY && stop !== undefined ? [stop] : []);
    if (stop === undefined) return [dx, dy];
    return alongX ? [dx + stop - at, dy] : [dx, dy + stop - at];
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

  // Ctrl+Z e Ctrl+Y valem na página toda, menos onde se escreve.
  document.addEventListener('keydown', event => {
    const key = event.key.toLowerCase();
    if (!active || !(event.ctrlKey || event.metaKey) || key !== 'z' && key !== 'y') return;
    if (event.target.matches('textarea, input:not([type=range], [type=radio], [type=checkbox])')) return;
    event.preventDefault();
    if (key === 'y' || event.shiftKey) redo();
    else undo();
  });

  layer.addEventListener('keydown', event => {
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

  // behind: por trás do que já está na tela. Conteúdo e quadro entram no lugar do texto de começo.
  function add(piece, behind) {
    if (art.pieces.length >= MAX_PIECES) return say(`O anúncio pode ter até ${MAX_PIECES} peças.`);
    seen = -1;
    change(() => {
      if (piece.kind === 'FEED' || piece.kind === 'BOARD' || piece.api) art.pieces = art.pieces.filter(p => p.text !== 'Escreva aqui');
      art.pieces[behind ? 'unshift' : 'push']({ ...BLANK, ...piece });
      selected = behind ? 0 : art.pieces.length - 1;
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

  // As peças do anúncio e as de dentro das telas.
  const inner = pieces => pieces.flatMap(p => p.screens ? p.screens.flatMap(s => s.pieces) : p);
  const usedPhotos = () => new Set(inner((inside?.ad || art).pieces).flatMap(p => p.photos || [p.photo]).filter(Boolean));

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

  // O fundo do formato fechado: a cor, uma imagem ou um vídeo atrás do conteúdo.
  let backing = false; // o arquivo que vem é para o fundo
  function setBack(back) {
    change(() => {
      const feed = art.pieces.at(-1);
      feed.veil = back ? feed.veil || 0.7 : 0;
      art.pieces = back ? [{ ...BLANK, x: 0, y: 0, w: WIDTH, h: HEIGHT, ...back }, feed] : [feed];
    });
  }
  function showBack(piece) {
    const back = closed && art.pieces.length > 1 ? art.pieces[0].kind : null;
    find('free-back-row').hidden = !closed || piece.what === 'QR';
    find('free-back-color').setAttribute('aria-pressed', String(!back));
    find('free-back-photo').setAttribute('aria-pressed', String(back === 'PHOTO'));
    find('free-back-photo').textContent = back === 'PHOTO' ? 'Trocar imagem' : 'Imagem';
    find('free-back-video').setAttribute('aria-pressed', String(back === 'VIDEO'));
    find('free-back-video').textContent = back === 'VIDEO' ? 'Trocar vídeo' : 'Vídeo';
    find('free-veil-row').hidden = piece.kind !== 'FEED' || piece.what === 'QR' || closed && !back;
    find('free-veil').value = Math.round((piece.veil || 1) * 100);
  }

  let replacing = false;
  find('free-file').addEventListener('change', async event => {
    const source = event.target.files[0];
    event.target.value = '';
    if (!source) return;
    if (backing) {
      backing = false;
      try {
        return setBack({ kind: 'PHOTO', photo: await storePhoto(source) });
      } catch (e) {
        return say('Não consegui abrir esta foto. Use JPG ou PNG.');
      }
    }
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

  const click = (id, action) => find(id).addEventListener('click', () => { say(''); action(); });

  // ── Vídeo ──

  // Um por anúncio: a TV só consegue abrir um ou dois ao mesmo tempo. Entra na tela inteira, atrás de tudo.
  const filmPiece = () => art.pieces.find(p => p.kind === 'VIDEO');
  function keepFilm(key, url, film) {
    const clip = Ad.clip(url);
    clip.kept = true;
    films.set(key, { ...film, clip });
  }
  async function useFilm(file) {
    const url = URL.createObjectURL(file);
    say('Abrindo o vídeo…');
    const { problem, seconds } = await checkVideo(file, url);
    say(problem || '');
    if (problem) return URL.revokeObjectURL(url);
    const key = 'new-' + ++keys;
    keepFilm(key, url, { file, seconds });
    if (closed) return setBack({ kind: 'VIDEO', video: key });
    const before = filmPiece();
    if (before) change(() => { before.video = key; });
    else add({ kind: 'VIDEO', video: key, x: 0, y: 0, w: WIDTH, h: HEIGHT }, true);
  }
  find('free-video-file').addEventListener('change', event => {
    const file = event.target.files[0];
    event.target.value = '';
    if (file) useFilm(file);
  });
  click('free-add-video', () => {
    if (filmPiece()) return say('O anúncio pode ter um vídeo. Para usar outro, toque nele e em "Trocar vídeo".');
    find('free-video-file').click();
  });
  click('free-video-replace', () => find('free-video-file').click());
  click('free-video-full', () => change(() => {
    const piece = current();
    Object.assign(piece, { x: 0, y: 0, w: WIDTH, h: HEIGHT, round: 0, tilt: 0 });
    art.pieces.splice(selected, 1);
    art.pieces.unshift(piece);
    selected = 0;
    seen = -1;
  }));
  click('free-video-part', () => change(() => {
    const { clip } = films.get(current().video);
    const ratio = clip.videoWidth / clip.videoHeight || 16 / 9;
    const h = Math.min(HEIGHT * 0.6, WIDTH * 0.6 / ratio);
    Object.assign(current(), { w: round(h * ratio), h: round(h), x: round((WIDTH - h * ratio) / 2), y: round((HEIGHT - h) / 2), round: 2 });
  }));
  const fillsAll = p => !p.x && !p.y && p.w === WIDTH && p.h === HEIGHT;
  function showFilm(piece) {
    const film = films.get(piece.video);
    find('free-video-name').textContent = `${film.file ? film.file.name + ', ' : ''}${film.seconds} s, sem som`;
    find('free-video-full').setAttribute('aria-pressed', String(fillsAll(piece)));
    find('free-video-part').setAttribute('aria-pressed', String(!fillsAll(piece)));
  }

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

  swatches(find('free-background'), color => change(() => { art.background = color; }));
  // Os desenhos de fundo, na cor de agora. O do conteúdo escolhido fica com ele.
  const GROUNDS = [['PLAIN', 'Liso'], ['ARCHES', 'Arcos'], ['RAYS', 'Raios'], ['DOTS', 'Bolinhas'], ['STRIPES', 'Listras'], ['WAVES', 'Ondas'], ['CIRCLES', 'Círculos'], ['CONFETTI', 'Confete']];
  function grounds(box, pick) {
    GROUNDS.forEach(([name, label]) => {
      const button = document.createElement('button');
      button.type = 'button';
      button.className = 'free-ground';
      button.dataset.figure = name;
      button.innerHTML = '<span class="figure-sample"></span>' + label;
      button.addEventListener('click', () => change(() => { pick(name); }));
      box.append(button);
    });
  }

  function markGround(box, background, figure) {
    box.querySelectorAll('button').forEach(button => {
      button.setAttribute('aria-pressed', String(button.dataset.figure === (figure || 'PLAIN')));
      if (button.dataset.on === background) return;
      button.dataset.on = background;
      const sample = button.firstChild;
      sample.style.backgroundColor = background;
      sample.replaceChildren();
      Ad.figure(sample, { background, figure: button.dataset.figure });
    });
  }

  grounds(find('free-grounds'), name => { art.figure = name; });
  grounds(find('free-piece-grounds'), name => { current().figure = name; });
  swatches(find('free-color'), color => change(() => { current().color = color; }));
  click('free-add-text', () => {
    const untouched = art.pieces.findIndex(p => p.text === 'Escreva aqui' && !p.api);
    if (untouched >= 0) { // já tem um esperando
      selected = untouched;
      seen = -1;
      draw();
      find('free-text').focus();
      return find('free-text').select();
    }
    add({ kind: 'TEXT', text: 'Escreva aqui', size: 6, bold: true, w: 50, x: round((WIDTH - 50) / 2), y: round(HEIGHT / 2 - 4), align: 'CENTER', color: ink() });
    find('free-text').focus();
    find('free-text').select();
  });
  fromApi.addEventListener('click', () => {
    add({ kind: 'TEXT', api: { address: '', every: 5 }, text: 'Escreva aqui', size: 8, bold: true, w: round(WIDTH * 0.8), x: round(WIDTH * 0.1), y: round(HEIGHT / 2 - 6), align: 'CENTER', color: ink() });
    find('free-api').focus();
  });
  function showApi(piece) {
    const scored = !!SCORES[piece.what];
    const prices = piece.what === 'PRICES';
    const plan = piece.what === 'AGENDA';
    const ticket = piece.what === 'TICKET';
    const from = sourceOf(piece);
    const sheet = from === 'SHEET' || from === 'CALENDAR';
    const poll = ['POLL', 'MURAL', 'REVIEWS'].includes(piece.what); // sem API
    const written = piece.kind === 'TEXT' || piece.kind === 'BAND' && says(piece, 'TEXT') || scored;
    find('free-api-toggle-row').hidden = !written || poll;
    find('free-api-hint').textContent = plan ? listsOf(piece).length ? 'Toque na lista para trazer todos os compromissos.' : 'Não achei uma lista com nome e hora nessa API.' : scored ? !prices && listsOf(piece).length && piece.what === 'RANKING' ? 'Toque na lista para trazer todas as pessoas.' : prices ? listsOf(piece).length ? 'Toque na lista para trazer todos os produtos.' : 'Não achei uma lista com nome e preço nessa API.' : ticket ? 'Toque na senha ou no guichê abaixo e depois no campo que vai no lugar dele.' : 'Toque em um número abaixo e depois no campo que vai no lugar dele.' : 'Toque no que vai para o texto.';
    const under = find(scored ? 'free-score-field' : 'free-text-fields');
    if (scored) showScores(piece);
    if (under.previousElementSibling !== find('free-api-field')) under.before(find('free-api-toggle-row'), find('free-api-field'));
    find('free-api-toggle').setAttribute('aria-pressed', String(!!piece.api && !sheet));
    find('free-calendar-toggle').hidden = !plan;
    find('free-calendar-toggle').setAttribute('aria-pressed', String(from === 'CALENDAR'));
    find('free-sheet-toggle').hidden = !prices && !plan;
    find('free-sheet-toggle').setAttribute('aria-pressed', String(from === 'SHEET'));
    find('free-api-toggle').textContent = prices || plan || ticket ? 'API' : scored ? 'Buscar de uma API' : 'Usar valores de uma API';
    find('free-api-typed').hidden = !scored;
    find('free-api-typed').textContent = ticket ? 'Chamar pelo celular' : prices || plan ? 'Digitar' : 'Digitar os valores';
    find('free-api-typed').setAttribute('aria-pressed', String(!piece.api));
    find('free-api-example').lastElementChild.textContent = piece.what === 'GOAL' ? '{"vendas": 86400, "meta": 120000}'
      : plan ? '{"agenda": [{"nome": "Reunião", "inicio": "09:00", "fim": "10:00", "lugar": "Sala 2"}]}' : prices ? '{"produtos": [{"nome": "Café", "preco": 7, "secao": "Bebidas"}]}' : piece.what === 'RANKING' ? '{"equipe": [{"nome": "Ana", "vendas": 42}, {"nome": "Bruno", "vendas": 37}]}' : '{"senha": "A047", "guiche": "3"}';
    find('free-api-field').hidden = !written || !piece.api;
    find('free-ticket').hidden = !ticket || !!piece.api;
    document.querySelector('label[for=free-api]').textContent = from === 'CALENDAR' ? 'Link da agenda' : sheet ? 'Link da planilha do Google' : 'Endereço da API';
    panel.querySelector('[data-api-every="5"]').hidden = sheet;
    find('free-sheet').hidden = !(prices && sheet);
    find('free-plan-sheet').hidden = !(plan && from === 'SHEET');
    find('free-calendar').hidden = from !== 'CALENDAR';
    find('free-api-fields').hidden = sheet;
    if (!written || !piece.api) return;
    const { address, every } = piece.api;
    if (find('free-api').value !== address && document.activeElement !== find('free-api')) find('free-api').value = address;
    panel.querySelectorAll('[data-api-every]').forEach(b => b.setAttribute('aria-pressed', String(Number(b.dataset.apiEvery) === every)));
    const some = scored ? ApiFields.show(find('free-api-fields'), address, () => scoreInput || find('free-score-title'), () => !scoreInput.value.includes('{'), () => scoreInput.dispatchEvent(new Event('input')))
      : ApiFields.show(find('free-api-fields'), address, () => find('free-text'), () => current().text === 'Escreva aqui', text => change(() => { current().text = text; }));
    // com a lista, os campos de cada pessoa não precisam aparecer. No cardápio, só a lista serve
    const listed = prices || plan || piece.what === 'RANKING';
    if (listed) [...find('free-api-fields').children].forEach(el => { el.hidden = prices || plan || listsOf(piece).some(l => el.firstChild.textContent.startsWith(l.start) && /^\d+\./.test(el.firstChild.textContent.slice(l.start.length))); });
    if (listed) find('free-api-fields').prepend(...listsOf(piece).map(({ label, line, size }) => {
      const el = button(label, () => change(() => { current().text = current().text.split('\n')[0] + '\n' + line; }), piece.text.includes(line));
      const count = document.createElement('small');
      count.textContent = prices ? size === 1 ? '1 produto' : `${size} produtos` : plan ? size === 1 ? '1 compromisso' : `${size} compromissos` : size === 1 ? '1 pessoa' : `${size} pessoas`;
      el.append(count);
      return el;
    }));
    find('free-api-hint').hidden = !some;
    find('free-api-example').hidden = some || sheet;
    if (sheet) {
      const rows = new Set(Object.keys(ApiFields.known[address] || {}).map(k => k.split('.')[0]).filter(n => /^\d+$/.test(n))).size;
      find('free-api-hint').textContent = plan ? `${rows || 'Nenhum'} ${rows < 2 ? 'compromisso' : 'compromissos'} ${from === 'SHEET' ? 'na planilha' : rows ? 'hoje e amanhã' : 'hoje nem amanhã'}.` : rows === 1 ? '1 produto na planilha.' : `${rows} produtos na planilha.`;
      ['free-sheet', 'free-plan-sheet', 'free-calendar'].forEach(id => { find(id).hidden ||= some; });
    }
    if (address && !some && !asked.has(address)) { // aberto de novo: o servidor ainda não tinha os valores
      asked.add(address);
      ApiFields.find(address, apiUrl).then(error => { if (!error) draw(); });
    }
  }
  const asked = new Set();
  // As listas da API que servem para o ranking: cada uma com um nome e um número por pessoa.
  // No cardápio, também a seção e a descrição.
  // Na agenda, o começo, o fim, o lugar e o dia.
  // De onde vêm as linhas do cardápio e da agenda: SHEET, CALENDAR, API ou nada, se são digitadas. Sem endereço, vale o botão tocado.
  const LINES = { PRICES: '{*.nome}|{*.preco}|{*.secao}|{*.descricao}', AGENDA: '{*.inicio}|{*.fim}|{*.nome}|{*.lugar}|{*.dias}', TICKET: '{senha}|{guiche}' };
  let wanted = 'SHEET';
  const sourceOf = piece => !LINES[piece.what] || !piece.api ? null : piece.what === 'TICKET' ? 'API' : !piece.api.address ? wanted
    : /^(https?:\/\/)?docs\.google\.com\/spreadsheets\//.test(piece.api.address) ? 'SHEET'
      : piece.what === 'AGENDA' && /\.ics($|\?)|^(https?:\/\/|webcal:\/\/)?(calendar\.google|outlook\.)/.test(piece.api.address) ? 'CALENDAR' : 'API';
  function plansOf(piece) {
    const lists = {};
    Object.keys(ApiFields.known[piece.api?.address] || {}).forEach(path => {
      const at = path.match(/^((?:.*?\.)?)(\d+)\.([^.]+)$/);
      if (at) { (lists[at[1]] ||= { rows: new Set(), fields: new Set() }).rows.add(at[2]); lists[at[1]].fields.add(at[3]); }
    });
    return Object.entries(lists).flatMap(([start, { rows, fields }]) => {
      const one = kind => [...fields].find(f => kind.test(f));
      const put = f => f ? `{${start}*.${f}}` : '';
      const begin = one(/^(in[ií]cio|hora|hor[aá]rio|come[cç]o|start|begin|from)/i);
      const name = one(/nome|t[ií]tulo|evento|compromisso|assunto|name|title|summary|subject/i);
      return begin && name ? [{ start, label: `Lista ${start}${name}`, size: rows.size,
        line: [begin, one(/^(fim|t[eé]rmino|end|to$)/i), name, one(/lugar|local|sala|place|room|location/i), one(/^(dias?|data|day|date)$/i)].map(put).join('|') }] : [];
    });
  }
  function listsOf(piece) {
    if (piece.what === 'AGENDA') return plansOf(piece);
    const prices = piece.what === 'PRICES';
    const lists = {};
    Object.entries(ApiFields.known[piece.api?.address] || {}).forEach(([path, value]) => {
      const at = path.match(/^((?:.*?\.)?)(\d+)\.([^.]+)$/);
      if (!at) return;
      const list = lists[at[1]] ||= { people: new Set(), names: new Set(), numbers: new Set() };
      list.people.add(at[2]);
      if (/^(R\$ ?)?-?[\d.,]+$/.test(value)) { if (!/^(id|codigo|código)$/i.test(at[3])) list.numbers.add(at[3]); } else list.names.add(at[3]);
    });
    return Object.entries(lists).flatMap(([start, { people, names, numbers }]) => {
      const name = [...names].find(n => /nome|name/i.test(n)) || [...names][0];
      const other = kind => { const n = [...names].find(n => n !== name && kind.test(n)); return n ? `{${start}*.${n}}` : ''; };
      const more = prices ? `|${other(/se[cç][aã]o|categ|grupo|tipo|section|group/i)}|${other(/descri|detalhe|detail/i)}` : '';
      return name ? [...numbers].filter(n => !names.has(n)).map(n => ({ start, label: `Lista ${start}${n}`, line: `{${start}*.${name}}|{${start}*.${n}}${more}`, size: people.size })) : [];
    });
  }
  const says = (piece, what) => !piece.show || !piece.show.length ? what === 'TEXT' : piece.show.includes(what);
  async function readApi() {
    const piece = current();
    let address = find('free-api').value.trim();
    if (LINES[piece.what] && address) address = address.replace(/^webcal:/i, 'https:').replace(/^(?![\w-]+:\/\/)/, 'https://');
    const read = find('free-api-read');
    asked.add(address);
    read.disabled = true;
    const error = await ApiFields.find(address, apiUrl);
    read.disabled = false;
    const now = art.pieces.find(p => p === piece) || current();
    if (!now || !now.api) return;
    say(error || '');
    if (!error) change(() => {
      now.api = { ...now.api, address };
      const [list, more] = sourceOf(now) === 'API' && now.what !== 'TICKET' ? listsOf(now) : [];
      if (list && !more) now.text = now.text.split('\n')[0] + '\n' + list.line; // só uma: já entra
    });
  }
  click('free-api-toggle', () => {
    if (LINES[current().what]) return source('API');
    if (current().what && current().api) return;
    change(() => { current().api = current().api ? null : { address: '', every: current().what ? 60 : 5 }; });
    if (current().what) find('free-api').focus();
  });
  // O cardápio e a agenda trocam de fonte. A linha da planilha é sempre a mesma; a da API vem com a lista.
  function source(from) {
    const now = current();
    if (sourceOf(now) === from) return;
    wanted = from;
    change(() => {
      now.text = now.text.split('\n')[0] + '\n' + LINES[now.what];
      now.api = { address: '', every: now.what === 'TICKET' ? 5 : 60 };
    });
    find('free-api').value = '';
    find('free-api').focus();
  }
  click('free-sheet-toggle', () => source('SHEET'));
  click('free-calendar-toggle', () => source('CALENDAR'));
  // De volta a digitar: ficam os valores de agora no lugar dos campos.
  click('free-api-typed', () => {
    const piece = current();
    if (!piece.api) return;
    if (piece.what === 'TICKET') return change(() => { current().text = current().text.split('\n')[0] + '\nGuichê|3|P'; current().api = null; });
    const now = ApiFields.known[piece.api.address] || {};
    const put = line => line.replace(/\{([^{}]+)\}/g, (all, field) => now[field] || '');
    const lines = piece.text.split('\n').flatMap(line => !line.includes('*') ? [put(line)]
      : [...Array(200).keys()].map(n => put(line.replaceAll('*', n))).filter(l => /[^|]/.test(l) && (piece.what === 'AGENDA' || !l.startsWith('|'))).slice(0, SCORES[piece.what].most));
    change(() => { current().text = lines.join('\n') + (piece.what !== 'GOAL' && lines.length === 1 ? '\n|' : ''); current().api = null; });
  });
  panel.querySelectorAll('[data-api-every]').forEach(b => b.addEventListener('click', () => change(() => { current().api = { ...current().api, every: Number(b.dataset.apiEvery) }; })));
  // quem não toca em Buscar também espera que o endereço fique
  find('free-api').addEventListener('change', () => {
    const address = find('free-api').value.trim();
    if (current()?.api && current().api.address !== address) change(() => { current().api = { ...current().api, address }; });
  });
  click('free-api-read', readApi);
  find('free-api').addEventListener('keydown', event => {
    if (event.key !== 'Enter') return;
    event.preventDefault();
    readApi();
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
  click('free-add-board', () => {
    const h = isTall() ? 40 : 34;
    add({ kind: 'BOARD', screens: [freshScreen('#0a4fe0')], enter: 'SLIDE', round: 2, w: round(WIDTH * 0.6), h, x: round(WIDTH * 0.2), y: round((HEIGHT - h) / 2) });
  });
  // As que chegam sozinhas ocupam a tela do quadro inteira; soltas no anúncio, um pedaço dele.
  panel.querySelectorAll('[data-feed]').forEach(b => b.addEventListener('click', () => {
    const what = b.dataset.feed;
    const fills = inside && what !== 'QR' && !art.pieces.some(p => p.kind === 'FEED');
    const [w, h] = what === 'QR' ? [22, 22] : fills ? [WIDTH, HEIGHT] : what.startsWith('COUNT') ? [round(WIDTH * 0.6), 20]
      : [round(WIDTH * 0.6), isTall() ? 36 : round(HEIGHT * 0.6)];
    add({ kind: 'FEED', what, ...FEED[what](), round: fills ? 0 : 2, w, h, x: round((WIDTH - w) / 2), y: round((HEIGHT - h) / 2) }, fills);
    if (what === 'QR') showQr();
  }));
  const longer = by => () => change(() => { art.seconds = clamp(art.seconds + by, Math.max(3, longestRound()), 60); });
  click('free-screen-less', longer(-1));
  click('free-screen-more', longer(1));
  panel.querySelectorAll('[data-count]').forEach(b => b.addEventListener('click', () => change(() => { current().count = Number(b.dataset.count); })));
  panel.querySelectorAll('[data-change]').forEach(b => b.addEventListener('click', () => change(() => { current().enter = b.dataset.change; })));
  panel.querySelectorAll('[data-stay]').forEach(b => b.addEventListener('click', () => change(() => { current().photoSeconds = Number(b.dataset.stay); })));
  click('free-add-turn', () => { filling = null; find('free-files').click(); });
  click('free-back-color', () => { if (art.pieces.length > 1) setBack(null); });
  click('free-back-photo', () => { backing = true; find('free-file').click(); });
  click('free-back-video', () => find('free-video-file').click());
  field('free-veil', (piece, value) => { piece.veil = value >= 100 ? 0 : value / 100; });
  click('free-add-photo', () => { backing = replacing = false; find('free-file').click(); });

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

  // As réguas contam os pontos da TV: 1920 por 1080. step: de quantos em quantos vai uma linha. A escolha fica guardada neste navegador.
  const POINT = LONG / 1920;
  let rulers = { on: false, step: 120 };
  try {
    const saved = JSON.parse(localStorage.getItem('free-rulers')) || {};
    rulers = { on: !!saved.on, step: [60, 120, 240].includes(saved.step) ? saved.step : 120 };
  } catch (e) { /* sem acesso ao navegador, começam escondidas */ }

  function linesUpTo(size) {
    const lines = [];
    for (let at = rulers.step * POINT; rulers.on && at < size - 0.01; at += rulers.step * POINT) lines.push(at);
    return lines;
  }

  function drawRulers() {
    stage.querySelectorAll('.free-ruler, .free-lines, .free-corner').forEach(el => el.remove());
    const on = active && rulers.on && !closed;
    stage.classList.toggle('has-rulers', on);
    if (!on) return;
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
      ruler.append(document.createElement('b')); // onde está a peça escolhida
      const points = Math.round(size / POINT);
      for (let at = 0; at <= points; at += 60) {
        const mark = document.createElement('i');
        mark.className = at % 240 ? at % 120 ? '' : 'is-half' : 'is-whole';
        mark.style[property] = at / points * 100 + '%';
        ruler.append(mark);
        if (at % 240 && at !== points) continue;
        const number = document.createElement('span');
        number.textContent = at;
        number.className = !at ? 'is-first' : at === points ? 'is-last' : '';
        number.style[property] = at / points * 100 + '%';
        if (at === points || points - at > 119) ruler.append(number);
      }
      stage.append(ruler);
    });
    const corner = document.createElement('div');
    corner.className = 'free-corner';
    corner.setAttribute('aria-hidden', 'true');
    corner.textContent = 'px';
    stage.append(corner);
    markRulers();
  }

  function markRulers() {
    const piece = art.pieces[selected];
    stage.querySelectorAll('.free-ruler > b').forEach(band => {
      const top = band.parentNode.classList.contains('is-top');
      band.hidden = !piece;
      if (!piece) return;
      const [at, size, whole] = top ? [piece.x, piece.w, WIDTH] : [piece.y, heightOf(selected), HEIGHT];
      band.style[top ? 'left' : 'top'] = at / whole * 100 + '%';
      band.style[top ? 'width' : 'height'] = size / whole * 100 + '%';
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
  click('free-rulers', () => chooseRulers({ on: !rulers.on }));
  find('free-steps').querySelectorAll('[data-step]').forEach(b => b.addEventListener('click', () => chooseRulers({ step: Number(b.dataset.step) })));

  click('free-undo', undo);
  click('free-redo', redo);
  click('free-restart', restart);
  click('free-plain', () => change(() => { current().plain = !current().plain; }));
  click('free-center', center);
  click('free-replace', () => { backing = false; replacing = true; find('free-file').click(); });
  click('free-delete', remove);
  click('free-copy', () => add({ ...structuredClone(current()), x: current().x + 3, y: current().y + 3 }));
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
      if (before) keep(before);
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
  // Uma linha por pergunta: a pergunta, a resposta certa e até três outras.
  const PARTS = [['Pergunta', 90], ['Resposta certa', 30], ['Outra resposta', 30], ['Outra resposta (opcional)', 30], ['Outra resposta (opcional)', 30]];
  function showQuestions(piece) {
    const box = find('free-questions');
    const lines = (piece.text || '||||').split('\n');
    if (box.contains(document.activeElement) && document.activeElement.matches('input') && box.children.length === lines.length) return;
    const save = () => change(() => { current().text = [...box.children].map(r => [...r.querySelectorAll('input')].map(i => i.value.replace(/[|\n]/g, ' ')).join('|')).join('\n'); });
    box.replaceChildren(...lines.map((line, i) => {
      const row = document.createElement('div');
      row.className = 'free-question';
      const values = line.split('|');
      PARTS.forEach(([label, max], j) => {
        const input = document.createElement('input');
        Object.assign(input, { type: 'text', maxLength: max, value: values[j] || '', placeholder: label });
        input.setAttribute('aria-label', label);
        input.addEventListener('input', save);
        row.append(input);
      });
      const remove = button('Tirar', () => change(() => { current().text = current().text.split('\n').filter((_, k) => k !== i).join('\n'); }));
      remove.disabled = lines.length === 1;
      row.append(remove);
      return row;
    }));
    find('free-question-add').hidden = lines.length >= 20;
  }
  find('free-question-add').addEventListener('click', () => change(() => { current().text = (current().text || '||||') + '\n||||'; }));
  panel.querySelectorAll('[data-think]').forEach(b => b.addEventListener('click', () => change(() => { current().photoSeconds = Number(b.dataset.think) + 4; })));

  // A meta: nome|agora|meta em cada linha. O ranking: o título na primeira linha e nome|valor nas outras.
  const SCORES = { GOAL: { fields: ['Nome', 'Agora', 'Meta'], most: 4, add: '+ Meta' }, RANKING: { fields: ['Nome', 'Valor'], most: 20, add: '+ Pessoa' },
    PRICES: { fields: ['Produto', 'Preço', 'Seção'], most: 60, add: '+ Produto' },
    MURAL: { fields: [], most: 0, add: '' },
    REVIEWS: { fields: [], most: 0, add: '' },
    POLL: { fields: ['Resposta'], most: 5, add: '+ Resposta' },
    TICKET: { fields: ['Senha', 'Guichê'], most: 1, add: '' },
    AGENDA: { fields: ['Começa', 'Termina', 'Compromisso', 'Lugar'], most: 40, add: '+ Compromisso' } };
  const WEEK = [['7', 'D', 'Domingo'], ['1', 'S', 'Segunda'], ['2', 'T', 'Terça'], ['3', 'Q', 'Quarta'], ['4', 'Q', 'Quinta'], ['5', 'S', 'Sexta'], ['6', 'S', 'Sábado']];
  let scoreInput = null; // o último número tocado: é onde entra o campo da API
  function showScores(piece) {
    const { fields, most, add } = SCORES[piece.what];
    const box = find('free-scores');
    const titled = piece.what !== 'GOAL';
    const all = piece.text.split('\n');
    const lines = titled ? all.slice(1) : all;
    find('free-score-title-row').hidden = !titled || piece.what === 'REVIEWS';
    document.querySelector('label[for=free-score-title]').textContent = piece.what === 'POLL' ? 'Pergunta' : piece.what === 'MURAL' ? 'Convite' : 'Título';
    find('free-score-title').maxLength = piece.what === 'POLL' ? 80 : 40;
    if (titled && find('free-score-title').value !== all[0]) find('free-score-title').value = all[0];
    find('free-score-add').textContent = add;
    find('free-score-add').hidden = lines.length >= most || piece.what === 'TICKET' || titled && !!piece.api && piece.text.includes('*');
    box.hidden = !!LINES[piece.what] && !!piece.api && piece.what !== 'TICKET';
    const votes = piece.what === 'POLL' && content().feeds.poll?.votes;
    find('free-poll').hidden = !votes;
    if (votes) {
      const total = lines.reduce((sum, l) => sum + (votes[l.trim()] || 0), 0);
      find('free-poll-votes').textContent = total === 1 ? '1 voto' : total + ' votos';
      find('free-poll-clear').disabled = !total;
    }
    find('free-reviews-why').hidden = piece.what !== 'REVIEWS';
    if (find('free-reviews-off')) find('free-reviews-off').hidden = piece.what !== 'REVIEWS';
    find('free-mural').hidden = piece.what !== 'MURAL';
    if (find('free-poll-unsaved')) find('free-poll-unsaved').hidden = piece.what !== 'POLL';
    if (piece.what === 'TICKET' && !piece.api) {
      box.hidden = true;
      const [place, many, priority] = (lines[0] || '').split('|');
      const names = find('free-desk');
      if (![...names.options].some(o => o.value === place)) names.add(new Option(place, place));
      names.value = place;
      if (document.activeElement !== find('free-desks')) find('free-desks').value = many;
      find('free-priority').checked = priority === 'P';
      return;
    }
    if (piece.what === 'REVIEWS') return showPlace(piece, box);
    if (piece.what === 'AGENDA') return showPlan(piece, box, lines);
    if (box.contains(scoreInput) && box.dataset.what === piece.what + !!piece.api && scores().join('\n') === lines.map(l => l.split('|').concat('', '').slice(0, fields.length).join('|')).join('\n')) return;
    box.dataset.what = piece.what + !!piece.api;
    box.replaceChildren(...lines.map((line, i) => {
      const row = document.createElement('div');
      row.className = 'free-score' + (fields.length > 2 ? ' is-three' : '');
      const values = line.split('|');
      fields.forEach((label, j) => {
        const input = document.createElement('input');
        Object.assign(input, { type: 'text', maxLength: piece.api ? 100 : j ? 20 : 30, value: values[j] || '', placeholder: label });
        input.setAttribute('aria-label', label);
        input.addEventListener('input', () => change(() => { current().text = (titled ? [find('free-score-title').value] : []).concat(scores()).join('\n'); }));
        input.addEventListener('focus', () => { scoreInput = input; });
        row.append(input);
      });
      const remove = button('Tirar', () => change(() => { current().text = current().text.split('\n').filter((_, k) => k !== i + (titled ? 1 : 0)).join('\n'); }));
      remove.disabled = lines.length <= (piece.what === 'POLL' ? 2 : 1);
      if (piece.what !== 'TICKET') row.append(remove);
      return row;
    }));
    scoreInput = box.querySelectorAll('input')[1];
  }
  click('free-poll-clear', async () => {
    if (!confirm('Apagar todos os votos desta enquete?')) return;
    const answer = await fetch(find('free-poll').dataset.clear, { method: 'POST' }).catch(() => null);
    say(answer?.ok ? '' : 'Não consegui zerar. Tente de novo.');
    if (!answer?.ok) return;
    content().feeds.poll.votes = {};
    draw();
  });
  // Quem chama pelo celular: "Guichê|3|P" na segunda linha.
  ['free-desk', 'free-desks', 'free-priority'].forEach(id => find(id).addEventListener(id === 'free-desks' ? 'input' : 'change', () => change(() => {
    const many = Math.min(30, Math.max(1, Math.round(Number(find('free-desks').value)) || 1));
    current().text = [current().text.split('\n')[0], [find('free-desk').value, many, find('free-priority').checked ? 'P' : ''].join('|')].join('\n');
  })));
  // Cada compromisso: as horas, o nome, o lugar e os dias da semana.
  function showPlan(piece, box, lines) {
    scoreInput = null; // aqui a lista entra inteira, sem campo por campo
    if (piece.api) return box.replaceChildren();
    const read = () => [...box.children].map(row => [...row.querySelectorAll('input')].map(i => i.value.replace(/[|\n]/g, ' '))
      .concat([...row.querySelectorAll('[data-day][aria-pressed=true]')].map(b => b.dataset.day).join('')).join('|'));
    if (box.dataset.what === 'AGENDA' && read().join('\n') === lines.map(l => l.split('|').concat('', '', '', '').slice(0, 5).join('|')).join('\n')) return;
    const save = () => change(() => { current().text = [find('free-score-title').value].concat(read()).join('\n'); });
    box.dataset.what = 'AGENDA';
    box.replaceChildren(...lines.map((line, i) => {
      const row = document.createElement('div');
      row.className = 'free-plan';
      const values = line.split('|');
      SCORES.AGENDA.fields.forEach((label, j) => {
        const input = document.createElement('input');
        Object.assign(input, { type: j < 2 ? 'time' : 'text', maxLength: j === 2 ? 60 : 40, value: values[j] || '', placeholder: label });
        input.setAttribute('aria-label', label);
        input.addEventListener('input', save);
        row.append(input);
      });
      const days = document.createElement('div');
      days.className = 'free-days';
      days.setAttribute('role', 'group');
      days.setAttribute('aria-label', 'Dias');
      days.append(...WEEK.map(([id, letter, name]) => {
        const day = document.createElement('button');
        day.type = 'button';
        day.dataset.day = id;
        day.textContent = letter;
        day.setAttribute('aria-label', name);
        day.setAttribute('aria-pressed', String(!values[4] || values[4].includes(id)));
        day.addEventListener('click', () => {
          const on = day.getAttribute('aria-pressed') === 'true';
          if (on && days.querySelectorAll('[aria-pressed=true]').length === 1) return;
          day.setAttribute('aria-pressed', String(!on));
          save();
        });
        return day;
      }));
      const remove = button('Tirar', () => change(() => { current().text = current().text.split('\n').filter((_, k) => k !== i + 1).join('\n'); }));
      remove.disabled = lines.length === 1;
      row.append(remove, days);
      return row;
    }));
  }
  const whyNot = async answer => answer?.status === 503 ? answer.text() : 'Não consegui falar com o Google. Tente de novo.';
  const askedPlaces = new Map(); // o anúncio salvo abre sem as avaliações na mão: { id: por que não veio }
  async function askPlace(id) {
    askedPlaces.set(id, 'Buscando as avaliações');
    const reply = await fetch(live.dataset.places + '/' + encodeURIComponent(id)).catch(() => null);
    if (reply?.ok) content().feeds.places[id] = await reply.json();
    else askedPlaces.set(id, await whyNot(reply));
    find('free-scores').dataset.what = '';
    draw();
  }
  // A loja no Google: "id|nome". A pessoa procura pelo nome e escolhe.
  function showPlace(piece, box) {
    scoreInput = null;
    const [id, name] = piece.text.split('|');
    const key = 'REVIEWS' + piece.text + piece.show;
    if (box.dataset.what === key) return;
    box.dataset.what = key;
    const places = () => (content().feeds.places = content().feeds.places || {});
    const note = Object.assign(document.createElement('p'), { className: 'text-muted' });
    note.setAttribute('role', 'status');
    if (id) {
      const chosen = Object.assign(document.createElement('strong'), { textContent: name });
      const place = places()[id];

      const row = document.createElement('div');
      row.className = 'free-place';
      row.append(chosen, button('Trocar', () => change(() => { current().text = '|'; current().show = []; })));
      const written = (place?.reviews || []).filter(r => r.text);
      if (!place && !askedPlaces.has(id)) askPlace(id);
      note.textContent = !place ? askedPlaces.get(id) : written.length ? 'Marque as que passam na TV. As novas esperam você marcar.' : 'Esta loja ainda não tem avaliações escritas.';
      return box.replaceChildren(row, note, ...written.map(r => {
        const label = document.createElement('label');
        label.className = 'free-review';
        const tick = Object.assign(document.createElement('input'), { type: 'checkbox', checked: piece.show.includes(r.id) });
        // as que o Google não manda mais saem da lista
        tick.addEventListener('change', () => change(() => { current().show = written.map(w => w.id).filter(w => w === r.id ? tick.checked : current().show.includes(w)); }));
        const words = document.createElement('span');
        words.append(Object.assign(document.createElement('strong'), { textContent: r.name + ', ' + (r.stars === 1 ? '1 estrela' : r.stars + ' estrelas') }), r.text);
        label.append(tick, words);
        return label;
      }));
    }
    const input = Object.assign(document.createElement('input'), { type: 'search', maxLength: 100, placeholder: 'Nome da loja e bairro' });
    input.setAttribute('aria-label', 'Procurar a loja no Google');
    const list = document.createElement('div');
    list.className = 'free-place-list';
    const find = async () => {
      if (!input.value.trim()) return input.focus();
      list.replaceChildren();
      note.textContent = 'Procurando';
      const answer = await fetch(live.dataset.places + '?q=' + encodeURIComponent(input.value.trim())).catch(() => null);
      const found = answer?.ok ? await answer.json() : null;
      note.textContent = !found ? await whyNot(answer) : found.length ? '' : 'Não achei. Tente com o bairro ou a cidade.';
      (found || []).forEach(p => {
        const option = button('', async () => {
          note.textContent = 'Buscando as avaliações';
          const reply = await fetch(live.dataset.places + '/' + encodeURIComponent(p.id)).catch(() => null);
          if (!reply?.ok) return void (note.textContent = await whyNot(reply));
          places()[p.id] = await reply.json();
          change(() => {
            current().text = p.id + '|' + p.name.replace(/[|\n]/g, ' ');
            current().show = places()[p.id].reviews.filter(r => r.text && r.stars > 3).map(r => r.id);
          });
        });
        option.append(Object.assign(document.createElement('strong'), { textContent: p.name }), Object.assign(document.createElement('span'), { textContent: p.address }));
        list.append(option);
      });
    };
    input.addEventListener('keydown', e => { if (e.key === 'Enter') { e.preventDefault(); find(); } });
    const row = document.createElement('div');
    row.className = 'free-place';
    row.append(input, button('Procurar', find));
    box.replaceChildren(row, note, list);
  }
  const scores = () => [...find('free-scores').children].map(r => [...r.querySelectorAll('input')].map(i => i.value.replace(/[|\n]/g, ' ')).join('|'));
  find('free-score-title').addEventListener('input', event => change(() => { current().text = [event.target.value.replace(/[|\n]/g, ' ')].concat(current().text.split('\n').slice(1)).join('\n'); }));
  find('free-score-add').addEventListener('click', () => change(() => { current().text += current().what === 'GOAL' ? '\n||' : current().what === 'AGENDA' ? '\n||||1234567' : current().what === 'POLL' ? '\n' : '\n|'; }));

  // Uma linha por destino: o nome que aparece e o lugar de verdade.
  function showRoutes(piece) {
    const box = find('free-routes');
    const lines = piece.text.split('\n');
    if (box.contains(document.activeElement) && box.children.length === lines.length) return;
    const save = () => change(() => { current().text = [...box.children].map(r => [...r.querySelectorAll('input')].map(i => i.value.replace(/[|\n]/g, ' ')).join('|')).join('\n'); });
    box.replaceChildren(...lines.map((line, i) => {
      const row = document.createElement('div');
      row.className = 'free-route';
      line.split('|').forEach((value, j) => {
        const input = document.createElement('input');
        input.type = 'text';
        input.maxLength = j ? 120 : 20;
        input.value = value;
        input.placeholder = j ? 'Bairro ou endereço' : 'Nome na TV';
        input.setAttribute('aria-label', input.placeholder);
        input.addEventListener('input', save);
        row.append(input);
      });
      const remove = button('Tirar', () => change(() => { current().text = current().text.split('\n').filter((_, k) => k !== i).join('\n'); }));
      remove.disabled = lines.length === 1;
      row.append(remove);
      return row;
    }));
    find('free-route-add').hidden = lines.length >= 5;
  }
  find('free-route-add').addEventListener('click', () => change(() => { current().text += '\n|'; }));
  field('free-own', (piece, value) => { piece.text = value; });
  field('free-place', (piece, value) => { piece.text = value; });
  field('free-until', (piece, value) => { if (value) piece.until = value; });

  // O QR code vem do servidor, um pouco depois de a pessoa parar de digitar.
  let asking;
  function showQr() {
    clearTimeout(asking);
    asking = setTimeout(async () => { if (await findQr(current()?.text)) draw(); }, 300);
  }
  find('free-place').addEventListener('input', () => { if (current().what === 'QR') showQr(); });
  field('free-tilt', (piece, value) => { piece.tilt = Number(value); });
  click('free-straight', () => change(() => { current().tilt = 0; }));
  field('free-round', (piece, value) => { piece.round = Number(value); });

  const nameOf = piece => piece.kind === 'FEED' ? LABELS[piece.what] : piece.api ? 'Texto por API'
    : piece.photos ? 'Quadro de fotos' : { TEXT: 'Texto', BAND: 'Faixa', PHOTO: 'Foto', VIDEO: 'Vídeo', BOARD: 'Quadro com telas', BOX: piece.h <= 2 ? 'Linha' : 'Quadrado' }[piece.kind]
    || FIGURES.find(f => f[1] === piece.shape)?.[0] || 'Forma';
  find('free-sides').querySelectorAll('button').forEach(b => b.addEventListener('click', () => { side = b.dataset.side; showPanel(); }));
  click('free-unlock', () => { closed = false; selected = -1; document.getElementById('ad-form').dispatchEvent(new Event('input')); });

  function showPanel() {
    const piece = current();
    find('free-undo').disabled = !history.length;
    find('free-redo').disabled = !future.length;
    find('free-restart').disabled = JSON.stringify(art) === first();
    if (selected !== seen) side = piece ? 'piece' : 'add'; // escolheu uma peça, aparecem as opções dela
    if (!piece && side === 'piece') side = 'add';
    seen = selected;
    const part = closed ? 'piece' : side;
    find('free-sides').hidden = closed;
    find('free-sides').querySelectorAll('button').forEach(b => {
      b.setAttribute('aria-pressed', String(b.dataset.side === part));
      b.disabled = b.dataset.side === 'piece' && !piece;
    });
    panel.querySelectorAll('[data-part]').forEach(el => { el.hidden = el.dataset.part !== part; });
    find('free-hint').hidden = part !== 'add' || !art.pieces.length;
    find('free-view').hidden = closed;
    find('free-unlock').hidden = !closed;
    ['free-acts', 'free-effects', 'free-tilt-field'].forEach(id => { find(id).hidden = closed; });
    markSwatch(find('free-background'), art.background);
    markGround(find('free-grounds'), art.background, art.figure);
    find('free-rulers').setAttribute('aria-pressed', String(rulers.on));
    find('free-steps').querySelectorAll('[data-step]').forEach(b => b.setAttribute('aria-pressed', String(Number(b.dataset.step) === rulers.step)));
    find('free-steps').hidden = !rulers.on;
    if (!piece) return;
    const text = piece.kind === 'TEXT';
    const band = piece.kind === 'BAND';
    find('free-text-fields').hidden = !text && !(band && says(piece, 'TEXT'));
    find('free-size-row').hidden = find('free-style-row').hidden = find('free-align-row').hidden = !text;
    find('free-band-hint').hidden = find('free-ink-field').hidden = find('free-speed-field').hidden = !band;
    find('free-strike-field').hidden = !text || !piece.strike;
    find('free-edge-field').hidden = !text || !(piece.outline || piece.shadow);
    find('free-color-label').textContent = band ? 'Cor da faixa' : piece.kind === 'FEED' ? piece.what === 'QR' ? 'Moldura' : closed ? 'Cor' : 'Fundo' : 'Cor';
    if (band) {
      if (find('free-text').value !== piece.text) find('free-text').value = piece.text;
      markSwatch(find('free-ink'), piece.ink);
      panel.querySelectorAll('[data-speed]').forEach(b => b.setAttribute('aria-pressed', String(b.dataset.speed === (piece.speed || ''))));
    }
    showApi(piece);
    find('free-color-field').hidden = piece.kind === 'PHOTO' || piece.kind === 'VIDEO' || piece.kind === 'BOARD';
    find('free-name').textContent = nameOf(piece);
    find('free-round-field').hidden = closed || text || piece.kind === 'SHAPE' || band;
    panel.querySelectorAll('[data-motion]').forEach(b => b.setAttribute('aria-pressed', String(b.dataset.motion === (piece.motion || ''))));
    const board = piece.kind === 'BOARD';
    const feed = piece.kind === 'FEED';
    find('free-board-field').hidden = !board;
    showBack(piece);
    find('free-ground-field').hidden = !feed || !!piece.veil || ['QR', 'HOLIDAYS', 'BIRTHDAYS'].includes(piece.what);
    if (feed) markGround(find('free-piece-grounds'), piece.color, piece.figure || (piece.what === 'NEWS' ? 'ARCHES' : null));
    if (board) showScreens(piece);
    find('free-count-row').hidden = !feed || !piece.count || piece.what === 'LOTTERY';
    const more = feed && (piece.what === 'NEWS' || piece.what === 'HISTORY');
    find('free-plain-row').hidden = !more;
    if (more) {
      const fits = Ad.fitsQr(piece);
      find('free-plain').disabled = !fits;
      find('free-plain').setAttribute('aria-pressed', String(fits && !piece.plain));
      find('free-plain-hint').hidden = fits;
    }
    const changes = feed && !!piece.enter;
    const quiz = feed && piece.what === 'QUIZ';
    find('free-stay-row').hidden = !changes || quiz;
    find('free-think-row').hidden = !quiz;
    panel.querySelectorAll('[data-think]').forEach(b => b.setAttribute('aria-pressed', String(Number(b.dataset.think) === piece.photoSeconds - 4)));
    find('free-questions-field').hidden = !quiz || !piece.show.includes('OWN');
    if (quiz) showQuestions(piece);
    find('free-change-row').hidden = !board && !changes;
    const choices = band ? CHOICES.BAND : feed && CHOICES[piece.what];
    find('free-show-row').hidden = !choices;
    find('free-show-label').hidden = !band;
    if (choices) find('free-show-row').replaceChildren(...choices.map(([id, label]) => {
      const el = button(label, () => change(() => { // sempre na mesma ordem, e nunca vazio
        const show = current().show || ['TEXT'];
        const next = ['COUNTER', 'GOAL', 'RANKING'].includes(piece.what) ? [id] : choices.map(c => c[0]).filter(c => (c === id) !== show.includes(c));
        if (next.length || ['TICKET', 'POLL'].includes(piece.what)) current().show = next;
        if (piece.what === 'LOTTERY') current().count = current().show.length;
      }), band ? says(piece, id) : piece.show.includes(id));
      return el;
    }));
    const own = feed && piece.what === 'PHRASE' && piece.show.includes('OWN');
    find('free-own-field').hidden = !own;
    if (own && find('free-own').value !== (piece.text || '')) find('free-own').value = piece.text || '';
    find('free-weather-field').hidden = !feed || piece.what !== 'CLOCK';
    find('free-lottery-note').hidden = piece.what !== 'LOTTERY' || !!(content().feeds.lottery || []).length;
    find('free-city-field').hidden = !['UV', 'SUN'].includes(piece.what);
    const scored = feed && !!SCORES[piece.what];
    find('free-score-field').hidden = !scored;
    find('free-routes-field').hidden = piece.what !== 'TRAFFIC';
    if (piece.what === 'TRAFFIC') showRoutes(piece);
    const counts = feed && piece.what.startsWith('COUNT');
    find('free-place-field').hidden = !counts && piece.what !== 'QR';
    find('free-place-label').textContent = counts ? 'Frase' : 'Endereço que o QR code abre';
    find('free-until-field').hidden = !counts;
    if (counts) {
      const until = find('free-until');
      const type = piece.what === 'COUNTER' ? 'date' : 'datetime-local';
      if (until.type !== type) until.type = type;
      if (until.value !== piece.until) until.value = piece.until;
      find('free-until-label').textContent = piece.what === 'COUNTER' ? 'Conta desde' : 'Conta até';
    }
    if (feed && find('free-place').value !== piece.text) find('free-place').value = piece.text || '';
    panel.querySelectorAll('[data-count]').forEach(b => b.setAttribute('aria-pressed', String(Number(b.dataset.count) === piece.count)));
    panel.querySelectorAll('[data-change]').forEach(b => b.setAttribute('aria-pressed', String(b.dataset.change === piece.enter)));
    panel.querySelectorAll('[data-stay]').forEach(b => b.setAttribute('aria-pressed', String(Number(b.dataset.stay) === piece.photoSeconds)));
    find('free-video-field').hidden = piece.kind !== 'VIDEO';
    if (piece.kind === 'VIDEO') showFilm(piece);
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
    await Promise.all([...new Set([source, other].flatMap(design => design ? inner(design.pieces) : []).map(p => p.url).filter(Boolean))].map(async url => {
      byUrl[url] = await storePhoto(await (await fetch(url)).blob());
    }));
    if (inside) leave();
    seen = -1;
    side = 'add';
    history = [];
    future = [];
    selected = -1;
    const filled = pieces => pieces.map(({ url, ...p }) => ({ ...BLANK, ...p, photo: url ? byUrl[url] : p.photo || null,
      screens: p.screens ? p.screens.map(s => ({ ...s, pieces: filled(s.pieces) })) : null }));
    const ready = design => ({ background: design.background, figure: design.figure || null, pieces: filled(design.pieces) });
    art = ready(source);
    twin = other ? { now: JSON.stringify(art), other: JSON.stringify(ready(other)) } : null;
    origin = { now: JSON.stringify(art), twin };
    setSize(standing);
    closed = isWhole();
  }

  function setSize(standing) {
    [WIDTH, HEIGHT] = standing ? [SHORT, LONG] : [LONG, SHORT];
  }

  // Passa o desenho para a TV na outra posição: tudo encolhe por igual e se espalha pela tela nova.
  function turn(standing) {
    const [now, itsTwin, was] = [JSON.stringify(art), twin, isTall()];
    [art, twin] = [JSON.parse(origin.now), origin.twin]; // o desenho do Recomeçar vira junto
    flip(standing);
    origin = { now: JSON.stringify(art), twin };
    setSize(was);
    [art, twin] = [JSON.parse(now), itsTwin];
    flip(standing);
  }

  function flip(standing) {
    const before = JSON.stringify(art);
    if (twin && twin.now === before) {
      art = JSON.parse(twin.other);
      setSize(standing);
    } else {
      Ad.preview(live, toAd(), content().city); // para medir a altura dos textos
      const scale = SHORT / LONG;
      const [oldWidth, oldHeight] = [WIDTH, HEIGHT];
      const sizes = art.pieces.map(({ w, h }) => ({ w, h }));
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
        if (piece.kind === 'BOARD') reshape(piece, sizes[i]);
      });
      Ad.preview(live, toAd(), content().city);
      art.pieces.forEach((piece, i) => {
        fitQuietly(i, places[i].x * WIDTH, places[i].y * HEIGHT);
        if (places[i].edge) piece.y = places[i].edge === 'TOP' ? 0 : round(HEIGHT - piece.h);
      });
    }
    twin = { now: JSON.stringify(art), other: before };
    selected = -1;
    history = [];
    future = []; // o que veio antes era da outra posição
  }

  // Sem a moldura da peça, que ainda não existe.
  function fitQuietly(i, x, y) {
    const piece = art.pieces[i];
    Ad.placePiece(drawn(i), piece);
    piece.x = round(within(x - piece.w / 2, piece.w, WIDTH));
    piece.y = round(within(y - heightOf(i) / 2, heightOf(i), HEIGHT));
  }

  // film: o vídeo guardado, se houver
  function open(saved, base, standing, film) {
    if (inside) leave();
    [selected, history, future] = [-1, [], []];
    setSize(standing);
    inner(saved.pieces).forEach(p => {
      (p.photos || [p.photo]).forEach(key => { if (key && !photos.has(key)) photos.set(key, { url: base + key }); });
    });
    saved.pieces.filter(p => p.kind === 'VIDEO').forEach(p => {
      p.video = 'saved';
      keepFilm('saved', film.url, { seconds: film.seconds });
    });
    art = saved;
    closed = isWhole();
    origin = { now: JSON.stringify(art), twin: null };
  }

  /** Mostra ou esconde o editor. Devolve false quando o formato não é o livre. */
  function show(on, standing) {
    stop();
    dock();
    active = on;
    if (on && standing !== isTall()) turn(standing);
    layer.hidden = panel.hidden = find('free-play').hidden = find('free-past').hidden = find('free-view').hidden = !on;
    if (!on) find('free-empty').hidden = true;
    document.getElementById('editor').classList.toggle('is-free', on);
    drawRulers();
    if (on) draw();
    follow();
    return on;
  }

  // Antes de enviar o formulário: o desenho em JSON e as fotos novas que ele usa.
  function prepare(form) {
    form.querySelectorAll('[data-free]').forEach(el => el.remove());
    if (inside) leave();
    if (!active) return true;
    const written = pieces => pieces.filter(p => p.kind !== 'TEXT' && !(p.kind === 'BAND' && says(p, 'TEXT')) || p.text.trim());
    art.pieces = written(art.pieces);
    art.pieces.forEach(p => (p.screens || []).forEach(s => { s.pieces = written(s.pieces); }));
    selected = -1;
    draw();
    if (!art.pieces.length) {
      say('Coloque pelo menos um texto ou uma foto.');
      panel.scrollIntoView({ block: 'center' });
      return false;
    }
    if (longestRound() > 60) {
      say('Uma volta do quadro pode levar até 60 segundos. Diminua o tempo ou tire uma parte.');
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
    input('art', 'hidden').value = JSON.stringify(art, (key, value) => key === 'video' ? undefined : value);
    const film = art.pieces.some(p => p.kind === 'VIDEO') && films.get(filmPiece().video).file;
    if (film) {
      const transfer = new DataTransfer();
      transfer.items.add(film);
      input('video', 'file').files = transfer.files;
    }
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

  return { closedName: () => active && closed ? LABELS[art.pieces.at(-1).what] : null, init: tools => { ({ shrink, checkVideo, needSeconds, givenSeconds, content, findQr, apiUrl } = tools); }, show, load, open, read, prepare };
})();
