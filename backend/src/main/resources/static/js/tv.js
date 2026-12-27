// Player da TV. ES5 de propósito: muitas TVs têm navegador antigo.
(function () {
  var REFRESH_MS = 15000;
  var stage = document.getElementById('stage');
  var idle = document.getElementById('idle');
  var playlist = [];
  var signature = '';
  var transition = '';
  var index = -1;
  var turn = 0; // cada troca invalida os temporizadores da anterior
  var timer;

  function fit() {
    stage.style.fontSize = Math.min(window.innerWidth / 100, window.innerHeight / 56.25) + 'px';
  }

  function next() {
    clearTimeout(timer);
    var mine = ++turn;
    if (!playlist.length) {
      index = -1;
      stage.innerHTML = '';
      idle.style.display = '';
      return;
    }
    index = (index + 1) % playlist.length;
    var ad = playlist[index];
    var shown = false;
    function show(withPhoto) {
      if (shown || mine !== turn) return;
      shown = true;
      // imagem em tela cheia que não carregou: mantém o que está passando e segue adiante
      if (withPhoto || !ad.fullScreen) put(withPhoto ? ad : withoutPhoto(ad));
      timer = setTimeout(next, ad.seconds * 1000);
    }
    if (!ad.image) return show(false);
    // só troca quando a foto chegou; sem ela em 8 s, passa o anúncio só com o texto
    var photo = new Image();
    photo.onload = function () { show(true); };
    photo.onerror = function () { show(false); };
    photo.src = ad.image;
    setTimeout(function () { show(false); }, 8000);
  }

  function withoutPhoto(ad) {
    return { title: ad.title, subtitle: ad.subtitle, badge: ad.badge, background: ad.background, ink: ad.ink };
  }

  function put(ad) {
    idle.style.display = 'none';
    var old = stage.lastChild;
    var el = Ad.draw(ad);
    el.className += ' ' + transition;
    stage.appendChild(el);
    document.body.style.backgroundColor = ad.background;
    setTimeout(function () { if (old && old.parentNode) old.parentNode.removeChild(old); }, 900);
  }

  function refresh() {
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
})();
