// Player da TV. ES5 de propósito: muitas TVs têm navegador antigo.
(function () {
  var REFRESH_MS = 15000;
  var tv = document.getElementById('tv'); // tudo o que aparece: na TV em pé, gira inteiro
  var stage = document.getElementById('stage');
  var idle = document.getElementById('idle');
  var side = document.getElementById('side');
  var bar = document.getElementById('bar');
  var cover = document.getElementById('cover'); // por cima de tudo: o número desta TV ou a tela preta
  var covered = '';
  var identity = null; // o que mostrar enquanto a pessoa procura esta TV: { number, name, place, city, until }
  var info = null;
  var version = null;
  var clockAhead = 0; // quanto a hora certa está à frente do relógio da TV
  var infoAt = 0;
  var VALUES_AGE_MS = 5 * 60 * 1000;
  var valuesAt = 0; // quando chegaram os valores das APIs
  var valuesFull = false;
  var MAX_AGE_MS = 3 * 3600 * 1000;
  var playlist = [];
  var columns = 1;
  var signature = '';
  var entered = 0; // quantas trocas esta TV já variou
  var entrance = ''; // a última transição usada
  var index = 0; // o próximo a entrar
  var current = 0; // onde começou o slide atual
  var turn = 0; // cada troca invalida os temporizadores da anterior
  var timer;
  var assembling;
  var standing = ''; // na TV em pé, o lado dela que ficou para cima: 'LEFT' ou 'RIGHT'
  var wall = null; // o lugar desta TV no painel, se ela estiver em um
  var photos = {}; // no painel: as fotos da programação que já carregaram
  var drawn = {}; // o que o rodapé e a coluna mostram agora, para só redesenhar quando muda
  var edition = null; // as notícias: { version, until, topics }
  var turns = {}; // quantas notícias ou páginas cada anúncio já mostrou
  var clockShown = false; // o anúncio na tela já mostra a hora, então a coluna e o rodapé não repetem
  var newsGroup = 0; // quais manchetes correm no rodapé
  var teaser = null; // o que o rodapé mostra em "A seguir"
  var onScreen = ''; // o anúncio que o painel de controle vê em "Passando agora"
  var opened = ticks();
  var page = new Date().getTime() + '-' + Math.random().toString(36).slice(2, 10); // esta abertura da página
  var closedBefore = remember('adscreen-closed'); // a página anterior foi fechada, e não cortada com a TV
  var failed = 0; // avisos que não saíram desde o último que deu certo
  var refused = 0; // e os que o servidor não aceitou
  var trip = 0; // quantos milissegundos o último aviso levou para ir e voltar
  var plays = {}; // quantas vezes cada anúncio passou desde o último aviso que deu certo
  var CALL_MS = 8000; // por quanto tempo a senha chamada fica por cima do que passava
  var calls = {}; // as senhas de cada anúncio, na mesma lista sempre: a peça que está na tela a relê a cada segundo
  var murals = {}; // as fotos e os recados, do mesmo jeito: { qr, posts }
  var places = {}; // as lojas das avaliações do Google, pelo id
  var polls = {}; // as enquetes, do mesmo jeito: { qr, votes }
  var called = null; // a chamada que está na frente: { ad, until }
  var heard = {}; // a última chamada que esta TV viu de cada anúncio
  var ending = 0; // quando o anúncio da tela dá a vez
  var lap = -1; // no painel: a vez que já foi contada

  // Lê, grava (value) ou apaga (null). Há TVs em que a página não pode guardar nada.
  function remember(key, value) {
    try {
      if (value === undefined) return localStorage.getItem(key);
      if (value === null) localStorage.removeItem(key);
      else localStorage.setItem(key, value);
    } catch (e) { /* fica sem saber */ }
    return null;
  }

  function count(ad) {
    if (!closed()) plays[ad.id] = (plays[ad.id] || 0) + 1;
  }

  // Avisa que a TV está ligada, o que tem na tela e o que ela passou. Se falhar, vai tudo no próximo aviso.
  function signal() {
    var sent = ticks();
    var counted = plays;
    plays = {};
    var list = [];
    for (var id in counted) list.push(id + ':' + counted[id]);
    var ratio = window.devicePixelRatio || 1;
    var body = ['page=' + page, 'up=' + Math.round(sent - opened), 'failed=' + failed, 'refused=' + refused,
      'closed=' + !!closedBefore, 'size=' + Math.round(screen.width * ratio) + '+x+' + Math.round(screen.height * ratio), 'plays=' + list.join()];
    if (trip) body.push('trip=' + trip);
    var request = new XMLHttpRequest();
    function again() {
      for (var id in counted) plays[id] = (plays[id] || 0) + counted[id];
    }
    request.open('POST', '/tv/signal' + (onScreen && !closed() ? '?ad=' + onScreen : ''));
    request.setRequestHeader('Content-Type', 'application/x-www-form-urlencoded');
    request.timeout = 10000;
    request.onerror = request.ontimeout = function () {
      failed++;
      again();
    };
    request.onload = function () {
      if (request.status !== 204) {
        refused++;
        return again();
      }
      failed = refused = 0;
      trip = Math.max(1, Math.round(ticks() - sent));
      if (closedBefore) closedBefore = remember('adscreen-closed', null);
    };
    request.send(body.join('&'));
  }

  function nowShowing(ad) {
    var id = ad ? ad.id : '';
    if (id === onScreen) return;
    onScreen = id;
    signal();
  }

  function fit() {
    var width = window.innerWidth;
    var height = window.innerHeight;
    var turn = standing && width > height; // o aparelho que já entrega a imagem em pé não precisa
    if (turn) {
      width = window.innerHeight;
      height = window.innerWidth;
    }
    tv.style.width = turn ? width + 'px' : '';
    tv.style.height = turn ? height + 'px' : '';
    tv.style.webkitTransform = tv.style.transform = !turn ? ''
      : standing === 'LEFT' ? 'rotate(-90deg) translateX(-100%)' : 'rotate(90deg) translateY(-100%)';
    stage.style.fontSize = side.style.fontSize = bar.style.fontSize =
      (standing ? Math.min(width / 56.25, height / 100) : Math.min(width / 100, height / 56.25)) + 'px';
    cover.style.fontSize = Math.min(width / 100, height / 56.25) + 'px';
    if (!wall) Ad.fill(stage);
  }

  // não anda para trás nem pula quando a TV acerta o próprio relógio
  function ticks() {
    return window.performance && performance.now ? performance.now() : new Date().getTime();
  }

  function clock() { return ticks() + clockAhead; }

  // sem internet há muito tempo, o tempo da cidade já não vale
  function live() {
    var fresh = info && Math.abs(ticks() - infoAt) < MAX_AGE_MS;
    return fresh ? { clock: clock(), city: info.city, temperature: info.temperature, icon: info.icon, forecast: info.forecast }
      : { clock: clock() };
  }

  // Fora do horário da loja, ou com o tempo pago vencido. A conta é da TV, para valer também sem internet.
  function closed() {
    if (info && info.ends && clock() >= info.ends) return true;
    var hours = info && info.hours;
    if (!hours) return false;
    var minute = Math.floor(clock() / 60000) % 1440;
    var early = minute < hours.opens;
    var late = minute >= hours.closes;
    return hours.opens < hours.closes ? early || late : early && late;
  }

  // Durante a montagem do painel, os números do painel ficam à mostra.
  function showCover() {
    var assemblingNow = wall && wall.number;
    if (identity && identity.until <= ticks()) identity = null;
    var state = assemblingNow ? '' : identity ? JSON.stringify([identity.number, identity.name, identity.place, identity.city])
      : closed() ? 'closed' : '';
    if (state === covered) return;
    covered = state;
    cover.innerHTML = '';
    cover.style.display = state ? 'block' : 'none';
    if (state && identity) cover.appendChild(Ad.identity(identity));
    signal();
  }

  function refreshIdentity() {
    var request = new XMLHttpRequest();
    request.open('GET', '/tv/identity');
    request.timeout = 5000;
    request.onload = function () {
      if (request.status !== 200 && request.status !== 204) return;
      if (request.getResponseHeader('X-AdScreen-Test')) signal(); // alguém clicou em Testar
      try {
        identity = request.status === 200 ? JSON.parse(request.responseText) : null;
      } catch (e) {
        return;
      }
      if (identity) identity.until = ticks() + identity.left;
      showCover();
    };
    request.send();
  }

  // As notícias dos assuntos do anúncio, uma de cada assunto por vez.
  function newsOf(ad) {
    return Ad.headlines(topicsNow(), ad.topics);
  }

  function topicsNow() { return edition && edition.until > clock() ? edition.topics : []; }

  // O que as peças do formato livre mostram: parte vem com o anúncio, e as notícias e a bolsa, à parte.
  function feedsOf(ad) {
    var feeds = {};
    for (var key in ad.feeds) feeds[key] = ad.feeds[key];
    if (Ad.uses(ad.art, 'TICKET')) feeds.tickets = calls[ad.id] = calls[ad.id] || [];
    if (Ad.uses(ad.art, 'POLL') && feeds.poll) {
      var poll = polls[ad.id] = polls[ad.id] || {};
      poll.qr = feeds.poll.qr;
      feeds.poll = poll;
    }
    if (Ad.uses(ad.art, 'MURAL') && feeds.mural) {
      var mural = murals[ad.id] = murals[ad.id] || {};
      mural.qr = feeds.mural.qr;
      feeds.mural = mural;
    }
    if (Ad.uses(ad.art, 'NEWS')) feeds.topics = topicsNow();
    if (Ad.uses(ad.art, 'REVIEWS')) feeds.places = places;
    if (Ad.uses(ad.art, 'TRAFFIC')) feeds.roads = info && Math.abs(ticks() - infoAt) < MAX_AGE_MS ? info.roads : null;
    if (Ad.uses(ad.art, 'UV') || Ad.uses(ad.art, 'SUN')) feeds.sky = info && Math.abs(ticks() - infoAt) < MAX_AGE_MS ? info.sky : null;
    if (Ad.uses(ad.art, 'MARKET')) feeds.market = info && Math.abs(ticks() - infoAt) < MAX_AGE_MS ? info.market : [];
    return feeds;
  }

  // O que passa no rodapé livre, com o que chega à parte.
  function stripNow() {
    var strip = {};
    for (var key in info.footer.strip) strip[key] = info.footer.strip[key];
    strip.feeds = {};
    for (key in info.footer.strip.feeds) strip.feeds[key] = info.footer.strip.feeds[key];
    if (strip.show.indexOf('NEWS') >= 0) strip.feeds.topics = topicsNow();
    if (strip.show.indexOf('MARKET') >= 0) strip.feeds.market = Math.abs(ticks() - infoAt) < MAX_AGE_MS ? info.market : [];
    return strip;
  }

  // O que o anúncio mostra em cada vez que aparece: uma notícia ou uma página de aniversariantes. No formato livre, vai o número da vez.
  function momentsOf(ad) {
    return ad.format === 'NEWS' ? newsOf(ad) : ad.format === 'BIRTHDAYS' ? Ad.birthdayPages(ad) : [];
  }

  function nextMoment(ad) {
    if (ad.art) return turns[ad.id] = (turns[ad.id] || 0) + 1;
    var list = momentsOf(ad);
    if (!list.length) return null;
    var shown = turns[ad.id] || 0;
    turns[ad.id] = shown + 1;
    return list[shown % list.length];
  }

  function worthShowing(ad) {
    if (ad.agenda && ad.agenda.until <= clock()) return false; // sem internet desde ontem
    if (ad.format === 'NEWS' || ad.format === 'BIRTHDAYS') return momentsOf(ad).length > 0;
    if (ad.art && !Ad.worth({ art: ad.art, feeds: feedsOf(ad) }, clock())) return false;
    return !ad.endsAt || ad.endsAt > clock();
  }

  // Os próximos count anúncios que ainda valem, sem repetir, e a posição depois deles.
  function upcoming(from, count) {
    var ads = [];
    var i = 0;
    for (; i < playlist.length && ads.length < count; i++) {
      var ad = playlist[(from + i) % playlist.length];
      if (worthShowing(ad)) ads.push(ad);
    }
    return { ads: ads, after: playlist.length ? (from + i) % playlist.length : 0 };
  }

  function advance() { next(true); }

  // onTime: o tempo do anúncio acabou. Nas outras vezes, algo mudou e a tela é montada de novo.
  function next(onTime) {
    clearTimeout(timer);
    var mine = ++turn;
    // a senha chamada entra sozinha, e depois volta o que estava passando
    var call = called && called.fresh ? called : null;
    if (call) call.fresh = false;
    else called = null;
    var group = call ? { ads: [call.ad], after: current } : upcoming(index, columns);
    // um vídeo sozinho na programação recomeça sem emenda, sem ser montado de novo
    if (onTime && group.ads.length === 1 && group.ads[0].video && !group.ads[0].art && group.ads[0].id === onScreen) {
      current = index;
      index = group.after;
      count(group.ads[0]);
      timer = setTimeout(advance, group.ads[0].seconds * 1000);
      return;
    }
    if (!group.ads.length) {
      stage.innerHTML = '';
      idle.style.display = '';
      showFixed();
      nowShowing(null);
      return;
    }
    if (!call) current = index;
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
        // vídeo ou imagem em tela cheia que não carregou: mantém o que está passando e segue adiante
        if (!ad.fullScreen && !ad.video || loaded[ad.video || ad.image]) ads.push(only(ad, loaded, nextMoment(ad)));
      }
      if (call) stay = CALL_MS / 1000;
      try {
        if (ads.length) put(ads, stay);
        for (i = 0; i < ads.length; i++) count(ads[i]);
      } catch (e) { // um anúncio com defeito não trava a TV: passa logo para o seguinte
        console.error(e);
        stay = 1;
      }
      stayFor(stay * 1000);
    }
    // só troca quando as fotos chegaram; sem alguma delas em 8 s, passa o anúncio sem ela
    var urls = [];
    var videos = [];
    for (var i = 0; i < group.ads.length; i++) {
      urls = urls.concat(Ad.images(group.ads[i]));
      if (group.ads[i].video) videos.push(group.ads[i].video);
    }
    var waiting = urls.length + videos.length;
    var loaded = {};
    function settle() { if (--waiting <= 0) show(loaded); }
    function load(url) {
      var photo = new Image();
      photo.onload = function () { loaded[url] = true; settle(); };
      photo.onerror = settle;
      photo.src = url;
    }
    function loadVideo(url) {
      var video = Ad.clip(url);
      video.oncanplay = function () {
        video.oncanplay = null; // tocar e recomeçar avisam de novo
        loaded[url] = video;
        settle();
      };
      video.onerror = function () {
        if (!loaded[url]) settle();
      };
      video.load();
    }
    if (!waiting) return show(loaded);
    for (i = 0; i < urls.length; i++) load(urls[i]);
    for (i = 0; i < videos.length; i++) loadVideo(videos[i]);
    setTimeout(function () { show(loaded); }, 8000);
  }

  function stayFor(ms) {
    clearTimeout(timer);
    ending = ticks() + ms;
    timer = setTimeout(advance, ms);
  }

  // Alguém foi chamado: o anúncio da senha entra na frente, ou fica mais um pouco se já está na tela.
  function call(ad) {
    if (!worthShowing(ad)) return;
    if (wall) {
      if (wall.number) return;
      called = { ad: ad, until: ticks() + CALL_MS, since: clock() };
      return showTile();
    }
    if (onScreen === ad.id) {
      Ad.tick(document, clock());
      if (ending - ticks() < CALL_MS) stayFor(CALL_MS);
      return;
    }
    called = { ad: ad, fresh: true };
    next();
  }

  // A peça da senha, também dentro do quadro com telas.
  function ticketOf(art) {
    for (var i = 0; art && i < art.pieces.length; i++) {
      var piece = art.pieces[i];
      if (piece.what === 'TICKET') return piece;
      for (var j = 0; piece.screens && j < piece.screens.length; j++) {
        var inside = ticketOf(piece.screens[j]);
        if (inside) return inside;
      }
    }
    return null;
  }

  // latest diz qual é a última chamada. A primeira que a TV vê, ao ligar, não interrompe nada.
  function hear(ad, piece, latest) {
    var before = heard[ad.id];
    heard[ad.id] = latest;
    if (before === undefined || before === latest || !latest) return;
    if (piece.show && piece.show.indexOf('OVER') >= 0 || onScreen === ad.id) call(ad);
  }

  // As senhas chamadas pelo celular.
  function refreshCalls() {
    var wanted = false;
    for (var i = 0; i < playlist.length; i++) {
      var piece = ticketOf(playlist[i].art);
      if (piece && !piece.api) wanted = true;
    }
    if (!wanted) return;
    var request = new XMLHttpRequest();
    request.open('GET', '/tv/calls');
    request.timeout = 5000;
    request.onload = function () {
      if (request.status !== 200) return;
      var boards;
      try {
        boards = JSON.parse(request.responseText);
      } catch (e) {
        return;
      }
      for (var i = 0; i < playlist.length; i++) {
        var ad = playlist[i];
        var piece = ticketOf(ad.art);
        if (!piece || piece.api) continue;
        var fresh = [];
        for (var j = 0; j < boards.length; j++) if (boards[j].ad === ad.id) fresh = boards[j].calls;
        var list = calls[ad.id] = calls[ad.id] || [];
        list.length = 0;
        for (j = 0; j < fresh.length; j++) list.push(fresh[j]);
        hear(ad, piece, fresh.length ? String(fresh[0].serial) : '');
      }
      if (!wall && idle.style.display !== 'none' && playlist.length) next(); // só faltava alguém ser chamado
    };
    request.send();
  }

  // Os votos das enquetes. A peça que está na tela redesenha as barras no próximo segundo.
  function refreshVotes() {
    var wanted = false;
    for (var i = 0; i < playlist.length; i++) if (playlist[i].art && Ad.uses(playlist[i].art, 'POLL')) wanted = true;
    if (!wanted) return;
    var request = new XMLHttpRequest();
    request.open('GET', '/tv/votes');
    request.timeout = 5000;
    request.onload = function () {
      if (request.status !== 200) return;
      try {
        var votes = JSON.parse(request.responseText);
        for (var id in votes) (polls[id] = polls[id] || {}).votes = votes[id];
      } catch (e) { /* tenta de novo daqui a pouco */ }
    };
    request.send();
  }

  // As fotos e os recados aprovados, já com as fotos baixadas para a hora de aparecer.
  var postPhotos = {};
  function refreshPosts() {
    var wanted = false;
    for (var i = 0; i < playlist.length; i++) if (playlist[i].art && Ad.uses(playlist[i].art, 'MURAL')) wanted = true;
    if (!wanted) return;
    var request = new XMLHttpRequest();
    request.open('GET', '/tv/posts');
    request.timeout = 8000;
    request.onload = function () {
      if (request.status !== 200) return;
      try {
        var all = JSON.parse(request.responseText);
      } catch (e) {
        return;
      }
      var kept = {};
      for (var id in all) {
        (murals[id] = murals[id] || {}).posts = all[id];
        for (var j = 0; j < all[id].length; j++) {
          var url = all[id][j].photo;
          if (!url) continue;
          kept[url] = postPhotos[url] || new Image();
          if (!postPhotos[url]) kept[url].src = url;
        }
      }
      postPhotos = kept;
    };
    request.send();
  }

  // As avaliações do Google. A primeira resposta do servidor pode vir vazia: ele ainda está perguntando.
  var placesAt = 0;
  function refreshReviews() {
    var wanted = false;
    for (var i = 0; i < playlist.length; i++) if (playlist[i].art && Ad.uses(playlist[i].art, 'REVIEWS')) wanted = true;
    if (!wanted) return;
    if (placesAt && Math.abs(ticks() - placesAt) > 2 * 60 * 60 * 1000) places = {}; // sem internet há muito tempo: o Google não deixa guardar
    var request = new XMLHttpRequest();
    request.open('GET', '/tv/reviews');
    request.timeout = 8000;
    request.onload = function () {
      if (request.status !== 200) return;
      try {
        places = JSON.parse(request.responseText);
        placesAt = ticks();
      } catch (e) {
        return;
      }
      var any = false;
      for (var id in places) any = true;
      if (!any) return;
      if (!wall && idle.style.display !== 'none' && playlist.length) next();
    };
    request.send();
  }

  // As que vêm de uma API, assim que os valores mudam.
  function hearApis() {
    for (var i = 0; i < playlist.length; i++) {
      var piece = ticketOf(playlist[i].art);
      if (!piece || !piece.api) continue;
      var list = Ad.calls(piece, live());
      if (list.length) hear(playlist[i], piece, JSON.stringify(list[0]));
    }
  }

  function start() {
    clearInterval(assembling);
    document.body.className = wall ? '' : 'tv-fill'; // no painel, cada TV mostra um pedaço de medida exata
    if (!wall) return next();
    clearTimeout(timer);
    turn++;
    drawn.tile = null;
    idle.style.display = 'none';
    if (wall.number) { // o painel está sendo montado: volta logo para ver se já acabou
      stage.innerHTML = '';
      stage.appendChild(Ad.number(wall.number));
      assembling = setInterval(refreshPlaylist, 3000);
      return;
    }
    photos = {};
    for (var i = 0; i < playlist.length; i++) preload(Ad.images(playlist[i]), turn);
    syncClock(showTile);
  }

  function preload(urls, mine) {
    function load(url) {
      var photo = new Image();
      photo.onload = function () {
        if (mine !== turn) return;
        photos[url] = true;
        showTile();
      };
      photo.src = url;
    }
    for (var i = 0; i < urls.length; i++) load(urls[i]);
  }

  /*
   * No painel ninguém espera pelo vizinho: a hora do servidor diz qual anúncio passa agora e quando ele acaba,
   * e todas as TVs fazem a mesma conta.
   */
  function showTile() {
    clearTimeout(timer);
    var total = 0;
    for (var i = 0; i < playlist.length; i++) total += playlist[i].seconds * 1000;
    if (!total && !Ad.isInfoTile(wall)) return rest();
    var time = clock();
    var left = time % total;
    var slot = 0;
    while (total && left >= playlist[slot].seconds * 1000) left -= playlist[slot++].seconds * 1000;
    if (total) timer = setTimeout(showTile, Math.ceil(playlist[slot].seconds * 1000 - left) + 1);
    var ad = total ? upcoming(slot, 1).ads[0] : null;
    if (called && called.until <= ticks()) called = null;
    if (called && ad) {
      ad = called.ad;
      left = time - called.since;
      clearTimeout(timer);
      timer = setTimeout(showTile, Math.max(0, called.until - ticks()) + 1);
    }
    if (!ad && !Ad.isInfoTile(wall)) return rest();
    var thisLap = ad ? Math.floor(time / total) * playlist.length + slot : -1;
    if (ad && thisLap !== lap) count(ad);
    lap = thisLap;
    // cada volta da programação mostra a notícia ou a página seguinte, a mesma em todas as TVs
    var list = ad ? momentsOf(ad) : [];
    var moment = list.length ? list[Math.floor(time / total) % list.length] : ad && comesAndGoes(ad) ? Math.floor(time / total) : null;
    var now = live();
    now.since = time - left;
    var weather = [now.city, now.temperature, now.icon, now.forecast, new Date(now.clock).getUTCDate()];
    var key = Ad.isInfoTile(wall) ? JSON.stringify(weather) : JSON.stringify([ad.id, (ad.format === 'CLOCK' || ad.format === 'SKY') && weather, moment, ad.agenda]);
    var missing = ad ? JSON.stringify(only(ad, photos, moment)) : '';
    if (drawn.tile === key && drawn.photos === missing) return;
    var entering = drawn.tile !== key;
    drawn.tile = key;
    drawn.photos = missing;
    nowShowing(ad);
    idle.style.display = 'none';
    var old = stage.lastChild;
    // quantas trocas já houve desde sempre: o mesmo número, e a mesma transição, em todas as TVs do painel
    var enter = ad && (ad.transition || Ad.varied(Math.floor(time / total) * playlist.length + slot));
    var el = Ad.tile(ad && only(ad, photos, moment), now, wall, entering && old ? enter : '');
    stage.appendChild(el);
    document.body.style.backgroundColor = ad ? ad.background : '';
    leave(old);
  }

  // As peças que sumiram precisam voltar quando o anúncio passa de novo, e as que se atualizam seguem adiante.
  function comesAndGoes(ad) {
    for (var i = 0; ad.art && i < ad.art.pieces.length; i++) {
      var piece = ad.art.pieces[i];
      if (piece.arrive || piece.leave || piece.crooked || piece.kind === 'BOARD' || piece.kind === 'FEED') return true;
    }
    return false;
  }

  function rest() {
    drawn.tile = null;
    nowShowing(null);
    stage.innerHTML = '';
    idle.style.display = '';
  }

  /*
   * Pergunta a hora algumas vezes e fica com a resposta mais rápida, que é a que menos erra.
   * Repete de tempos em tempos, porque o relógio de cada TV anda em um passo um pouco diferente.
   */
  function syncClock(then) {
    var mine = turn;
    var best = Infinity;
    var asked = 0;
    function ask() {
      if (mine !== turn) return;
      var sent = ticks();
      var request = new XMLHttpRequest();
      request.open('GET', '/tv/time');
      request.timeout = 5000;
      request.onload = function () {
        var trip = ticks() - sent;
        if (mine === turn && request.status === 200 && trip < best) {
          best = trip;
          clockAhead = Number(request.responseText) + trip / 2 - ticks();
        }
        again();
      };
      request.onerror = request.ontimeout = again;
      request.send();
    }
    function again() {
      if (mine !== turn) return;
      if (++asked < 8) return setTimeout(ask, 100);
      then();
      setTimeout(function () { if (mine === turn) syncClock(showTile); }, 5 * 60000);
    }
    ask();
  }

  // Sai quando o novo já cobriu a tela.
  function leave(old) {
    setTimeout(function () {
      if (!old || !old.parentNode) return;
      Ad.release(old);
      old.parentNode.removeChild(old);
    }, 900);
  }

  // o mesmo anúncio, sem as fotos que não carregaram e com a notícia da vez
  function only(ad, loaded, moment) {
    var copy = {};
    for (var key in ad) copy[key] = ad[key];
    if (!loaded[ad.image]) copy.image = null;
    if (ad.video && loaded[ad.video]) copy.clip = loaded[ad.video];
    copy.news = ad.format === 'NEWS' ? moment : null;
    copy.page = ad.format === 'BIRTHDAYS' ? moment : null;
    if (ad.art) {
      copy.lap = moment;
      copy.feeds = feedsOf(ad);
    }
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
    nowShowing(ads[0]);
    idle.style.display = 'none';
    teaser = following();
    if (teaser) teaser.seconds = seconds;
    if (info && info.footer && info.footer.kind === 'NEXT') drawn.bar = null;
    var hasClock = false;
    for (var i = 0; i < ads.length; i++) if (ads[i].format === 'CLOCK') hasClock = true;
    var mine = turn;
    // o que sai espera o anúncio novo cobrir a tela
    if (hasClock && !clockShown && stage.lastChild) setTimeout(function () {
      if (mine !== turn) return;
      clockShown = true;
      showFixed();
    }, 800);
    else clockShown = hasClock;
    showFixed();
    var old = stage.lastChild;
    var el = standing ? Ad.standingSlide(ads, live(), Ad.below(columnBeside(hasClock), footerBelow(hasClock)))
      : Ad.slide(ads, live(), !!columnBeside(hasClock), !!footerBelow(hasClock));
    entrance = ads[0].transition || another();
    el.className += ' ' + entrance;
    stage.appendChild(el);
    Ad.fill(el);
    document.body.style.backgroundColor = ads[0].background;
    leave(old);
  }

  function another() {
    if (Ad.varied(entered) === entrance) entered++; // um anúncio com transição própria acabou de usar esta
    return Ad.varied(entered++);
  }

  // Ao lado do anúncio de hora, a coluna fica só com o logo, o QR code e o recado. Sem nenhum deles, ela sai.
  function columnBeside(hasClock) {
    var column = info && info.column;
    if (!column) return null;
    var days = live().forecast;
    return !hasClock ? { text: column.text, qr: column.qr, logo: column.logo, forecast: column.forecast && !!(days && days.length) }
      : column.text || column.qr || column.logo ? { text: column.text, qr: column.qr, logo: column.logo, bare: true } : null;
  }

  // Embaixo do anúncio de hora, sai o rodapé que mostraria a hora de novo.
  function footerBelow(hasClock) {
    var footer = info && info.footer;
    if (footer && footer.kind === 'NEWS') footer = newsFooter();
    if (footer && footer.kind === 'FREE') footer = freeFooter();
    if (!footer || !hasClock) return footer;
    var forecast = live().forecast;
    var repeats = footer.kind === 'INFO' || footer.kind === 'NEXT' && !teaser ||
      footer.kind === 'FORECAST' && !(forecast && forecast.length);
    return repeats ? null : footer;
  }

  // Poucas manchetes de cada vez, para a faixa não ficar comprida demais para a TV. Sem notícias, mostra a hora.
  function newsFooter() {
    var news = newsOf({ topics: [] });
    if (!news.length) return { kind: 'INFO' };
    var groups = Math.ceil(news.length / 4);
    var from = newsGroup % groups * 4;
    var phrases = [];
    for (var i = from; i < Math.min(from + 4, news.length); i++) phrases.push(news[i].title + ' (' + news[i].source + ')');
    return { kind: 'NEWS', phrases: phrases };
  }

  // Sem nada para passar, mostra a hora.
  function freeFooter() {
    var strip = stripNow();
    var now = live();
    now.feeds = strip.feeds;
    return Ad.strips(strip, now).length ? { kind: 'FREE', strip: strip } : { kind: 'INFO' };
  }

  function nextNews() {
    newsGroup++;
    drawn.bar = null;
    showFixed();
  }

  // Coluna e rodapé, que não saem na troca de anúncio.
  function showFixed() {
    var on = info && !wall && idle.style.display === 'none';
    var now = live();
    var weather = [now.city, now.temperature, now.icon, now.forecast, new Date(now.clock).getUTCDate()];
    var column = columnBeside(clockShown);
    var footer = footerBelow(clockShown);
    redraw(side, on && column && [column, footer && footer.kind, weather], function () {
      column.standing = !!standing;
      column.bottom = Ad.footerHeight(footer);
      return Ad.column(now, column, !!footer);
    });
    // frases correndo não dependem do tempo, e recomeçariam do início
    var running = footer && (footer.kind === 'TICKER' || footer.kind === 'NEWS');
    if (footer && footer.kind === 'FREE') { // acerta a hora e os valores sozinho; só a cidade e o tempo pedem outro
      now.feeds = footer.strip.feeds;
      weather = [now.city, now.temperature];
    }
    redraw(bar, on && footer && [footer, running || weather], function () {
      var el = Ad.footer(now, footer, teaser, !!standing);
      if (footer.kind === 'NEWS') el.firstChild.onanimationiteration = el.firstChild.onwebkitanimationiteration = nextNews;
      return el;
    });
  }

  function redraw(box, content, draw) {
    var key = content ? JSON.stringify(content) : '';
    if (drawn[box.id] === key) return;
    drawn[box.id] = key;
    box.innerHTML = '';
    try {
      if (content) box.appendChild(draw());
    } catch (e) { // sem a coluna ou o rodapé, os anúncios continuam
      console.error(e);
    }
  }

  function following() {
    var ads = upcoming(index, 1).ads;
    // com um anúncio só, ou todos na tela, não há próximo
    return playlist.length > columns && ads.length ? Ad.teaser(ads[0]) : null;
  }

  var lastShape = '0,false,0';

  // Ligar ou desligar o rodapé ou a coluna muda o tamanho do anúncio.
  function reshaped() {
    var shape = [Ad.footerHeight(footerBelow(false)), !!columnBeside(false), Ad.columnHeight(columnBeside(false))].join();
    var changed = shape !== lastShape;
    lastShape = shape;
    return changed;
  }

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
    infoAt = ticks();
    if (!wall) clockAhead = info.clock - infoAt;
    showCover();
    if (reshaped() && playlist.length && !wall) {
      index = current;
      next();
    } else {
      showFixed();
    }
  }

  // Só as TVs com notícias na programação ou no rodapé buscam, e só quando muda.
  function refreshNews() {
    var footer = info && info.footer;
    var wanted = !!(footer && (footer.kind === 'NEWS' || footer.kind === 'FREE' && footer.strip.show.indexOf('NEWS') >= 0));
    for (var i = 0; i < playlist.length; i++) if (playlist[i].format === 'NEWS' || playlist[i].art && Ad.uses(playlist[i].art, 'NEWS')) wanted = true;
    if (!wanted || !info || !info.news || edition && edition.version === info.news) return;
    var request = new XMLHttpRequest();
    request.open('GET', '/tv/news');
    request.timeout = 10000;
    request.onload = function () {
      if (request.status !== 200) return;
      try {
        edition = JSON.parse(request.responseText);
      } catch (e) {
        return;
      }
      if (!wall && reshaped() && playlist.length) {
        index = current;
        return next();
      }
      if (idle.style.display === 'none') return;
      if (!wall) next(); // só faltavam as notícias
      else if (!wall.number) showTile();
    };
    request.send();
  }

  // Os valores das APIs. every: a mais apressada de todas, em segundos.
  function apiEvery() {
    var strip = info && info.footer && info.footer.strip;
    var every = strip && strip.api ? strip.api.every : 0;
    function look(art) {
      for (var i = 0; i < art.pieces.length; i++) {
        var piece = art.pieces[i];
        if (piece.api) every = every ? Math.min(every, piece.api.every) : piece.api.every;
        for (var j = 0; piece.screens && j < piece.screens.length; j++) look(piece.screens[j]);
      }
    }
    for (var i = 0; i < playlist.length; i++) if (playlist[i].art) look(playlist[i].art);
    return every;
  }

  function refreshValues() {
    var every = apiEvery();
    if (!every) return;
    if (valuesAt && ticks() - valuesAt > VALUES_AGE_MS) Ad.feed({}); // sem internet, uma senha velha confunde
    // o servidor responde com o que tem e busca depois: enquanto falta algum valor, pergunta de novo logo
    if (valuesFull && ticks() - valuesAt < Math.min(every, 60) * 1000 - 500) return;
    var request = new XMLHttpRequest();
    request.open('GET', '/tv/values');
    request.timeout = 4500;
    request.onload = function () {
      if (request.status !== 200) return;
      var values;
      try {
        values = JSON.parse(request.responseText);
      } catch (e) {
        return;
      }
      valuesAt = ticks();
      valuesFull = true;
      for (var key in values) {
        var some = false;
        for (var field in values[key]) some = true;
        if (!some) valuesFull = false;
      }
      Ad.feed(values);
      hearApis();
      if (!wall && reshaped() && playlist.length) {
        index = current;
        next();
      } else if (!wall && idle.style.display !== 'none' && playlist.length) {
        next(); // só faltavam os valores
      }
    };
    request.send();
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
          wall = data.wall;
          standing = wall || data.mount === 'LYING' ? '' : data.mount.replace('STANDING_', '');
        } catch (e) {
          return;
        }
        signature = request.responseText;
        index = 0;
        fit();
        drawn = {};
        start();
        valuesFull = false;
        refreshValues();
        refreshVotes();
        refreshPosts();
        refreshReviews();
        setTimeout(refreshReviews, 5000);
      }
      refreshNews();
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
  // desligar a TV corta a página sem passar por aqui
  window.addEventListener('pagehide', function () { remember('adscreen-closed', '1'); });
  window.addEventListener('pageshow', function (e) { if (e.persisted) remember('adscreen-closed', null); });
  fit();
  refresh();
  setInterval(refresh, REFRESH_MS);
  setInterval(refreshValues, 5000);
  signal();
  setInterval(signal, REFRESH_MS);
  refreshIdentity();
  setInterval(refreshIdentity, 4000);
  setInterval(refreshCalls, 2000);
  setInterval(refreshVotes, 5000);
  setInterval(refreshPosts, 10000);
  setInterval(refreshReviews, 60000);
  setInterval(function () {
    if (wall && !wall.number && drawn.tile) showTile(); // o tempo da cidade pode ter mudado
    showFixed();
    showCover();
    Ad.tick(document, clock());
  }, 1000);
})();
