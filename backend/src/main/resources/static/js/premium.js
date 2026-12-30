/*
 * As cenas dos anúncios premium, em um quadro de 100 por 56,25 ou, em pé, de 56,25 por 100. ad.js chama draw.
 * Roda também em navegador antigo de TV: nada de sintaxe nova aqui, e os movimentos usam só transform e opacity.
 */
var Premium = (function () {
  'use strict';

  function part(parent, className, text) {
    var el = document.createElement('div');
    el.className = className;
    if (text !== undefined && text !== null) el.textContent = text;
    parent.appendChild(el);
    return el;
  }

  function place(el, x, y, w, h) {
    el.style.left = x + 'em';
    el.style.top = y + 'em';
    if (w) el.style.width = w + 'em';
    if (h) el.style.height = h + 'em';
    return el;
  }

  function wait(el, seconds) { el.style.webkitAnimationDelay = el.style.animationDelay = seconds + 's'; }
  function turn(el, value) { el.style.webkitTransform = el.style.transform = value; }
  function image(parent, url) {
    var img = document.createElement('img');
    img.src = url;
    img.alt = '';
    parent.appendChild(img);
  }

  // Sempre o mesmo número para o mesmo i, entre 0 e 1: espalha sem mudar de uma prévia para a outra.
  function spread(i, k) {
    var n = Math.sin(i * 127.1 + k * 311.7) * 43758.5453;
    return n - Math.floor(n);
  }

  // Repete enquanto o anúncio está na página.
  function loop(el, ms, step) {
    var shown = false;
    var asked = 0;
    var id = setInterval(function () {
      if (document.documentElement.contains(el)) {
        shown = true;
        if (!document.hidden) step();
      } else if (shown || ++asked * ms > 60000) clearInterval(id);
    }, ms);
  }

  function lines(words, room) {
    var count = 1;
    var used = 0;
    for (var i = 0; i < words.length; i++) {
      if (words[i].length > room) return Infinity;
      if (used && used + 1 + words[i].length > room) {
        count++;
        used = words[i].length;
      } else used += (used ? 1 : 0) + words[i].length;
    }
    return count;
  }

  // Um texto no maior tamanho que couber em w por h, sem passar de max.
  function fit(parent, className, text, w, h, max) {
    var el = part(parent, className, text);
    var words = String(text).split(/\s+/);
    var size = max;
    while (size > 1.4 && lines(words, w / (size * 0.62)) * size * 1.1 > h) size *= 0.95;
    el.style.fontSize = size + 'em';
    return el;
  }

  var SAYS = { sun: 'Sol', moon: 'Noite de céu limpo', partly: 'Sol entre nuvens', cloud: 'Nublado', rain: 'Chuva', storm: 'Temporal' };

  function sky(back, kind) {
    var el = part(back, 'ad-p-sky ad-p-sky-' + kind);
    var i;
    if (kind === 'sun' || kind === 'partly') {
      part(part(el, 'ad-p-sun'), 'ad-p-sun-rays');
      part(el, 'ad-p-sun ad-p-sun-core');
    }
    if (kind === 'moon') {
      for (i = 0; i < 36; i++) {
        var star = part(el, 'ad-p-star');
        star.style.left = spread(i, 4) * 100 + '%';
        star.style.top = spread(i, 5) * 65 + '%';
        wait(star, -spread(i, 6) * 3);
      }
      part(el, 'ad-p-moon');
    }
    var clouds = { sun: 1, partly: 3, cloud: 4, rain: 3, storm: 4 }[kind] || 0;
    for (i = 0; i < clouds; i++) {
      var cloud = part(el, 'ad-p-cloud');
      cloud.style.top = (kind === 'sun' ? 27 : 7 + i * 5) + 'em';
      wait(cloud, -(kind === 'sun' ? 17 : 10 + i * 8.5));
    }
    for (i = 0; (kind === 'rain' || kind === 'storm') && i < 50; i++) {
      var drop = part(el, 'ad-p-drop');
      drop.style.left = spread(i, 1) * 106 + '%';
      drop.style.opacity = 0.35 + spread(i, 3) * 0.6;
      wait(drop, -spread(i, 2) * 1.2);
    }
    if (kind === 'storm') part(el, 'ad-p-bolt');
    return el;
  }

  // Sem o tempo, a cena mostra a hora. Na prévia o céu vai mudando, para a pessoa ver.
  function drawSky(back, box, ad, live, tall, help) {
    var known = typeof live.temperature === 'number';
    var hour = new Date(live.clock).getUTCHours();
    var kinds = [known ? live.icon in SAYS ? live.icon : 'cloud' : hour >= 6 && hour < 18 ? 'partly' : 'moon'];
    if (known && live.preview && !live.still) kinds = kinds.concat(['rain', 'moon']);
    var skies = [];
    for (var i = 0; i < kinds.length; i++) skies.push(sky(back, kinds[i]));
    var days = known && live.forecast ? live.forecast.slice(0, 4) : [];
    var main = place(part(box, 'ad-p-weather'), 5, tall ? 8 : days.length ? 4.5 : 12, tall ? 48 : 60);
    if (known) {
      fit(main, 'ad-p-strong', live.city, tall ? 46 : 58, 4.6, 4);
      part(main, 'ad-p-degrees', live.temperature + '°');
    } else {
      part(main, 'ad-p-hour ad-live-time', help.time(live.clock));
    }
    var says = part(main, 'ad-p-says', known ? SAYS[kinds[0]] : help.day(live.clock) + ', ' + help.date(live.clock));
    if (known) part(main, 'ad-p-credit', 'OpenWeather');
    if (days.length) {
      var panel = part(box, 'ad-p-days' + (tall ? ' ad-p-days-tall' : ''));
      for (i = 0; i < days.length; i++) {
        var day = part(panel, 'ad-p-day');
        day.style.width = 100 / (tall ? 2 : days.length) + '%';
        var inside = part(day, 'ad-p-day-in');
        help.icon(inside, 'ad-p-day-icon', days[i].icon);
        part(inside, 'ad-p-day-name', days[i].day);
        part(inside, 'ad-p-day-high', days[i].high + '°');
        part(inside, 'ad-p-day-low', days[i].low + '°');
      }
    }
    var now = 0;
    skies[0].className += ' is-on';
    if (skies.length > 1) loop(back, 4500, function () {
      skies[now].className = skies[now].className.replace(' is-on', '');
      now = (now + 1) % skies.length;
      skies[now].className += ' is-on';
      says.textContent = SAYS[kinds[now]];
    });
  }

  function drawStage(back, box, ad, live, tall) {
    part(back, 'ad-p-shade');
    var beams = tall ? [2, 32] : [46, 72];
    for (var i = 0; i < 2; i++) wait(place(part(box, 'ad-p-beam'), beams[i], -14, 22, tall ? 64 : 66), -i * 2.5);
    place(part(box, 'ad-p-disc'), tall ? 6 : 47, tall ? 45 : 42.5, 44, 9);
    var hero = part(place(part(box, 'ad-p-hero'), tall ? 10 : 52, tall ? 7 : 8, 36, tall ? 42 : 38.5), 'ad-p-hero-in');
    if (ad.image) image(hero, ad.image);
    for (i = 0; i < 14; i++) {
      var ember = place(part(box, 'ad-p-ember'), (tall ? 2 : 44) + spread(i, 1) * 52, 48);
      wait(ember, -spread(i, 2) * 5);
    }
    var words = place(part(box, 'ad-p-words' + (tall ? ' ad-p-center' : '')), tall ? 4 : 5, tall ? 77 : 28, tall ? 48.25 : 42);
    fit(words, 'ad-p-strong ad-p-rise', ad.title, tall ? 48 : 42, tall ? 15 : 18, tall ? 7.5 : 8.5);
    if (ad.subtitle) fit(words, 'ad-p-line ad-p-rise', ad.subtitle, tall ? 48 : 42, 7.5, 3.2);
    if (ad.oldPrice) part(words, 'ad-p-old ad-p-rise', 'R$ ' + ad.oldPrice);
    var cost = 'R$ ' + (ad.price || '0,00');
    var tag = part(words, 'ad-p-cost ad-p-pop', cost);
    tag.style.fontSize = Math.min(8, 40 / (cost.length * 0.62 + 0.7)) + 'em';
    part(back, 'ad-p-shine');
  }

  var SPARKS = ['#ffd21a', '#ff5a5f', '#4dd6ff', '#7dff9b', '#ff8a00', '#d08bff'];

  function fireworks(back, tall, still) {
    var canvas = document.createElement('canvas');
    canvas.className = 'ad-p-canvas';
    var W = canvas.width = tall ? 432 : 768;
    var H = canvas.height = tall ? 768 : 432;
    back.appendChild(canvas);
    var paper = canvas.getContext('2d');
    var sparks = [];
    var step = 0;
    function paint() {
      var i;
      if (step++ % 20 === 0 && sparks.length < 230) {
        var x = W * (0.08 + Math.random() * 0.84);
        var y = H * (0.08 + Math.random() * 0.45);
        var color = SPARKS[Math.floor(Math.random() * SPARKS.length)];
        for (i = 0; i < 40; i++) {
          var angle = Math.random() * 6.283;
          var speed = 0.8 + Math.random() * 3.4;
          sparks.push({ x: x, y: y, vx: Math.cos(angle) * speed, vy: Math.sin(angle) * speed, life: 1, color: color });
        }
      }
      paper.globalCompositeOperation = 'destination-out';
      paper.globalAlpha = 0.16;
      paper.fillRect(0, 0, W, H);
      paper.globalCompositeOperation = 'lighter';
      var alive = [];
      for (i = 0; i < sparks.length; i++) {
        var s = sparks[i];
        s.life -= 0.017;
        if (s.life <= 0) continue;
        s.x += s.vx;
        s.y += s.vy;
        s.vy += 0.045;
        s.vx *= 0.98;
        paper.globalAlpha = s.life;
        paper.fillStyle = s.color;
        paper.fillRect(s.x, s.y, 3.4, 3.4);
        alive.push(s);
      }
      sparks = alive;
    }
    for (var i = 0; i < 28; i++) paint();
    if (!still) loop(canvas, 40, paint);
  }

  function drawFireworks(back, box, ad, live, tall) {
    part(back, 'ad-p-night');
    fireworks(back, tall, live.still);
    var city = part(back, 'ad-p-city');
    for (var i = 0; i < 18; i++) {
      var house = part(city, 'ad-p-house');
      house.style.left = i / 18 * 100 + '%';
      house.style.height = 25 + spread(i, 7) * 75 + '%';
    }
    fit(place(part(box, 'ad-p-center'), 4, tall ? 14 : 5, tall ? 48.25 : 92), 'ad-p-strong', ad.title, tall ? 48 : 92, tall ? 20 : 14, tall ? 6.6 : 6.4);
    var units = place(part(box, 'ad-p-units ad-p-center'), tall ? 6 : 10, tall ? 38 : 22, tall ? 44.25 : 80);
    var names = ['dias', 'horas', 'min', 'seg'];
    var numbers = [];
    for (i = 0; i < 4; i++) {
      var unit = part(part(units, 'ad-p-unit'), 'ad-p-unit-in');
      unit.parentNode.style.width = tall ? '50%' : '25%';
      numbers.push(part(unit, 'ad-p-number'));
      part(unit, 'ad-p-name', names[i]);
    }
    units.className += ' ad-ticks';
    units.tick = function (clock) {
      var left = Math.max(0, Math.ceil(((ad.endsAt || clock) - clock) / 1000));
      var values = [Math.floor(left / 86400), Math.floor(left / 3600) % 24, Math.floor(left / 60) % 60, left % 60];
      for (var n = 0; n < 4; n++) {
        var text = (values[n] < 10 ? '0' : '') + values[n];
        if (numbers[n].textContent !== text) numbers[n].textContent = text;
      }
    };
    units.tick(live.clock);
  }

  var LETTERS = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789';

  // O nome à esquerda e o preço à direita. Em pé, o preço vai na linha de baixo.
  function drawFlaps(back, box, ad, live, tall, help) {
    part(back, 'ad-p-board');
    var width = tall ? 50 : 92;
    var clock = part(box, 'ad-p-clock ad-live-time', help.time(live.clock));
    clock.style.right = tall ? '.8em' : '1em';
    fit(place(part(box, 'ad-p-gold'), tall ? 3 : 4, tall ? 4 : 2.8, tall ? 36 : 74), 'ad-p-strong', ad.title, tall ? 36 : 74, tall ? 10 : 9, tall ? 5 : 5.6);
    var columns = tall ? 13 : 21;
    var i, j;
    for (i = 0; i < ad.items.length; i++) {
      var name = ad.items[i].name.length;
      columns = Math.max(columns, tall ? Math.max(name, ad.items[i].price.length) : name + 2 + ad.items[i].price.length);
    }
    var step = width / columns;
    var size = Math.min(tall ? 6 : 6.4, step * 1.6);
    var cells = [];
    function row(text, y, order, gold) {
      for (j = 0; j < columns; j++) {
        var cell = place(part(box, 'ad-p-flap' + (j >= gold ? ' ad-p-gold' : '')), (tall ? 3 : 4) + j * step, y, step * 0.93, size);
        var letter = part(cell, 'ad-p-flap-in');
        letter.style.fontSize = Math.min(step * 0.98, size * 0.68) + 'em';
        letter.style.lineHeight = size / Math.min(step * 0.98, size * 0.68);
        cells.push({ el: cell, letter: letter, want: text.charAt(j), stop: 8 + order * 6 + j });
      }
    }
    function pad(count) { return new Array(Math.max(0, count) + 1).join(' '); }
    for (i = 0; i < ad.items.length; i++) {
      var title = ad.items[i].name.toUpperCase();
      var price = ad.items[i].price;
      if (tall) {
        row(title + pad(columns - title.length), 18 + i * 20, i * 2, columns);
        row(pad(columns - price.length) + price, 18.8 + size + i * 20, i * 2 + 1, 0);
      } else row(title + pad(columns - title.length - price.length) + price, 14 + i * 10.3, i, columns - price.length);
    }
    var now = 0;
    function show(c, text) { if (c.letter.textContent !== text) c.letter.textContent = text; }
    function spin() {
      var at = now++ % 170;
      for (var n = 0; n < cells.length; n++) {
        var c = cells[n];
        if (c.want === ' ' || at > c.stop) continue;
        if (at === 0) c.el.className += ' is-turning';
        if (at === c.stop) c.el.className = c.el.className.replace(/ is-turning/g, '');
        show(c, at === c.stop ? c.want : LETTERS.charAt(Math.floor(Math.random() * LETTERS.length)));
      }
    }
    if (!live.still) {
      spin();
      loop(box, 90, spin);
    } else for (i = 0; i < cells.length; i++) show(cells[i], cells[i].want);
  }

  function drawCarousel(back, box, ad, live, tall) {
    part(back, 'ad-p-shade ad-p-shade-low');
    place(part(box, 'ad-p-floor'), tall ? 3 : 10, tall ? 62 : 39.5, tall ? 50.25 : 80, 13);
    var products = [];
    var count = ad.items.length;
    for (var i = 0; i < count; i++) {
      var product = place(part(box, 'ad-p-product'), tall ? 13 : 38, tall ? 34 : 15, tall ? 30 : 24, tall ? 34 : 25);
      if (ad.items[i].image) image(product, ad.items[i].image);
      else part(product, 'ad-p-blank', ad.items[i].name.charAt(0).toUpperCase());
      products.push(product);
    }
    var name = place(part(box, 'ad-p-center ad-p-front'), 4, tall ? 9 : 3, tall ? 48.25 : 92);
    var cost = place(part(box, 'ad-p-center ad-p-front'), 4, tall ? 80 : 45, tall ? 48.25 : 92);
    var now = 0;
    function show() {
      for (var n = 0; n < count; n++) {
        var angle = (n - now) / count * Math.PI * 2;
        var near = Math.cos(angle);
        turn(products[n], 'translate(' + (Math.sin(angle) * (tall ? 15 : 32)).toFixed(2) + 'em,' + ((1 - near) * (tall ? -5 : -2.5)).toFixed(2) + 'em) scale(' + (0.72 + near * 0.3).toFixed(3) + ')');
        products[n].style.zIndex = Math.round(near * 10) + 11;
        products[n].style.opacity = near > 0.9 ? 1 : near < -0.5 ? 0.25 : 0.6;
      }
      var item = ad.items[now % count];
      name.innerHTML = cost.innerHTML = '';
      fit(name, 'ad-p-strong', item.name, tall ? 48 : 90, tall ? 16 : 8, tall ? 6.4 : 5.8);
      part(cost, 'ad-p-cost', 'R$ ' + item.price).style.fontSize = (tall ? 6 : 5.2) + 'em';
      now++;
    }
    show();
    if (count > 1 && !live.still) loop(box, 2800, show);
  }

  // Traços de um quadro de 100 por 170. O que vem depois de | é da outra cor.
  var TUBES = {
    BEER: 'M10 45h60v110a9 9 0 0 1-9 9H19a9 9 0 0 1-9-9zM70 68h13a11 11 0 0 1 11 11v38a11 11 0 0 1-11 11H70M26 72v66M40 72v66M54 72v66|M10 43a14 14 0 0 1 8-26 18 18 0 0 1 33-5 16 16 0 0 1 22 17 9 9 0 0 1-3 15',
    COFFEE: 'M10 72h62v44a26 26 0 0 1-26 26H36a26 26 0 0 1-26-26zM72 82h8a13 13 0 0 1 0 28h-8M4 156h74|M28 58q-9-11 0-22t0-22M46 58q-9-11 0-22t0-22',
    PIZZA: 'M6 48q44-30 88 0L50 154zM13 62q37-24 74 0|M42 84a8 8 0 1 0 .1 0M61 76a7 7 0 1 0 .1 0M52 112a7 7 0 1 0 .1 0',
    HEART: 'M50 140L12 92a24 24 0 0 1 38-30 24 24 0 0 1 38 30z|M50 116L29 89a13 13 0 0 1 21-15',
    SCISSORS: 'M26 118L74 22M74 118L26 22|M20 116a15 15 0 1 0 .1 0M80 116a15 15 0 1 0 .1 0',
    DUMBBELL: 'M26 62v52M74 62v52M26 88h48|M14 70v36M86 70v36M5 80v16M95 80v16'
  };

  function drawNeon(back, box, ad, live, tall) {
    part(back, 'ad-p-wall');
    part(back, 'ad-p-glow');
    var tube = TUBES[ad.neon];
    if (tube) {
      var sign = place(part(box, 'ad-p-tube ad-p-flick'), tall ? 17 : 70, tall ? 7 : 9, 22, 37.4);
      wait(sign, -3);
      var path = tube.split('|');
      sign.innerHTML = '<svg viewBox="0 0 100 170" width="100%" height="100%" fill="none" stroke-width="4.5" stroke-linecap="round" stroke-linejoin="round"><path d="' +
        path[0] + '" stroke="#ffdf6b"/><path d="' + path[1] + '" stroke="#e2fbff"/></svg>';
    }
    var width = tall ? 47 : tube ? 58 : 86;
    var words = place(part(box, 'ad-p-words' + (tall || !tube ? ' ad-p-center' : '')), tall ? 4.6 : 7, tall ? tube ? 73 : 50 : 28, width);
    fit(words, 'ad-p-neon ad-p-pink ad-p-flick', ad.title, width, tall ? 24 : 26, tall ? 13 : 16);
    if (ad.subtitle) fit(words, 'ad-p-neon ad-p-blue', ad.subtitle, width, 11, 4.8);
    if (ad.badge) fit(words, 'ad-p-neon ad-p-yellow', ad.badge, width, 11, 6.2);
  }

  var SCENES = { SKY: drawSky, STAGE: drawStage, FIREWORKS: drawFireworks, FLAPS: drawFlaps, CAROUSEL: drawCarousel, NEON: drawNeon };

  // help: { icon, time, day, date, qrCode }, de ad.js. Com QR code, a cena encolhe para dar lugar a ele. A cena fica no meio, e o fundo ocupa o espaço todo.
  function draw(el, ad, live, width, height, help) {
    var tall = width < height;
    el.className += ' ad-premium' + (tall ? ' ad-p-tall' : '') + (live.still ? ' is-still' : '');
    var back = part(el, 'ad-p-back');
    var box = part(el, 'ad-free-box' + (tall ? ' ad-free-tall' : ''));
    var size = Math.min(width / (tall ? 56.25 : 100), height / (tall ? 100 : 56.25));
    box.style.fontSize = size * (ad.qr ? tall ? 0.82 : 0.78 : 1) + 'em';
    if (ad.qr) {
      box.className += ' ad-p-beside';
      var side = part(el, 'ad-free-box' + (tall ? ' ad-free-tall' : ''));
      side.style.fontSize = size + 'em';
      help.qrCode(side, 'ad-scan', ad.qr);
      part(side, 'ad-scan-call', 'Aponte a câmera');
    }
    SCENES[ad.format](back, box, ad, live, tall, help);
  }

  return { draw: draw, has: function (format) { return format in SCENES; } };
})();
