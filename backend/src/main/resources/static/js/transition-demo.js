// Mostra a TV com as escolhas do formulário, usando anúncios de exemplo.
(function () {
  const box = document.getElementById('transition-demo');
  if (!box) return;
  const field = id => document.getElementById(id);
  const samples = [
    { format: 'TEXT', title: 'Pão quentinho', background: '#d8141c', ink: '#ffffff' },
    { format: 'TEXT', title: 'Café passado', background: '#ffd21a', ink: '#12123a' }
  ];
  let turn = 0;
  let qr = null;

  const live = () => {
    const place = field('city').value.replace(/,[^,]*$/, '').trim();
    const example = Ad.sample(place);
    return place && box.dataset.weather === 'true' ? example : { clock: example.clock };
  };
  const scale = el => { el.style.fontSize = box.clientWidth / 100 + 'px'; return el; };
  const hasColumn = () => field('layout').value === 'COLUMN';
  const hasFooter = () => field('footer').value !== 'NONE';

  function play() {
    const pair = [samples[turn % 2], samples[(turn + 1) % 2]];
    turn++;
    const el = scale(Ad.slide(field('layout').value === 'DOUBLE' ? pair : pair.slice(0, 1), live(), hasColumn(), hasFooter()));
    if (box.querySelector('.ad-slide')) el.className += ' ' + (field('transition').selectedOptions[0].dataset.css || Ad.varied(turn));
    box.prepend(el);
    // o novo entra por cima do anterior, e os dois ficam atrás da coluna e do rodapé
    const old = [...box.querySelectorAll('.ad-slide')].slice(1);
    old.slice(1).forEach(e => e.remove());
    if (old[0]) box.prepend(old[0]);
    setTimeout(() => { if (old[0]) old[0].remove(); }, 900);
    drawFixed();
  }

  function drawFixed() {
    box.querySelectorAll('.ad-column-side, .ad-footer').forEach(el => el.remove());
    if (hasColumn()) {
      const text = field('columnText').value.trim();
      box.append(scale(Ad.column(live(), { text: text || (qr ? 'Aponte a câmera' : ''), qr }, hasFooter())));
    }
    if (hasFooter()) {
      const phrases = field('ticker').value.split('\n').map(p => p.trim()).filter(Boolean);
      box.append(scale(Ad.footer(live(), {
        kind: field('footer').value,
        phrases: phrases.length ? phrases : [field('ticker').placeholder],
        store: box.dataset.store,
        hours: field('storeHours').value.trim(),
        contact: field('storeContact').value.trim()
      }, { title: 'Bolo de cenoura', price: '9,90', seconds: 10 })));
    }
  }

  function applyChoices() {
    document.querySelectorAll('[data-for]').forEach(el => {
      el.hidden = field(el.dataset.for).value !== el.dataset.when;
    });
    field('ticker').required = field('footer').value === 'TICKER';
    field('city').required = field('footer').value === 'FORECAST';
  }

  let qrSearch;
  function loadQr() {
    clearTimeout(qrSearch);
    qrSearch = setTimeout(async () => {
      const link = field('columnLink');
      const answer = await fetch(link.dataset.qr + '?link=' + encodeURIComponent(link.value));
      qr = answer.status === 200 ? await answer.json() : null;
      drawFixed();
    }, 250);
  }

  let search;
  field('city').addEventListener('input', () => {
    clearTimeout(search);
    search = setTimeout(async () => {
      const answer = await fetch(field('city').dataset.search + '?q=' + encodeURIComponent(field('city').value));
      if (!answer.ok) return;
      field('cities').replaceChildren(...(await answer.json()).map(name => new Option('', name)));
    }, 200);
  });
  ['city', 'columnText', 'ticker', 'storeHours', 'storeContact'].forEach(id => field(id).addEventListener('input', drawFixed));
  field('columnLink').addEventListener('input', loadQr);
  ['layout', 'footer'].forEach(id => field(id).addEventListener('change', () => { applyChoices(); play(); }));
  field('transition').addEventListener('change', play);
  field('transition-play').addEventListener('click', play);

  applyChoices();
  play();
  if (field('columnLink').value) loadQr();
  Ad.tickPreviews();
})();
