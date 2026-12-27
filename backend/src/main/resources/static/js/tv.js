// Player da TV. ES5 de propósito: muitas TVs têm navegador antigo.
(function () {
  var REFRESH_MS = 15000;
  var stage = document.getElementById('stage');
  var idle = document.getElementById('idle');
  var bar = document.getElementById('bar');
  var info = null;
  var clockAhead = 0; // quanto a hora certa está à frente do relógio da TV
  var infoAt = 0;
  var MAX_AGE_MS = 3 * 3600 * 1000;
  var playlist = [];
  var signature = '';
  var transition = '';
  var index = -1;
  var turn = 0; // cada troca invalida os temporizadores da anterior
  var timer;

  function fit() {
    stage.style.fontSize = bar.style.fontSize = Math.min(window.innerWidth / 100, window.innerHeight / 56.25) + 'px';
  }

  function next() {
    clearTimeout(timer);
    var mine = ++turn;
    if (!playlist.length) {
      index = -1;
      stage.innerHTML = '';
      idle.style.display = '';
      showFooter();
      return;
    }
    index = (index + 1) % playlist.length;
    var ad = playlist[index];
    var shown = false;
    function show(loaded) {
      if (shown || mine !== turn) return;
      shown = true;
      // imagem em tela cheia que não carregou: mantém o que está passando e segue adiante
      if (!ad.fullScreen || loaded[ad.image]) put(only(ad, loaded));
      timer = setTimeout(next, ad.seconds * 1000);
    }
    // só troca quando as fotos chegaram; sem alguma delas em 8 s, passa o anúncio sem ela
    var urls = Ad.images(ad);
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
    for (var i = 0; i < urls.length; i++) load(urls[i]);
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

  function put(ad) {
    idle.style.display = 'none';
    showFooter();
    var old = stage.lastChild;
    var el = Ad.draw(ad);
    el.className += ' ' + transition;
    stage.appendChild(el);
    document.body.style.backgroundColor = ad.background;
    setTimeout(function () { if (old && old.parentNode) old.parentNode.removeChild(old); }, 900);
  }

  function showFooter() {
    var visible = !!(info && info.footer && playlist.length);
    document.body.className = visible ? 'with-footer' : '';
    bar.innerHTML = '';
    if (!visible) return;
    var now = new Date().getTime();
    // sem internet há muito tempo, a temperatura já não vale
    var weather = Math.abs(now - infoAt) < MAX_AGE_MS ? info : {};
    bar.appendChild(Ad.footer(now + clockAhead, weather));
  }

  function refreshInfo() {
    var request = new XMLHttpRequest();
    request.open('GET', '/tv/info');
    request.timeout = 10000;
    request.onload = function () {
      if (request.status !== 200) return;
      try {
        info = JSON.parse(request.responseText);
      } catch (e) {
        return;
      }
      infoAt = new Date().getTime();
      clockAhead = info.clock - infoAt;
      showFooter();
    };
    request.send();
  }

  function refresh() {
    refreshInfo();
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
          transition = data.transition;
        } catch (e) {
          return;
        }
        signature = request.responseText;
        index = -1;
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
  setInterval(showFooter, 1000);
})();
