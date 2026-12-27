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

  const field = (item, name) => item.querySelector(`[data-field=${name}]`);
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

    const nameOnly = ['IMAGE', 'SHOWCASE', 'CLOCK', 'NEWS', 'BIRTHDAYS'].includes(format);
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

  function refresh() {
    const choice = form.querySelector('[name=format]:checked');
    const format = choice.value;
    const maxItems = Number(choice.dataset.maxItems);
    applyFormat(format, maxItems);
    if (format === 'QR') refreshQr();
    const color = form.querySelector('[name=color]:checked');
    const filled = items.slice(0, maxItems)
      .filter((item, i) => i === 0 || field(item, 'name').value.trim() || field(item, 'price').value.trim());
    Ad.preview(live, {
      format,
      title: format === 'IMAGE' ? '' : form.title.value || 'Seu título aqui',
      subtitle: form.subtitle.value,
      badge: form.badge.value,
      background: color.dataset.background,
      ink: color.dataset.ink,
      image: photoOf(image, document.getElementById('removeImage')),
      price: price(form.price.value),
      oldPrice: form.oldPrice.value.trim() ? price(form.oldPrice.value) : null,
      endsAt: form.endsAt.value ? Date.parse(form.endsAt.value + 'Z') : null,
      qr,
      news: news(),
      agenda: agenda(),
      ...calendar(form.eventDate.value),
      items: filled.map((item, i) => {
        const own = colorOf(SHOWCASE[(SHOWCASE.indexOf(color.value) + i) % SHOWCASE.length]);
        return {
          name: field(item, 'name').value || 'Produto',
          price: price(field(item, 'price').value),
          detail: field(item, 'detail').value,
          code: field(item, 'code').value,
          background: own.background,
          ink: own.ink,
          image: photoOf(item.querySelector('[data-photo]'), item.querySelector('[data-remove]'))
        };
      })
    }, live.dataset.city);
  }

  // Foto de celular vem enorme: reduz aqui. O canvas também acerta a rotação e descarta os dados de localização.
  async function shrink(original, maxSide) {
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
      if (blob.size > MAX_BYTES) blob = await encode('image/jpeg'); // PNG de foto passa do limite
      return new File([blob], 'foto', { type: blob.type });
    } finally {
      URL.revokeObjectURL(url);
    }
  }

  form.querySelectorAll('[data-photo]').forEach(file => file.addEventListener('change', async () => {
    if (chosen.has(file)) URL.revokeObjectURL(chosen.get(file));
    chosen.delete(file);
    file.setCustomValidity('');
    if (file.files[0]) {
      const button = form.querySelector('.actions button');
      button.disabled = true;
      try {
        const small = await shrink(file.files[0], Number(file.dataset.photo));
        const transfer = new DataTransfer();
        transfer.items.add(small);
        file.files = transfer.files;
        chosen.set(file, URL.createObjectURL(small));
      } catch (e) {
        file.setCustomValidity('Não consegui abrir esta foto. Use JPG ou PNG.');
        file.reportValidity();
      }
      button.disabled = false;
    }
    refresh();
  }));

  // Quem cuida de vários clientes vê só as TVs do cliente escolhido.
  const client = document.getElementById('organizationId');
  function showScreens() {
    const all = [...form.querySelectorAll('[data-organization]')];
    all.forEach(el => {
      el.hidden = el.dataset.organization !== client.value;
      el.querySelector('input').disabled = el.hidden;
    });
    const none = !!client.value && all.every(el => el.hidden);
    document.getElementById('no-screens').hidden = !none;
    const group = document.getElementById('seconds-group');
    if (group) {
      group.hidden = all.every(el => el.hidden);
      form.seconds.disabled = group.hidden;
    }
  }
  if (client) {
    client.addEventListener('change', showScreens);
    showScreens();
  }

  form.addEventListener('input', refresh);
  window.addEventListener('resize', refresh);
  refresh();
})();
