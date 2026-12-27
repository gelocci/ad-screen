// Desenha um anúncio. ES5 de propósito: roda também no navegador de TVs antigas.
var Ad = (function () {
  function part(parent, className, text) {
    var el = document.createElement('div');
    el.className = className;
    if (text) el.textContent = text;
    parent.appendChild(el);
    return el;
  }

  function color(el, background, ink) {
    el.style.backgroundColor = background;
    el.style.color = ink;
  }

  function photo(parent, className, url) {
    part(parent, className).style.backgroundImage = 'url("' + url + '")';
  }

  function titleSize(text) {
    return text.length > 36 ? ' ad-title-long' : text.length > 18 ? ' ad-title-medium' : '';
  }

  // Os campos de ad vêm de AdView.java.
  function draw(ad) {
    var el = document.createElement('div');
    el.className = 'ad';
    color(el, ad.background, ad.ink);
    if (ad.format === 'IMAGE') {
      if (ad.image) photo(el, 'ad-full', ad.image);
    } else if (ad.format === 'PRICE') {
      drawPrice(el, ad);
    } else if (ad.format === 'TABLE') {
      drawTable(el, ad);
    } else if (ad.format === 'SHOWCASE') {
      drawShowcase(el, ad);
    } else {
      drawText(el, ad);
    }
    return el;
  }

  function drawText(el, ad) {
    if (ad.image) el.className += ' ad-with-photo';
    part(el, 'ad-arches');
    if (ad.image) photo(el, 'ad-photo', ad.image);
    var text = part(el, 'ad-text');
    if (ad.badge) color(part(text, 'ad-badge', ad.badge), ad.ink, ad.background);
    part(text, 'ad-title' + titleSize(ad.title), ad.title);
    if (ad.subtitle) part(text, 'ad-subtitle', ad.subtitle);
  }

  function drawPrice(el, ad) {
    el.className += ' ad-price-tag' + (ad.image ? ' ad-with-photo' : '');
    if (ad.image) photo(el, 'ad-photo', ad.image);
    var head = part(el, 'ad-price-head');
    part(head, 'ad-title' + titleSize(ad.title), ad.title);
    if (ad.subtitle) part(head, 'ad-subtitle', ad.subtitle);
    var pieces = (ad.price || '0,00').split(',');
    var price = part(part(el, 'ad-price-box'), 'ad-price');
    // o maior tamanho que cabe na largura livre e deixa espaço para o texto de cima
    var letters = pieces[0].replace(/\./g, '').length * 0.62 + pieces[0].split('.').length * 0.25 + 0.6;
    var lines = ad.title.length > 36 ? 3 : ad.title.length > 18 || (ad.subtitle || '').length > 34 ? 2 : 1;
    price.style.fontSize = Math.min((ad.image ? 50 : 88) / letters, 36 - lines * 6) + 'em';
    part(price, 'ad-price-currency', 'R$');
    part(price, 'ad-price-whole', pieces[0]);
    part(price, 'ad-price-cents', ',' + pieces[1]);
  }

  function drawTable(el, ad) {
    el.className += ' ad-table';
    var side = part(el, 'ad-table-side');
    var text = part(side, 'ad-text');
    part(text, 'ad-title' + titleSize(ad.title), ad.title);
    if (ad.subtitle) part(text, 'ad-subtitle', ad.subtitle);
    var rows = part(part(el, 'ad-table-body'), 'ad-table-rows');
    rows.style.height = Math.min(100, ad.items.length * 21) + '%';
    var small = ad.items.length > 4;
    for (var i = 0; i < ad.items.length; i++) {
      var item = ad.items[i];
      var row = part(rows, 'ad-row');
      row.style.top = i * 100 / ad.items.length + '%';
      row.style.height = 100 / ad.items.length + '%';
      var line = part(row, 'ad-row-line');
      var priceSize = small ? 4.2 : 4.8;
      part(line, 'ad-row-price', item.price).style.fontSize = priceSize + 'em';
      // o nome encolhe até caber ao lado do preço
      var free = 58 - item.price.length * 0.56 * priceSize;
      var letters = item.name.length + (item.detail || '').length * 0.7 + 1 +
        item.name.replace(/[^A-ZÀ-Ý]/g, '').length * 0.3;
      var nameSize = Math.min(small ? 3.2 : 3.6, free / (letters * 0.55));
      var name = part(line, 'ad-row-name', item.name);
      name.style.fontSize = nameSize + 'em';
      name.style.lineHeight = priceSize * 1.1 / nameSize;
      if (item.detail) part(name, 'ad-row-detail', item.detail);
    }
  }

  function drawShowcase(el, ad) {
    var photos = false;
    var i;
    for (i = 0; i < ad.items.length; i++) photos = photos || !!ad.items[i].image;
    el.className += ' ad-showcase ad-showcase-' + ad.items.length + (photos ? '' : ' ad-showcase-plain');
    for (i = 0; i < ad.items.length; i++) {
      var item = ad.items[i];
      var column = part(el, 'ad-column');
      column.style.left = i * 100 / ad.items.length + '%';
      color(column, item.background, item.ink);
      if (item.image) photo(column, 'ad-column-photo', item.image);
      var text = part(column, 'ad-column-text');
      part(text, 'ad-column-name', item.name);
      part(text, 'ad-column-price' + (item.price.length > 6 ? ' ad-column-price-long' : ''), 'R$ ' + item.price);
      if (item.code) color(part(text, 'ad-badge', 'Peça o ' + item.code), item.ink, item.background);
    }
  }

  // O que precisa estar carregado antes de o anúncio entrar.
  function images(ad) {
    var list = ad.image && (ad.format === 'TEXT' || ad.format === 'PRICE' || ad.format === 'IMAGE') ? [ad.image] : [];
    for (var i = 0; ad.items && i < ad.items.length; i++) if (ad.items[i].image) list.push(ad.items[i].image);
    return list;
  }

  var DAYS = ['Domingo', 'Segunda-feira', 'Terça-feira', 'Quarta-feira', 'Quinta-feira', 'Sexta-feira', 'Sábado'];
  var MONTHS = ['janeiro', 'fevereiro', 'março', 'abril', 'maio', 'junho', 'julho', 'agosto', 'setembro', 'outubro',
    'novembro', 'dezembro'];
  var CLOUD = '<path d="M28 76a17 17 0 0 1 0-34 24 24 0 0 1 46-4 19 19 0 0 1 0 38z" fill="#fff"/>';
  var SUN = '<circle cx="50" cy="50" r="20" fill="#ffd21a"/><path d="M50 8v12M50 80v12M8 50h12M80 50h12M20 20l9 9' +
    'M71 71l9 9M80 20l-9 9M29 71l-9 9" stroke="#ffd21a" stroke-width="7" stroke-linecap="round"/>';
  var LIFTED = '<g transform="translate(0 -14)">' + CLOUD + '</g>';
  var ICONS = {
    sun: SUN,
    moon: '<path d="M62 14a38 38 0 1 0 24 56 32 32 0 0 1-24-56z" fill="#ffd21a"/>',
    partly: '<g transform="translate(30 -10) scale(.75)">' + SUN + '</g><g transform="translate(-4 12)">' + CLOUD + '</g>',
    cloud: CLOUD,
    rain: LIFTED + '<path d="M32 72l-5 16M52 72l-5 16M72 72l-5 16" stroke="#8fd0ff" stroke-width="7" stroke-linecap="round"/>',
    storm: LIFTED + '<path d="M54 56L38 78h12l-6 18 20-24H52l8-16z" fill="#ffd21a"/>'
  };

  function two(n) { return n < 10 ? '0' + n : '' + n; }

  // clock: a hora do local em milissegundos, lida como UTC. info: { city, temperature, icon }
  function footer(clock, info) {
    var now = new Date(clock);
    var el = document.createElement('div');
    el.className = 'ad-footer';
    part(el, 'ad-footer-time', two(now.getUTCHours()) + ':' + two(now.getUTCMinutes()));
    var date = part(el, 'ad-footer-date');
    part(date, '', DAYS[now.getUTCDay()]);
    part(date, '', now.getUTCDate() + ' de ' + MONTHS[now.getUTCMonth()]);
    if (typeof info.temperature === 'number') {
      var weather = part(el, 'ad-footer-weather');
      part(weather, 'ad-footer-icon').innerHTML =
        '<svg viewBox="0 0 100 100" aria-hidden="true">' + (ICONS[info.icon] || CLOUD) + '</svg>';
      part(weather, 'ad-footer-temperature', info.temperature + '°');
      var place = part(weather, 'ad-footer-place');
      part(place, info.city.length > 16 ? 'ad-footer-city-long' : '', info.city);
      part(place, 'ad-footer-credit', 'OpenWeather');
    }
    return el;
  }

  function preview(box, ad) {
    box.innerHTML = '';
    var el = draw(ad);
    el.style.fontSize = box.clientWidth / 100 + 'px';
    box.appendChild(el);
  }

  function previews() {
    var boxes = document.querySelectorAll('.ad-preview[data-ad]');
    for (var i = 0; i < boxes.length; i++) preview(boxes[i], JSON.parse(boxes[i].getAttribute('data-ad')));
  }

  previews();
  window.addEventListener('resize', previews);
  return { draw: draw, preview: preview, images: images, footer: footer };
})();
