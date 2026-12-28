(function () {
  const form = document.getElementById('ad-form');
  const live = document.getElementById('live');
  const image = document.getElementById('image');
  const items = [...form.querySelectorAll('[data-item]')];
  const MAX_BYTES = 4.5 * 1024 * 1024;
  const PRICE = /^\s*(R\$)?\s*(\d{1,3}(\.\d{3})+|\d+)([,.]\d{1,2})?\s*$/;
  // a mesma ordem de AdColor.SHOWCASE
  const SHOWCASE = ['BLUE', 'YELLOW', 'GREEN', 'ORANGE', 'PURPLE', 'RED'];
  const chosen = new Map(); // campo de foto -> endereço da foto recém-escolhida

  const makeFree = document.getElementById('make-free');
  const CAN_BE_FREE = ['TEXT', 'PRICE', 'TABLE', 'SHOWCASE', 'PHOTO', 'NOTICE'];

  const field = (item, name) => item.querySelector(`[data-field=${name}]`);
  const isStanding = () => form.querySelector('[name=standing]:checked').value === 'true';
  const colorOf = name => form.querySelector(`[name=color][value=${name}]`).dataset;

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

    const nameOnly = ['IMAGE', 'SHOWCASE', 'CLOCK', 'NEWS', 'BIRTHDAYS', 'FREE'].includes(format);
    document.getElementById('color-group').hidden = format === 'FREE';
    document.getElementById('title-label').textContent = nameOnly ? 'Nome do anúncio (não aparece na TV)' : 'Título';
    document.getElementById('image-label').textContent = format === 'IMAGE' ? 'Imagem (JPG ou PNG)' : 'Foto (JPG ou PNG, até 5 MB)';
    image.required = (format === 'IMAGE' || format === 'PHOTO') && !image.dataset.saved;
    form.price.required = format === 'PRICE' || format === 'FLASH';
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
    if (link === qrLink) return;
    qrLink = link;
    clearTimeout(search);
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

  // O anúncio que ad.js desenha. values tem os campos do formulário, e em image vai o endereço da foto.
  function toAd(values) {
    if (values.format === 'FREE') {
      return { format: 'FREE', standing: values.standing, background: values.free.background, ink: '#12123a', items: [], art: values.free };
    }
    const color = colorOf(values.color);
    const { format } = values;
    return {
      ...values,
      title: format === 'IMAGE' ? '' : values.title || 'Seu título aqui',
      background: color.background,
      ink: color.ink,
      price: price(values.price || ''),
      oldPrice: (values.oldPrice || '').trim() ? price(values.oldPrice) : null,
      endsAt: values.endsAt ? Date.parse(values.endsAt + 'Z') : null,
      ...calendar(values.eventDate),
      items: values.items.map((item, i) => {
        const own = colorOf(SHOWCASE[(SHOWCASE.indexOf(values.color) + i) % SHOWCASE.length]);
        return { ...item, name: item.name || 'Produto', price: price(item.price), background: own.background, ink: own.ink };
      })
    };
  }

  function refresh() {
    const choice = form.querySelector('[name=format]:checked');
    const format = choice.value;
    const maxItems = Number(choice.dataset.maxItems);
    applyFormat(format, maxItems);
    if (format === 'QR') refreshQr();
    if (makeFree) makeFree.hidden = !CAN_BE_FREE.includes(format);
    document.getElementById('image-size').textContent = isStanding() ? '1080 x 1920' : '1920 x 1080';
    if (FreeEditor.show(format === 'FREE', isStanding())) return;
    const picture = photoOf(image, document.getElementById('removeImage'));
    if (format === 'IMAGE' && !picture) return Ad.preview(live, Templates.imageSample(isStanding()));
    const filled = items.slice(0, maxItems)
      .filter((item, i) => i === 0 || field(item, 'name').value.trim() || field(item, 'price').value.trim());
    Ad.preview(live, toAd({
      format,
      standing: isStanding(),
      title: form.title.value,
      subtitle: form.subtitle.value,
      badge: form.badge.value,
      color: form.querySelector('[name=color]:checked').value,
      image: picture,
      price: form.price.value,
      oldPrice: form.oldPrice.value,
      endsAt: form.endsAt.value,
      eventDate: form.eventDate.value,
      qr,
      news: news(),
      agenda: agenda(),
      items: filled.map(item => ({
        name: field(item, 'name').value,
        price: field(item, 'price').value,
        detail: field(item, 'detail').value,
        code: field(item, 'code').value,
        image: photoOf(item.querySelector('[data-photo]'), item.querySelector('[data-remove]'))
      }))
    }), live.dataset.city);
  }

  // Foto de celular vem enorme: reduz aqui. O canvas também acerta a rotação e descarta os dados de localização.
  async function shrink(original, maxSide, maxBytes = MAX_BYTES) {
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
      let blob = await encode(original.type === 'image/png' ? 'image/png' : 'image/jpeg');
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
  async function usePhoto(file, load) {
    const button = form.querySelector('.actions button');
    const turn = file.photoTurn = (file.photoTurn || 0) + 1;
    if (chosen.has(file)) URL.revokeObjectURL(chosen.get(file));
    chosen.delete(file);
    file.setCustomValidity('');
    button.disabled = ++working > 0;
    try {
      const small = await shrink(await load(), Number(file.dataset.photo));
      if (turn === file.photoTurn) {
        const transfer = new DataTransfer();
        transfer.items.add(small);
        file.files = transfer.files;
        chosen.set(file, URL.createObjectURL(small));
      }
    } catch (e) {
      if (turn === file.photoTurn) {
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

  form.querySelectorAll('[data-photo]').forEach(file => file.addEventListener('change', () => {
    const original = file.files[0];
    if (original) return usePhoto(file, async () => original);
    clearPhoto(file);
    refresh();
  }));

  FreeEditor.init({ shrink });
  if (live.dataset.art) FreeEditor.open(JSON.parse(live.dataset.art), live.dataset.photos, isStanding());
  form.addEventListener('submit', event => {
    if (!FreeEditor.prepare(form)) event.preventDefault();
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
  }

  if (makeFree) {
    makeFree.addEventListener('click', () => openFree(FreeEditor.read(live.querySelector('.ad'))));
  }

  // Modelos: a escolha fica no endereço (#gym-plan), para o botão Voltar do navegador levar à lista.
  const gallery = document.getElementById('gallery');

  function fill(template) {
    const button = form.querySelector('.actions button');
    const setPhoto = (file, art) => art
      ? usePhoto(file, async () => (await fetch(Templates.artUrl(art))).blob()) : clearPhoto(file);
    form.querySelector(`[name=format][value=${template.format}]`).checked = true;
    form.querySelector(`[name=color][value=${template.color}]`).checked = true;
    ['title', 'subtitle', 'badge', 'price', 'oldPrice', 'endsAt', 'eventDate', 'link']
      .forEach(name => { form[name].value = template[name] || ''; });
    items.forEach((el, i) => {
      const item = template.items[i] || {};
      ['name', 'price', 'detail', 'code'].forEach(name => { field(el, name).value = item[name] || ''; });
      setPhoto(el.querySelector('[data-photo]'), item.art);
    });
    setPhoto(image, template.art);
    if (template.free) openFree(...(isStanding() ? [template.tall, template.free] : [template.free, template.tall]));
    button.disabled = working > 0;
  }

  let current = null;
  function openChoice() {
    const id = location.hash.slice(1);
    const template = id === 'livre' ? Templates.blankFree : Templates.find(id);
    const choosing = !template;
    gallery.hidden = !choosing;
    document.getElementById('editor').hidden = choosing;
    document.getElementById('template-note').hidden = !template || id === 'livre';
    document.querySelector('.admin-header h1').textContent = choosing ? 'Escolha um modelo' : 'Novo anúncio';
    if (choosing) return drawGallery();
    if (current !== id) fill(template);
    current = id;
    window.scrollTo(0, 0);
    refresh();
  }

  let cards = null;
  let sampleQr = null;
  function drawGallery() {
    if (!cards) {
      const grid = gallery.querySelector('.ad-grid');
      cards = Templates.all().map(template => {
        const card = document.createElement('a');
        card.className = 'ad-card';
        card.href = '#' + template.id;
        card.dataset.group = template.group;
        const box = document.createElement('div');
        box.className = 'ad-preview';
        box.dataset.shaped = '';
        const name = document.createElement('strong');
        name.textContent = template.title;
        const kind = document.createElement('span');
        kind.className = 'text-muted';
        kind.textContent = form.querySelector(`[name=format][value=${template.format}]`).nextElementSibling.textContent;
        card.append(box, name, kind);
        grid.append(card);
        return { card, box, template };
      });
      drawChips();
      fetch(form.link.dataset.qr + '?link=www.sualoja.com.br').then(async answer => {
        if (answer.status === 200) sampleQr = await answer.json();
        if (!gallery.hidden) drawCards();
      }).catch(() => {});
    }
    drawCards();
  }

  function drawCards() {
    const standing = isStanding();
    gallery.querySelector('.ad-grid').classList.toggle('is-standing', standing);
    cards.filter(c => !c.card.hidden).forEach(({ box, template }) => Ad.preview(box, template.format === 'IMAGE' ? Templates.imageSample(standing) : toAd({
      ...template, standing, qr: sampleQr, agenda: agenda(), news: news(), free: template.free && Templates.drawable(standing ? template.tall : template.free), image: Templates.artUrl(template.art),
      items: template.items.map(item => ({ ...item, image: Templates.artUrl(item.art) }))
    })));
  }

  function drawChips() {
    const chips = gallery.querySelector('.chips');
    [['', 'Todos'], ...Templates.groups].forEach(([group, label]) => {
      const chip = document.createElement('button');
      chip.type = 'button';
      chip.textContent = label;
      chip.setAttribute('aria-pressed', String(!group));
      chip.addEventListener('click', () => {
        chips.querySelectorAll('button').forEach(b => b.setAttribute('aria-pressed', String(b === chip)));
        cards.forEach(c => { c.card.hidden = !!group && c.card.dataset.group !== group; });
        drawCards();
      });
      chips.append(chip);
    });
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
    const buttons = gallery.querySelectorAll('[data-standing]');
    const mark = () => buttons.forEach(b => b.setAttribute('aria-pressed', String(b.dataset.standing === String(isStanding()))));
    buttons.forEach(button => button.addEventListener('click', () => {
      form.querySelector(`[name=standing][value=${button.dataset.standing}]`).checked = true;
      mark();
      showScreens();
      drawCards();
    }));
    window.addEventListener('hashchange', mark);
    mark();
  }

  form.addEventListener('input', refresh);
  window.addEventListener('resize', () => {
    if (gallery && !gallery.hidden) drawCards();
    else refresh();
  });
  if (gallery) {
    window.addEventListener('hashchange', openChoice);
    openChoice();
  } else {
    refresh();
  }
})();
