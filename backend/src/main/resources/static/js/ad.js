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

  // normal e medium: as letras da maior palavra que cabe em cada tamanho, para nenhuma quebrar no meio
  function titleSize(text, normal, medium) {
    var words = text.split(/[\s-]+/);
    var longest = 0;
    for (var i = 0; i < words.length; i++) longest = Math.max(longest, words[i].length);
    return text.length > 36 || longest > (medium || 99) ? ' ad-title-long'
      : text.length > 18 || longest > (normal || 99) ? ' ad-title-medium' : '';
  }

  // o maior tamanho, até max, com que o texto cabe em width
  function fitText(text, max, width) {
    return Math.min(max, width / (text.length * 0.6)) + 'em';
  }

  /*
   * Os campos de ad vêm de AdView.java e os de live, do TvController: { clock, city, temperature, icon, forecast }.
   * live.since: no painel, a hora em que o anúncio entrou.
   * shape: 'ad-short' com rodapé embaixo, 'ad-half' em meia tela, 'ad-wall' dividido em duas fileiras de TVs ou nada.
   * height: a altura do espaço, na medida do anúncio. Só o formato livre, o animado e os premium precisam, para caberem inteiros.
   */
  function draw(ad, live, shape, height) {
    var el = document.createElement('div');
    // no formato livre, a forma vale para a tela, e não para o que está dentro das peças
    el.className = 'ad' + (!shape ? '' : ad.format !== 'FREE' ? ' ' + shape : shape === 'ad-short' ? ' ad-low' : '');
    var half = shape === 'ad-half';
    var wall = shape === 'ad-wall';
    color(el, ad.background, ad.ink);
    if (ad.format === 'IMAGE') {
      if (ad.video) drawVideo(el, ad, live);
      else if (ad.image) photo(el, 'ad-full', ad.image);
      if (ad.qr) qrCode(el, 'ad-scan ad-scan-corner', ad.qr);
    } else if (ad.format === 'PRICE') {
      drawPrice(el, ad, half, wall);
    } else if (ad.format === 'TABLE') {
      drawTable(el, ad, wall);
    } else if (ad.format === 'SHOWCASE') {
      drawShowcase(el, ad, half);
    } else if (ad.format === 'MENU') {
      drawMenu(el, ad, live, half, wall);
    } else if (ad.format === 'PHOTO' && ad.image) {
      drawPhoto(el, ad);
    } else if (ad.format === 'FLASH') {
      drawFlash(el, ad, live, half);
    } else if (ad.format === 'QR') {
      drawQr(el, ad);
    } else if (ad.format === 'NOTICE') {
      drawNotice(el, ad);
    } else if (ad.format === 'CLOCK') {
      drawClock(el, ad, live, half);
    } else if (ad.format === 'NEWS') {
      drawNews(el, ad);
    } else if (ad.format === 'BIRTHDAYS') {
      drawBirthdays(el, ad, shape);
    } else if (ad.format === 'MOTION') {
      drawMotion(el, ad, half ? HALF : 100, height || (shape === 'ad-short' ? 46.25 : half ? 80 : 56.25));
    } else if (Premium.has(ad.format)) {
      Premium.draw(el, ad, live, half ? HALF : 100, height || (shape === 'ad-short' ? 46.25 : half ? 80 : 56.25), { icon: icon, time: time, day: day, date: date, qrCode: qrCode });
    } else if (ad.format === 'FREE') {
      drawFree(el, ad, half ? HALF : 100, height || (shape === 'ad-short' ? 46.25 : half ? 80 : 56.25), live);
    } else {
      drawText(el, ad);
    }
    if (ad.credit && ad.image) part(el, 'ad-credit', ad.credit);
    return el;
  }

  // Sem som, porque o navegador só deixa tocar sozinho assim.
  function clip(url) {
    var video = document.createElement('video');
    video.muted = true;
    video.loop = true;
    video.setAttribute('muted', '');
    video.setAttribute('playsinline', '');
    video.setAttribute('webkit-playsinline', '');
    video.preload = 'auto';
    video.src = url;
    return video;
  }

  // ad.clip: o vídeo que a TV já carregou. live.still: nas listas, só o primeiro quadro.
  function drawVideo(el, ad, live) {
    var video = ad.clip || clip(ad.video);
    video.className = 'ad-full ad-video';
    el.appendChild(video);
    if (live.still) {
      video.preload = 'metadata';
      return;
    }
    start(video, live);
  }

  function start(video, live) {
    // no painel, cada TV começa do ponto em que as outras estão
    if (live.since) {
      video.addEventListener('loadedmetadata', function () {
        video.currentTime = (live.clock - live.since) / 1000 % video.duration;
      });
    }
    var playing = video.play();
    if (playing && playing['catch']) playing['catch'](function () {});
  }

  // O vídeo como peça do formato livre: enche o espaço dela. O arquivo é o do anúncio, ou piece.clip no editor.
  function drawFilm(el, piece, live) {
    var video = piece.clip || live.film.clip || live.film.video && clip(live.film.video);
    if (!video) return;
    video.className = 'ad-film';
    el.appendChild(video);
    if (live.still) video.preload = 'metadata';
    else start(video, live);
  }

  // Solta o vídeo que saiu da tela: a TV só consegue abrir um ou dois por vez.
  function release(root) {
    var videos = root.getElementsByTagName('video');
    for (var i = 0; i < videos.length; i++) {
      if (videos[i].kept) continue; // o editor desenha de novo com o mesmo vídeo, sem recomeçar
      videos[i].pause();
      videos[i].removeAttribute('src');
      videos[i].load();
    }
  }

  function linear(channel) {
    var c = channel / 255;
    return c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
  }

  function light(background) {
    var rgb = parseInt(background.slice(1), 16);
    return 0.2126 * linear(rgb >> 16) + 0.7152 * linear(rgb >> 8 & 255) + 0.0722 * linear(rgb & 255);
  }

  // a cor de texto que dá para ler sobre o fundo; a mesma conta de AdColor.inkOn
  function ink(background) { return light(background) > 0.198 ? '#12123a' : '#ffffff'; }

  // Os desenhos de fundo, com os nomes de AdFigure, em um quadro de 160 por 90. a pinta mais que b.
  var FIGURES = {
    RAYS: function (a) {
      var rays = '';
      for (var turn = 0; turn < 180; turn += 18) {
        rays += '<path d="M115 96L' + around(turn) + 'L' + around(turn + 9) + 'z" ' + a + '/>';
      }
      return rays;
    },
    DOTS: function (a) {
      var dots = '';
      for (var y = 0; y < 8; y++) {
        for (var x = 0; x < 11; x++) dots += '<circle cx="' + (x * 16 + y % 2 * 8) + '" cy="' + (y * 12 + 3) + '" r="2.7" ' + a + '/>';
      }
      return dots;
    },
    STRIPES: function (a) {
      var stripes = '';
      for (var x = -90; x < 160; x += 26) stripes += '<path d="M' + x + ' 90l90-90h13l-90 90z" ' + a + '/>';
      return stripes;
    },
    WAVES: function (a) {
      var waves = '';
      for (var y = 6; y < 100; y += 13) {
        waves += '<path d="M-8 ' + y + 'q10-8 20 0t20 0 20 0 20 0 20 0 20 0 20 0 20 0 20 0v4q-10-8-20 0t-20 0-20 0-20 0-20 0-20 0-20 0-20 0-20 0z" ' + a + '/>';
      }
      return waves;
    },
    CIRCLES: function (a, b) {
      return '<circle cx="147" cy="13" r="48" ' + a + '/><circle cx="147" cy="13" r="30" ' + a + '/><circle cx="10" cy="90" r="32" ' + b +
        '/><circle cx="96" cy="93" r="19" ' + a + '/>';
    },
    CONFETTI: function (a, b) {
      var bits = '';
      for (var i = 0; i < 34; i++) {
        var x = (i * 37 + 3) % 98 * 1.6;
        var y = (i * 23 + 5) % 54 * 1.6;
        bits += '<rect x="' + x + '" y="' + y + '" width="5" height="2.5" transform="rotate(' + i * 47 % 180 + ' ' + x + ' ' + y + ')" ' + (i % 2 ? a : b) + '/>';
      }
      return bits;
    }
  };

  function around(turn) {
    var angle = turn * Math.PI / 180;
    return (115 + 200 * Math.cos(angle)).toFixed(1) + ' ' + (96 - 200 * Math.sin(angle)).toFixed(1);
  }

  // Sem escolha, usual é o que o formato sempre teve. Em fundo quase branco o desenho é escuro, para aparecer.
  function figure(parent, ad, usual) {
    var name = ad.figure || usual;
    if (name === 'ARCHES') return part(parent, 'ad-arches');
    if (!FIGURES[name]) return;
    var pale = light(ad.background) > 0.7;
    var fill = function (opacity) { return 'fill="' + (pale ? '#12123a' : '#fff') + '" fill-opacity="' + (pale ? opacity / 2 : opacity) + '"'; };
    part(parent, 'ad-figure').style.backgroundImage = 'url("data:image/svg+xml,' + encodeURIComponent(
      '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 160 90" width="1600" height="900">' + FIGURES[name](fill(0.2), fill(0.12)) + '</svg>') + '")';
  }

  function drawText(el, ad) {
    if (ad.image) el.className += ' ad-with-photo';
    figure(el, ad, 'ARCHES');
    if (ad.image) photo(el, 'ad-photo', ad.image);
    var text = part(el, 'ad-text');
    if (ad.badge) color(part(text, 'ad-badge', ad.badge), ad.ink, ad.background);
    part(text, 'ad-title' + titleSize(ad.title, ad.image ? 10 : 15, ad.image ? 12 : 19), ad.title);
    if (ad.subtitle) part(text, 'ad-subtitle', ad.subtitle);
  }

  function drawPrice(el, ad, half, wall) {
    el.className += ' ad-price-tag' + (ad.image ? ' ad-with-photo' : '');
    figure(el, ad, 'PLAIN');
    if (ad.image) photo(el, 'ad-photo', ad.image);
    var head = part(el, 'ad-price-head');
    part(head, 'ad-title' + titleSize(ad.title), ad.title);
    if (ad.subtitle) part(head, 'ad-subtitle', ad.subtitle);
    var pieces = (ad.price || '0,00').split(',');
    var price = part(part(el, 'ad-price-box'), 'ad-price');
    // o maior tamanho que cabe na largura livre e deixa espaço para o texto de cima
    var letters = pieces[0].replace(/\./g, '').length * 0.62 + pieces[0].split('.').length * 0.25 + 0.6;
    var lines = ad.title.length > 36 ? 3 : ad.title.length > 18 || (ad.subtitle || '').length > 34 ? 2 : 1;
    price.style.fontSize = (half ? Math.min(60 / letters, ad.image ? 17 : 26)
      : Math.min((ad.image ? 50 : 88) / letters, wall ? 22 : 36 - lines * 6)) + 'em';
    part(price, 'ad-price-currency', 'R$');
    part(price, 'ad-price-whole', pieces[0]);
    part(price, 'ad-price-cents', ',' + pieces[1]);
  }

  function drawTable(el, ad, wall) {
    el.className += ' ad-table';
    var side = part(el, 'ad-table-side');
    var text = part(side, 'ad-text');
    part(text, 'ad-title' + titleSize(ad.title, 6, 9), ad.title);
    if (ad.subtitle) part(text, 'ad-subtitle', ad.subtitle);
    var rows = part(part(el, 'ad-table-body'), 'ad-table-rows');
    // número par de linhas no painel, para a moldura do meio passar entre duas
    var places = ad.items.length + (wall ? ad.items.length % 2 : 0);
    rows.style.height = Math.min(100, places * 21) + '%';
    var small = ad.items.length > 4;
    for (var i = 0; i < ad.items.length; i++) {
      var item = ad.items[i];
      var row = part(rows, 'ad-row');
      row.style.top = i * 100 / places + '%';
      row.style.height = 100 / places + '%';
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

  function drawShowcase(el, ad, half) {
    var photos = false;
    var i;
    for (i = 0; i < ad.items.length; i++) photos = photos || !!ad.items[i].image;
    el.className += ' ad-showcase ad-showcase-' + ad.items.length + (photos ? '' : ' ad-showcase-plain');
    for (i = 0; i < ad.items.length; i++) {
      var item = ad.items[i];
      var column = part(el, 'ad-column');
      // em meia tela os produtos ficam um embaixo do outro
      column.style[half ? 'top' : 'left'] = i * 100 / ad.items.length + '%';
      if (half) column.style.height = 100 / ad.items.length + '%';
      color(column, item.background, item.ink);
      if (item.image) photo(column, 'ad-column-photo', item.image);
      var text = part(column, 'ad-column-text');
      part(text, 'ad-column-name', item.name);
      part(text, 'ad-column-price' + (item.price.length > 6 ? ' ad-column-price-long' : ''), 'R$ ' + item.price);
      if (item.code) color(part(text, 'ad-badge', 'Peça o ' + item.code), item.ink, item.background);
    }
  }

  // não anda para trás nem pula quando a TV acerta o próprio relógio
  function ticks() { return window.performance && performance.now ? performance.now() : new Date().getTime(); }

  // O destaque passa por um produto de cada vez, desde live.since: no painel, todas as TVs contam da mesma hora.
  function drawMenu(el, ad, live, half, wall) {
    el.className += ' ad-menu';
    var stage = part(el, 'ad-menu-stage');
    var rows = part(part(el, 'ad-menu-list'), 'ad-menu-rows');
    var count = ad.items.length;
    // número par de linhas no painel, para a moldura do meio passar entre duas
    var places = count + (wall ? count % 2 : 0);
    var size = count > 4 ? 3.8 : 4.6;
    var bar = part(rows, 'ad-menu-bar');
    var lines = [];
    rows.style.height = Math.min(92, places * 18) + '%';
    bar.style.height = 100 / places + '%';
    for (var i = 0; i < count; i++) {
      var item = ad.items[i];
      var row = part(rows, 'ad-menu-row');
      row.style.top = i * 100 / places + '%';
      row.style.height = 100 / places + '%';
      var line = part(row, 'ad-row-line');
      part(line, 'ad-row-price', item.price).style.fontSize = size + 'em';
      // o nome encolhe até caber ao lado do preço; se ficar pequeno, vai em duas linhas
      var free = (half ? 60 : 39) - item.price.length * 0.56 * size;
      var nameSize = Math.min(size, free / (item.name.length * 0.66));
      var two = nameSize < 2.6;
      if (two) nameSize = Math.min(2.6, free / (Math.max(item.name.length * 0.6, longestWord(item.name).length) * 0.66));
      var name = part(line, 'ad-row-name' + (two ? ' ad-menu-two' : ''), item.name);
      name.style.fontSize = nameSize + 'em';
      if (!two) name.style.lineHeight = size * 1.1 / nameSize;
      lines.push(row);
    }
    var length = (ad.itemSeconds || 3) * 1000;
    var began = ticks() - (live.since ? live.clock - live.since : 0);
    var shown = -1;
    function step() {
      var gone = Math.max(0, ticks() - began);
      var now = Math.floor(gone / length) % count;
      if (now !== shown) {
        if (shown >= 0) lines[shown].className = 'ad-menu-row';
        lines[now].className = 'ad-menu-row ad-menu-on';
        bar.style.top = now * 100 / places + '%';
        stage.innerHTML = '';
        menuScene(stage, ad.items[now], half);
        shown = now;
      }
      if (count < 2) return;
      // no fim da volta espera um pouco: se o anúncio está saindo, não recomeça à vista
      setTimeout(function () {
        if (document.documentElement.contains(el)) step();
      }, length - gone % length + (now === count - 1 ? 900 : 5));
    }
    step();
  }

  function menuScene(parent, item, half) {
    var scene = part(parent, 'ad-menu-scene');
    color(scene, item.background, item.ink);
    if (item.image) {
      // o nome corre atrás da foto, em duas metades iguais, como em drawTicker
      var word = item.name.toUpperCase() + ' • ';
      var times = Math.ceil(12 / word.length);
      var words = new Array(times + 1).join(word);
      var belt = part(part(scene, 'ad-menu-behind'), 'ad-menu-belt', words + words);
      belt.style.webkitAnimationDuration = belt.style.animationDuration = words.length * 0.45 + 's';
      var image = document.createElement('img');
      image.src = item.image;
      image.alt = '';
      part(scene, 'ad-menu-photo').appendChild(image);
    } else {
      part(scene, 'ad-menu-name', item.name).style.fontSize = fitText(longestWord(item.name), half ? 11 : 8, half ? 62 : 44);
    }
    var tag = part(scene, 'ad-menu-price ad-motion-pulse' + (item.ink === '#ffffff' ? '' : ' ad-menu-price-dark'));
    part(tag, 'ad-menu-currency', 'R$');
    part(tag, 'ad-menu-value', item.price).style.fontSize = fitText(item.price, half ? 6.4 : 5.4, half ? 20 : 16.5);
  }

  function drawPhoto(el, ad) {
    el.className += ' ad-caption';
    photo(el, 'ad-caption-photo', ad.image);
    var strip = part(el, 'ad-caption-strip');
    color(strip, ad.background, ad.ink);
    part(strip, 'ad-title' + titleSize(ad.title), ad.title);
    if (ad.subtitle) part(strip, 'ad-subtitle', ad.subtitle);
  }

  function drawFlash(el, ad, live, half) {
    el.className += ' ad-flash' + (ad.image ? ' ad-with-photo' : '');
    figure(el, ad, 'PLAIN');
    if (ad.image) photo(el, 'ad-photo', ad.image);
    else part(el, 'ad-flash-bolt').innerHTML = '<svg viewBox="0 0 300 760" aria-hidden="true">' +
      '<path d="M210 0L20 420h110L70 760 300 320H176L300 0z" fill="' + (ad.background === '#ff8a00' ? '#ffd21a' : '#ff8a00') +
      '"/></svg>';
    var head = part(el, 'ad-flash-head');
    part(head, 'ad-title' + titleSize(ad.title), ad.title);
    if (ad.subtitle) part(head, 'ad-subtitle', ad.subtitle);
    var box = part(el, 'ad-flash-box');
    part(box, 'ad-flash-label', 'Acaba em');
    var left = part(box, 'ad-flash-left');
    left.setAttribute('data-ends', ad.endsAt || live.clock + 15 * 60000);
    left.setAttribute('data-width', half || !ad.image ? 60 : 50);
    countdown(left, live.clock);
    part(box, 'ad-flash-price', (ad.oldPrice ? 'De R$ ' + ad.oldPrice + ' por ' : 'Por ') + 'R$ ' + (ad.price || '0,00'));
  }

  function countdown(el, clock) {
    var seconds = Math.max(0, Math.floor((el.getAttribute('data-ends') - clock) / 1000));
    var minutes = Math.floor(seconds / 60);
    var hours = Math.floor(minutes / 60);
    var text = hours >= 48 ? Math.floor(hours / 24) + ' dias'
      : hours ? hours + 'h' + two(minutes % 60) : two(minutes) + ':' + two(seconds % 60);
    if (el.textContent === text) return;
    el.textContent = text;
    el.style.fontSize = fitText(text, 17, Number(el.getAttribute('data-width')));
  }

  function qrCode(parent, className, qr) {
    var card = part(parent, className);
    if (!qr) return;
    card.innerHTML = '<svg viewBox="0 0 ' + qr.size + ' ' + qr.size + '" shape-rendering="crispEdges" role="img" ' +
      'aria-label="QR code"><path fill="#12123a" d="' + qr.path + '"/></svg>';
  }

  // Nas prévias, antes de a pessoa escolher a loja.
  var SAMPLE_PLACE = { score: 5, total: 0, reviews: [{ text: 'Aqui aparece o que os clientes escreveram no Google.', name: 'Nome do cliente', stars: 5, when: 'hoje' }] };

  // As cinco estrelas. A nota 4,8 enche quase tudo.
  function stars(parent, score) {
    var row = '';
    for (var i = 0; i < 5; i++) row += '<path transform="translate(' + i * 112 + ')" d="M50 0l15.500 32.600L100 38 75 63l6 37-31-17.500L19 100l6-37L0 38l34.500-5.400z"/>';
    var box = part(parent, 'ad-stars');
    box.setAttribute('role', 'img');
    box.setAttribute('aria-label', String(score).replace('.', ',') + ' de 5 estrelas');
    box.innerHTML = '<svg viewBox="0 0 548 100">' + row + '</svg><div style="width:' + Math.max(0, Math.min(5, score || 0)) * 20 + '%"><svg viewBox="0 0 548 100">' + row + '</svg></div>';
  }

  function drawQr(el, ad) {
    el.className += ' ad-qr';
    figure(el, ad, 'ARCHES');
    var text = part(el, 'ad-text');
    part(text, 'ad-title' + titleSize(ad.title, 8, 10), ad.title);
    if (ad.subtitle) part(text, 'ad-subtitle', ad.subtitle);
    qrCode(el, 'ad-qr-card', ad.qr);
  }

  function drawNotice(el, ad) {
    el.className += ad.day ? ' ad-notice ad-notice-dated' : ' ad-notice';
    if (ad.day) {
      color(el, '#ffffff', '#12123a');
      var page = part(el, 'ad-calendar');
      color(part(page, 'ad-calendar-month', ad.month), ad.background, ad.ink);
      part(page, 'ad-calendar-day', ad.day);
    } else {
      figure(el, ad, 'ARCHES');
    }
    var text = part(el, 'ad-text');
    part(text, 'ad-title' + titleSize(ad.title), ad.title);
    if (ad.subtitle) part(text, 'ad-subtitle', ad.subtitle);
  }

  function hasWeather(live) { return typeof live.temperature === 'number'; }

  function drawClock(el, ad, live, half) {
    var days = live.forecast && live.forecast.length > 0;
    el.className += ' ad-clock' + (hasWeather(live) ? '' : ' ad-clock-plain') + (days ? '' : ' ad-clock-today');
    figure(el, ad, 'PLAIN');
    if (hasWeather(live)) {
      var now = part(el, 'ad-clock-weather');
      color(now, ad.ink, ad.background);
      part(now, 'ad-clock-temperature', live.temperature + '°');
      part(now, 'ad-clock-city', live.city).style.fontSize = fitText(live.city, 2.8, 24);
      part(now, 'ad-clock-credit', 'OpenWeather');
    }
    var box = part(el, 'ad-clock-box');
    part(box, 'ad-clock-time ad-live-time', time(live.clock));
    part(box, 'ad-clock-date', day(live.clock) + ', ' + date(live.clock));
    if (days) forecast(part(el, 'ad-clock-days'), live.forecast, half ? 2 : 4);
  }

  // ad.news: { topic, title, source, qr }. Nulo na prévia, enquanto as notícias não chegam.
  function drawNews(el, ad) {
    var news = ad.news;
    var qr = news && news.qr;
    el.className += ' ad-news' + (qr ? '' : ' ad-news-plain');
    var main = part(el, 'ad-news-main');
    figure(main, ad, 'ARCHES');
    var text = part(main, 'ad-text');
    if (news) color(part(text, 'ad-badge', news.topic), el.style.color, el.style.backgroundColor);
    var title = news ? news.title : 'As notícias do dia aparecem aqui';
    var size = title.length > 110 ? 4 : title.length > 75 ? 4.5 : title.length > 45 ? 5.4 : 6.4;
    part(text, 'ad-news-title', title).style.fontSize = size + 'em';
    if (news) part(text, 'ad-news-source', news.source);
    if (qr) readMore(el, qr);
  }

  // Cores dos aniversariantes, na mesma ordem de AdColor.SHOWCASE, sem repetir vizinhas.
  var PEOPLE = [['#0a4fe0', '#ffffff'], ['#ffd21a', '#12123a'], ['#0b7a3c', '#ffffff'], ['#ff8a00', '#12123a'], ['#d8141c', '#ffffff']];

  // Uma tela por vez: a semana, de cinco em cinco pessoas, e depois os parabéns de cada um de hoje.
  function birthdayPages(ad) {
    var week = ad.agenda ? ad.agenda.week : [];
    var pages = [];
    for (var i = 0; i < week.length; i += PEOPLE.length) pages.push({ people: week.slice(i, i + PEOPLE.length) });
    for (i = 0; i < week.length; i++) if (week[i].today) pages.push({ person: week[i] });
    return pages;
  }

  function drawBirthdays(el, ad, shape) {
    var page = ad.page || birthdayPages(ad)[0];
    if (page && page.person) return drawParty(el, ad, page.person);
    el.className += ' ad-week';
    part(el, 'ad-week-title', 'Aniversariantes da semana');
    if (!page) {
      part(el, 'ad-week-empty', 'Ninguém faz aniversário nesta semana');
      return;
    }
    var count = page.people.length;
    for (var i = 0; i < count; i++) {
      var person = page.people[i];
      var box = part(el, 'ad-person' + (person.today ? ' ad-person-today' : ''));
      color(box, PEOPLE[i][0], PEOPLE[i][1]);
      if (shape === 'ad-half') {
        box.style.top = 18 + i * 82 / count + '%';
        box.style.height = 82 / count + .2 + '%';
      } else {
        box.style.left = i * 100 / count + '%';
        box.style.width = 100 / count + .1 + '%';
      }
      var content = part(box, 'ad-person-content');
      var when = part(content, 'ad-person-when');
      part(when, 'ad-person-weekday', person.weekday);
      part(when, 'ad-person-day', String(person.day));
      color(part(content, 'ad-person-initials', person.initials), PEOPLE[i][1], PEOPLE[i][0]);
      var who = part(content, 'ad-person-who');
      part(who, 'ad-person-name', person.name).style.fontSize = fitText(longestWord(person.name), 3.6, shape === 'ad-half' ? 46 : 100 / count - 2);
      if (person.note) part(who, 'ad-person-note', person.note);
    }
  }

  function longestWord(text) {
    var words = text.split(' ');
    var longest = '';
    for (var i = 0; i < words.length; i++) if (words[i].length > longest.length) longest = words[i];
    return longest;
  }

  function drawParty(el, ad, person) {
    el.className += ' ad-party';
    // sempre no mesmo lugar, para as TVs de um painel desenharem igual
    for (var i = 0; i < 34; i++) {
      var bit = part(el, 'ad-confetti');
      bit.style.left = (i * 37 + 3) % 100 + '%';
      bit.style.top = i % 2 ? (i * 23) % 15 + '%' : 84 + (i * 29) % 14 + '%';
      bit.style.backgroundColor = PEOPLE[i % PEOPLE.length][0] === ad.background ? '#ffffff' : PEOPLE[i % PEOPLE.length][0];
      bit.style.webkitTransform = bit.style.transform = 'rotate(' + i * 47 % 180 + 'deg)';
    }
    color(part(el, 'ad-party-initials', person.initials), ad.ink, ad.background);
    var text = part(el, 'ad-text');
    var title = 'Parabéns, ' + person.firstName + '!';
    part(text, 'ad-title' + titleSize(title), title);
    part(text, 'ad-subtitle', person.name + (person.note ? ', ' + person.note : ''));
  }

  var HALF = 71.43; // a largura de um anúncio em pé
  var TALL = 126.98; // e a altura dele na TV em pé

  // As formas do formato livre, em um quadro de 100 por 100, com os nomes de AdArt.Shape.
  var SHAPES = {
    CIRCLE: 'M50 0a50 50 0 1 0 0 100a50 50 0 1 0 0-100z',
    TRIANGLE: 'M50 0L100 100H0z',
    STAR: 'M50 0l15.5 32.6L100 38 75 63l6 37-31-17.500L19 100l6-37L0 38l34.500-5.400z',
    HEART: 'M50 100C4 66-4 42 2 24 9 2 38 0 50 22 62 0 91 2 98 24c6 18-2 42-48 76z',
    ARROW: 'M0 30h55V0l45 50-45 50V70H0z',
    BALLOON: 'M12 0h76a12 12 0 0 1 12 12v52a12 12 0 0 1-12 12H46L22 100V76H12A12 12 0 0 1 0 64V12A12 12 0 0 1 12 0z',
    SEAL: 'M50 0L60 13 75 7 77 23 93 25 87 40 100 50 87 60 93 75 77 77 75 93 60 87 50 100 40 87 25 93 23 77 7 75 13 60 0 50 13 40 7 25 23 23 25 7 40 13z'
  };

  function shapeSvg(name) {
    return '<svg viewBox="0 0 100 100" preserveAspectRatio="none" aria-hidden="true"><path fill="currentColor" d="' + SHAPES[name] + '"/></svg>';
  }

  // O desenho tem sempre a proporção da TV. Quando sobra ou falta espaço, ele encolhe e fica no meio.
  // Na miniatura as peças ficam todas à vista. No painel, a TV que ligou no meio entra no ponto em que as outras estão.
  function drawFree(el, ad, width, height, live) {
    var art = ad.art;
    var gone = live.since ? (live.clock - live.since) / 1000 : 0;
    live = liveNow(live, Date.now());
    live.feeds = ad.feeds || {};
    live.lap = ad.lap || 0;
    live.film = ad;
    figure(el, { background: ad.background, figure: art.figure });
    var box = part(el, 'ad-free-box' + (ad.standing ? ' ad-free-tall' : ''));
    box.style.fontSize = Math.min(width / (ad.standing ? 56.25 : 100), height / (ad.standing ? 100 : 56.25)) + 'em';
    if (ad.deep) { // uma tela do quadro, sozinha no editor: 100 de largura e a altura do quadro
      box.style.fontSize = '1em';
      el.style.height = box.style.height = ad.deep + 'em';
      box.style.margin = -ad.deep / 2 + 'em 0 0 -50em';
    }
    drawPieces(box, art, gone, live);
  }

  function drawPieces(box, art, gone, live) {
    for (var i = 0; i < art.pieces.length; i++) {
      var piece = art.pieces[i];
      var piecePart = part(part(part(part(box, 'ad-stage'), 'ad-spot'), 'ad-own'), 'ad-piece');
      if (piece.api && piece.kind === 'TEXT' || piece.kind === 'BAND') fed(piecePart, piece, live);
      if (piece.api && piece.kind !== 'FEED') piece = filled(piece, live);
      if (piece.kind === 'TEXT') {
        drawWords(piecePart, piece, live.still ? null : gone);
      } else if (piece.kind === 'BAND') {
        drawBand(piecePart, piece, live);
      } else if (piece.kind === 'BOX') {
        piecePart.style.backgroundColor = piece.color;
      } else if (piece.kind === 'SHAPE') {
        piecePart.innerHTML = shapeSvg(piece.shape);
        piecePart.className += ' ad-piece-shape';
        piecePart.style.color = piece.color;
      } else if (piece.kind === 'BOARD') {
        drawBoard(piecePart, piece, live, gone);
      } else if (piece.kind === 'FEED') {
        drawFeed(piecePart, piece, live, gone);
      } else if (piece.kind === 'VIDEO') {
        drawFilm(piecePart, piece, live);
      } else if (piece.photo) {
        piecePart.className += ' ad-piece-photo';
        if (piece.photos && piece.photos.length > 1) drawTurn(piecePart, piece, gone);
        else piecePart.style.backgroundImage = 'url("' + piece.photo + '")';
      }
      if (piece.motion) piecePart.className += ' ad-motion-' + piece.motion.toLowerCase();
      placePiece(piecePart, piece);
      if (!live.still) {
        drawEntrance(piecePart, piece, gone);
        if (piece.crooked) straighten(piecePart.parentNode.parentNode, piece, gone);
      }
    }
  }

  var apis = {}; // na TV, os valores de agora de cada API. Nas prévias, eles vêm nos feeds.

  // O texto com os valores da API no lugar de cada {campo}. Sem algum deles, a TV não mostra o texto: devolve nulo.
  function fillText(text, api, live) {
    if (!api) return text;
    var values = apis[api.address] || live.feeds && live.feeds.apis && live.feeds.apis[api.address] || {};
    var missing = false;
    var words = text.replace(/\{([^{}]+)\}/g, function (all, field) {
      if (Object.prototype.hasOwnProperty.call(values, field)) return values[field];
      missing = true;
      return all;
    });
    return missing && !live.preview ? null : words;
  }

  function filled(piece, live) {
    var copy = {};
    for (var key in piece) copy[key] = piece[key];
    copy.text = fillText(piece.text, piece.api, live) || '';
    return copy;
  }

  // O texto e a faixa que mudam com o anúncio na tela. O tick chama refresh a cada segundo.
  function fed(el, piece, live) {
    var drawnAt = Date.now();
    var stage = el.parentNode.parentNode.parentNode;
    var last;
    el.className += ' ad-fed';
    if (piece.kind === 'TEXT') {
      last = fillText(piece.text, piece.api, live);
      if (last === null) stage.style.display = 'none';
      el.refresh = function () {
        var now = fillText(piece.text, piece.api, live);
        if (now === last) return;
        last = now;
        stage.style.display = now === null ? 'none' : '';
        el.innerHTML = '';
        drawWords(el, filled(piece, live), null);
        el.firstChild.className += ' ad-fresh';
      };
      return;
    }
    if (!strips(piece, live).length) stage.style.display = 'none';
    el.refresh = function () {
      var phrases = strips(piece, liveNow(live, drawnAt));
      stage.style.display = phrases.length ? '' : 'none';
      if (!sameBelt(el, phrases, 'ad-band-phrase')) {
        el.innerHTML = '';
        drawBand(el, piece, liveNow(live, drawnAt));
      }
    };
  }

  // Troca as frases sem a faixa recomeçar. Se mudou quantas são, é preciso desenhar de novo.
  function sameBelt(el, phrases, name) {
    var shown = el.getElementsByClassName(name);
    if (el.phrases !== phrases.length) return false;
    for (var i = 0; i < shown.length; i++) {
      var words = phrases[i % phrases.length];
      if (shown[i].textContent !== words) shown[i].textContent = words;
    }
    return true;
  }

  // O que passa em uma faixa, no anúncio ou no rodapé: { show, text, api }. Sem show, só o texto.
  function strips(strip, live) {
    var show = strip.show && strip.show.length ? strip.show : ['TEXT'];
    var feeds = live.feeds || {};
    var list = [];
    var i;
    for (var part = 0; part < show.length; part++) {
      if (show[part] === 'TEXT') {
        var lines = (strip.text || '').split('\n');
        for (i = 0; i < lines.length; i++) {
          var words = lines[i].trim() && fillText(lines[i].trim(), strip.api, live);
          if (words) list.push(words);
        }
      } else if (show[part] === 'CLOCK') {
        list.push(time(live.clock), day(live.clock) + ', ' + date(live.clock));
        if (hasWeather(live)) list.push(live.temperature + '° em ' + live.city + ' (OpenWeather)');
      } else if (show[part] === 'NEWS') {
        // quatro de cada vez, para a faixa não ficar comprida demais para a TV
        var news = headlines(feeds.topics);
        var from = Math.floor(live.clock / 120000) * 4;
        for (i = 0; i < Math.min(4, news.length); i++) {
          var one = news[(from + i) % news.length];
          list.push(one.title + ' (' + one.source + ')');
        }
      } else if (show[part] === 'MARKET') {
        for (i = 0; feeds.market && i < feeds.market.length; i++) {
          var quote = feeds.market[i];
          list.push(quote.name + ' ' + quote.value + (quote.change ? ' ' + arrow(quote.change) : ''));
        }
      } else if (show[part] === 'HOLIDAYS') {
        var coming = scenes({ what: 'HOLIDAYS', count: 2 }, { clock: live.clock, feeds: feeds });
        for (i = 0; i < coming.length; i++) list.push(coming[i].name + ', ' + coming[i].day + ' de ' + coming[i].month.toLowerCase());
      } else if (SAYINGS[show[part]]) {
        var saying = scenes({ what: show[part], count: 1 }, { clock: live.clock, feeds: feeds })[0];
        if (saying) list.push((saying.year ? 'Hoje na história, em ' + saying.year + ': ' : show[part] === 'TRIVIA' ? 'Você sabia? ' : '') + saying.text + (saying.who ? ' (' + saying.who + ')' : saying.year ? ' (Wikipédia)' : ''));
      } else if (show[part] === 'BIRTHDAYS' && feeds.agenda && !(feeds.agenda.until <= live.clock)) {
        for (i = 0; i < feeds.agenda.week.length; i++) {
          var person = feeds.agenda.week[i];
          list.push(person.today ? 'Hoje é aniversário de ' + person.name : 'Aniversário de ' + person.name + ', dia ' + person.day);
        }
      }
    }
    return list;
  }

  function arrow(change) { return (change.charAt(0) === '-' ? '▼ ' : '▲ ') + change.replace(/^[-+]/, ''); }

  // Como cada peça aparece e some. STAGE mexe a tela inteira em volta da peça: ela cruza a borda, e a profundidade sai
  // do meio da tela. OWN mexe a peça no lugar dela.
  var ARRIVE = {
    FADE: ['STAGE', .8, 'ease-out'], DROP: ['STAGE', 1.1, 'linear'], RISE: ['STAGE', .8, 'cubic-bezier(.15,.8,.3,1)'],
    LEFT: ['STAGE', .8, 'cubic-bezier(.15,.8,.3,1)'], RIGHT: ['STAGE', .8, 'cubic-bezier(.15,.8,.3,1)'],
    NEAR: ['STAGE', .9, 'cubic-bezier(.2,.7,.3,1)'], FAR: ['STAGE', 1, 'cubic-bezier(.2,.7,.3,1)'],
    BURST: ['OWN', .7, 'ease-out'], STAMP: ['OWN', .5, 'ease-in'], SPIN: ['OWN', .9, 'ease-out'], FLIP: ['OWN', .9, 'ease-out']
  };
  var LEAVE = {
    FADE: ['STAGE', .8, 'ease-in'], DROP: ['STAGE', .8, 'ease-in'], RISE: ['STAGE', .7, 'ease-in'], LEFT: ['STAGE', .7, 'ease-in'],
    RIGHT: ['STAGE', .7, 'ease-in'], NEAR: ['STAGE', .8, 'ease-in'], FAR: ['STAGE', .8, 'ease-in'], SPIN: ['OWN', .8, 'ease-in'], FLIP: ['OWN', .7, 'ease-in']
  };

  // gone: há quantos segundos o anúncio entrou.
  function drawEntrance(el, piece, gone) {
    var own = el.parentNode;
    var stage = own.parentNode.parentNode;
    var steps = { STAGE: [], OWN: [] };
    var come = ARRIVE[piece.arrive];
    var go = LEAVE[piece.leave];
    if (come) steps[come[0]].push('ad-come-' + piece.arrive.toLowerCase() + ' ' + come[1] + 's ' + come[2] + ' ' + (piece.arriveAt - gone) + 's backwards');
    if (go) steps[go[0]].push('ad-go-' + piece.leave.toLowerCase() + ' ' + go[1] + 's ' + go[2] + ' ' + (piece.leaveAt - gone) + 's forwards');
    stage.style.webkitAnimation = stage.style.animation = steps.STAGE.join(',');
    own.style.webkitAnimation = own.style.animation = steps.OWN.join(',');
    if (piece.arrive === 'BURST') sparks(own, piece, gone);
    if (piece.leave === 'BURST') setTimeout(function () {
      if (document.documentElement.contains(el)) shatter(el, piece);
    }, (piece.leaveAt - gone) * 1000);
  }

  // A peça fica torta até a hora de endireitar. Cada ângulo tem a sua animação, criada na primeira vez,
  // porque navegador antigo de TV não aceita variável dentro dela.
  var turnsMade = {};
  var turnsSheet;
  function straighten(spot, piece, gone) {
    var end = piece.tilt || 0;
    var name = ('ad-straight-' + piece.crooked + '-' + end).replace(/\./g, '_');
    if (!turnsMade[name]) {
      if (!turnsSheet) turnsSheet = document.head.appendChild(document.createElement('style')).sheet;
      var prefixes = ['-webkit-', ''];
      for (var i = 0; i < 2; i++) {
        var turn = function (degrees) { return '{' + prefixes[i] + 'transform:rotate(' + degrees + 'deg)}'; };
        try {
          turnsSheet.insertRule('@' + prefixes[i] + 'keyframes ' + name + '{0%' + turn(end + piece.crooked) + '70%' + turn(end - piece.crooked * .1) + '100%' + turn(end) + '}', turnsSheet.cssRules.length);
        } catch (e) { /* o navegador só conhece a outra forma */ }
      }
      turnsMade[name] = true;
    }
    spot.style.webkitAnimation = spot.style.animation = name + ' ' + piece.straightSeconds + 's ease-in-out ' + (piece.straightAt - gone) + 's backwards';
  }

  // As faíscas de quem aparece explodindo. Cada uma é girada, e a de dentro só anda para a frente.
  function sparks(own, piece, gone) {
    var reach = Math.max(piece.w, piece.h || piece.size * 2) * 0.75 + 4;
    for (var i = 0; i < 14; i++) {
      var ray = part(own, 'ad-ray');
      ray.style.webkitTransform = ray.style.transform = 'rotate(' + (i * 360 / 14 + i % 3 * 7) + 'deg)';
      ray.style.width = reach * (i % 2 ? 1 : .75) + 'em';
      var spark = part(ray, 'ad-spark');
      spark.style.backgroundColor = piece.color || ['#ffd21a', '#ff8a00', '#d8141c'][i % 3];
      spark.style.webkitAnimationDelay = spark.style.animationDelay = piece.arriveAt - gone + .12 + 's';
    }
  }

  // A peça se parte em pedaços iguais, que voam para longe do meio dela.
  function shatter(el, piece) {
    var columns = 5, rows = piece.kind === 'TEXT' || piece.kind === 'BAND' ? 2 : 4;
    var bits = [];
    for (var i = 0; i < columns * rows; i++) {
      var column = i % columns, row = Math.floor(i / columns);
      var bit = part(el.parentNode, 'ad-bit');
      bit.style.left = column * 100 / columns + '%';
      bit.style.top = row * 100 / rows + '%';
      bit.style.width = 100 / columns + '%';
      bit.style.height = 100 / rows + '%';
      var whole = part(bit, 'ad-bit-whole');
      whole.style.width = columns * 100 + '%';
      whole.style.height = rows * 100 + '%';
      whole.style.left = -column * 100 + '%';
      whole.style.top = -row * 100 + '%';
      var copy = el.cloneNode(true);
      copy.className = copy.className.replace(/ ad-(turn|motion-\w+)(?= |$)/g, '');
      whole.appendChild(copy);
      var x = column - (columns - 1) / 2, y = row - (rows - 1) / 2;
      bits.push([bit, 'translate(' + x * 14 + 'em,' + (y * 14 + 6) + 'em) rotate(' + (x * 70 + y * 40) + 'deg) scale(' + (1 + (i * 7 % 5) * .25) + ')']);
    }
    el.style.visibility = 'hidden';
    el.offsetWidth; // aplica o começo antes de soltar os pedaços
    bits.forEach(function (b) {
      b[0].style.webkitTransform = b[0].style.transform = b[1];
      b[0].style.opacity = 0;
    });
  }

  // Letra por letra: cada palavra fica inteira na mesma linha.
  function drawLetters(words, piece, gone) {
    var step = Math.min(.07, 1.6 / piece.text.length);
    var n = 0;
    words.textContent = '';
    piece.text.split(/(\s+)/).forEach(function (word) {
      if (!word.trim()) return void words.appendChild(document.createTextNode(word));
      var holder = document.createElement('span');
      holder.className = 'ad-letters-word';
      var each = letters(word);
      for (var i = 0; i < each.length; i++) {
        var letter = document.createElement('span');
        letter.className = 'ad-letter-come';
        letter.textContent = each[i];
        letter.style.webkitAnimationDelay = letter.style.animationDelay = piece.arriveAt - gone + n++ * step + 's';
        holder.appendChild(letter);
      }
      words.appendChild(holder);
    });
  }

  // A largura das letras maiúsculas da Archivo Ads, em centésimos do tamanho dela. O que falta aqui conta como 100.
  var WIDTHS = {
    11: ' \u00a0', 20: '`|´', 22: "'·,.:;-", 27: 'IÌÍÎÏ!¡/\\²³', 30: 'ºª', 38: '*1_', 40: '()[]{}"$7F°', 43: '?¿248L§035', 46: '69JEÈÉÊËSTZ£',
    50: 'PYÝV#BUXÙÚÛÜ', 53: 'CDHKRÇNÑ+<=>AÀÁÂÃÄÅ×', 56: 'GOQÒÓÔÕÖØ&', 71: '@MW', 75: '%Æ'
  };

  function wordWidth(text) {
    var total = 0;
    for (var i = 0; i < text.length; i++) {
      var width = 100;
      for (var key in WIDTHS) if (WIDTHS[key].indexOf(text.charAt(i)) >= 0) width = Number(key);
      total += width;
    }
    return Math.max(total, 11) / 100;
  }

  // Um nome comprido vai em duas linhas, o mais iguais que der.
  function wordLines(text, longest) {
    var words = text.replace(/^\s+|\s+$/g, '').toUpperCase().split(/\s+/);
    var best = [words.join(' ')];
    if (words.length < 2 || best[0].length <= longest) return best;
    var gap = Infinity;
    for (var i = 1; i < words.length; i++) {
      var pair = [words.slice(0, i).join(' '), words.slice(i).join(' ')];
      var difference = Math.abs(wordWidth(pair[0]) - wordWidth(pair[1]));
      if (difference < gap) {
        gap = difference;
        best = pair;
      }
    }
    return best;
  }

  function widest(lines) {
    var width = 0;
    for (var i = 0; i < lines.length; i++) width = Math.max(width, wordWidth(lines[i]));
    return width;
  }

  function place(el, x, y, w, h) {
    el.style.left = x + 'em';
    el.style.top = y + 'em';
    el.style.width = w + 'em';
    if (h) el.style.height = h + 'em';
    return el;
  }

  function wait(el, seconds) { el.style.webkitAnimationDelay = el.style.animationDelay = seconds + 's'; }
  function last(el, seconds) { el.style.webkitAnimationDuration = el.style.animationDuration = seconds + 's'; }

  // Uma letra por caixa. Os dois pedaços de um emoji ficam juntos.
  function letters(text) { return text.match(/[\ud800-\udbff][\udc00-\udfff]\ufe0f?|[^]/g) || []; }

  // A palavra ocupa a largura toda de um quadro, com cada linha no maior tamanho que couber. bottom: encosta embaixo.
  function motionWord(box, ad, x, y, w, h, bottom) {
    var lines = wordLines(ad.title, ad.tallMotion ? 6 : 9);
    var sizes = [];
    var total = 0;
    for (var i = 0; i < lines.length; i++) {
      sizes.push(Math.min(w / wordWidth(lines[i]), h / lines.length / 0.86));
      total += sizes[i] * 0.86;
    }
    var word = place(part(box, 'ad-word'), x, y + (bottom ? h - total : (h - total) / 2), w);
    word.style.color = ad.background === '#ffd21a' ? '#d8141c' : ad.ink;
    var count = lines.join('').length;
    var turn = 0;
    for (i = 0; i < lines.length; i++) {
      var line = part(word, 'ad-word-line');
      line.style.fontSize = sizes[i] + 'em';
      var each = letters(lines[i]);
      for (var j = 0; j < each.length; j++) {
        wait(part(line, 'ad-letter ad-letter-' + ad.motion.title.toLowerCase(), each[j] === ' ' ? '\u00a0' : each[j]), 0.5 + turn * Math.min(0.08, 0.9 / count));
        turn++;
      }
    }
  }

  // "R$ 9,90" com os centavos em cima. Devolve a largura, na medida da própria letra.
  function motionPrice(parent, price) {
    var pieces = price.split(',');
    var el = part(parent, 'ad-cost');
    part(el, 'ad-cost-currency', 'R$');
    part(el, 'ad-cost-whole', pieces[0]);
    part(el, 'ad-cost-cents', ',' + pieces[1]);
    return wordWidth(pieces[0]) + 0.92;
  }

  // O selo com o preço ou o texto. Sem nenhum dos dois, não tem selo.
  function motionBadge(box, ad, x, y, size) {
    if (!ad.price && !ad.badge) return;
    var dark = ad.ink !== '#ffffff';
    var how = ad.motion.badge.toLowerCase();
    var badge = place(part(box, 'ad-stamp ad-stamp-' + (how === 'pulse' ? 'fast' : how)), x, y, size, size);
    if (how === 'pulse') badge = part(badge, 'ad-stamp-beat');
    var star = part(badge, 'ad-stamp-star');
    star.innerHTML = shapeSvg('SEAL');
    star.style.color = dark ? '#d8141c' : '#ffd21a';
    var text = part(badge, 'ad-stamp-text');
    text.style.color = dark ? '#ffffff' : '#12123a';
    if (ad.price) {
      var width = motionPrice(text, ad.price);
      text.style.fontSize = Math.min(size * 0.38, size * 0.74 / width) + 'em';
    } else {
      var lines = wordLines(ad.badge, 5);
      for (var i = 0; i < lines.length; i++) part(text, '', lines[i]);
      text.style.fontSize = Math.min(size * 0.3, size * 0.7 / widest(lines)) + 'em';
    }
  }

  // Com a foto recortada, o produto fica solto e encostado embaixo. As outras ganham moldura.
  function motionPhoto(box, ad, x, y, w, h, enter, alive) {
    if (!ad.image) return;
    var framed = !ad.motion.cutout;
    var margin = framed ? 0.1 : 0;
    var el = place(part(box, enter), x + w * margin, y + h * margin, w * (1 - margin * 2), h * (1 - margin * 2));
    photo(el, 'ad-hero ' + alive + (framed ? ' ad-hero-framed' : ''), ad.image);
    return el;
  }

  // O que cai na frente é maior e mais rápido.
  function motionRain(box, ad, near) {
    if (!ad.image) return;
    var tall = ad.tallMotion;
    for (var i = 0; i < (near ? 4 : tall ? 9 : 11); i++) {
      var size = near ? tall ? 17 : 25 : 9 + i * 5 % 7;
      var seconds = near ? 3.2 : 4.6 + i * 7 % 5 * 0.5;
      var drop = place(part(box, 'ad-drop' + (tall ? ' ad-drop-tall' : '')),
        (near ? [1, 98, 9, 91][i] : (i * 37 + 5) % 100) / 100 * (tall ? 56.25 : 100) - size / 2, -26, size, size);
      last(drop, seconds);
      wait(drop, -(i * 1.7 % seconds));
      photo(drop, 'ad-drop-photo' + (i % 2 ? ' ad-drop-back' : '') + (ad.motion.cutout ? '' : ' ad-hero-framed'), ad.image);
    }
  }

  function motionBubbles(box, tall) {
    for (var i = 0; i < 12; i++) {
      var size = 3 + i * 5 % 9;
      var bubble = place(part(box, 'ad-bubble' + (tall ? ' ad-bubble-tall' : '')), (i * 41 + 4) % 100 / 100 * (tall ? 56 : 100), tall ? 100 : 57, size, size);
      last(bubble, 4 + i % 5);
      wait(bubble, -i * 0.9);
    }
  }

  // A foto na tela toda, ou em parte dela, sumindo na cor do anúncio. from e to: onde a cor começa e onde ela já cobriu tudo.
  function motionShade(el, ad, side, from, to) {
    var rgb = parseInt(ad.background.slice(1), 16);
    var color = [rgb >> 16, rgb >> 8 & 255, rgb & 255].join(',');
    part(el, 'ad-shade').style.backgroundImage = 'linear-gradient(to ' + side + ', rgba(' + color + ',0) ' + from + '%, rgb(' + color + ') ' + to + '%)';
  }

  function motionSlices(el, ad, tall) {
    var count = tall ? 5 : 8;
    for (var i = 0; i < count; i++) {
      var slice = part(el, 'ad-slice' + (i % 2 ? ' ad-slice-up' : ''));
      slice.style.left = i * 100 / count + '%';
      slice.style.width = 100 / count + 0.1 + '%';
      wait(slice, 0.5 + i * 0.08);
      photo(slice, 'ad-slice-photo', ad.image);
      slice.firstChild.style.left = -i * 100 + '%';
      slice.firstChild.style.width = count * 100 + '%';
    }
  }

  // A palavra é o recorte por onde a foto aparece. Em pé ela se repete, para encher a tela.
  function motionLetter(box, ad, x, y, w, h) {
    var lines = wordLines(ad.title, ad.tallMotion ? 6 : 9);
    if (ad.tallMotion) lines = lines.length === 1 ? [lines[0], lines[0], lines[0]] : lines.concat(lines);
    var size = Math.min(w * 0.97 / widest(lines), h / lines.length / 0.86);
    var word = part(place(part(box, 'ad-window'), x, y + (h - size * lines.length * 0.86) / 2, w), 'ad-window-word');
    word.style.backgroundImage = 'url("' + ad.image + '")';
    word.style.fontSize = size + 'em';
    for (var i = 0; i < lines.length; i++) part(word, '', lines[i]);
  }

  function motionStrip(box, ad, tall) {
    if (!ad.subtitle) return;
    var strip = part(box, 'ad-strip', ad.subtitle);
    var size = Math.min(tall ? 5 : 4.6, (tall ? 48 : 66) / (ad.subtitle.length * 0.45 + 1));
    var dark = ad.ink !== '#ffffff';
    color(strip, dark ? '#12123a' : '#ffd21a', dark ? '#ffffff' : '#12123a');
    strip.style.fontSize = size + 'em';
    strip.style.left = 4 / size + 'em';
    strip.style.bottom = (tall ? 4 : 3.4) / size + 'em';
  }

  /*
   * O anúncio animado, em um quadro de 100 por 56,25 ou, em pé, de 56,25 por 100. ad.motion vem de AdMotion.java.
   * A entrada começa meio segundo depois, quando a transição já mostrou a tela.
   */
  function drawMotion(el, source, width, height) {
    var tall = width < height;
    var ad = { tallMotion: tall, title: source.title, subtitle: source.subtitle, badge: source.badge, price: source.price, image: source.image,
      background: source.background, ink: source.ink, motion: source.motion };
    el.className += ' ad-moving';
    var effect = ad.image || ad.motion.effect === 'PRICE' ? ad.motion.effect : 'JUMP';
    if (effect === 'SLICES' || effect === 'COVER') {
      if (effect === 'SLICES') motionSlices(el, ad, tall);
      else photo(part(el, 'ad-cover' + (tall ? ' ad-cover-tall' : '')), 'ad-cover-photo', ad.image);
      if (effect === 'SLICES') motionShade(el, ad, 'bottom', tall ? 25 : 5, tall ? 72 : 82);
      else if (tall) motionShade(el, ad, 'bottom', 36, 59);
      else motionShade(el, ad, 'left', 34, 57);
    } else {
      part(el, 'ad-rays');
    }
    var box = part(el, 'ad-free-box' + (tall ? ' ad-free-tall' : ''));
    box.style.fontSize = Math.min(width / (tall ? 56.25 : 100), height / (tall ? 100 : 56.25)) + 'em';
    if (effect === 'PRICE') {
      if (tall) motionWord(box, ad, 3, 3, 50, 20);
      else motionWord(box, ad, 40, 2, 57, 15);
      var cost = tall ? place(part(box, 'ad-big-cost'), 3, 25, 50, 25) : place(part(box, 'ad-big-cost'), 40, 17, 57, 36);
      cost.style.color = ad.ink;
      var line = part(cost, 'ad-big-cost-line');
      line.style.fontSize = Math.min(tall ? 32 : 46, (tall ? 50 : 57) / motionPrice(line, ad.price || '0,00')) + 'em';
      if (tall) motionPhoto(box, ad, 5, 50, 46, 38, 'ad-jump', 'ad-alive-squash');
      else motionPhoto(box, ad, 2, 5, 38, 45, 'ad-jump', 'ad-alive-squash');
    } else if (effect === 'RAIN') {
      motionRain(box, ad);
      if (tall) motionWord(box, ad, 3, 26, 50, 32);
      else motionWord(box, ad, 10, 4, 66, 38);
      motionRain(box, ad, true);
      if (tall) motionBadge(box, ad, 14, 58, 29);
      else motionBadge(box, ad, 73, 29, 25);
    } else if (effect === 'LETTER') {
      if (tall) motionLetter(box, ad, 2, 3, 52.25, 64);
      else motionLetter(box, ad, 3, 3, 94, 38);
      if (tall) motionBadge(box, ad, 31, 66, 22);
      else motionBadge(box, ad, 75, 32, 23);
    } else if (effect === 'SLICES') {
      if (tall) motionWord(box, ad, 3, 58, 50, 29, true);
      else motionWord(box, ad, 3, 16, 94, 28, true);
      if (tall) motionBadge(box, ad, 32, 2, 23);
      else motionBadge(box, ad, 76, 1, 22);
    } else if (effect === 'COVER') {
      if (tall) motionWord(box, ad, 3, 56, 50, 31);
      else motionWord(box, ad, 3, 5, 48, 38);
      if (tall) motionBadge(box, ad, 32, 2, 23);
      else motionBadge(box, ad, 75, 31, 23);
    } else if (effect === 'CROSS') {
      for (var i = 0; i < 3; i++) {
        var wind = place(part(box, 'ad-wind'), 0, (tall ? [34, 52, 70] : [12, 30, 47])[i], tall ? 18 : 26);
        wind.style.backgroundColor = ad.ink;
        wait(wind, -i * 0.27);
      }
      if (tall) motionWord(box, ad, 2, 3, 52, 27);
      else motionWord(box, ad, 2, 2, 96, 42);
      for (i = 0; i < 2; i++) {
        var runner = tall ? motionPhoto(box, ad, i ? 5 : -8, 27, 50, 61, 'ad-cross', i ? 'ad-alive-trot' : 'ad-ghost')
          : motionPhoto(box, ad, i ? 26 : 15, 3, 48, 49, 'ad-cross', i ? 'ad-alive-trot' : 'ad-ghost');
        if (!i) wait(runner, 1);
      }
      if (tall) motionBadge(box, ad, 32, 71, 23);
      else motionBadge(box, ad, 75, 30, 24);
    } else {
      var alive = effect === 'BUBBLES' ? 'ad-alive-sway' : 'ad-alive-squash';
      if (tall) motionWord(box, ad, 2, 3, 52, 27);
      else motionWord(box, ad, 2, 2, 96, 38);
      if (tall) motionPhoto(box, ad, 3, 29, 50, 59, 'ad-jump', alive);
      else motionPhoto(box, ad, 25, 6, 50, 46, 'ad-jump', alive);
      if (effect === 'BUBBLES') motionBubbles(box, tall);
      if (tall) motionBadge(box, ad, 32, 71, 23);
      else motionBadge(box, ad, 75, 30, 24);
    }
    motionStrip(box, ad, tall);
  }

  // O risco e a sombra usam só o que navegador antigo de TV já tem.
  function drawWords(el, piece, gone) {
    var spelled = gone !== null && piece.arrive === 'LETTERS';
    var words = part(el, 'ad-piece-text' + (piece.bold ? ' ad-piece-bold' : '') + (piece.underline ? ' ad-piece-underline' : ''), piece.text);
    words.style.textShadow = shadows(piece);
    if (spelled) drawLetters(words, piece, gone);
    if (!piece.strike) return;
    // uma cópia invisível do texto, por cima, para o risco passar em cada linha
    var points = piece.strike === 'SLANTED' ? '0,66 100,36 100,45 0,75' : '0,50 100,50 100,59 0,59';
    var svg = '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100" preserveAspectRatio="none"><polygon fill="' + piece.strikeColor + '" points="' + points + '"/></svg>';
    var over = document.createElement('span');
    over.textContent = piece.text;
    over.style.backgroundImage = 'url("data:image/svg+xml,' + encodeURIComponent(svg) + '")';
    var strike = part(words, 'ad-piece-strike');
    strike.appendChild(over);
    if (spelled) strike.style.webkitAnimation = strike.style.animation = 'ad-come-fade .4s ' + (piece.arriveAt - gone + 1.2) + 's backwards';
  }

  function shadows(piece) {
    var list = [];
    var steps = piece.outline ? 16 : 0;
    for (var i = 0; i < steps; i++) {
      var turn = i / steps * 2 * Math.PI;
      list.push((Math.cos(turn) * 0.045).toFixed(3) + 'em ' + (Math.sin(turn) * 0.045).toFixed(3) + 'em 0 ' + piece.edgeColor);
    }
    for (i = 1; piece.shadow && i <= 5; i++) list.push(i * 0.02 + 'em ' + i * 0.02 + 'em 0 ' + piece.edgeColor);
    return list.join(',');
  }

  var BAND_SPEED = { SLOW: 5, NORMAL: 10, FAST: 18 }; // centésimos da tela por segundo

  // Duas metades iguais: quando a primeira sai inteira, a volta não aparece.
  function drawBand(el, piece, live) {
    if (el.className.indexOf('ad-band') < 0) el.className += ' ad-band';
    el.style.backgroundColor = piece.color;
    el.style.color = piece.ink;
    var phrases = strips(piece, live);
    el.phrases = phrases.length;
    if (!phrases.length) return;
    var size = piece.h * 0.5;
    var round = 0;
    for (var i = 0; i < phrases.length; i++) round += phrases[i].length * 0.6 + 1.6;
    var times = Math.ceil((piece.tilt || piece.crooked ? 115 + piece.h : piece.w * 1.7) / size / round) + 1;
    var track = part(el, 'ad-band-track');
    track.style.fontSize = size + 'em';
    for (var turn = 0; turn < times * 2; turn++) {
      for (i = 0; i < phrases.length; i++) {
        part(track, 'ad-band-phrase', phrases[i]);
        part(track, 'ad-band-dot');
      }
    }
    if (!piece.speed) return void (track.className += ' is-still');
    var seconds = round * times * size / BAND_SPEED[piece.speed];
    track.style.webkitAnimationDuration = track.style.animationDuration = seconds + 's';
    track.style.webkitAnimationDelay = track.style.animationDelay = -(Date.now() / 1000 % seconds) + 's';
  }

  // O quadro que troca de foto: a nova entra por cima da que estava, com o mesmo efeito que os anúncios usam.
  function drawTurn(el, piece, gone) {
    el.className += ' ad-turn';
    el.turn = { photos: piece.photos, ms: piece.photoSeconds * 1000, enter: piece.enter, now: -1, start: Date.now() - gone * 1000 };
    turnPhoto(el);
  }

  function liveNow(live, drawnAt) {
    var now = {};
    for (var key in live) now[key] = live[key];
    now.clock = live.clock + Date.now() - drawnAt;
    return now;
  }

  // O quadro com telas: cada tela é um desenho livre pequeno, com o tempo dela.
  // Na TV, a tela que ficou sem o conteúdo principal não passa.
  function drawBoard(el, piece, live, gone) {
    var drawnAt = Date.now();
    var ends = [];
    var total = 0;
    var screens = [];
    for (var i = 0; i < piece.screens.length; i++) {
      if (!live.preview && hollow(piece.screens[i].pieces, 100 * piece.h / piece.w * 100, live)) continue;
      screens.push(piece.screens[i]);
      ends.push(total += piece.screens[i].seconds * 1000);
    }
    if (!screens.length) return void (el.style.display = 'none');
    el.className += ' ad-turn';
    el.turn = { photos: screens, ends: ends, ms: total, enter: piece.enter, now: -1, start: drawnAt - gone * 1000, own: true, only: piece.only, paint: function (next, screen, inside) {
      next.style.backgroundColor = screen.background;
      figure(next, screen);
      var box = part(next, 'ad-board-box');
      box.style.fontSize = piece.w / 100 + 'em';
      drawPieces(box, screen, inside, liveNow(live, drawnAt));
    } };
    turnPhoto(el);
  }

  // Usa what em alguma peça do desenho, ou das telas dele.
  function uses(art, what) {
    for (var i = 0; i < art.pieces.length; i++) {
      var piece = art.pieces[i];
      if (piece.what === what || piece.kind === 'BAND' && piece.show && piece.show.indexOf(what) >= 0) return true;
      for (var j = 0; piece.screens && j < piece.screens.length; j++) if (uses(piece.screens[j], what)) return true;
    }
    return false;
  }

  function usesApi(art) {
    return art.pieces.some(function (piece) { return piece.api || piece.screens && piece.screens.some(usesApi); });
  }

  // As manchetes dos assuntos escolhidos, uma de cada assunto por vez. Sem escolha, todos.
  function headlines(topics, chosen) {
    var list = [];
    for (var row = 0, found = true; found; row++) {
      found = false;
      for (var i = 0; topics && i < topics.length; i++) {
        var topic = topics[i];
        if (chosen && chosen.length && chosen.indexOf(topic.id) < 0 || row >= topic.headlines.length) continue;
        found = true;
        list.push({ topic: topic.name, qr: topic.qr, title: topic.headlines[row].title, source: topic.headlines[row].source });
      }
    }
    return list;
  }

  var DAY = 86400000;

  function holiday(day, today) {
    var at = Date.parse(day.date);
    var left = Math.round((at - today) / DAY);
    var name = DAYS[new Date(at).getUTCDay()];
    var month = MONTHS[new Date(at).getUTCMonth()];
    return { format: 'HOLIDAY', name: day.name, day: new Date(at).getUTCDate(), month: month.charAt(0).toUpperCase() + month.slice(1), weekday: name,
      left: left > 1 ? 'Faltam ' + left + ' dias' : left ? 'É amanhã' : 'É hoje' };
  }

  // Frase do dia, curiosidade e hoje na história. Cada uma vem em feeds como { group, text, who } ou { year, text }.
  var SAYINGS = { PHRASE: 'phrases', TRIVIA: 'trivia', HISTORY: 'history' };

  // As loterias, com a cor de cada uma
  var GAMES = { MEGA: ['Mega-Sena', '#209869'], QUINA: ['Quina', '#4b2a9b'], LOTOFACIL: ['Lotofácil', '#930089'] };
  // Os exemplos das prévias, enquanto não chega o de verdade
  var DRAWS = [
    { game: 'MEGA', number: 9001, balls: [4, 11, 23, 37, 45, 58], rolled: true, nextPrize: 32000000 },
    { game: 'QUINA', number: 9002, balls: [8, 19, 42, 63, 77], rolled: false, nextPrize: 600000 },
    { game: 'LOTOFACIL', number: 9003, balls: [1, 2, 4, 5, 7, 9, 10, 12, 14, 15, 18, 20, 21, 23, 25], rolled: false, nextPrize: 1800000 }];
  // As faixas do índice UV, da Organização Mundial da Saúde: até onde vai, nome, cor, letra e o que fazer
  var SUNS = [[2, 'Baixo', '#1fa34a', '#ffffff', 'Pode aproveitar o dia lá fora'], [5, 'Moderado', '#ffd21a', '#12123a', 'Use protetor e procure a sombra ao meio-dia'],
    [7, 'Alto', '#ff8a00', '#12123a', 'Use protetor, chapéu e óculos escuros'], [10, 'Muito alto', '#d8141c', '#ffffff', 'Evite o sol das 10h às 16h'], [99, 'Extremo', '#7a1fd0', '#ffffff', 'Fique na sombra e reforce o protetor']];
  var UV_SAMPLE = [0, 0, 0, 0, 0, 0, 1, 2, 4, 7, 9, 11, 12, 11, 9, 7, 4, 2, 1, 0, 0, 0, 0, 0];
  var SUN_SAMPLE = { rise: 309, set: 1121 }; // em minutos do dia
  function sunLevel(value) { for (var i = 0; i < SUNS.length; i++) if (value <= SUNS[i][0]) return SUNS[i]; }
  // 32000000 vira "R$ 32 milhões", e 1850000, "R$ 1,8 milhão"
  function prize(value) {
    if (value < 1000000) return 'R$ ' + Math.floor(value / 1000) + ' mil';
    if (value >= 1000000000) return 'R$ ' + String(Math.floor(value / 100000000) / 10).replace('.', ',') + (value < 2000000000 ? ' bilhão' : ' bilhões');
    var millions = Math.floor(value / 100000) / 10;
    if (millions >= 10) millions = Math.floor(millions);
    return 'R$ ' + String(millions).replace('.', ',') + (millions < 2 ? ' milhão' : ' milhões');
  }
  function drawDay(iso, clock) {
    var at = Date.parse(iso);
    var days = Math.round((at - Math.floor(clock / DAY) * DAY) / DAY);
    var date = new Date(at);
    return days < 0 ? null : days === 0 ? 'Hoje' : days === 1 ? 'Amanhã' : days < 7 ? ['Domingo', 'Segunda', 'Terça', 'Quarta', 'Quinta', 'Sexta', 'Sábado'][date.getUTCDay()] : shortDate(iso);
  }
  function longestWord(text) {
    var words = text.split(' ');
    var most = 1;
    for (var i = 0; i < words.length; i++) most = Math.max(most, words[i].length);
    return most;
  }
  function clockOf(minutes) { return ('0' + hour(minutes)).slice(-5); }
  function shortDate(iso) { return iso.slice(8, 10) + '/' + iso.slice(5, 7); }
  function hour(minutes) { return Math.floor(minutes / 60) + ':' + ('0' + minutes % 60).slice(-2); }
  function span(minutes) { return minutes < 60 ? minutes + ' min' : Math.floor(minutes / 60) + ' h' + (minutes % 60 ? ' ' + minutes % 60 + ' min' : ''); }

  // O número escrito por uma pessoa ou por uma API: 1.234,5, R$ 1234 ou 1234.5
  function amount(words) {
    if (/[{}]/.test(words)) return null; // o campo da API ainda sem valor, na prévia
    var clean = String(words).replace(/[^\d.,-]/g, '');
    if (clean.indexOf(',') >= 0 || /^-?\d{1,3}(\.\d{3})+$/.test(clean)) clean = clean.replace(/\./g, '').replace(',', '.');
    var value = parseFloat(clean);
    return isNaN(value) ? null : value;
  }
  function written(value, money) {
    var cents = Math.round(Math.abs(value) * 100) % 100;
    var whole = String(Math.floor(Math.abs(value) + (cents ? 0 : 0.5))).replace(/\B(?=(\d{3})+$)/g, '.');
    if (cents) whole += ',' + (money || cents % 10 ? ('0' + cents).slice(-2) : cents / 10);
    return (value < 0 ? '-' : '') + (money ? 'R$ ' : '') + whole;
  }
  // Maria Fernanda Souza vira Maria S. onde o nome inteiro não cabe
  function shortName(name, most) {
    var words = name.split(' ');
    return name.length <= most || words.length < 2 ? name : words[0] + ' ' + words[words.length - 1].charAt(0) + '.';
  }
  function filledParts(line, api, live) {
    var parts = line.split('|');
    for (var i = 0; i < parts.length; i++) parts[i] = fillText(parts[i], api, live) || '';
    return parts;
  }
  // As metas, uma por linha: nome|agora|meta. A que não tem os dois números não aparece.
  function goalsOf(piece, live) {
    var lines = (piece.text || '').split('\n');
    var list = [];
    for (var i = 0; i < lines.length; i++) {
      var words = filledParts(lines[i], piece.api, live);
      var now = amount(words[1]);
      var goal = amount(words[2]);
      if (now !== null && goal > 0) list.push({ name: words[0], now: now, goal: goal, gone: Math.max(0, Math.floor(now / goal * 100 + 1e-9)) });
    }
    return list;
  }
  // O ranking: o título na primeira linha e, nas outras, nome|valor. O maior vem primeiro.
  // Com a lista de uma API, {equipe.*.nome}|{equipe.*.vendas} vale por todas as pessoas dela.
  function rankOf(piece, live) {
    var lines = (piece.text || '').split('\n');
    var list = [];
    for (var i = 1; i < lines.length; i++) {
      var many = piece.api && /\{[^{}]*\*[^{}]*\}/.test(lines[i]);
      for (var n = 0; n < (many ? 100 : 1); n++) {
        var words = filledParts(many ? lines[i].replace(/\*/g, n) : lines[i], piece.api, live);
        var value = amount(words[1]);
        if (words[0] && words[0].indexOf('{') < 0 && value !== null) list.push({ name: words[0], value: value, line: i * 100 + n });
      }
    }
    list.sort(function (a, b) { return b.value - a.value || a.line - b.line; });
    for (i = 0; i < list.length; i++) list[i].place = i && list[i].value === list[i - 1].value ? list[i - 1].place : i + 1;
    return list;
  }

  // O cardápio: o título na primeira linha e, nas outras, produto|preço|seção|descrição.
  // Com a planilha, a linha {*.nome}|{*.preco}|{*.secao}|{*.descricao} vale por todas as dela.
  function pricesOf(piece, live) {
    var rows = rowsOf(piece, live);
    var list = [];
    for (var i = 0; i < rows.length; i++) {
      var words = rows[i];
      if (words[0]) list.push({ name: words[0], price: priced(words[1] || ''), section: words[2] || '', about: words[3] || '', out: /^esgotad/i.test(words[1] || '') });
    }
    return list;
  }
  // As linhas depois do título, cada uma com os seus campos. Uma linha com * vale por todas as da lista da API.
  function rowsOf(piece, live) {
    var lines = (piece.text || '').split('\n');
    var list = [];
    for (var i = 1; i < lines.length; i++) {
      var many = piece.api && lines[i].indexOf('*') >= 0;
      for (var n = 0; n < (many ? 200 : 1); n++) {
        var words = filledParts(many ? lines[i].replace(/\*/g, n) : lines[i], piece.api, live);
        for (var j = 0; j < words.length; j++) if (words[j].indexOf('{') >= 0) words[j] = '';
        list.push(words);
      }
    }
    return list;
  }
  function priced(words) {
    var value = /^(R\$)?\s*[\d.,]+$/.test(words) ? amount(words) : null;
    if (value === null) return words;
    var cents = Math.round(value * 100);
    return written(Math.floor(cents / 100), true) + ',' + ('0' + cents % 100).slice(-2);
  }
  // Em páginas de uma ou duas colunas. O nome da seção ocupa uma linha, e volta na coluna em que ela continua.
  function pricePages(list, half) {
    var rows = half ? 12 : 7;
    var columns = [];
    var column = null;
    var section = '';
    for (var i = 0; i < list.length; i++) {
      var fresh = list[i].section !== section;
      section = list[i].section;
      var left = 1; // a seção que cabe inteira na coluna seguinte não começa nesta
      while (fresh && section && i + left < list.length && list[i + left].section === section) left++;
      if (!column || column.length + (fresh && section ? left + 1 > rows ? 2 : left + 1 : 1) > rows) {
        columns.push(column = []);
        fresh = true;
      }
      if (fresh && section) column.push({ head: section });
      column.push(list[i]);
    }
    var pages = [];
    for (i = 0; i < columns.length; i += half ? 1 : 2) pages.push(half ? [columns[i]] : columns.slice(i, i + 2));
    return pages;
  }

  // A agenda: o título na primeira linha e, nas outras, início|fim|nome|lugar|dias. Os dias são de 1, segunda, a 7, domingo, ou uma data.
  function minutesOf(words) {
    var found = /^(\d{1,2})(?:\s*[:h]\s*(\d{2})?)?(?!\d)/i.exec((words || '').replace(/^\d{4}-\d\d-\d\d[T ]/, ''));
    return found && found[1] < 24 && (found[2] || 0) < 60 ? found[1] * 60 + Number(found[2] || 0) : null;
  }
  function onDay(words, at) {
    if (!words) return true;
    var day = new Date(at);
    var iso = day.toISOString().slice(0, 10);
    if (/^\d{4}-\d\d-\d\d/.test(words)) return words.slice(0, 10) === iso;
    var date = /^(\d{1,2})\/(\d{1,2})(?:\/(\d{2,4}))?/.exec(words);
    if (date) return Number(date[1]) === day.getUTCDate() && Number(date[2]) === day.getUTCMonth() + 1 && (!date[3] || Number(date[3]) % 100 === day.getUTCFullYear() % 100);
    var today = day.getUTCDay();
    if (/^[1-7]+$/.test(words)) return words.indexOf(today || 7) >= 0;
    // "seg, qua", "segunda a sexta" ou "todo dia"
    var names = /(dom|seg|ter|qua|qui|sex|s[a\u00e1]b)[a-z\u00e7]*(?:-feira)?(\s*(?:a|\u00e0|at\u00e9|-)\s*(?=dom|seg|ter|qua|qui|sex|s[a\u00e1]b))?/gi;
    var from = -1;
    var found;
    var any = false;
    while ((found = names.exec(words))) {
      var one = ['dom', 'seg', 'ter', 'qua', 'qui', 'sex', 'sab'].indexOf(found[1].toLowerCase().replace('\u00e1', 'a'));
      any = true;
      if (one === today || from >= 0 && (today - from + 7) % 7 <= (one - from + 7) % 7) return true;
      from = found[2] ? one : -1;
    }
    return !any && /tod|di[a\u00e1]ri/i.test(words);
  }
  // As senhas, da última para a primeira: as chamadas pelo celular ou, com api, as linhas senha|guichê.
  function callsOf(piece, live) {
    if (!piece.api) return (live.feeds.tickets || []).slice(0, 5);
    var rows = rowsOf(piece, live);
    var list = [];
    for (var i = 0; i < rows.length && list.length < 5; i++) if (rows[i][0]) list.push({ number: rows[i][0], desk: rows[i][1] || '' });
    return list;
  }
  function planOf(piece, live) {
    var rows = rowsOf(piece, live);
    var today = Math.floor(live.clock / DAY) * DAY;
    var now = Math.floor((live.clock - today) / 60000);
    for (var ahead = 0; ahead < 2; ahead++) { // acabou o de hoje, já mostra o de amanhã
      var list = [];
      for (var i = 0; i < rows.length * (ahead ? 1 : 2); i++) {
        var row = rows[i % rows.length];
        var late = i >= rows.length; // o de ontem que passa da meia-noite
        if (!row[2] || !onDay(row[4] || (/^\d{4}-/.test(row[0]) ? row[0] : ''), today + (late ? -1 : ahead) * DAY)) continue;
        var from = minutesOf(row[0]);
        var to = minutesOf(row[1]);
        if (from !== null && to !== null && to <= from) to += 1440; else if (late) continue;
        if (late) {
          if (from === null) continue;
          from -= 1440;
          to -= 1440;
        }
        var item = { from: from, to: to, end: to === null ? from + 60 : to, name: row[2], place: row[3] || '' };
        if (from !== null && !ahead && item.end <= now) continue;
        item.on = from !== null && !ahead && from <= now;
        list.push(item);
      }
      list.sort(function (a, b) { return (a.from === null ? -1 : a.from) - (b.from === null ? -1 : b.from); });
      var main = 0; // no destaque, o que acontece agora ou o próximo com hora
      while (main < list.length && list[main].from === null) main++;
      for (i = 0; i < list.length; i++) if (list[i].on) { main = i; break; }
      if (main === list.length) main = 0;
      if (list.length) return { main: list.splice(main, 1)[0], next: list, ahead: ahead, now: now, day: today + ahead * DAY };
    }
    return null;
  }

  var ANSWER = 4; // os segundos da resposta na tela
  var LETTERS = [['A', '#ff8a00', '#12123a'], ['B', '#0a4fe0', '#ffffff'], ['C', '#ffd21a', '#12123a'], ['D', '#d8141c', '#ffffff']];

  // Cada uma é a pergunta, a resposta certa e as outras.
  function questionsOf(piece, feeds) {
    var show = piece.show || [];
    var list = [];
    var i;
    var own = show.indexOf('OWN') >= 0 ? (piece.text || '').split('\n') : [];
    for (i = 0; i < own.length; i++) {
      var words = own[i].split('|');
      var filled = [];
      for (var j = 0; j < words.length; j++) if (words[j].trim()) filled.push(words[j].trim());
      if (words[0].trim() && filled.length > 2) list.push(filled);
    }
    for (i = 0; feeds.quiz && i < feeds.quiz.length; i++) if (show.indexOf(feeds.quiz[i].group) >= 0) list.push([feeds.quiz[i].text].concat(feeds.quiz[i].answers));
    return list;
  }

  // A certa cai sempre na mesma letra para a mesma pergunta, mas não sempre na A.
  function quizScene(words, piece, live) {
    var right = 0;
    for (var i = 0; i < words[0].length; i++) right = (right * 7 + words[0].charCodeAt(i)) % 997;
    var answers = words.slice(2);
    right = right % (answers.length + 1);
    answers.splice(right, 0, words[1]);
    return { format: 'QUIZ', text: words[0], answers: answers, right: right, think: piece.photoSeconds - ANSWER, still: live.still };
  }

  var LEVELS = { FREE: ['Livre', '#1fa34a', '#ffffff'], SLOW: ['Lento', '#ffd21a', '#12123a'], STUCK: ['Parado', '#d8141c', '#ffffff'] };
  var ROAD_SAMPLES = [[41, 'SLOW'], [15, 'FREE'], [68, 'STUCK'], [27, 'FREE'], [52, 'SLOW']];

  // Um destino por linha: o nome que aparece e o lugar. Na TV, só os que já têm o tempo.
  function roadsOf(piece, live) {
    var lines = (piece.text || '').split('\n');
    var trips = live.feeds && live.feeds.roads && live.feeds.roads.trips;
    var list = [];
    for (var i = 0; i < lines.length; i++) {
      var at = lines[i].indexOf('|');
      var name = lines[i].slice(0, at).trim();
      var trip = live.preview ? { minutes: ROAD_SAMPLES[i % 5][0], level: ROAD_SAMPLES[i % 5][1] } : trips && trips[lines[i].slice(at + 1)];
      if (name && trip) list.push({ name: name, minutes: trip.minutes, level: trip.level });
    }
    return list;
  }

  function sayingsOf(piece, live) {
    var all = live.feeds && live.feeds[SAYINGS[piece.what]] || [];
    var show = piece.show || [];
    var list = [];
    var i;
    for (i = 0; i < all.length; i++) {
      if (piece.what === 'HISTORY' || !show.length || show.indexOf(all[i].group) >= 0) list.push({ format: piece.what, text: all[i].text, who: all[i].who, year: all[i].year, day: date(live.clock), qr: piece.what === 'HISTORY' && fitsQr(piece) && !piece.plain && live.feeds.qrs ? live.feeds.qrs.HISTORY : null });
    }
    if (piece.what === 'PHRASE' && show.indexOf('OWN') >= 0) {
      var own = (piece.text || '').split('\n');
      for (i = 0; i < own.length; i++) if (own[i].trim()) list.push({ format: 'PHRASE', text: own[i].trim() });
    }
    return list;
  }

  // Na peça pequena, o celular não lê o QR code de longe.
  function fitsQr(piece) {
    return (piece.w < piece.h * 1.15 ? Math.min(piece.w / HALF, piece.h / 80) * 17 : Math.min(piece.w / 100, piece.h / 56.25) * 20) >= 9;
  }

  // O QR code de onde ler mais, ao lado ou embaixo.
  function readMore(el, qr) {
    var more = part(el, 'ad-news-more');
    qrCode(more, 'ad-news-qr', qr);
    part(more, 'ad-news-call', 'Leia no celular');
  }

  // O que uma peça que se atualiza passa, uma cena de cada vez. Vazio quando não há o que mostrar.
  // live.lap: a volta da programação, para não repetir sempre as primeiras.
  function scenes(piece, live) {
    var feeds = live.feeds;
    var list = [];
    var i;
    if (piece.what === 'NEWS') {
      var news = headlines(feeds.topics, piece.show);
      for (i = 0; i < Math.min(piece.count, news.length); i++) {
        var chosen = news[(live.lap * piece.count + i) % news.length];
        list.push({ format: 'NEWS', news: { topic: chosen.topic, title: chosen.title, source: chosen.source, qr: fitsQr(piece) && !piece.plain ? chosen.qr : null } });
      }
    } else if (piece.what === 'BIRTHDAYS') {
      var pages = feeds.agenda && !(feeds.agenda.until <= live.clock) ? birthdayPages(feeds) : [];
      for (i = 0; i < pages.length; i++) list.push({ format: 'BIRTHDAYS', page: pages[(live.lap + i) % pages.length] });
    } else if (piece.what === 'HOLIDAYS') {
      var today = Math.floor(live.clock / DAY) * DAY;
      for (i = 0; feeds.holidays && i < feeds.holidays.length && list.length < piece.count; i++) {
        var day = feeds.holidays[i];
        var wanted = !piece.show || !piece.show.length || piece.show.indexOf(day.national ? 'HOLIDAY' : 'DATE') >= 0;
        if (wanted && Date.parse(day.date) >= today) list.push(holiday(day, today));
      }
    } else if (piece.what === 'MARKET') {
      var items = [];
      for (i = 0; feeds.market && i < feeds.market.length; i++) if (!piece.show || !piece.show.length || piece.show.indexOf(feeds.market[i].id) >= 0) items.push(feeds.market[i]);
      if (items.length) list.push({ format: 'MARKET', items: items });
    } else if (SAYINGS[piece.what]) {
      var sayings = sayingsOf(piece, live);
      var first = Math.floor(live.clock / DAY) * piece.count; // as do dia: amanhã vêm as seguintes
      for (i = 0; i < Math.min(piece.count, sayings.length); i++) list.push(sayings[(first + i) % sayings.length]);
    } else if (piece.what === 'QUIZ') {
      var asked = questionsOf(piece, feeds);
      var from = (Math.floor(live.clock / DAY) + (live.lap || 0)) * piece.count;
      for (i = 0; i < Math.min(piece.count, asked.length); i++) list.push(quizScene(asked[(from + i) % asked.length], piece, live));
      if (!list.length && live.preview) list.push(quizScene(['Escreva a sua pergunta', 'Resposta certa', 'Outra', 'Outra'], piece, live));
    } else if (piece.what === 'LOTTERY') {
      var draws = feeds.lottery || [];
      for (i = 0; i < DRAWS.length; i++) {
        var game = DRAWS[i].game;
        if (piece.show.indexOf(game) < 0) continue;
        var draw = live.preview ? DRAWS[i] : null;
        for (var d = 0; d < draws.length; d++) if (draws[d].game === game) draw = draws[d];
        if (draw) list.push({ format: 'LOTTERY', draw: draw });
      }
    } else if (piece.what === 'UV') {
      var hours = live.preview ? UV_SAMPLE : feeds.sky && feeds.sky.uv;
      if (hours) list.push({ format: 'UV', city: live.city, hours: hours, sample: live.preview });
    } else if (piece.what === 'SUN') {
      var sun = live.preview ? SUN_SAMPLE : feeds.sky && feeds.sky.sun;
      if (sun) list.push({ format: 'SUN', city: live.city, sun: sun });
    } else if (piece.what === 'GOAL') {
      var goals = goalsOf(piece, live);
      if (!goals.length && live.preview) goals.push({ name: 'Preencha a meta', now: 0, goal: 100, gone: 0 });
      if (goals.length) list.push({ format: 'GOAL', goals: goals, money: piece.show[0] === 'MONEY' });
    } else if (piece.what === 'RANKING') {
      var rank = rankOf(piece, live);
      if (!rank.length && live.preview) rank.push({ name: 'Nome', value: 0, place: 1 });
      if (rank.length) list.push({ format: 'RANKING', title: piece.text.split('\n')[0], rank: rank, money: piece.show[0] === 'MONEY' });
    } else if (piece.what === 'PRICES') {
      var prices = pricesOf(piece, live);
      if (!prices.length && live.preview) prices.push({ name: 'Produto', price: 'R$ 0,00', section: '', about: '' });
      var sheets = pricePages(prices, piece.w < piece.h * 1.15);
      for (i = 0; i < sheets.length; i++) {
        var sheet = ((live.lap || 0) + i) % sheets.length; // a cada volta começa em outra, para todas passarem
        list.push({ format: 'PRICES', title: piece.text.split('\n')[0], columns: sheets[sheet], at: sheets.length > 1 ? sheet + 1 + '/' + sheets.length : '' });
      }
    } else if (piece.what === 'MURAL') {
      var mural = feeds.mural || {};
      var sent = mural.posts || (live.preview ? [{ text: 'Parabéns, vó! 80 anos de muita alegria!', name: 'Ana e família' }, { text: 'O melhor pão de queijo do bairro.', name: 'Bruno' }] : []);
      var turn = (live.lap || 0) * piece.count;
      for (i = 0; i < Math.min(piece.count, sent.length); i++) {
        var post = sent[(turn + i) % sent.length];
        list.push({ format: 'MURAL', title: piece.text, photo: post.photo, text: post.text, name: post.name, qr: mural.qr });
      }
      // ninguém mandou nada ainda: só o convite
      if (!list.length && (mural.qr || live.preview)) list.push({ format: 'MURAL', title: piece.text, qr: mural.qr });
    } else if (piece.what === 'REVIEWS') {
      var place = (feeds.places || {})[piece.text.split('|')[0]] || (live.preview ? SAMPLE_PLACE : null);
      var opinions = [];
      // só as que a loja escolheu
      for (i = 0; place && i < place.reviews.length; i++) if (place.reviews[i].text && (place === SAMPLE_PLACE || piece.show && piece.show.indexOf(place.reviews[i].id) >= 0)) opinions.push(place.reviews[i]);
      for (i = 0; i < Math.min(piece.count, opinions.length); i++) {
        list.push({ format: 'REVIEWS', place: place, review: opinions[((live.lap || 0) * piece.count + i) % opinions.length] });
      }
      if (place && !list.length) list.push({ format: 'REVIEWS', place: place }); // só a nota e o convite
    } else if (piece.what === 'POLL') {
      var lines = piece.text.split('\n');
      var poll = feeds.poll || {};
      var choices = [];
      var votes = 0;
      for (i = 1; i < lines.length; i++) {
        if (!lines[i] && !live.preview) continue;
        var got = poll.votes ? poll.votes[lines[i]] || 0 : live.preview ? [48, 31, 27, 12, 9][i - 1] || 0 : 0;
        choices.push({ text: lines[i], votes: got });
        votes += got;
      }
      if (choices.length && (poll.qr || live.preview)) list.push({ format: 'POLL', text: lines[0], choices: choices, votes: votes, results: !!piece.show && piece.show.indexOf('RESULTS') >= 0, qr: poll.qr, color: piece.color });
    } else if (piece.what === 'TICKET') {
      var calls = callsOf(piece, live);
      if (!calls.length && live.preview) calls = [{ number: 'A047', desk: 'Guichê 3' }, { number: 'P012', desk: 'Guichê 1' }, { number: 'A046', desk: 'Guichê 2' }, { number: 'A045', desk: 'Guichê 3' }];
      if (calls.length) list.push({ format: 'TICKET', title: piece.text.split('\n')[0], calls: calls, color: piece.color });
    } else if (piece.what === 'AGENDA') {
      var plan = planOf(piece, live);
      if (!plan && live.preview) plan = { main: { from: 540, to: 600, name: 'Compromisso', place: 'Lugar' }, next: [], ahead: 1, now: 0, day: Math.floor(live.clock / DAY) * DAY + DAY };
      if (plan) list.push({ format: 'AGENDA', title: piece.text.split('\n')[0], plan: plan, color: piece.color, tall: piece.h / piece.w });
    } else if (piece.what === 'TRAFFIC') {
      var roads = roadsOf(piece, live);
      if (roads.length) list.push({ format: 'TRAFFIC', roads: roads, at: live.preview ? null : feeds.roads.at });
    } else {
      list.push({ format: piece.what, text: piece.text, until: piece.until, years: !!piece.show && piece.show[0] === 'YEARS' });
    }
    // nas prévias, a peça não some
    if (!list.length && live.preview && piece.what !== 'HOLIDAYS' && piece.what !== 'TRAFFIC' && piece.what !== 'QUIZ') list.push(SAYINGS[piece.what] ? { format: piece.what, text: piece.what === 'HISTORY' ? 'A história de hoje aparece aqui.' : 'Escreva suas frases.', day: date(live.clock) } : piece.what === 'MARKET' ? { format: 'MARKET', items: [] } : { format: piece.what, news: null, page: null });
    return list;
  }

  // Ficou sem o que mostrar: uma peça vazia ocupa a maior parte do espaço.
  function hollow(pieces, area, live) {
    if (silent(pieces, live)) return true;
    for (var i = 0; i < pieces.length; i++) {
      var piece = pieces[i];
      if (piece.w * piece.h < area * 0.6) continue;
      if (piece.kind === 'FEED' && !scenes(piece, live).length) return true;
      if (piece.kind !== 'BOARD') continue;
      var left = piece.screens.length;
      for (var j = 0; j < piece.screens.length; j++) if (hollow(piece.screens[j].pieces, 10000 * piece.h / piece.w, live)) left--;
      if (!left) return true;
    }
    return false;
  }

  // Só tem texto, e todos esperam por uma API que não responde.
  function silent(pieces, live) {
    var written = 0;
    for (var i = 0; i < pieces.length; i++) {
      var piece = pieces[i];
      if (piece.kind === 'PHOTO' || piece.kind === 'VIDEO' || piece.kind === 'FEED' || piece.kind === 'BOARD') return false;
      if (piece.kind !== 'TEXT' && piece.kind !== 'BAND') continue;
      written++;
      if (piece.kind === 'BAND' ? strips(piece, live).length : fillText(piece.text, piece.api, live) !== null) return false;
    }
    return written > 0;
  }

  // O anúncio livre tem o que mostrar agora.
  function worth(ad, clock) {
    return !hollow(ad.art.pieces, 5625, { clock: clock, feeds: ad.feeds || {}, lap: 0 });
  }

  // O que só existe como peça: bolsa, feriados e as contagens.
  var FEEDS = {
    MARKET: function (el, scene, half) {
      part(el, 'ad-data-title', 'Bolsa e moedas');
      var across = half ? 1 : scene.items.length < 4 ? scene.items.length : Math.ceil(scene.items.length / 2);
      var rows = Math.ceil(scene.items.length / across);
      var box = part(el, 'ad-data-body');
      for (var i = 0; i < scene.items.length; i++) {
        var item = scene.items[i];
        var cell = part(part(box, 'ad-quote'), 'ad-quote-box');
        cell.parentNode.style.width = 100 / across + '%';
        cell.parentNode.style.height = 100 / rows + '%';
        var words = part(cell, 'ad-quote-words');
        part(words, 'ad-quote-name', item.name);
        part(words, 'ad-quote-value', item.value);
        if (item.change) part(words, 'ad-quote-change ' + (item.change.charAt(0) === '-' ? 'is-down' : 'is-up'), arrow(item.change));
      }
    },
    HOLIDAY: function (el, scene) {
      var sheet = part(el, 'ad-sheet');
      part(sheet, 'ad-sheet-month', scene.month);
      part(sheet, 'ad-sheet-day', scene.day);
      part(sheet, 'ad-sheet-week', scene.weekday);
      var words = part(el, 'ad-sheet-words');
      part(words, 'ad-sheet-name', scene.name);
      part(words, 'ad-sheet-left', scene.left);
    },
    PHRASE: function (el, scene, half) {
      part(el, 'ad-say-mark', '\u201c');
      var box = part(el, 'ad-say');
      part(box, 'ad-say-text', scene.text).style.fontSize = sayingSize(scene.text, half, half ? 46 : 34, 8.5);
      if (scene.who) part(box, 'ad-say-who', scene.who);
    },
    TRIVIA: function (el, scene, half) {
      part(el, 'ad-say-tag', 'Você sabia?');
      part(part(el, 'ad-say is-low'), 'ad-say-text', scene.text).style.fontSize = sayingSize(scene.text, half, half ? 46 : 32, 8);
    },
    HISTORY: function (el, scene, half) {
      if (scene.qr) el.className += ' ad-more';
      part(el, 'ad-say-day', 'Hoje na história, ' + scene.day);
      var box = part(el, 'ad-say is-low');
      if (scene.year) part(box, 'ad-say-year', scene.year);
      part(box, 'ad-say-text', scene.text).style.fontSize = sayingSize(scene.text, half || scene.qr, half ? scene.qr ? 22 : 32 : 20, 6);
      part(el, 'ad-say-from', 'Fonte: Wikipédia');
      if (scene.qr) readMore(el, scene.qr);
    },
    TRAFFIC: function (el, scene, half) {
      part(el, 'ad-road-title', 'Trânsito agora');
      var box = part(el, 'ad-road');
      for (var i = 0; i < scene.roads.length; i++) {
        var road = scene.roads[i];
        var level = LEVELS[road.level];
        var row = part(box, 'ad-road-row');
        row.style.height = 100 / Math.max(scene.roads.length, 2) - 3 + '%';
        row.style.fontSize = '1em';
        color(row, level[1], level[2]);
        var parts = [part(row, 'ad-road-name', road.name), part(row, 'ad-road-time', road.minutes + ' min')];
        if (!half) parts.push(part(row, 'ad-road-state', level[0]));
        for (var j = 0; j < parts.length; j++) parts[j].style.fontSize = Math.min(5, 27 / scene.roads.length) + 'em';
      }
      part(el, 'ad-road-from', scene.at ? 'Saindo daqui, às ' + scene.at + '. Fonte: TomTom' : 'Tempos de exemplo. Fonte: TomTom');
    },
    QUIZ: function (el, scene, half) {
      el.className += ' ad-quiz' + (scene.still ? ' is-still' : '');
      part(el, 'ad-quiz-tag', 'Quiz');
      var ask = part(el, 'ad-quiz-ask');
      part(ask, 'ad-quiz-text', scene.text).style.fontSize = Math.min(half ? 6.4 : 6.2, Math.sqrt((half ? 61 * 19 : 88 * 14) / (scene.text.length * 0.72))) + 'em';
      var box = part(el, 'ad-quiz-box');
      var rows = half ? scene.answers.length : Math.ceil(scene.answers.length / 2);
      var space = half ? 47 : 28;
      var longest = 0;
      for (var i = 0; i < scene.answers.length; i++) longest = Math.max(longest, scene.answers[i].length);
      var size = Math.min(4.4, space / (longest * 0.64));
      for (i = 0; i < scene.answers.length; i++) {
        var right = i === scene.right;
        var cell = part(box, 'ad-quiz-cell');
        cell.style.width = half ? '100%' : '50%';
        cell.style.height = 100 / rows + '%';
        var row = part(cell, 'ad-quiz-answer' + (right ? ' is-right' : ''));
        var letter = part(row, 'ad-quiz-letter', LETTERS[i][0]);
        color(letter, LETTERS[i][1], LETTERS[i][2]);
        var words = part(row, 'ad-quiz-words', scene.answers[i]);
        words.style.fontSize = Math.max(2.8, size) + 'em';
        words.style.left = 9 / Math.max(2.8, size) + 'em';
        if (size < 2.8) { // em duas linhas
          words.style.width = space / 2.8 + 'em';
          words.style.whiteSpace = 'normal';
        }
        var after = [row];
        if (right) after.push(part(row, 'ad-quiz-green'), part(row, 'ad-quiz-check'));
        for (var j = 0; j < after.length; j++) after[j].style.webkitAnimationDelay = after[j].style.animationDelay = scene.think + 's';
      }
      var bar = part(part(el, 'ad-quiz-time'), 'ad-quiz-left');
      bar.style.webkitAnimationDuration = bar.style.animationDuration = scene.think + 's';
    },
    PRICES: function (el, scene, half) {
      part(el, 'ad-tab-title', scene.title).style.fontSize = fitText(scene.title, 5.4, half ? 54 : 80);
      if (scene.at) part(el, 'ad-tab-at', scene.at);
      var one = !half && scene.columns.length === 1;
      var wide = half ? 62 : one ? 91 : 43;
      var rows = half ? 7 : 5; // com pouca coisa, as linhas ficam mais altas
      for (var i = 0; i < scene.columns.length; i++) rows = Math.max(rows, scene.columns[i].length);
      var box = part(el, 'ad-tab-box');
      for (i = 0; i < scene.columns.length; i++) {
        var column = part(box, 'ad-tab-column');
        column.style.width = half || one ? '100%' : '47.3%';
        column.style.left = i * 52.7 + '%';
        for (var j = 0; j < scene.columns[i].length; j++) {
          var item = scene.columns[i][j];
          var row = part(column, item.head ? 'ad-tab-head' : 'ad-tab-row' + (item.out ? ' is-out' : ''));
          row.style.height = 100 / rows + '%';
          if (item.head) {
            part(row, 'ad-tab-section', item.head).style.fontSize = fitText(item.head, 3.2, wide);
            continue;
          }
          var size = Math.min(one ? 4.4 : half ? 3.6 : 3.3, wide / ((item.name.length + item.price.length + 2) * 0.56));
          var both = part(row, 'ad-tab-both');
          var line = part(both, 'ad-tab-line');
          line.style.fontSize = size + 'em';
          part(line, 'ad-tab-name', item.name);
          part(line, 'ad-tab-dots');
          part(line, 'ad-tab-value', item.price);
          if (item.about) part(both, 'ad-tab-about', item.about).style.fontSize = Math.min(2.1, wide / (item.about.length * 0.52)) + 'em';
        }
      }
    },
    MURAL: function (el, scene, half) {
      var alone = !scene.photo && !scene.text;
      el.className += ' ad-mural' + (half ? ' is-tall' : '') + (alone ? ' is-invite' : scene.photo ? '' : ' is-words');
      if (scene.photo) photo(part(el, 'ad-mural-frame'), 'ad-mural-photo', scene.photo);
      if (scene.text || scene.name) {
        var box = part(part(el, 'ad-mural-said'), 'ad-mural-words');
        var wide = half ? 60 : scene.photo ? 35 : 88;
        var tall = scene.photo ? half ? 13 : 22 : half ? 42 : 19;
        if (scene.text) part(box, 'ad-mural-text', scene.text).style.fontSize = Math.min(scene.photo ? 4.6 : 8, Math.sqrt(wide * tall / (scene.text.length * 0.74)), wide / (longestWord(scene.text) * 0.62)) + 'em';
        if (scene.name) part(box, 'ad-mural-name', scene.name).style.fontSize = fitText(scene.name, scene.photo ? 3 : 4, wide);
      }
      var invite = part(el, 'ad-mural-invite');
      qrCode(invite, 'ad-mural-qr', scene.qr);
      var room = alone ? half ? 60 : 50 : half ? 40 : scene.photo ? 19 : 60;
      var high = alone ? 24 : 9;
      part(part(invite, 'ad-mural-ask'), '', scene.title).style.fontSize = Math.min(alone ? 8 : 3.2, Math.sqrt(room * high / ((scene.title.length || 1) * 0.72)), room / (longestWord(scene.title) * 0.62)) + 'em';
    },
    // O Google pede o autor junto, o nome Google Maps e como as avaliações foram escolhidas.
    REVIEWS: function (el, scene, half) {
      var place = scene.place;
      var review = scene.review;
      el.className += ' ad-review' + (half ? ' is-tall' : '') + (place.qr ? '' : ' no-qr') + (review ? '' : ' is-asking');
      var side = part(el, 'ad-review-side');
      part(side, 'ad-review-score', place.score.toFixed(1).replace('.', ','));
      var sum = part(side, 'ad-review-sum');
      stars(sum, place.score);
      if (place.total) part(sum, 'ad-review-total', String(place.total).replace(/\B(?=(\d{3})+$)/g, '.') + (place.total === 1 ? ' avaliação' : ' avaliações'));
      part(sum, 'ad-review-total', 'Google Maps').setAttribute('translate', 'no');
      if (place.qr) {
        var ask = part(el, 'ad-review-ask');
        qrCode(ask, 'ad-review-qr', place.qr);
        part(ask, 'ad-review-call', 'Avalie a gente');
      }
      if (!review) return;
      var card = part(el, 'ad-review-card');
      var words = part(card, 'ad-review-words');
      stars(words, review.stars);
      var text = review.text.length > 240 ? review.text.slice(0, 240).replace(/\s+\S*$/, '') + '…' : review.text;
      var wide = half ? 54 : 48;
      var tall = half ? place.qr ? 34 : 50 : 19;
      part(words, 'ad-review-text', text).style.fontSize = Math.min(half ? 6 : 4.6, Math.sqrt(wide * tall / (text.length * 0.74)), wide / (longestWord(text) * 0.62)) + 'em';
      var who = part(card, 'ad-review-who');
      var face = part(who, 'ad-review-face', review.photo ? '' : review.name.charAt(0));
      if (review.photo) face.style.backgroundImage = 'url("' + review.photo + '")';
      part(who, 'ad-review-name', review.name).style.fontSize = fitText(review.name, 2.8, half ? 45 : 39);
      part(who, 'ad-review-when', review.when + ' · escolhida pela loja');
    },
    // Sem o resultado, só as respostas, com a letra de cada uma.
    POLL: function (el, scene, half) {
      var most = 0;
      if (half) el.className += ' is-tall';
      part(part(el, 'ad-poll-ask'), 'ad-poll-text', scene.text).style.fontSize = Math.min(6, Math.sqrt((half ? 61 * 15 : 58 * 14) / ((scene.text.length || 1) * 0.72)), (half ? 61 : 58) / (longestWord(scene.text) * 0.62)) + 'em';
      var box = part(el, 'ad-poll-box');
      for (var i = 0; i < scene.choices.length; i++) most = Math.max(most, scene.choices[i].votes);
      for (i = 0; i < scene.choices.length; i++) {
        var choice = scene.choices[i];
        var first = most > 0 && choice.votes === most;
        var row = part(box, 'ad-poll-row' + (scene.results ? '' : ' is-plain') + (first ? ' is-first' : ''));
        row.style.height = 100 / Math.max(4, scene.choices.length) + '%';
        if (!scene.results) color(part(row, 'ad-poll-letter', 'ABCDE'.charAt(i)), ink(scene.color), ink(ink(scene.color)));
        part(part(row, 'ad-poll-name'), '', choice.text).style.fontSize = fitText(choice.text || ' ', half ? scene.results ? 3.8 : 4.8 : scene.results ? 3.2 : 4, scene.results ? 47 : 49);
        if (!scene.results) continue;
        part(row, 'ad-poll-share', (scene.votes ? Math.round(choice.votes * 100 / scene.votes) : 0) + '%');
        var bar = part(part(row, 'ad-poll-bar'), 'ad-poll-fill');
        bar.style.width = (scene.votes ? choice.votes * 100 / scene.votes : 0) + '%';
        bar.style.backgroundColor = ink(scene.color) !== '#ffffff' ? '#12123a' : first ? '#ffd21a' : '#ffffff';
      }
      var side = part(el, 'ad-poll-side');
      qrCode(side, 'ad-poll-qr', scene.qr);
      var words = part(side, 'ad-poll-words');
      part(words, 'ad-poll-call', 'Vote pelo celular');
      if (scene.results && scene.votes) part(words, 'ad-poll-votes', scene.votes === 1 ? '1 voto' : scene.votes + ' votos');
    },
    TICKET: function (el, scene, half) {
      var now = scene.calls[0];
      var last = scene.calls.slice(1, half ? 5 : 5);
      if (half) el.className += ' is-tall';
      if (!last.length) el.className += ' is-alone';
      part(el, 'ad-call-title', scene.title).style.fontSize = fitText(scene.title, 5.4, half ? 62 : 90);
      var card = part(el, 'ad-call-card');
      if (/^#ff[cd]/i.test(scene.color)) card.style.background = '#ffffff';
      var words = part(card, 'ad-call-words');
      var room = half || last.length ? 52 : 84;
      part(words, 'ad-call-number', now.number).style.fontSize = Math.min(half || last.length ? 20 : 24, room / (now.number.length * 0.64)) + 'em';
      if (now.desk) part(words, 'ad-call-desk', now.desk).style.fontSize = fitText(now.desk, 7, room);
      if (!last.length) return;
      var box = part(el, 'ad-call-last');
      part(box, 'ad-call-head', 'Últimas');
      var list = part(box, 'ad-call-list');
      for (var i = 0; i < last.length; i++) {
        var row = part(list, 'ad-call-row');
        part(row, 'ad-call-old', last[i].number).style.fontSize = fitText(last[i].number, 4.6, half ? 28 : 15);
        if (last[i].desk) part(row, 'ad-call-where', last[i].desk).style.fontSize = fitText(last[i].desk, 2.6, half ? 26 : 13);
      }
    },
    AGENDA: function (el, scene, half) {
      var plan = scene.plan;
      var main = plan.main;
      if (half) el.className += ' is-tall';
      if (!plan.next.length) el.className += ' is-alone';
      var when = (plan.ahead ? 'Amanhã, ' : '') + day(plan.day).split('-')[0] + ', ' + date(plan.day);
      if (plan.ahead) when = when.replace(/, (.)/, function (all, first) { return ', ' + first.toLowerCase(); });
      part(el, 'ad-plan-title', scene.title).style.fontSize = fitText(scene.title, 5.4, half ? 62 : 46);
      part(el, 'ad-plan-day', when);
      var card = part(el, 'ad-plan-card');
      if (/^#ff[cd]/i.test(scene.color)) card.style.background = '#ffffff';
      part(card, 'ad-plan-tag', main.from === null ? 'O dia todo' : main.on ? 'Agora' : plan.ahead ? 'Começa com' : 'A seguir');
      var wide = half ? 55 : plan.next.length ? 38 : 82;
      var words = part(card, 'ad-plan-words');
      if (main.from !== null) part(words, 'ad-plan-hour', clockOf((main.from + 1440) % 1440) + (main.to === null ? '' : ' às ' + clockOf(main.to % 1440)));
      part(words, 'ad-plan-name', main.name).style.fontSize = Math.max(3.4, Math.min(half ? 5.6 : plan.next.length ? 6 : 8, Math.sqrt(wide * 13 / (main.name.length * 0.66)), wide / (longestWord(main.name) * 0.62))) + 'em';
      if (main.place) part(words, 'ad-plan-place', main.place).style.fontSize = fitText(main.place, 3.2, wide);
      if (main.from !== null && !plan.ahead) {
        var left = main.on ? main.end - plan.now : main.from - plan.now;
        if (main.on && main.to !== null) {
          part(card, 'ad-plan-left', 'Termina em ' + span(left));
          part(part(card, 'ad-plan-bar'), 'ad-plan-gone').style.width = Math.max(3, 100 * (plan.now - main.from) / (main.end - main.from)) + '%';
        } else if (!main.on) part(card, 'ad-plan-left is-low', 'Começa em ' + span(left));
      }
      var box = part(el, 'ad-plan-list');
      var most = Math.min(half ? Math.max(1, Math.floor((71.43 * scene.tall - 60) / 8.5)) : 5, plan.next.length, 6);
      for (var i = 0; i < most; i++) {
        var item = plan.next[i];
        var row = part(box, 'ad-plan-row');
        row.style.height = 100 / Math.max(half && scene.tall < 1.5 ? most : half ? 5 : 4, most) + '%';
        part(row, 'ad-plan-time' + (item.from === null || item.on ? ' is-word' : ''), item.on ? 'Agora' : item.from === null ? 'Dia todo' : clockOf(item.from));
        var both = part(row, 'ad-plan-both');
        var what = part(both, 'ad-plan-what', item.name);
        var room = half ? 48 : 31;
        what.style.fontSize = Math.max(most > 4 && !half ? 2.2 : 2.6, Math.min(3.3, room / (item.name.length * 0.6))) + 'em';
        if (item.name.length * 0.58 * parseFloat(what.style.fontSize) > room) what.className += ' is-long';
        if (item.place) part(both, 'ad-plan-where', item.place).style.fontSize = fitText(item.place, 2.3, half ? 48 : 31);
      }
    },
    GOAL: function (el, scene, half) {
      var one = scene.goals.length === 1;
      var money = scene.money;
      if (!one) part(el, 'ad-goal-title', 'Nossas metas');
      var box = part(el, one ? 'ad-goal-one' : 'ad-goal-box');
      for (var i = 0; i < scene.goals.length; i++) {
        var goal = scene.goals[i];
        var done = goal.now >= goal.goal;
        var row = part(box, 'ad-goal' + (done ? ' is-done' : ''));
        if (!one) row.style.height = 100 / scene.goals.length + '%';
        part(row, 'ad-goal-name', goal.name).style.fontSize = fitText(goal.name, one ? 5.6 : half ? 4.4 : 4, one ? half ? 60 : 88 : half ? 42 : 60);
        part(row, 'ad-goal-gone', goal.gone + '%');
        var bar = part(part(row, 'ad-goal-bar'), 'ad-goal-now');
        bar.style.width = Math.max(4, Math.min(100, goal.gone)) + '%';
        var now = written(goal.now, money) + ' de ' + written(goal.goal, money);
        var words = part(row, 'ad-goal-words', now);
        words.style.fontSize = fitText(now, one ? 4 : 2.8, half ? 60 : 50);
        if (one && !half) words.style.bottom = 6 / parseFloat(words.style.fontSize) + 'em';
        if (!one) continue;
        var left = done ? 'Meta batida!' : (money || goal.goal - goal.now !== 1 ? 'Faltam ' : 'Falta ') + written(goal.goal - goal.now, money);
        part(row, 'ad-goal-left', left);
        if (done) for (var c = 0; c < 26; c++) {
          var bit = part(el, 'ad-goal-bit');
          bit.style.left = (c * 37 + 5) % 100 + '%';
          bit.style.backgroundColor = ['#ffd21a', '#ffffff', '#ff8a00', '#2ecc71', '#4db5ff'][c % 5];
          bit.style.webkitAnimationDelay = bit.style.animationDelay = -(c * 0.7 % 4) + 's';
        }
      }
    },
    RANKING: function (el, scene, half) {
      var rank = scene.rank;
      var rest = rank.slice(3, 8);
      part(el, 'ad-rank-title', scene.title).style.fontSize = fitText(scene.title, 5.4, half ? 60 : 88);
      var stand = part(el, 'ad-rank-stand' + (rest.length ? '' : ' is-alone'));
      var wide = half ? 20 : rest.length ? 16.5 : 27;
      var look = [['#ffd21a', 100], ['#ffffff', 74], ['#ff8a00', 53]];
      var order = [1, 0, 2];
      for (var i = 0; i < 3; i++) {
        var first = rank[order[i]];
        if (!first) continue;
        var step = part(stand, 'ad-rank-step');
        step.style.left = i * (wide + 1) + 'em';
        step.style.width = wide + 'em';
        step.style.height = look[Math.min(first.place, 3) - 1][1] + '%';
        step.style.backgroundColor = look[Math.min(first.place, 3) - 1][0];
        step.style.webkitAnimationDelay = step.style.animationDelay = [0.5, 0.25, 0][order[i]] + 's';
        part(step, 'ad-rank-place', first.place + 'º');
        var called = shortName(first.name, Math.floor(wide / 1.7));
        part(step, 'ad-rank-name', called).style.fontSize = fitText(called, half ? 4.2 : 3.8, wide + 0.5);
        var value = written(first.value, scene.money);
        part(step, 'ad-rank-value', value).style.fontSize = fitText(value, 3.4, wide - 1.5);
      }
      stand.style.width = 3 * wide + 2 + 'em';
      if (!rest.length) stand.style.marginLeft = -(3 * wide + 2) / 2 + 'em';
      if (!rest.length) return;
      var box = part(el, 'ad-rank-rest');
      for (i = 0; i < rest.length; i++) {
        var row = part(box, 'ad-rank-row');
        row.style.height = 100 / Math.max(rest.length, 3) - 2.5 + '%';
        var last = written(rest[i].value, scene.money);
        var room = (half ? 60 : 33) - 6;
        var who = shortName(rest[i].name, Math.floor(room / 1.7) - last.length);
        var size = Math.min(3.4, room / ((who.length + last.length + 1) * 0.6));
        part(row, 'ad-rank-n', rest[i].place + 'º').style.fontSize = '3em';
        var name = part(row, 'ad-rank-who', who);
        name.style.fontSize = size + 'em';
        name.style.left = 7 / size + 'em';
        part(row, 'ad-rank-got', last).style.fontSize = size + 'em';
      }
    },
    LOTTERY: function (el, scene, half, clock) {
      var draw = scene.draw;
      var game = GAMES[draw.game];
      var many = draw.balls.length > 6;
      part(el, 'ad-draw-name', game[0]);
      part(el, 'ad-draw-number', 'Concurso ' + draw.number + (draw.date ? ', ' + shortDate(draw.date) : ''));
      var box = part(part(el, 'ad-draw-box'), 'ad-draw-balls');
      var across = half ? many ? 5 : 3 : many ? 8 : draw.balls.length;
      var size = (half ? 62 : 90) / across;
      size = Math.min(size, many ? 11 : half ? 19 : 14.5);
      box.style.width = across * size + 'em';
      for (var i = 0; i < draw.balls.length; i++) {
        var cell = part(box, 'ad-draw-cell');
        cell.style.width = cell.style.height = size + 'em';
        var ball = part(cell, 'ad-draw-ball', ('0' + draw.balls[i]).slice(-2));
        ball.style.fontSize = size * 0.46 + 'em';
        ball.style.color = game[1];
        ball.style.webkitAnimationDelay = ball.style.animationDelay = i * (many ? 0.08 : 0.18) + 's';
      }
      part(el, 'ad-draw-from', (draw.date ? '' : 'Resultado de exemplo. ') + 'Fonte: Loterias Caixa');
      var when = draw.date ? draw.nextDate && drawDay(draw.nextDate, clock) : 'Amanhã';
      if (!when || !draw.nextPrize) return;
      var next = part(el, 'ad-draw-next');
      part(next, 'ad-draw-rolled', draw.rolled ? 'Acumulou!' : 'Próximo');
      part(next, 'ad-draw-prize', prize(draw.nextPrize));
      part(next, 'ad-draw-when', when);
    },
    UV: function (el, scene, half, clock) {
      var now = new Date(clock).getUTCHours();
      var value = scene.hours[now];
      var level = sunLevel(value);
      var top = Math.max.apply(null, scene.hours);
      part(el, 'ad-uv-title', 'Índice UV agora');
      part(el, 'ad-uv-city', scene.city).style.fontSize = fitText(scene.city, 3.2, half ? 58 : 42);
      var badge = part(el, 'ad-uv-now');
      color(badge, level[2], level[3]);
      part(badge, 'ad-uv-value', String(value));
      part(badge, 'ad-uv-level', level[1]);
      part(el, 'ad-uv-tip', now < 6 ? 'O máximo de hoje será ' + top : now > 18 ? 'O máximo de hoje foi ' + top : level[4]);
      var bars = part(el, 'ad-uv-hours');
      for (var i = 6; i <= 18; i++) {
        var slot = part(bars, 'ad-uv-slot');
        var bar = part(slot, 'ad-uv-bar' + (i === now ? ' is-now' : ''));
        bar.style.height = 6 + 74 * scene.hours[i] / Math.max(top, 11) + '%';
        bar.style.backgroundColor = sunLevel(scene.hours[i])[2];
        if (i % 3 === 0) part(slot, 'ad-uv-hour', i + 'h');
      }
      part(el, 'ad-uv-from', (scene.sample ? 'Valores de exemplo. ' : '') + 'Fonte: currentuvindex.com');
    },
    SUN: function (el, scene, half, clock) {
      var width = half ? 60 : 84;
      var height = half ? 26 : 27;
      part(el, 'ad-sun-title', scene.city).style.fontSize = fitText(scene.city, half ? 5.6 : 4.4, half ? 60 : 88);
      var box = part(el, 'ad-sun-sky');
      box.style.width = width + 'em';
      box.style.height = height + 'em';
      box.style.marginLeft = -width / 2 + 'em';
      var arc = 'M0 ' + height + 'Q' + width / 2 + ' ' + -height + ' ' + width + ' ' + height;
      box.innerHTML = '<svg viewBox="0 0 ' + width + ' ' + height + '" aria-hidden="true"><path d="' + arc + 'z" fill="#fff" fill-opacity=".14"/><path d="' + arc + '" fill="none" stroke="#fff" stroke-opacity=".75" stroke-width=".5" stroke-dasharray="1.4 1.2"/></svg>';
      var sun = part(box, 'ad-sun-dot');
      part(el, 'ad-sun-line');
      var rise = part(el, 'ad-sun-side is-rise');
      part(rise, 'ad-sun-hour', hour(scene.sun.rise));
      part(rise, 'ad-sun-label', 'Nascer do sol');
      var set = part(el, 'ad-sun-side is-set');
      part(set, 'ad-sun-hour', hour(scene.sun.set));
      part(set, 'ad-sun-label', 'Pôr do sol');
      var left = part(el, 'ad-sun-left ad-ticks');
      left.tick = function (at) {
        var minute = Math.floor(at / 60000) % 1440;
        var day = minute >= scene.sun.rise && minute < scene.sun.set;
        var gone = Math.min(1, Math.max(0, (minute - scene.sun.rise) / (scene.sun.set - scene.sun.rise)));
        var text = day ? 'Faltam ' + span(scene.sun.set - minute) + ' para o pôr do sol' : 'O sol nasce em ' + span((scene.sun.rise - minute + 1440) % 1440);
        if (left.textContent !== text) left.textContent = text;
        sun.style.left = gone * width + 'em';
        sun.style.top = height * (1 - 4 * gone * (1 - gone)) + 'em';
        sun.style.display = day ? '' : 'none';
      };
      left.tick(clock);
    },
    COUNTDOWN: function (el, scene, half, clock) {
      count(el, scene, half, clock);
    },
    COUNTER: function (el, scene, half, clock) {
      count(el, scene, half, clock);
    }
  };

  // A maior letra em que a frase cabe no espaço dela.
  function sayingSize(text, half, height, max) {
    return Math.min(max, Math.sqrt((half ? 61 : 88) * height / (text.length * 0.72))) + 'em';
  }

  // Quanto falta, ou há quanto tempo. Quem acerta a cada segundo é o tick.
  function count(el, scene, half, clock) {
    var box = part(el, 'ad-count');
    var label = scene.text || '';
    var down = scene.format === 'COUNTDOWN';
    var fitLabel = function () { if (label) part(box, 'ad-count-label', label).style.fontSize = Math.max(label.length > 24 ? 3.6 : 0, parseFloat(fitText(label, 7, half ? 62 : 88))) + 'em'; };
    if (down) fitLabel();
    var number = part(box, 'ad-count-now');
    number.setAttribute('data-until', Date.parse(scene.until + (down ? 'Z' : '')));
    number.setAttribute('data-kind', down ? 'DOWN' : scene.years ? 'YEARS' : 'DAYS');
    number.setAttribute('data-width', half ? 62 : 88);
    if (!down) fitLabel();
    counting(number, clock);
  }

  function counting(el, clock) {
    var until = Number(el.getAttribute('data-until'));
    var kind = el.getAttribute('data-kind');
    var text;
    if (kind === 'DOWN') {
      var seconds = Math.ceil((until - clock) / 1000);
      var days = Math.floor(seconds / 86400);
      text = seconds <= 0 ? 'É agora!' : days ? days + (days > 1 ? ' dias' : ' dia')
        : two(Math.floor(seconds / 3600)) + ':' + two(Math.floor(seconds / 60) % 60) + ':' + two(seconds % 60);
    } else if (kind === 'YEARS') {
      var from = new Date(until);
      var now = new Date(clock);
      var before = now.getUTCMonth() * 100 + now.getUTCDate() < from.getUTCMonth() * 100 + from.getUTCDate();
      var years = Math.max(0, now.getUTCFullYear() - from.getUTCFullYear() - (before ? 1 : 0));
      text = years + (years === 1 ? ' ano' : ' anos');
    } else {
      var gone = Math.max(0, Math.floor((clock - until) / DAY));
      text = gone + (gone === 1 ? ' dia' : ' dias');
    }
    if (el.textContent === text) return;
    el.textContent = text;
    el.style.fontSize = fitText(text, 24, Number(el.getAttribute('data-width')));
  }

  function drawData(scene, ad, half, clock) {
    var el = document.createElement('div');
    el.className = 'ad ad-data' + (half ? ' ad-half' : '');
    color(el, ad.background, ad.ink);
    figure(el, ad);
    FEEDS[scene.format](el, scene, half, clock);
    return el;
  }

  // veil: a cor do fundo deixa ver a imagem ou o vídeo de trás. É quanto ela cobre, de 0,1 a 0,9.
  function veiled(hex, much) {
    return 'rgba(' + parseInt(hex.slice(1, 3), 16) + ',' + parseInt(hex.slice(3, 5), 16) + ',' + parseInt(hex.slice(5, 7), 16) + ',' + much + ')';
  }

  // Notícias, aniversariantes ou hora dentro do desenho livre, com o mesmo desenho de quando ocupam a tela toda.
  function drawFeed(el, piece, live, gone) {
    if (piece.what === 'QR') { // sempre escuro no branco, para a câmera ler
      el.style.backgroundColor = piece.color;
      return qrCode(el, 'ad-piece-qr', live.feeds.qrs && live.feeds.qrs[piece.text]);
    }
    var list = scenes(piece, live);
    var drawnAt = Date.now();
    if (piece.api || piece.what === 'TICKET' || piece.what === 'POLL') {
      var last = JSON.stringify(list);
      el.className += ' ad-fed';
      el.refresh = function () {
        var fresh = scenes(piece, liveNow(live, drawnAt));
        if (JSON.stringify(fresh) === last) return;
        last = JSON.stringify(fresh);
        el.innerHTML = '';
        el.className = el.className.replace(' ad-turn', '').replace(' ad-again', '') + ' ad-again'; // sem repetir a entrada
        el.style.display = '';
        show(fresh);
      };
    }
    show(list);

    function show(list) {
      if (!list.length) return void (el.style.display = 'none');
      var half = piece.w < piece.h * 1.15;
      var size = half ? Math.min(piece.w / HALF, piece.h / 80) : Math.min(piece.w / 100, piece.h / 56.25);
      el.className += ' ad-turn' + (piece.veil ? ' ad-clear' : '');
      el.style.backgroundColor = piece.veil ? veiled(piece.color, piece.veil) : piece.color;
      el.turn = { photos: list, ms: piece.photoSeconds * 1000, enter: piece.enter, now: -1, start: drawnAt - gone * 1000, own: true, clear: !!piece.veil, paint: function (next, scene) {
        var ad = {};
        for (var key in scene) ad[key] = scene[key];
        ad.background = piece.color;
        ad.ink = ink(piece.color);
        if (piece.veil) ad.figure = 'PLAIN';
        else if (piece.figure) ad.figure = piece.figure;
        var small = next.appendChild(FEEDS[scene.format] ? drawData(scene, ad, half, liveNow(live, drawnAt).clock) : draw(ad, liveNow(live, drawnAt), half ? 'ad-half' : ''));
        small.className += ' ad-feed';
        small.style.fontSize = size + 'em';
        if (piece.veil) small.style.backgroundColor = 'transparent';
      } };
      turnPhoto(el);
    }
  }

  function turnPhoto(el) {
    var turn = el.turn;
    var gone = Math.max(0, Date.now() - turn.start);
    var now = turn.photos.length > 1 ? Math.floor(gone / turn.ms) % turn.photos.length : 0;
    if (turn.ends) for (now = 0; gone % turn.ms >= turn.ends[now];) now++;
    if (turn.only >= 0) now = turn.only;
    if (now === turn.now) return;
    var first = turn.now < 0;
    turn.now = now;
    var old = el.lastChild;
    var next = part(el, 'ad-turn-photo' + (first ? '' : ' ad-enter-' + turn.enter.toLowerCase()));
    if (turn.paint) turn.paint(next, turn.photos[now], turn.ends ? (gone % turn.ms - (now ? turn.ends[now - 1] : 0)) / 1000 : 0);
    else next.style.backgroundImage = 'url("' + turn.photos[now] + '")';
    if (old) setTimeout(function () { if (old.parentNode) old.parentNode.removeChild(old); }, turn.clear || turn.enter === 'NONE' ? 0 : 850);
  }

  setInterval(function () {
    var all = document.querySelectorAll('.ad-turn');
    for (var i = 0; i < all.length; i++) turnPhoto(all[i]);
  }, 100);

  // A faixa de lado a lado cresce ao inclinar, para as pontas não aparecerem.
  function drawnWidth(piece, tall) {
    var screen = tall ? 56.25 : 100;
    var turn = Math.max(Math.abs(piece.tilt || 0), Math.abs((piece.tilt || 0) + (piece.crooked || 0))) * Math.PI / 180;
    if (piece.kind !== 'BAND' || !turn || piece.w < screen * 0.98) return piece.w;
    return Math.min(115 + piece.h, (piece.w + piece.h * Math.sin(turn)) / Math.max(0.01, Math.cos(turn)));
  }

  function placePiece(el, piece) {
    var spot = el.parentNode.parentNode;
    var width = drawnWidth(piece, spot.parentNode.parentNode.className.indexOf('ad-free-tall') >= 0);
    spot.piece = piece;
    spot.style.left = piece.x - (width - piece.w) / 2 + 'em';
    spot.style.top = piece.y + 'em';
    spot.style.width = width + 'em';
    spot.style.webkitTransform = spot.style.transform = piece.tilt ? 'rotate(' + piece.tilt + 'deg)' : '';
    if (piece.kind === 'TEXT') {
      el.firstChild.style.fontSize = piece.size + 'em';
      el.style.color = piece.color;
      el.style.textAlign = piece.align.toLowerCase();
    } else {
      el.style.height = piece.h + 'em';
      el.style.borderRadius = piece.round + 'em';
    }
  }

  // Em tela que não é 16:9, ou ao lado da coluna, sobra espaço em volta do desenho livre.
  // O que vai de uma borda à outra dele estica até a borda da tela. root já está na página.
  function fill(root) {
    var boxes = root.querySelectorAll('.ad-free-box');
    for (var i = 0; i < boxes.length; i++) {
      var box = boxes[i];
      var unit = parseFloat(window.getComputedStyle(box).fontSize);
      if (!unit || !box.offsetWidth) continue;
      var wide = box.offsetWidth / unit;
      var high = box.offsetHeight / unit;
      var beside = Math.max(0, (box.parentNode.offsetWidth / unit - wide) / 2);
      var above = Math.max(0, (box.parentNode.offsetHeight / unit - high) / 2);
      for (var j = 0; j < box.children.length; j++) {
        var spot = box.children[j].firstChild;
        var piece = spot && spot.piece;
        if (!piece || piece.tilt || piece.crooked || !/^(BOX|PHOTO|FEED|BAND|VIDEO)$/.test(piece.kind)) continue;
        var el = spot.querySelector('.ad-piece');
        if (piece.x < 0.2 && piece.x + piece.w > wide - 0.2) {
          spot.style.left = piece.x - beside + 'em';
          spot.style.width = piece.w + 2 * beside + 'em';
        }
        if (piece.kind !== 'BAND' && piece.y < 0.2 && piece.y + piece.h > high - 0.2) {
          spot.style.top = piece.y - above + 'em';
          el.style.height = piece.h + 2 * above + 'em';
        }
      }
    }
  }

  function forecast(parent, days, max) {
    max = Math.min(max, days.length);
    for (var i = 0; i < max; i++) {
      var box = part(parent, 'ad-day');
      box.style.width = 100 / max + '%';
      icon(box, 'ad-day-icon', days[i].icon);
      part(box, 'ad-day-name', days[i].day);
      part(box, 'ad-day-high', days[i].high + '°');
      part(box, 'ad-day-low', days[i].low + '°');
    }
  }

  // O que precisa estar carregado antes de o anúncio entrar.
  function images(ad) {
    var list = ad.image && / (TEXT|PRICE|IMAGE|PHOTO|FLASH|MOTION|STAGE) /.test(' ' + ad.format + ' ') ? [ad.image] : [];
    for (var i = 0; ad.items && i < ad.items.length; i++) if (ad.items[i].image) list.push(ad.items[i].image);
    return ad.art ? list.concat(photosOf(ad.art.pieces)) : list;
  }

  function photosOf(pieces) {
    var list = [];
    for (var i = 0; i < pieces.length; i++) {
      if (pieces[i].photo) list = list.concat(pieces[i].photos || [pieces[i].photo]);
      for (var j = 0; pieces[i].screens && j < pieces[i].screens.length; j++) list = list.concat(photosOf(pieces[i].screens[j].pieces));
    }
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

  // clock é a hora do local em milissegundos, para ler como UTC
  function time(clock) {
    var now = new Date(clock);
    return two(now.getUTCHours()) + ':' + two(now.getUTCMinutes());
  }

  function day(clock) { return DAYS[new Date(clock).getUTCDay()]; }

  function date(clock) {
    var now = new Date(clock);
    return now.getUTCDate() + ' de ' + MONTHS[now.getUTCMonth()];
  }

  function icon(parent, className, name) {
    part(parent, className).innerHTML = '<svg viewBox="0 0 100 100" aria-hidden="true">' + (ICONS[name] || CLOUD) + '</svg>';
  }

  // Um anúncio, um ao lado da coluna ou dois lado a lado. O slide inteiro entra com a transição.
  function slide(ads, live, hasColumn, hasFooter) {
    var el = document.createElement('div');
    el.className = 'ad-slide' + (hasFooter ? ' ad-slide-short' : '');
    for (var i = 0; i < ads.length; i++) {
      var cell = part(el, 'ad-cell' + (ads.length > 1 ? ' ad-cell-half' : hasColumn ? ' ad-cell-main' : ''));
      cell.style.left = i * 50 + '%';
      cell.appendChild(draw(ads[i], live, ads.length > 1 ? 'ad-half' : hasFooter && !hasColumn ? 'ad-short' : ''));
    }
    return el;
  }

  // Quanto a coluna e o rodapé ocupam embaixo, na TV em pé.
  function columnHeight(content) {
    return !content ? 0 : (content.logo ? 10 : 0) + (content.bare ? 0 : 14) + (content.forecast ? 10 : 0) + (content.text || content.qr ? 16 : 0);
  }
  function footerHeight(content) { return content ? content.kind === 'TICKER' || content.kind === 'NEWS' || content.kind === 'FREE' ? 10 : 16 : 0; }
  function below(column, footer) { return columnHeight(column) + footerHeight(footer); }

  // Na TV em pé, dois anúncios ficam um em cima do outro. bottom: o que sobra embaixo, vindo de below.
  function standingSlide(ads, live, bottom) {
    var el = document.createElement('div');
    el.className = 'ad-slide';
    el.style.width = '100%';
    el.style.height = 'auto';
    el.style.bottom = bottom + 'em';
    var height = (100 - bottom) / ads.length;
    var tall = height > 60; // mais baixo que isso, cabe melhor o desenho deitado
    var size = 56.25 / (tall ? HALF : 100);
    for (var i = 0; i < ads.length; i++) {
      var cell = part(el, 'ad-cell');
      cell.style.top = i * 100 / ads.length + '%';
      cell.style.bottom = 'auto';
      cell.style.width = '100%';
      cell.style.height = 100 / ads.length + '%';
      var drawing = draw(ads[i], live, tall ? 'ad-half' : '', height / size);
      drawing.style.fontSize = size + 'em';
      cell.appendChild(drawing);
    }
    return el;
  }

  // A arte inteira do painel fica atrás das molduras, e cada TV mostra o pedaço dela.
  function piece(el, ad, live, wall, columns) {
    var width = columns * 100 + (columns - 1) * wall.gap;
    var height = wall.rows * 56.25 + (wall.rows - 1) * wall.gap;
    var art = part(el, 'ad-art');
    art.style.left = -(wall.position % wall.columns) * (100 + wall.gap) + 'em';
    art.style.top = -Math.floor(wall.position / wall.columns) * (56.25 + wall.gap) + 'em';
    art.style.width = width + 'em';
    art.style.height = height + 'em';
    var whole = draw(ad, live, 'ad-wall');
    if (columns > 2) whole.className += ' ad-wide';
    whole.style.fontSize = height / 56.25 + 'em';
    art.appendChild(whole);
    return art;
  }

  // A TV de informações do painel misto: em cima a hora, embaixo o QR code ou o recado.
  function isInfoTile(wall) { return wall.shape === 'MIXED' && wall.position % wall.columns === 2; }

  function infoAd(wall) {
    return wall.position < wall.columns ? { format: 'CLOCK', background: '#0a4fe0', ink: '#ffffff' }
      : { format: wall.qr ? 'QR' : 'NOTICE', title: wall.text, qr: wall.qr, background: '#ffd21a', ink: '#12123a' };
  }

  // O que uma TV do painel mostra. wall vem de TvController.WallTile. A transição corre pela arte inteira.
  function tile(ad, live, wall, transition) {
    var el = document.createElement('div');
    el.className = 'ad-slide';
    var art;
    if (isInfoTile(wall)) {
      art = part(el, 'ad-art ad-art-whole');
      art.appendChild(draw(infoAd(wall), live));
    } else if (wall.shape === 'ROW' || wall.shape === 'STANDING') {
      // a vitrine dá um produto para cada TV; os outros formatos se repetem nas três
      if (ad.format === 'SHOWCASE') ad = oneProduct(ad, wall.position);
      var standing = wall.shape === 'STANDING';
      var box = standing ? part(el, 'ad-standing' + (wall.turnedLeft ? ' ad-standing-left' : '')) : el;
      art = part(box, 'ad-art ad-art-whole');
      art.appendChild(draw(ad, live, standing ? 'ad-half' : '', standing ? TALL : 0));
    } else {
      art = piece(el, ad, live, wall, wall.shape === 'MIXED' ? 2 : wall.columns);
    }
    if (transition) art.className += ' ' + transition;
    return el;
  }

  // A transição de número n quando a TV varia: duas trocas seguidas nunca usam a mesma.
  var VARIED = ['ad-enter-slide', 'ad-enter-arches', 'ad-enter-fade', 'ad-enter-curtain', 'ad-enter-zoom'];
  function varied(n) { return VARIED[n % VARIED.length]; }

  function oneProduct(ad, position) {
    var item = ad.items[position % ad.items.length];
    return { format: 'SHOWCASE', title: ad.title, background: item.background, ink: item.ink, items: [item] };
  }

  function number(n) {
    var el = document.createElement('div');
    var colors = [['#d8141c', '#fff'], ['#0a4fe0', '#fff'], ['#ffd21a', '#12123a'], ['#0b7a3c', '#fff'],
      ['#6a1fe0', '#fff'], ['#ff8a00', '#12123a']];
    el.className = 'ad-slide ad-number';
    color(el, colors[(n - 1) % 6][0], colors[(n - 1) % 6][1]);
    part(el, '', String(n));
    return el;
  }

  // O que a TV mostra quando a pessoa quer saber qual é qual.
  function identity(tv) {
    var el = number(tv.number);
    el.className += ' ad-identity';
    var box = document.createElement('div');
    box.className = 'ad-identity-box';
    box.appendChild(el.firstChild);
    part(box, 'ad-identity-name', tv.name).style.fontSize = fitText(tv.name, 6, 92);
    if (tv.place) part(box, 'ad-identity-place', tv.place).style.fontSize = fitText(tv.place, 7, 92);
    if (tv.city) part(box, 'ad-identity-city', tv.city);
    el.appendChild(box);
    return el;
  }

  // Logo, hora, tempo, previsão e o QR code, nas partes que existirem. content.bare: sem a hora e o tempo, que já estão no anúncio.
  function column(live, content, hasFooter) {
    if (content.standing) return band(live, content);
    var el = document.createElement('div');
    el.className = 'ad-column-side' + (hasFooter ? ' ad-column-side-short' : '') + (content.bare ? ' ad-column-side-bare' : '');
    var extra = content.text || content.qr;
    var weathered = hasWeather(live) && !content.bare;
    var days = weathered && content.forecast && live.forecast && live.forecast.length;
    var total = (content.logo ? 2 : 0) + (content.bare ? 0 : 3) + (weathered ? 2.5 : 0) + (days ? 2.4 : 0) + (extra ? 4 : 0);
    var size = Math.min(1, (hasFooter ? 46.25 : 56.25) / total / 4.8); // com muitas partes, todas encolhem para caber
    var top = 0;
    function block(className, weight) {
      var box = part(el, 'ad-side ' + className);
      box.style.top = top + '%';
      box.style.height = weight / total * 100 + '%';
      top += weight / total * 100;
      box = part(box, 'ad-side-content');
      box.style.fontSize = size + 'em';
      return box;
    }
    if (content.logo) sideLogo(block('ad-side-top', 2), content.logo);
    if (!content.bare) sideNow(block('ad-side-now', 3), live);
    if (weathered) sideWeather(block('ad-side-weather', 2.5), live);
    if (days) forecast(block('ad-side-days', 2.4), live.forecast, 3);
    if (extra) sideLink(block('ad-side-link' + (content.qr ? '' : ' ad-side-plain'), 4), content);
    return el;
  }

  // sem conseguir carregar o arquivo, não sobra um cartão vazio
  function sideLogo(box, url) {
    var probe = new Image();
    probe.onload = function () { photo(part(box, 'ad-side-card'), 'ad-side-logo', url); };
    probe.src = url;
  }

  function sideNow(box, live) {
    part(box, 'ad-side-time ad-live-time', time(live.clock));
    part(box, 'ad-side-text', day(live.clock));
    part(box, 'ad-side-text', date(live.clock));
  }

  function sideWeather(box, live) {
    icon(box, 'ad-side-icon', live.icon);
    part(box, 'ad-side-temperature', live.temperature + '°');
    part(box, 'ad-side-city', live.city).style.fontSize = fitText(live.city, 2.2, 25);
    part(box, 'ad-side-credit', 'OpenWeather');
  }

  function sideLink(box, content) {
    if (content.qr) qrCode(box, 'ad-side-qr', content.qr);
    if (content.text) part(box, 'ad-side-call', content.text);
  }

  // Na TV em pé a coluna vira uma faixa: o logo, a hora e o tempo lado a lado, a previsão e o QR code. bottom: a altura do rodapé.
  function band(live, content) {
    var el = document.createElement('div');
    var height = columnHeight(content);
    el.className = 'ad-column-side ad-band' + (content.bare ? ' ad-column-side-bare' : '');
    el.style.height = height + 'em';
    el.style.bottom = content.bottom + 'em';
    function block(className, left, width, top, tall) {
      var box = part(el, 'ad-side ' + className);
      box.style.top = top + 'em';
      box.style.left = left + '%';
      box.style.right = 'auto';
      box.style.width = width + '%';
      box.style.height = tall + 'em';
      return part(box, 'ad-side-content');
    }
    var top = 0;
    if (content.logo) {
      sideLogo(block('ad-side-top', 0, 100, 0, 10), content.logo);
      top = 10;
    }
    if (!content.bare) {
      var weathered = hasWeather(live);
      sideNow(block('ad-side-now', 0, weathered ? 50 : 100, top, 14), live);
      if (weathered) sideWeather(block('ad-side-weather', 50, 50, top, 14), live);
      top += 14;
    }
    if (content.forecast) {
      forecast(block('ad-side-days', 0, 100, top, 10), live.forecast, 4);
      top += 10;
    }
    if (content.text || content.qr) {
      sideLink(block('ad-side-link' + (content.qr ? '' : ' ad-side-plain'), 0, 100, top, 16), content);
    }
    return el;
  }

  // caixa parada no lugar, com o texto do tamanho que couber em width
  function fitted(parent, className, text, max, width) {
    part(part(parent, 'ad-fitted ' + className), '', text).style.fontSize = fitText(text, max, width);
  }

  // footer: { kind, phrases, store, hours, contact }. next: o próximo anúncio e quantos segundos faltam para ele.
  // standing: na TV em pé, o que não cabe em uma linha vai em duas.
  function footer(live, content, next, standing) {
    var el = document.createElement('div');
    var kind = content.kind;
    if (kind === 'FORECAST' && !(live.forecast && live.forecast.length) || kind === 'NEXT' && !next) kind = 'INFO';
    el.className = 'ad-footer ad-bar-' + kind.toLowerCase();
    var tall = standing;
    if (tall) {
      el.className += ' ad-footer-tall';
      el.style.height = footerHeight(content) + 'em';
    }
    if (kind === 'TICKER') {
      drawTicker(el, content.phrases);
    } else if (kind === 'FREE') {
      drawStrip(el, live, content.strip, tall);
    } else if (kind === 'NEWS') {
      drawHeadlines(el, content.phrases);
    } else if (kind === 'STORE') {
      var alone = !content.hours && !content.contact;
      var wrap = !alone && content.store.length > 18; // nome comprido vai em duas linhas
      fitted(el, 'ad-footer-store' + (wrap ? ' ad-footer-store-wrap' : ''), content.store, wrap ? 2.8 : 4.2,
        tall ? wrap ? 80 : 48 : alone ? 90 : wrap ? 54 : 34);
      if (alone) el.className += ' ad-bar-alone';
      if (content.hours) fitted(el, 'ad-footer-hours', content.hours, 2.8, tall ? 26 : 30);
      if (content.contact) fitted(el, 'ad-footer-contact', content.contact, 2.8, tall ? 17 : 20);
    } else if (kind === 'FORECAST') {
      fitted(el, 'ad-footer-where', live.city, 3, tall ? 32 : 18);
      part(el, 'ad-footer-credit', 'OpenWeather');
      forecast(part(el, 'ad-footer-days'), live.forecast, tall ? 3 : 4);
    } else if (kind === 'NEXT') {
      fitted(el, 'ad-footer-label', 'A seguir', 2.6, 20);
      if (next.image) photo(el, 'ad-footer-photo', next.image);
      fitted(el, 'ad-footer-title' + (next.image ? ' ad-footer-title-photo' : ''), next.title, 3.4, tall ? next.image ? 34 : 48 : next.image ? 40 : 54);
      if (next.price) fitted(el, 'ad-footer-price', 'R$ ' + next.price, 4, 18);
      var bar = part(el, 'ad-footer-progress');
      bar.style.webkitAnimationDuration = bar.style.animationDuration = next.seconds + 's';
    } else {
      drawInfo(el, live);
    }
    return el;
  }

  function drawInfo(el, live) {
    part(el, 'ad-footer-time ad-live-time', time(live.clock));
    var today = part(el, 'ad-footer-date');
    part(today, '', day(live.clock));
    part(today, '', date(live.clock));
    if (!hasWeather(live)) {
      el.className += ' ad-bar-alone';
      return;
    }
    var weather = part(el, 'ad-footer-weather');
    icon(weather, 'ad-footer-icon', live.icon);
    part(weather, 'ad-footer-temperature', live.temperature + '°');
    var place = part(weather, 'ad-footer-place');
    part(place, live.city.length > 16 ? 'ad-footer-city-long' : '', live.city);
    part(place, 'ad-footer-credit', 'OpenWeather');
  }

  // A faixa livre do rodapé. Parada, mostra uma coisa de cada vez.
  function drawStrip(el, live, strip, tall) {
    var drawnAt = Date.now();
    var last;
    el.className += ' ad-fed';
    el.refresh = function () {
      var now = liveNow(live, drawnAt);
      var phrases = strips(strip, now);
      if (!strip.still) {
        if (sameBelt(el, phrases, 'ad-ticker-phrase')) return;
        el.innerHTML = '';
        el.phrases = phrases.length;
        if (phrases.length) drawTicker(el, phrases);
        return;
      }
      var words = phrases.length ? phrases[Math.floor(now.clock / 6000) % phrases.length] : '';
      if (words === last) return;
      last = words;
      el.innerHTML = '';
      var line = part(el, 'ad-strip-line');
      var text = part(line, words.length > (tall ? 24 : 44) ? 'ad-strip-long' : '', words);
      // o que é comprido vai em duas linhas
      text.style.fontSize = Math.min(5, (tall ? 50 : 92) * (words.length > (tall ? 24 : 44) ? 1.7 : 1) / (words.length * 0.6)) + 'em';
    };
    el.refresh();
  }

  // Duas metades iguais, cada uma mais larga que a tela: a animação anda uma metade e recomeça sem emenda.
  function drawTicker(el, phrases) {
    var letters = phrases.join('').length + phrases.length * 5;
    var times = Math.ceil(90 / letters);
    var belt = part(el, 'ad-ticker');
    for (var i = 0; i < times * 2 * phrases.length; i++) {
      part(belt, 'ad-ticker-phrase', phrases[i % phrases.length]);
      part(belt, 'ad-ticker-dot');
    }
    belt.style.webkitAnimationDuration = belt.style.animationDuration = Math.round(letters * times / 6) + 's';
  }

  // As manchetes entram pela direita e saem inteiras pela esquerda. Quando a última sai, já dá para trocar por outras.
  function drawHeadlines(el, phrases) {
    var belt = part(el, 'ad-news-belt');
    for (var i = 0; i < phrases.length; i++) {
      if (i) part(belt, 'ad-ticker-dot');
      part(belt, 'ad-ticker-phrase', phrases[i]);
    }
    belt.style.webkitAnimationDuration = belt.style.animationDuration = Math.round(phrases.join('').length / 6 + 8) + 's';
    part(el, 'ad-news-label', 'Notícias');
  }

  // O que dá para anunciar em "A seguir". Os outros formatos não têm um nome feito para o público.
  function teaser(ad) {
    if (ad.format === 'SHOWCASE' || ad.format === 'MENU' || ad.format === 'CAROUSEL') {
      return { title: ad.items[0].name, price: ad.items[0].price, image: ad.items[0].image };
    }
    if (ad.format === 'IMAGE' || ad.format === 'CLOCK' || ad.format === 'SKY' || ad.format === 'FREE') return null;
    if (ad.format === 'NEWS') return { title: 'Notícias do dia' };
    if (ad.format === 'BIRTHDAYS') return { title: 'Aniversariantes' };
    return { title: ad.title, price: ad.price, image: ad.image };
  }

  // Acerta a hora e as contagens que estão na tela.
  function tick(root, clock) {
    var i;
    var times = root.getElementsByClassName('ad-live-time');
    for (i = 0; i < times.length; i++) if (times[i].textContent !== time(clock)) times[i].textContent = time(clock);
    var counts = root.getElementsByClassName('ad-flash-left');
    for (i = 0; i < counts.length; i++) countdown(counts[i], clock);
    counts = root.getElementsByClassName('ad-count-now');
    for (i = 0; i < counts.length; i++) counting(counts[i], clock);
    counts = root.getElementsByClassName('ad-ticks');
    for (i = 0; i < counts.length; i++) counts[i].tick(clock);
    var changing = root.getElementsByClassName('ad-fed');
    for (i = 0; i < changing.length; i++) if (changing[i].refresh) changing[i].refresh();
  }

  // Os valores novos das APIs. O que está na tela muda no próximo tick.
  function feed(values) { apis = values; }

  // Nas prévias: a hora deste computador e um tempo de exemplo.
  function localClock() {
    var now = new Date();
    return now.getTime() - now.getTimezoneOffset() * 60000;
  }

  function sample(city) {
    var ahead = function (days) { return DAYS[(new Date().getDay() + days) % 7].slice(0, 3); };
    return {
      clock: localClock(), city: city || 'Sua cidade', temperature: 27, icon: 'sun',
      forecast: [{ day: ahead(1), high: 31, low: 23, icon: 'sun' }, { day: ahead(2), high: 29, low: 22, icon: 'partly' },
        { day: ahead(3), high: 25, low: 21, icon: 'rain' }, { day: ahead(4), high: 28, low: 21, icon: 'partly' }]
    };
  }

  var ticking;
  function tickPreviews() {
    if (!ticking) ticking = setInterval(function () { tick(document, localClock()); }, 1000);
  }

  // city: a da TV onde ele passa, como "Campinas, SP". Sem ela, a TV não mostra o tempo, e a prévia também não.
  // A caixa com data-shaped fica na forma da TV. Nas outras, o anúncio em pé aparece inteiro, no meio.
  function preview(box, ad, city) {
    var tall = !!ad.standing;
    release(box);
    box.innerHTML = '';
    box.classList[box.hasAttribute('data-shaped') && tall ? 'add' : 'remove']('is-standing');
    box.classList[!box.hasAttribute('data-shaped') && tall ? 'add' : 'remove']('has-standing');
    var live = city ? sample(city.replace(/,[^,]*$/, '')) : { clock: localClock() };
    live.still = !box.hasAttribute('data-shaped');
    live.preview = true;
    var el = draw(ad, live, tall ? 'ad-half' : '', tall ? TALL : 0);
    var width = tall ? Math.min(box.clientWidth, box.clientHeight * 0.5625) : box.clientWidth;
    el.style.fontSize = width / (tall ? HALF : 100) + 'px';
    if (tall) {
      el.className += ' ad-tall';
      el.style.left = (box.clientWidth - width) / 2 + 'px';
    }
    box.appendChild(el);
    // no editor a volta segue o relógio, para não recomeçar a cada mudança no desenho
    var turning = el.querySelectorAll('.ad-turn');
    for (var i = 0; i < turning.length; i++) if (!turning[i].turn.own) turning[i].turn.start = 0;
    tickPreviews();
  }

  function previews() {
    var boxes = document.querySelectorAll('.ad-preview[data-ad]');
    for (var i = 0; i < boxes.length; i++) {
      try {
        preview(boxes[i], JSON.parse(boxes[i].getAttribute('data-ad')), boxes[i].getAttribute('data-city'));
      } catch (e) { // um anúncio com defeito não apaga os outros
        console.error(e);
      }
    }
  }

  previews();
  // só a largura importa: no celular, a barra do navegador some ao rolar e muda a altura
  var width = window.innerWidth;
  window.addEventListener('resize', function () {
    if (window.innerWidth === width) return;
    width = window.innerWidth;
    previews();
  });
  // a letra do anúncio animado já fica pronta para quando ele entrar
  if (document.fonts && document.fonts.load) document.fonts.load('900 1em "Archivo Ads"');
  return {
    ink: ink, figure: figure, slide: slide, standingSlide: standingSlide, below: below, footerHeight: footerHeight, columnHeight: columnHeight, shapeSvg: shapeSvg, fill: fill, tile: tile, varied: varied, isInfoTile: isInfoTile, number: number, identity: identity, column: column, footer: footer, teaser: teaser, birthdayPages: birthdayPages, headlines: headlines, uses: uses, usesApi: usesApi, pages: function (piece, feeds) { return scenes(piece, { preview: true, clock: 0, feeds: feeds }).length; }, strips: strips, feed: feed, worth: worth, tick: tick, calls: callsOf, images: images, clip: clip, release: release,
    fitsQr: fitsQr, placePiece: placePiece, preview: preview, sample: sample, tickPreviews: tickPreviews
  };
})();
