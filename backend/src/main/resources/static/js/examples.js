/* A página "Veja exemplos": só usa o anúncio animado, que qualquer cliente monta no painel. */
(function () {
  const TIME = 6500;
  const YELLOW = '#ffd21a', RED = '#d8141c', BLUE = '#0a4fe0', GREEN = '#0b7a3c', ORANGE = '#ff8a00', PURPLE = '#6a1fe0', PINK = '#ff4d8d', CYAN = '#12c2e9';

  // extra: price ou badge no selo. Foto .webp é recortada, sem fundo.
  const ad = (effect, title, subtitle, photo, background, extra, enter = 'DROP', stamp = 'FAST') => ({
    format: 'MOTION', items: [], title, subtitle, background, ink: Ad.ink(background), image: '/img/photos/' + photo, ...extra,
    motion: { effect, title: enter, badge: stamp, cutout: photo.endsWith('.webp') }
  });

  const KINDS = [
    { name: 'Academia', color: RED, ads: [
      ad('CROSS', 'Corre', 'Grupo de corrida, 6h30', 'corredora.webp', YELLOW, { badge: '1ª aula grátis' }),
      ad('LETTER', 'Força', 'Por mês, sem matrícula', 'halteres.jpg', RED, { price: '89,90' }, 'DROP', 'SPIN'),
      ad('JUMP', 'Funcional', 'De segunda a sexta, às 19h', 'musculacao.webp', CYAN, { badge: 'Vagas abertas' }, 'FAST', 'PULSE')] },
    { name: 'Pet shop', color: BLUE, ads: [
      ad('BUBBLES', 'Banho!', 'Hoje, sem hora marcada', 'banho.webp', CYAN, { price: '59,90' }),
      ad('JUMP', 'Me leva?', 'Adoção no sábado, às 10h', 'gato.webp', PINK, {}, 'FAST'),
      ad('COVER', 'Sorriso de banho', 'Banho e tosa', 'sorriso.jpg', BLUE, { price: '99,90' }, 'RISE', 'SPIN')] },
    { name: 'Padaria', color: ORANGE, ads: [
      ad('RAIN', 'Pão quente', 'Croissant na manteiga', 'croissants.webp', RED, { price: '9,90' }, 'FAST'),
      ad('SLICES', 'Saiu do forno', 'Todo dia, às 7h e às 17h', 'baguetes.jpg', '#4a1c00', {}, 'RISE'),
      ad('PRICE', 'Bolo', 'A fatia, com café', 'bolo.webp', PINK, { price: '16,90' })] },
    { name: 'Farmácia', color: GREEN, ads: [
      ad('RAIN', 'Mais vitamina', 'Vitamina C, 30 comprimidos', 'laranjas.webp', GREEN, { price: '29,90' }, 'DROP', 'PULSE'),
      ad('LETTER', 'Sorriso', 'Escova macia', 'escovas.jpg', BLUE, { price: '7,90' }),
      ad('JUMP', 'Perfume', 'Só nesta semana', 'perfume.webp', YELLOW, { badge: '30% off' }, 'RISE', 'DROP')] },
    { name: 'Estética', color: PURPLE, ads: [
      ad('LETTER', 'Esmalte', 'Em gel, todas as cores', 'esmaltes.jpg', PURPLE, { price: '59,90' }, 'DROP', 'SPIN'),
      ad('COVER', 'Relaxa', 'Limpeza de pele', 'limpeza.jpg', PINK, { price: '119,90' }, 'FAST'),
      ad('SLICES', '50 minutos só seus', 'Massagem relaxante', 'massagem.jpg', '#1d0f06', {}, 'RISE')] },
    { name: 'Mercadinho', color: YELLOW, ads: [
      ad('PRICE', 'Melancia', 'O quilo, geladinha', 'melancia.webp', GREEN, { price: '2,99' }),
      ad('RAIN', 'Feira', 'Quarta, a partir das 7h', 'pimentao.webp', BLUE, {}, 'FAST'),
      ad('LETTER', 'Laranja', 'O quilo', 'laranja.jpg', RED, { price: '4,99' }, 'DROP', 'DROP')] }
  ];

  const $ = id => document.getElementById(id);
  const page = $('examples');
  const tv = $('tv');
  const PAUSE = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M5 3h5v18H5zM14 3h5v18h-5z" fill="currentColor"/></svg>';
  const PLAY = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M5 2l16 10L5 22z" fill="currentColor"/></svg>';
  const calm = matchMedia('(prefers-reduced-motion: reduce)').matches;
  let kind = 0, now = 0, standing = false, paused = false, timer, left = 0, since = 0;

  $('kinds').innerHTML = KINDS.map((k, i) => `<button type="button" data-i="${i}">${k.name}</button>`).join('');
  $('marks').innerHTML = KINDS[0].ads.map((_, i) => `<button type="button" data-i="${i}" aria-label="Anúncio ${i + 1}"><i></i></button>`).join('');

  function schedule(ms) {
    clearTimeout(timer);
    left = ms;
    since = performance.now();
    if (!paused) timer = setTimeout(() => show((now + 1) % KINDS[kind].ads.length), ms);
  }

  // O novo entra por cima do anterior, como na TV.
  function show(index, over = true) {
    now = index;
    if (!over || !tv.firstElementChild) tv.innerHTML = '<div class="ex-glass"></div>';
    const glass = tv.firstElementChild;
    while (glass.children.length > 1) glass.firstElementChild.remove();
    const old = glass.firstElementChild;
    const box = document.createElement('div');
    box.className = 'ad-preview';
    box.dataset.shaped = '';
    glass.append(box);
    Ad.preview(box, { ...KINDS[kind].ads[now], standing });
    if (old) {
      box.classList.add(Ad.varied(now + kind));
      setTimeout(() => old.remove(), 900);
    }
    [...$('marks').children].forEach((mark, i) => {
      mark.className = '';
      void mark.offsetWidth; // recomeça a barra
      mark.className = i < now ? 'is-past' : i === now ? 'is-on' : '';
      mark.toggleAttribute('aria-current', i === now);
    });
    schedule(TIME);
  }

  function open() {
    const { color } = KINDS[kind];
    page.style.setProperty('--back', color);
    page.classList.toggle('is-light', Ad.ink(color) !== '#ffffff');
    [...$('kinds').children].forEach((b, i) => b.setAttribute('aria-pressed', i === kind));
    $('position').querySelectorAll('button').forEach(b => b.setAttribute('aria-pressed', b.dataset.standing === String(standing)));
    tv.classList.toggle('is-tall', standing);
    show(0, false);
  }

  function pause(yes) {
    if (yes && !paused) {
      clearTimeout(timer);
      left -= performance.now() - since;
    }
    paused = yes;
    page.classList.toggle('is-paused', paused);
    $('pause').innerHTML = paused ? PLAY : PAUSE;
    $('pause').setAttribute('aria-label', paused ? 'Continuar' : 'Pausar');
    if (!paused) schedule(Math.max(300, left));
  }

  const picked = event => event.target.closest('button');
  $('kinds').addEventListener('click', event => {
    const button = picked(event);
    if (!button) return;
    kind = Number(button.dataset.i);
    pause(false);
    open();
    button.scrollIntoView({ block: 'nearest', inline: 'center', behavior: calm ? 'auto' : 'smooth' });
  });
  $('marks').addEventListener('click', event => {
    if (!picked(event)) return;
    pause(false);
    show(Number(picked(event).dataset.i));
  });
  $('position').addEventListener('click', event => {
    if (!picked(event)) return;
    standing = picked(event).dataset.standing === 'true';
    pause(false);
    open();
  });
  $('pause').addEventListener('click', () => pause(!paused));
  let width = innerWidth;
  addEventListener('resize', () => {
    if (innerWidth === width) return;
    width = innerWidth;
    show(now, false);
  });

  page.style.setProperty('--time', TIME + 'ms');
  pause(false);
  open();
  // quem pede menos movimento vê o anúncio já montado, parado, e passa quando quiser
  if (calm) setTimeout(() => pause(true), 3000);
})();
