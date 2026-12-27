// Player da TV. ES5 de propósito: muitas TVs têm navegador antigo.
(function () {
  var REFRESH_MS = 15000;
  var stage = document.getElementById('stage');
  var idle = document.getElementById('idle');
  var side = document.getElementById('side');
  var bar = document.getElementById('bar');
  var info = null;
  var version = null;
  var clockAhead = 0; // quanto a hora certa está à frente do relógio da TV
  var infoAt = 0;
  var MAX_AGE_MS = 3 * 3600 * 1000;
  var playlist = [];
  var columns = 1;
  var signature = '';
  var transition = '';
  var index = 0; // o próximo a entrar
  var current = 0; // onde começou o slide atual
  var turn = 0; // cada troca invalida os temporizadores da anterior
  var timer;
  var drawn = {}; // o que o rodapé e a coluna mostram agora, para só redesenhar quando muda
  var teaser = null; // o que o rodapé mostra em "A seguir"

  function fit() {
    stage.style.fontSize = side.style.fontSize = bar.style.fontSize =
      Math.min(window.innerWidth / 100, window.innerHeight / 56.25) + 'px';
  }

  function clock() { return new Date().getTime() + clockAhead; }

  // sem internet há muito tempo, o tempo da cidade já não vale
  function live() {
    var fresh = info && Math.abs(new Date().getTime() - infoAt) < MAX_AGE_MS;
    return fresh ? { clock: clock(), city: info.city, temperature: info.temperature, icon: info.icon, forecast: info.forecast }
      : { clock: clock() };
  }

  // Os próximos count anúncios que ainda valem, sem repetir, e a posição depois deles.
  function upcoming(from, count) {
    var ads = [];
    var i = 0;
    for (; i < playlist.length && ads.length < count; i++) {
      var ad = playlist[(from + i) % playlist.length];
      if (!ad.endsAt || ad.endsAt > clock()) ads.push(ad);
    }
    return { ads: ads, after: playlist.length ? (from + i) % playlist.length : 0 };
  }

  function next() {
    clearTimeout(timer);
    var mine = ++turn;
    var group = upcoming(index, columns);
    if (!group.ads.length) {
      stage.innerHTML = '';
      idle.style.display = '';
      showFixed();
      return;
    }
    current = index;
    index = group.after;
    var shown = false;
    function show(loaded) {
      if (shown || mine !== turn) return;
      shown = true;
      var ads = [];
      var stay = 0;
      for (var i = 0; i < group.ads.length; i++) {
        var ad = group.ads[i];
        stay = Math.max(stay, ad.seconds);
        // imagem em tela cheia que não carregou: mantém o que está passando e segue adiante
        if (!ad.fullScreen || loaded[ad.image]) ads.push(only(ad, loaded));
      }
      if (ads.length) put(ads, stay);
      timer = setTimeout(next, stay * 1000);
    }
    // só troca quando as fotos chegaram; sem alguma delas em 8 s, passa o anúncio sem ela
    var urls = [];
    for (var i = 0; i < group.ads.length; i++) urls = urls.concat(Ad.images(group.ads[i]));
    var waiting = urls.length;
    var loaded = {};
    function settle() { if (--waiting <= 0) show(loaded); }
    function load(url) {
      var photo = new Image();
      photo.onload = function () { loaded[url] = true; settle(); };
      photo.onerror = settle;
      photo.src = url;
    }
    if (!waiting) return show(loaded);
    for (i = 0; i < urls.length; i++) load(urls[i]);
    setTimeout(function () { show(loaded); }, 8000);
  }

  // o mesmo anúncio, sem as fotos que não carregaram
  function only(ad, loaded) {
    var copy = {};
    for (var key in ad) copy[key] = ad[key];
    if (!loaded[ad.image]) copy.image = null;
    copy.items = [];
    for (var i = 0; i < ad.items.length; i++) {
      var item = {};
      for (key in ad.items[i]) item[key] = ad.items[i][key];
      if (!loaded[item.image]) item.image = null;
      copy.items.push(item);
    }
    return copy;
  }

  function put(ads, seconds) {
    idle.style.display = 'none';
    teaser = following();
    if (teaser) teaser.seconds = seconds;
    if (info && info.footer && info.footer.kind === 'NEXT') drawn.bar = null;
    showFixed();
    var old = stage.lastChild;
    var el = Ad.slide(ads, live(), !!(info && info.column), !!(info && info.footer));
    el.className += ' ' + transition;
    stage.appendChild(el);
    document.body.style.backgroundColor = ads[0].background;
    setTimeout(function () { if (old && old.parentNode) old.parentNode.removeChild(old); }, 900);
  }

  // Coluna e rodapé, que não saem na troca de anúncio.
  function showFixed() {
    var on = info && idle.style.display === 'none';
    var now = live();
    var weather = [now.city, now.temperature, now.icon, now.forecast, new Date(now.clock).getUTCDate()];
    redraw(side, on && info.column && [info.column, !!info.footer, weather], function () {
      return Ad.column(now, info.column, !!info.footer);
    });
    redraw(bar, on && info.footer && [info.footer, weather], function () {
      return Ad.footer(now, info.footer, teaser);
    });
  }

  function redraw(box, content, draw) {
    var key = content ? JSON.stringify(content) : '';
    if (drawn[box.id] === key) return;
    drawn[box.id] = key;
    box.innerHTML = '';
    if (content) box.appendChild(draw());
  }

  function following() {
    var ads = upcoming(index, 1).ads;
    // com um anúncio só, ou todos na tela, não há próximo
    return playlist.length > columns && ads.length ? Ad.teaser(ads[0]) : null;
  }

  var lastShape = 'false false';

  // then roda com ou sem resposta
  function refreshInfo(then) {
    var request = new XMLHttpRequest();
    request.open('GET', '/tv/info');
    request.timeout = 10000;
    request.onerror = request.ontimeout = then;
    request.onload = function () {
      readInfo(request);
      then();
    };
    request.send();
  }

  function readInfo(request) {
    if (request.status !== 200) return;
    try {
      info = JSON.parse(request.responseText);
    } catch (e) {
      return;
    }
    if (version && info.version !== version) return window.location.reload();
    version = info.version;
    infoAt = new Date().getTime();
    clockAhead = info.clock - infoAt;
    // ligar ou desligar o rodapé ou a coluna muda o tamanho do anúncio
    var shape = !!info.footer + ' ' + !!info.column;
    var changed = shape !== lastShape;
    lastShape = shape;
    if (changed && playlist.length) {
      index = current;
      next();
    } else {
      showFixed();
    }
  }

  // a hora certa vem antes, porque as ofertas com prazo dependem dela
  function refresh() { refreshInfo(refreshPlaylist); }

  function refreshPlaylist() {
    var request = new XMLHttpRequest();
    request.open('GET', '/tv/playlist');
    request.timeout = 10000;
    request.onload = function () {
      if (request.status === 410) { // a TV foi desvinculada
        window.location.href = '/activate';
        return;
      }
      if (request.status === 200 && request.responseText !== signature) {
        try {
          var data = JSON.parse(request.responseText);
          playlist = data.slides;
          columns = data.columns;
          transition = data.transition;
        } catch (e) {
          return;
        }
        signature = request.responseText;
        index = 0;
        next();
      }
    };
    // sem internet, continua passando a última programação
    request.send();
  }

  document.addEventListener('click', function () {
    var page = document.documentElement;
    var full = page.requestFullscreen || page.webkitRequestFullscreen;
    if (full) full.call(page);
  });
  window.addEventListener('resize', fit);
  fit();
  refresh();
  setInterval(refresh, REFRESH_MS);
  setInterval(function () {
    showFixed();
    Ad.tick(document, clock());
  }, 1000);
})();
