// Mostra a TV com as escolhas do formulário, usando anúncios de exemplo.
(function () {
  const box = document.getElementById('transition-demo');
  if (!box) return;
  const field = id => document.getElementById(id);
  const samples = [
    { format: 'TEXT', title: 'Pão quentinho', background: '#d8141c', ink: '#ffffff' },
    { format: 'TEXT', title: 'Café passado', background: '#ffd21a', ink: '#12123a' }
  ];
  const newsSample = ['Feira de ciências reúne alunos no sábado (Fonte)', 'Parque ganha nova pista de caminhada (Fonte)'];
  let turn = 0;
  let qr = null;
  let logo = field('logo').dataset.url;

  const live = () => {
    const place = (box.dataset.city || '').replace(/,[^,]*$/, '').trim();
    const example = Ad.sample(place);
    return place && box.dataset.weather === 'true' ? example : { clock: example.clock };
  };
  const scale = el => { el.style.fontSize = box.clientWidth / (standing ? 56.25 : 100) + 'px'; return el; };
  const standing = box.classList.contains('is-standing');
  const hasColumn = () => field('layout').value === 'COLUMN';
  const hasFooter = () => field('footer').value !== 'NONE';

  function play() {
    const pair = [samples[turn % 2], samples[(turn + 1) % 2]];
    turn++;
    const ads = field('layout').value === 'DOUBLE' ? pair : pair.slice(0, 1);
    const el = scale(standing ? Ad.standingSlide(ads, live(), Ad.below(hasColumn() && columnContent(), footerKind()))
      : Ad.slide(ads, live(), hasColumn(), hasFooter()));
    if (box.querySelector('.ad-slide')) el.className += ' ' + (field('transition').selectedOptions[0].dataset.css || Ad.varied(turn));
    box.prepend(el);
    // o novo entra por cima do anterior, e os dois ficam atrás da coluna e do rodapé
    const old = [...box.querySelectorAll('.ad-slide')].slice(1);
    old.slice(1).forEach(e => e.remove());
    if (old[0]) box.prepend(old[0]);
    setTimeout(() => { if (old[0]) old[0].remove(); }, 900);
    drawFixed();
  }

  const footerKind = () => hasFooter() && { kind: field('footer').value };

  function columnContent() {
    const text = field('columnText').value.trim();
    return {
      text: text || (qr ? 'Aponte a câmera' : ''), qr, standing, bottom: Ad.footerHeight(footerKind()),
      logo: field('columnLogo').checked ? logo : null, forecast: field('columnForecast').checked && !!live().forecast
    };
  }

  // A faixa livre: o que está marcado, com os valores de agora.
  const feeds = { ...JSON.parse(box.dataset.feeds || '{}'), apis: ApiFields.known };
  const shows = () => [...document.querySelectorAll('[name=stripShows]:checked')].map(el => el.value);
  const strip = () => ({
    show: shows(), text: field('stripText').value.trim() || field('stripText').placeholder,
    api: field('stripApi').value.trim() ? { address: field('stripApi').value.trim() } : null, still: field('stripStill').value === 'true'
  });
  function showFields() {
    const some = ApiFields.show(field('strip-fields'), field('stripApi').value.trim(), () => field('stripText'), () => false, () => { showFields(); drawFixed(); });
    field('strip-hint').hidden = some;
    field('strip-every').hidden = !field('stripApi').value.trim();
  }
  async function readApi() {
    const error = await ApiFields.find(field('stripApi').value.trim(), field('stripApi').dataset.url);
    showFields();
    if (error) {
      field('strip-hint').hidden = false;
      field('strip-hint').textContent = error;
    }
    drawFixed();
  }

  function drawFixed() {
    box.querySelectorAll('.ad-column-side, .ad-footer').forEach(el => el.remove());
    if (hasColumn()) {
      box.append(scale(Ad.column(live(), columnContent(), hasFooter())));
    }
    if (hasFooter()) {
      const phrases = field('ticker').value.split('\n').map(p => p.trim()).filter(Boolean);
      box.append(scale(Ad.footer({ ...live(), feeds, preview: true }, {
        kind: field('footer').value,
        phrases: field('footer').value === 'NEWS' ? newsSample : phrases.length ? phrases : [field('ticker').placeholder],
        store: box.dataset.store,
        hours: field('storeHours').value.trim(),
        contact: field('storeContact').value.trim(),
        strip: strip()
      }, { title: 'Bolo de cenoura', price: '9,90', seconds: 10 }, standing)));
    }
  }

  function applyChoices() {
    document.querySelectorAll('[data-for]').forEach(el => {
      el.hidden = field(el.dataset.for).value !== el.dataset.when;
    });
    field('logo-file').hidden = !field('columnLogo').checked;
    field('logo').required = field('layout').value === 'COLUMN' && field('columnLogo').checked && !field('logo').dataset.url;
    field('ticker').required = field('footer').value === 'TICKER';
    field('strip-words').hidden = !shows().includes('TEXT');
    field('stripText').required = field('footer').value === 'FREE' && shows().includes('TEXT');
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

  ['columnText', 'ticker', 'stripText', 'storeHours', 'storeContact'].forEach(id => field(id).addEventListener('input', drawFixed));
  field('stripText').addEventListener('input', showFields);
  field('stripApi').addEventListener('input', showFields);
  field('stripApi').addEventListener('keydown', event => {
    if (event.key !== 'Enter') return;
    event.preventDefault();
    readApi();
  });
  field('strip-read').addEventListener('click', readApi);
  field('stripStill').addEventListener('change', drawFixed);
  document.querySelectorAll('[name=stripShows]').forEach(el => el.addEventListener('change', () => { applyChoices(); drawFixed(); }));
  field('columnLink').addEventListener('input', loadQr);
  ['layout', 'footer'].forEach(id => field(id).addEventListener('change', () => { applyChoices(); play(); }));
  ['columnLogo', 'columnForecast'].forEach(id => field(id).addEventListener('change', () => { applyChoices(); play(); }));
  field('logo').addEventListener('change', () => {
    const file = field('logo').files[0];
    logo = file ? URL.createObjectURL(file) : field('logo').dataset.url;
    play();
  });
  field('transition').addEventListener('change', play);
  field('transition-play').addEventListener('click', play);

  applyChoices();
  play();
  if (field('columnLink').value) loadQr();
  showFields();
  if (field('stripApi').value) readApi();
  Ad.tickPreviews();
})();
