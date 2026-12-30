(function () {
  const form = document.getElementById('ad-form');
  const live = document.getElementById('live');
  const image = document.getElementById('image');
  const video = document.getElementById('video'); // o vídeo escolhido no campo de imagem vai neste
  const items = [...form.querySelectorAll('[data-item]')];
  const MAX_BYTES = 4.5 * 1024 * 1024;
  const PRICE = /^\s*(R\$)?\s*(\d{1,3}(\.\d{3})+|\d+)([,.]\d{1,2})?\s*$/;
  // a mesma ordem de AdColor.SHOWCASE
  const SHOWCASE = ['BLUE', 'YELLOW', 'GREEN', 'ORANGE', 'PURPLE', 'RED'];
  const chosen = new Map(); // campo de foto -> endereço da foto recém-escolhida

  // Anúncio novo: o passo fica no endereço, para o botão Voltar do navegador funcionar. #criar são os formatos, #novo-PRICE
  // um deles em branco, #modelos os modelos e #gym-plan um deles. Sem nada, a escolha entre os dois.
  const start = document.getElementById('start');
  const kinds = document.getElementById('kinds');
  const gallery = document.getElementById('gallery');
  const premium = document.getElementById('premium');
  const request = document.getElementById('request'); // só para o cliente: quem é do AdScreen cria direto
  const ask = document.getElementById('ask');
  const makeFree = document.getElementById('make-free');
  const CAN_BE_FREE = ['TEXT', 'PRICE', 'TABLE', 'SHOWCASE', 'PHOTO', 'NOTICE'];

  const field = (item, name) => item.querySelector(`[data-field=${name}]`);
  const effect = () => form.querySelector('[name=effect]:checked').value;
  const cutouts = new Map(); // endereço da foto -> se ela não tem fundo

  // Olha a foto em miniatura. Enquanto não sabe, vale o que está no campo.
  function isCutout(url) {
    if (!cutouts.has(url)) {
      cutouts.set(url, form.cutout.value === 'true');
      const img = new Image();
      img.onload = () => {
        const canvas = document.createElement('canvas');
        canvas.width = canvas.height = 40;
        const paper = canvas.getContext('2d');
        paper.drawImage(img, 0, 0, 40, 40);
        const { data } = paper.getImageData(0, 0, 40, 40);
        let clear = 0;
        for (let i = 3; i < data.length; i += 4) if (data[i] < 20) clear++;
        cutouts.set(url, clear > 80); // mais de 5% da foto
        refresh();
      };
      img.src = url;
    }
    return cutouts.get(url);
  }

  // Sem cidade na TV, o editor mostra um exemplo do tempo e avisa. A TV mostra só a hora.
  const CITY = live.dataset.city || 'Sua cidade';
  const isStanding = () => form.querySelector('[name=standing]:checked').value === 'true';
  const colorOf = name => form.querySelector(`.swatches [name=color][value=${name}]`).dataset;
  const labelOf = format => form.querySelector(`[name=format][value=${format}]`).nextElementSibling.textContent;
  const ownColor = document.getElementById('own-color'); // marcado, vale a cor de customColor
  const customColor = document.getElementById('custom-color');
  // os que têm desenho de fundo, e qual é o de sempre em cada um, como no ad.js
  const FIGURED = { TEXT: 'ARCHES', QR: 'ARCHES', NOTICE: 'ARCHES', NEWS: 'ARCHES', PRICE: 'PLAIN', FLASH: 'PLAIN', CLOCK: 'PLAIN' };
  const chosenFigure = () => form.querySelector('[name=figure]:checked');

  // Os anúncios premium: o que cada um chama de título, texto e destaque. Os outros usam os nomes de sempre.
  const PREMIUM = { SKY: {}, STAGE: { title: 'Produto', subtitle: 'Frase (opcional)' }, FIREWORKS: { title: 'Frase' }, FLAPS: {}, CAROUSEL: {},
    NEON: { title: 'Letreiro', subtitle: 'Frase (opcional)', badge: 'Destaque, como o preço (opcional)' } };

  // Mostra os campos do formato. Os escondidos ficam desligados, para não serem enviados nem cobrados.
  function applyFormat(format, maxItems) {
    const hiddenByFormat = el => {
      for (let e = el.closest('[data-formats]'); e; e = e.parentElement.closest('[data-formats]')) {
        if (!e.dataset.formats.split(' ').includes(format)) return true;
      }
      return items.indexOf(el.closest('[data-item]')) >= maxItems && !!el.closest('[data-item]');
    };
    form.querySelectorAll('[data-formats], [data-item]').forEach(el => { el.hidden = hiddenByFormat(el); });
    form.querySelectorAll('[data-formats] input').forEach(el => { el.disabled = hiddenByFormat(el); });

    if (format === 'MOTION') {
      const show = (id, on) => {
        const group = document.getElementById(id);
        group.hidden = !on;
        group.querySelectorAll('input:not([type=radio])').forEach(el => { el.disabled = !on; });
      };
      const big = effect() === 'PRICE';
      const stamp = form.querySelector('[name=stamp]:checked').value;
      show('stamp-group', !big);
      show('price-group', big || stamp === 'price');
      show('badge-group', !big && stamp === 'badge');
      show('badge-entrance-group', !big && !!stamp);
      show('title-entrance-group', effect() !== 'LETTER');
    }
    document.getElementById('subtitle-label').textContent = PREMIUM[format]?.subtitle || (format === 'MOTION' ? 'Faixa (opcional)' : 'Texto de apoio');
    document.getElementById('badge-label').textContent = PREMIUM[format]?.badge || (format === 'MOTION' ? 'Texto do selo' : 'Destaque, como preço ou desconto');
    form.title.maxLength = format === 'MOTION' ? 30 : 60;
    form.subtitle.maxLength = format === 'MOTION' ? 40 : 90;
    const nameOnly = ['IMAGE', 'SHOWCASE', 'MENU', 'CLOCK', 'NEWS', 'BIRTHDAYS', 'FREE', 'SKY', 'CAROUSEL'].includes(format);
    document.getElementById('color-group').hidden = format === 'FREE' || format === 'IMAGE' || format in PREMIUM && format !== 'STAGE' && format !== 'CAROUSEL';
    customColor.name = ownColor.checked ? 'customColor' : ''; // sem nome, não é enviada
    const figured = format in FIGURED && !(format === 'NOTICE' && form.eventDate.value);
    document.getElementById('figure-group').hidden = !figured;
    form.querySelectorAll('[name=figure]').forEach(el => { el.disabled = !figured; });
    if (figured && !chosenFigure()) form.querySelector(`[name=figure][value=${FIGURED[format]}]`).checked = true;
    document.getElementById('title-label').textContent = nameOnly ? 'Nome do anúncio (não aparece na TV)' : format === 'MOTION' ? 'Palavra grande' : PREMIUM[format]?.title || 'Título';
    document.getElementById('image-label').textContent = format === 'IMAGE' ? 'Imagem (JPG ou PNG) ou vídeo (MP4)' : 'Foto (JPG ou PNG, até 5 MB)';
    image.accept = format === 'IMAGE' ? 'image/jpeg,image/png,video/mp4,video/quicktime' : 'image/jpeg,image/png';
    form.price.required = format === 'PRICE' || format === 'FLASH' || format === 'STAGE' || format === 'MOTION' && !form.price.disabled;
    form.endsAt.required = format === 'FLASH' || format === 'FIREWORKS';
    form.badge.required = format === 'MOTION' && !form.badge.disabled;
    items.forEach((item, i) => {
      const used = i < maxItems && (i === 0 || field(item, 'name').value.trim() || field(item, 'price').value.trim());
      field(item, 'name').required = field(item, 'price').required = !!used;
    });
    form.querySelectorAll('[data-price]').forEach(el => {
      el.setCustomValidity(!el.value || PRICE.test(el.value) ? '' : 'Escreva o preço como 49,90.');
    });
  }

  // "12.9" e "R$ 12,9" viram "12,90", como a TV mostra
  function price(text) {
    if (!PRICE.test(text)) return '0,00';
    const [, whole, cents] = text.replace(/[R$\s]/g, '').match(/^(.*?)(?:[,.](\d{1,2}))?$/);
    return Number(whole.replace(/\./g, '')).toLocaleString('pt-BR') + ',' + (cents || '').padEnd(2, '0');
  }

  // refresh já redesenhou a prévia, no evento input
  form.transition.addEventListener('change', () => {
    const css = form.transition.selectedOptions[0].dataset.css;
    if (css) live.firstElementChild.classList.add(css);
  });

  // O QR code vem do servidor, um pouco depois de a pessoa parar de digitar.
  let qr = null;
  let qrLink = null;
  let search;
  function refreshQr() {
    const link = form.link.value.trim();
    if (link === (qrLink || '')) return;
    qrLink = link;
    clearTimeout(search);
    if (!link) return void (qr = null);
    search = setTimeout(async () => {
      const answer = await fetch(form.link.dataset.qr + '?link=' + encodeURIComponent(link));
      if (link !== qrLink) return;
      qr = answer.status === 200 ? await answer.json() : null;
      refresh();
    }, 250);
  }

  // a primeira notícia dos assuntos marcados, ou de qualquer um
  function news() {
    const topic = form.querySelector('[name=topics]:checked') || form.querySelector('[name=topics]');
    return topic && topic.dataset.news ? JSON.parse(topic.dataset.news) : null;
  }

  // De exemplo, para quem ainda não tem ninguém nesta semana ver como fica.
  const EXAMPLE = { week: [['Segunda', 11, 'Marina', 'Financeiro'], ['Hoje', 12, 'Caio', 'Tecnologia'], ['Sexta', 15, 'Rafael', 'Logística']]
    .map(([weekday, day, name, note]) => ({ weekday, day, name, note, firstName: name, initials: name[0], today: weekday === 'Hoje' })) };

  function agenda() {
    const week = live.dataset.week ? JSON.parse(live.dataset.week) : EXAMPLE;
    return week.week.length ? week : EXAMPLE;
  }

  function calendar(value) {
    if (!value) return {};
    const date = new Date(value + 'T12:00');
    return {
      day: date.getDate() === 1 ? '1º' : String(date.getDate()),
      month: date.toLocaleDateString('pt-BR', { month: 'long' })
    };
  }

  function photoOf(input, remove) {
    return chosen.get(input) || (remove && remove.checked && !remove.disabled ? null : input.dataset.saved);
  }

  // Uma imagem recém-escolhida entra no lugar do vídeo.
  const currentVideo = () => chosen.get(video) || (chosen.has(image) ? null : video.dataset.saved);

  // O anúncio que ad.js desenha. values tem os campos do formulário, e em image vai o endereço da foto.
  function toAd(values) {
    if (values.format === 'FREE') {
      return { format: 'FREE', standing: values.standing, background: values.free.background, ink: '#12123a', items: [], art: values.free, feeds };
    }
    const color = values.customColor ? { background: values.customColor, ink: Ad.ink(values.customColor) } : colorOf(values.color);
    const { format } = values;
    return {
      ...values,
      title: format === 'IMAGE' ? '' : values.title || 'Seu título aqui',
      background: color.background,
      ink: color.ink,
      price: format === 'MOTION' && !(values.price || '').trim() ? values.motion.effect === 'PRICE' ? '0,00' : null : price(values.price || ''),
      oldPrice: (values.oldPrice || '').trim() ? price(values.oldPrice) : null,
      endsAt: values.endsAt ? Date.parse(values.endsAt + 'Z') : null,
      ...calendar(values.eventDate),
      items: values.items.map((item, i) => {
        const own = i === 0 ? color : colorOf(SHOWCASE[(SHOWCASE.indexOf(values.color) + i) % SHOWCASE.length]);
        return { ...item, name: item.name || 'Produto', price: price(item.price), background: own.background, ink: own.ink };
      })
    };
  }

  // O que as peças que se atualizam mostram no formato livre.
  const feeds = live.dataset.feeds ? JSON.parse(live.dataset.feeds) : {};
  feeds.agenda = agenda();
  feeds.qrs = feeds.qrs || {};
  const EXAMPLE_LINK = 'www.sualoja.com.br';

  // Devolve se o endereço tem um QR code.
  async function findQr(link) {
    if (!link || feeds.qrs[link]) return !!link;
    const answer = await fetch(live.dataset.qr + '?link=' + encodeURIComponent(link));
    if (answer.status === 200) feeds.qrs[link] = await answer.json();
    return answer.status === 200;
  }

  feeds.apis = Object.assign(ApiFields.known, feeds.apis);

  // Quanto o destaque do cardápio leva para passar por todos os produtos.
  function roundSeconds(maxItems) {
    const filled = items.slice(0, maxItems).filter(item => field(item, 'name').value.trim() || field(item, 'price').value.trim());
    return Math.max(1, filled.length) * Number(form.querySelector('[name=itemSeconds]:checked').value);
  }

  // As amostras de fundo, na cor do anúncio.
  function drawFigures() {
    const background = ownColor.checked ? customColor.value : form.querySelector('[name=color]:checked').dataset.background;
    form.querySelectorAll('[name=figure]').forEach(radio => {
      const sample = radio.nextElementSibling;
      sample.style.backgroundColor = background;
      sample.replaceChildren();
      Ad.figure(sample, { background, figure: radio.value });
    });
  }

  // O anúncio fica na TV pelo menos uma volta do cardápio ou do quadro de fotos.
  function needSeconds(round) {
    if (!form.seconds) return;
    round = Math.min(60, round); // acima disso, quem avisa é o editor
    form.seconds.min = Math.max(4, round);
    if (document.activeElement === form.seconds) return; // ainda está digitando: o próprio campo avisa
    if (form.seconds.value && Number(form.seconds.value) < round) form.seconds.value = round;
  }

  function refresh() {
    const choice = form.querySelector('[name=format]:checked');
    const format = choice.value;
    const maxItems = Number(choice.dataset.maxItems);
    applyFormat(format, maxItems);
    form.link.required = format === 'QR';
    if (format === 'QR' || format === 'IMAGE' || format in PREMIUM) refreshQr();
    if (gallery) document.querySelector('.admin-header h1').textContent = labelOf(format);
    drawFigures();
    if (makeFree) makeFree.hidden = !CAN_BE_FREE.includes(format);
    document.getElementById('image-size').textContent = isStanding() ? '1080 x 1920' : '1920 x 1080';
    document.getElementById('premium-lock').hidden = true;
    const saving = form.querySelector('.actions button');
    if (saving) saving.hidden = false;
    if (FreeEditor.show(format === 'FREE', isStanding())) {
      if (gallery && FreeEditor.closedName()) document.querySelector('.admin-header h1').textContent = FreeEditor.closedName();
      return;
    }
    const locked = format in PREMIUM && !Extras.has('PREMIUM');
    document.getElementById('premium-lock').hidden = !locked;
    if (saving) saving.hidden = locked;
    const own = photoOf(image, document.getElementById('removeImage'));
    const animated = format === 'MOTION';
    const picture = own;
    if (animated && own) form.cutout.value = isCutout(own);
    document.getElementById('replay').hidden = !animated;
    const round = format === 'MENU' ? roundSeconds(maxItems) : 0;
    document.getElementById('menu-round').textContent = `Uma volta leva ${round} s`;
    needSeconds(round);
    const clip = format === 'IMAGE' ? currentVideo() : null;
    if (format === 'IMAGE' && !picture && !clip) return Ad.preview(live, Templates.imageSample(isStanding()));
    const filled = items.slice(0, maxItems)
      .filter((item, i) => i === 0 || field(item, 'name').value.trim() || field(item, 'price').value.trim());
    Ad.preview(live, toAd({
      format,
      standing: isStanding(),
      title: form.title.value,
      subtitle: form.subtitle.value,
      badge: form.badge.disabled ? '' : form.badge.value,
      motion: animated ? { effect: effect(), title: form.titleEntrance.value, badge: form.badgeEntrance.value, cutout: !!own && isCutout(own) } : null,
      color: form.querySelector('[name=color]:checked').value,
      customColor: ownColor.checked ? customColor.value : null,
      neon: form.querySelector('[name=neon]:checked').value,
      figure: chosenFigure() && !chosenFigure().disabled ? chosenFigure().value : null,
      image: picture,
      credit: picture && form.imageCredit.value,
      video: clip,
      price: form.price.disabled ? '' : form.price.value,
      oldPrice: form.oldPrice.value,
      endsAt: form.endsAt.value,
      eventDate: form.eventDate.value,
      qr,
      news: news(),
      agenda: agenda(),
      itemSeconds: Number(form.querySelector('[name=itemSeconds]:checked').value),
      items: filled.map(item => ({
        name: field(item, 'name').value,
        price: field(item, 'price').value,
        detail: field(item, 'detail').value,
        code: field(item, 'code').value,
        image: photoOf(item.querySelector('[data-photo]'), item.querySelector('[data-remove]'))
      }))
    }), CITY);
  }

  // Foto de celular vem enorme: reduz aqui. O canvas também acerta a rotação e descarta os dados de localização.
  // keepClear: antes de perder o fundo transparente, tenta uma foto menor.
  async function shrink(original, maxSide, maxBytes = MAX_BYTES, keepClear = false) {
    const url = URL.createObjectURL(original);
    try {
      const img = new Image();
      img.src = url;
      await img.decode();
      const scale = Math.min(1, maxSide / Math.max(img.naturalWidth, img.naturalHeight));
      const canvas = document.createElement('canvas');
      canvas.width = Math.round(img.naturalWidth * scale);
      canvas.height = Math.round(img.naturalHeight * scale);
      canvas.getContext('2d').drawImage(img, 0, 0, canvas.width, canvas.height);
      const encode = type => new Promise(done => canvas.toBlob(done, type, 0.88));
      let blob = await encode(/png|svg|webp/.test(original.type) ? 'image/png' : 'image/jpeg');
      if (blob.size > maxBytes && keepClear && blob.type === 'image/png' && maxSide > 500) {
        return shrink(original, maxSide * 0.7, maxBytes, true);
      }
      if (blob.size > maxBytes) { // PNG de foto passa do limite, e JPG não tem fundo transparente
        const paper = canvas.getContext('2d');
        paper.globalCompositeOperation = 'destination-over';
        paper.fillStyle = '#ffffff';
        paper.fillRect(0, 0, canvas.width, canvas.height);
        blob = await encode('image/jpeg');
      }
      return new File([blob], 'foto', { type: blob.type });
    } finally {
      URL.revokeObjectURL(url);
    }
  }

  // Põe a foto no campo, já reduzida, e segura o envio enquanto ela não está pronta.
  let working = 0;
  // Uma foto de modelo pronto que não abriu não segura ninguém: o anúncio fica sem ela.
  async function usePhoto(file, load, ready) {
    const button = form.querySelector('.actions button');
    const turn = file.photoTurn = (file.photoTurn || 0) + 1;
    if (chosen.has(file)) URL.revokeObjectURL(chosen.get(file));
    chosen.delete(file);
    file.setCustomValidity('');
    button.disabled = ++working > 0;
    try {
      const small = await (file.closest('[data-item]') // até seis no mesmo envio
        ? shrink(await load(), Number(file.dataset.photo), 900 * 1024, true)
        : shrink(await load(), Number(file.dataset.photo), MAX_BYTES, ['MOTION', 'STAGE'].includes(form.querySelector('[name=format]:checked').value)));
      if (turn === file.photoTurn) {
        const transfer = new DataTransfer();
        transfer.items.add(small);
        file.files = transfer.files;
        chosen.set(file, URL.createObjectURL(small));
      }
    } catch (e) {
      if (turn === file.photoTurn && !ready) {
        file.setCustomValidity('Não consegui abrir esta foto. Use JPG ou PNG.');
        file.reportValidity();
      }
    }
    button.disabled = --working > 0;
    refresh();
  }

  function clearPhoto(file) {
    file.photoTurn = (file.photoTurn || 0) + 1;
    if (chosen.has(file)) URL.revokeObjectURL(chosen.get(file));
    chosen.delete(file);
    file.value = '';
    file.setCustomValidity('');
  }

  const checkVideo = (file, url) => new Promise(done => {
    if (file.size > 40 * 1024 * 1024) return done({ problem: 'O vídeo pode ter até 40 MB.' });
    const probe = document.createElement('video');
    const unreadable = { problem: 'Este vídeo não roda na TV. Salve em MP4 (H.264) e envie de novo.' };
    probe.preload = 'metadata';
    probe.onloadedmetadata = () => done(!probe.videoWidth ? unreadable
      : probe.duration > 60.25 ? { problem: 'O vídeo pode ter até 60 segundos.' }
      : { seconds: Math.max(1, Math.round(probe.duration)) });
    probe.onerror = () => done(unreadable);
    probe.src = url;
  });

  // Confere aqui o que der, para a pessoa não esperar o envio à toa. O servidor confere tudo de novo.
  async function useVideo(original) {
    clearPhoto(image);
    clearPhoto(video);
    const url = URL.createObjectURL(original);
    const { problem } = await checkVideo(original, url);
    if (problem) {
      URL.revokeObjectURL(url);
      refresh();
      image.setCustomValidity(problem);
      return image.reportValidity();
    }
    const transfer = new DataTransfer();
    transfer.items.add(original);
    video.files = transfer.files;
    chosen.set(video, url);
    document.getElementById('video-name').textContent = original.name;
    refresh();
  }

  form.querySelectorAll('[data-photo]').forEach(file => file.addEventListener('change', () => {
    const original = file.files[0];
    if (file === image) {
      form.imageCredit.value = ''; // era da foto do modelo
      if (original && original.type.startsWith('video/')) return useVideo(original);
      clearPhoto(video);
      document.getElementById('video-name').textContent = '';
    }
    if (original) return usePhoto(file, async () => original);
    clearPhoto(file);
    refresh();
  }));

  FreeEditor.init({ shrink, checkVideo, needSeconds, findQr, apiUrl: live.dataset.api, content: () => ({ city: CITY, feeds }), givenSeconds: () => form.seconds && !form.seconds.disabled ? Number(form.seconds.value) : 0 });
  if (live.dataset.art) FreeEditor.open(JSON.parse(live.dataset.art), live.dataset.photos, isStanding(), { url: video.dataset.saved, seconds: Number(video.dataset.seconds) });
  form.addEventListener('submit', event => {
    if (!FreeEditor.prepare(form)) return event.preventDefault();
    if (video.files.length && !video.disabled) { // demora: mostra que está indo
      const button = form.querySelector('.actions button');
      button.textContent = 'Enviando o vídeo...';
      setTimeout(() => { button.disabled = true; });
    }
  });

  // Segura o envio enquanto as fotos do desenho não estão prontas.
  async function openFree(source, other) {
    const button = form.querySelector('.actions button');
    button.disabled = ++working > 0;
    try {
      await FreeEditor.load(source, isStanding(), other);
      form.querySelector('[name=format][value=FREE]').checked = true;
    } finally {
      button.disabled = --working > 0;
    }
    refresh();
    if (source.pieces.some(p => p.what === 'QR') && !feeds.qrs[EXAMPLE_LINK] && await findQr(EXAMPLE_LINK)) refresh();
  }

  if (makeFree) {
    makeFree.addEventListener('click', () => openFree(FreeEditor.read(live.querySelector('.ad'))));
  }


  function fill(template) {
    const button = form.querySelector('.actions button');
    const setPhoto = (file, url) => url ? usePhoto(file, async () => (await fetch(url)).blob(), true) : clearPhoto(file);
    form.querySelector(`[name=format][value=${template.format}]`).checked = true;
    form.querySelector(`.swatches [name=color][value=${template.color}]`).checked = true;
    form.querySelectorAll('[name=figure]').forEach(el => { el.checked = el.value === (template.figure || FIGURED[template.format]); });
    ['title', 'subtitle', 'badge', 'price', 'oldPrice', 'endsAt', 'eventDate', 'link']
      .forEach(name => { form[name].value = template[name] || ''; });
    items.forEach((el, i) => {
      const item = template.items[i] || {};
      ['name', 'price', 'detail', 'code'].forEach(name => { field(el, name).value = item[name] || ''; });
      setPhoto(el.querySelector('[data-photo]'), Templates.artUrl(item.art));
    });
    ownColor.checked = !!template.customColor;
    if (template.customColor) customColor.value = template.customColor;
    form.cutout.value = !!template.motion?.cutout;
    form.imageCredit.value = template.credit || '';
    if (template.motion) {
      form.querySelector(`[name=effect][value=${template.motion.effect}]`).checked = true;
      form.titleEntrance.value = template.motion.title;
      form.badgeEntrance.value = template.motion.badge;
      form.querySelector(`[name=stamp][value="${template.badge ? 'badge' : template.price || template.motion.effect === 'PRICE' ? 'price' : ''}"]`).checked = true;
    }
    form.querySelector(`[name=neon][value=${template.neon || 'NONE'}]`).checked = true;
    form.querySelector('[name=itemSeconds]').checked = true;
    setPhoto(image, template.sample || Templates.artUrl(template.art));
    if (template.free) openFree(...(isStanding() ? [template.tall, template.free] : [template.free, template.tall]));
    button.disabled = working > 0;
  }

  if (ask) {
    ask.addEventListener('click', () => {
      request.querySelector(`[name=standing][value=${isStanding()}]`).checked = true;
    });
  }

  const changeFormat = document.getElementById('change-format');
  let current = null;
  function openChoice() {
    const id = location.hash.slice(1);
    const blank = id.startsWith('novo-') ? id.slice(5) : null;
    if (Extras.isLocked(blank)) { // o endereço foi digitado
      location.hash = 'criar';
      return;
    }
    const template = blank ? Templates.blank(blank) : Templates.find(id);
    start.hidden = !!template || ['criar', 'modelos', 'animados', 'premium', 'pedir'].includes(id);
    kinds.hidden = id !== 'criar';
    gallery.hidden = id !== 'modelos' && id !== 'animados';
    premium.hidden = id !== 'premium';
    if (premium.hidden) premium.querySelectorAll('.ad-preview').forEach(box => box.replaceChildren());
    if (request) {
      request.hidden = id !== 'pedir';
      ask.hidden = start.hidden && gallery.hidden && premium.hidden;
    }
    document.getElementById('editor').hidden = !template;
    if (!template) live.replaceChildren();
    window.scrollTo(0, 0);
    if (!template) {
      document.querySelector('.admin-header h1').textContent = id === 'criar' ? 'Criar anúncio' : id === 'modelos' ? 'Modelos prontos' : id === 'animados' ? 'Anúncio animado' : id === 'premium' ? 'Anúncios premium' : id === 'pedir' ? 'Nossa equipe cria pra você' : 'Novo anúncio';
      if (!start.hidden) drawStart();
      else start.querySelectorAll('.ad-preview').forEach(box => box.replaceChildren()); // as cenas não ficam rodando escondidas
      if (!premium.hidden) drawPremium();
      if (!kinds.hidden) drawKinds();
      if (!gallery.hidden) drawGallery(id === 'animados' ? 'animated' : null);
      return;
    }
    document.getElementById('leave').href = blank ? '#criar' : template.format in PREMIUM ? '#premium' : '#modelos';
    if (current !== id) {
      showFormats(false);
      changeFormat.hidden = !!blank || template.format === 'FREE' || template.format in PREMIUM; // os formatos antigos ficam só para os modelos que já os usam
      fill(template);
    }
    current = id;
    refresh();
  }

  function showFormats(open) {
    document.getElementById('formats').hidden = !open;
    changeFormat.setAttribute('aria-expanded', String(open));
  }
  changeFormat.addEventListener('click', () => showFormats(document.getElementById('formats').hidden));

  function drawStart() {
    const icons = start.querySelector('[data-icons]');
    if (!icons.children.length) icons.innerHTML = icons.dataset.icons.split(' ').map(FormatIcons).join('');
    start.querySelectorAll('[data-templates]').forEach(samples => {
      const ids = samples.dataset.templates.split(' ');
      if (!samples.children.length) {
        ids.forEach(() => {
          const box = document.createElement('span');
          box.className = 'ad-preview';
          if (ids[0].startsWith('premium-')) box.dataset.shaped = ''; // esses se mexem
          samples.append(box);
        });
      }
      ids.forEach((id, i) => drawTemplate(samples.children[i], Templates.find(id), false));
    });
  }

  function drawPremium() {
    const grid = premium.querySelector('.ad-grid');
    grid.classList.toggle('is-standing', isStanding());
    grid.replaceChildren(...Templates.premium().map(template => {
      const card = document.createElement('a');
      card.className = 'ad-card';
      card.href = '#' + template.id;
      card.innerHTML = '<div class="ad-preview" data-shaped></div><strong class="premium-name"><span></span></strong>';
      card.querySelector('span').textContent = labelOf(template.format);
      if (!Extras.has('PREMIUM')) card.lastChild.append(paidTag());
      return card;
    }));
    Templates.premium().forEach((template, i) => drawTemplate(grid.children[i].firstChild, template, isStanding()));
  }

  function paidTag() {
    const tag = document.createElement('small');
    tag.className = 'paid-tag';
    tag.textContent = 'Pago';
    return tag;
  }

  // Só o que não dá para montar à mão. O resto é formato livre ou modelo pronto.
  const KINDS = { FREE: 'Formato livre', NEWS: 'Notícias', CLOCK: 'Hora e tempo', MARKET: 'Bolsa e moedas', HOLIDAYS: 'Feriados', BIRTHDAYS: 'Aniversariantes',
    PHRASE: 'Frase do dia', TRIVIA: 'Curiosidade', HISTORY: 'Hoje na história', QUIZ: 'Quiz', LOTTERY: 'Loterias', UV: 'Índice UV', SUN: 'Nascer e pôr do sol', GOAL: 'Meta', RANKING: 'Ranking', PRICES: 'Cardápio e preços', AGENDA: 'Agenda do dia', TICKET: 'Chamada de senha', POLL: 'Enquete', MURAL: 'Fotos e recados', ...Extras.NAMES, IMAGE: 'Minha imagem ou vídeo' };
  function drawKinds() {
    const list = kinds.querySelector('.ad-kinds');
    if (list.children.length) return;
    Object.entries(KINDS).forEach(([kind, label]) => {
      const card = document.createElement('a');
      card.className = 'ad-card';
      card.href = '#novo-' + kind;
      card.dataset.kind = kind;
      card.innerHTML = FormatIcons(kind);
      const name = document.createElement('strong');
      name.textContent = label;
      card.append(name);
      list.append(card);
    });
    Extras.watch(list, card => card.dataset.kind);
  }

  function drawTemplate(box, template, standing) {
    Ad.preview(box, template.format === 'IMAGE' ? Templates.imageSample(standing) : toAd({
      ...template, standing, qr: template.format === 'QR' ? sampleQr : null, agenda: agenda(), news: news(), image: template.sample || Templates.artUrl(template.art),
      free: template.free && Templates.drawable(standing ? template.tall : template.free),
      items: template.items.map(item => ({ ...item, image: Templates.artUrl(item.art) }))
    }), CITY);
  }

  let cards = null;
  let sampleQr = null;
  const filter = { kind: '', group: '' };
  // Só os modelos que estão à vista se mexem, para a página não pesar.
  const seen = gallery && new IntersectionObserver(entries => entries.forEach(entry => {
    const card = cards.find(c => c.card === entry.target);
    card.visible = entry.isIntersecting;
    if (card.visible) drawCard(card);
    else card.box.replaceChildren();
  }), { rootMargin: '150px' });

  function drawGallery(kind) {
    if (!cards) {
      const grid = gallery.querySelector('.ad-grid');
      cards = Templates.all().map(template => {
        const card = document.createElement('a');
        card.className = 'ad-card';
        card.href = '#' + template.id;
        const box = document.createElement('div');
        box.className = 'ad-preview';
        box.dataset.shaped = '';
        const name = document.createElement('strong');
        name.textContent = template.title;
        const kind = document.createElement('span');
        kind.className = 'text-muted';
        kind.textContent = template.motion ? form.querySelector(`[name=effect][value=${template.motion.effect}]`).parentElement.textContent.trim() : labelOf(template.format);
        card.append(box, name, kind);
        grid.append(card);
        seen.observe(card);
        return { card, box, template, visible: false };
      });
      drawChips('kinds-chips', Templates.kinds, 'kind');
      drawChips('group-chips', Templates.groups, 'group');
      findQr(EXAMPLE_LINK).then(() => {
        sampleQr = feeds.qrs[EXAMPLE_LINK];
        if (!gallery.hidden) drawCards();
      }).catch(() => {});
    }
    if (kind) filter.kind = kind;
    showCards();
  }

  const drawCard = ({ box, template }) => drawTemplate(box, template, isStanding());

  function drawCards() {
    gallery.querySelector('.ad-grid').classList.toggle('is-standing', isStanding());
    cards.filter(c => c.visible && !c.card.hidden).forEach(drawCard);
  }

  function drawChips(id, options, name) {
    const chips = document.getElementById(id);
    [['', 'Todos'], ...options].forEach(([value, label]) => {
      const chip = document.createElement('button');
      chip.type = 'button';
      chip.textContent = label;
      chip.dataset.value = value;
      chip.addEventListener('click', () => {
        filter[name] = value;
        showCards();
      });
      chips.append(chip);
    });
  }

  // Os dois filtros valem juntos.
  function showCards() {
    [['kinds-chips', 'kind'], ['group-chips', 'group']].forEach(([id, name]) => document.getElementById(id).querySelectorAll('button')
      .forEach(b => b.setAttribute('aria-pressed', String(b.dataset.value === filter[name]))));
    cards.forEach(({ card, template }) => {
      card.hidden = !!filter.kind && !template.kinds.includes(filter.kind) || !!filter.group && template.group !== filter.group;
    });
    document.getElementById('no-templates').hidden = cards.some(c => !c.card.hidden);
    drawCards();
  }

  // Só as TVs na posição do anúncio. Quem cuida de vários clientes vê só as do cliente escolhido.
  const client = document.getElementById('organizationId');
  function showScreens() {
    const all = [...form.querySelectorAll('[data-organization]')];
    const own = all.filter(el => !client || el.dataset.organization === client.value);
    all.forEach(el => {
      el.hidden = !own.includes(el) || el.dataset.standing !== String(isStanding());
      el.querySelector('input').disabled = el.hidden;
    });
    const message = document.getElementById('no-screens');
    if (!message) return;
    message.hidden = client && !client.value || all.some(el => !el.hidden);
    message.textContent = !own.length ? 'Ainda não há TV ativada. O anúncio fica guardado, e você o coloca na TV depois.'
      : isStanding() ? 'Nenhuma TV em pé. A posição fica no cadastro da TV.' : 'Nenhuma TV deitada. A posição fica no cadastro da TV.';
    const group = document.getElementById('seconds-group');
    if (group) {
      group.hidden = all.every(el => el.hidden);
      form.seconds.disabled = group.hidden;
    }
  }
  if (client) client.addEventListener('change', showScreens);
  form.querySelectorAll('[name=standing]').forEach(radio => radio.addEventListener('change', showScreens));
  showScreens();
  if (gallery) {
    const buttons = start.querySelectorAll('[data-standing]');
    const mark = () => buttons.forEach(b => b.setAttribute('aria-pressed', String(b.dataset.standing === String(isStanding()))));
    buttons.forEach(button => button.addEventListener('click', () => {
      form.querySelector(`[name=standing][value=${button.dataset.standing}]`).checked = true;
      mark();
      showScreens();
    }));
    window.addEventListener('hashchange', mark);
    mark();
  }

  customColor.addEventListener('input', () => { ownColor.checked = true; }); // antes do refresh, que vem do form
  // o anúncio animado recomeça a cada mudança: espera a pessoa parar de digitar
  let typing;
  form.addEventListener('input', event => {
    clearTimeout(typing);
    if (form.querySelector('[name=format]:checked').value in { MOTION: 1, ...PREMIUM } && /^(title|subtitle|badge|price|oldPrice|items.*(name|price))$/.test(event.target.name)) typing = setTimeout(refresh, 400);
    else refresh();
  });
  document.getElementById('replay').addEventListener('click', refresh);
  let width = window.innerWidth;
  window.addEventListener('resize', () => {
    if (window.innerWidth === width) return; // só a altura mudou, como quando a barra do navegador some
    width = window.innerWidth;
    if (gallery && !gallery.hidden) drawCards();
    else if (premium && !premium.hidden) drawPremium();
    else if (start && !start.hidden) drawStart();
    else if (!kinds || kinds.hidden) refresh();
  });
  if (gallery) {
    window.addEventListener('hashchange', openChoice);
    openChoice();
  } else {
    if (form.querySelector('[name=format]:checked').value in PREMIUM) changeFormat.hidden = true;
    document.getElementById('editor').hidden = false;
    refresh();
  }
})();
