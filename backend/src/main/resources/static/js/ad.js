// Desenha um anúncio. ES5 de propósito: roda também no navegador de TVs antigas.
var Ad = (function () {
  function part(parent, className, text) {
    var el = document.createElement('div');
    el.className = className;
    if (text) el.textContent = text;
    parent.appendChild(el);
    return el;
  }

  // ad: { title, subtitle, badge, background, ink, image, fullScreen }
  function draw(ad) {
    var el = document.createElement('div');
    if (ad.fullScreen && ad.image) {
      el.className = 'ad';
      el.style.backgroundColor = ad.background;
      part(el, 'ad-full').style.backgroundImage = 'url("' + ad.image + '")';
      return el;
    }
    el.className = 'ad' + (ad.image ? ' ad-with-photo' : '');
    el.style.backgroundColor = ad.background;
    el.style.color = ad.ink;
    part(el, 'ad-arches');
    if (ad.image) part(el, 'ad-photo').style.backgroundImage = 'url("' + ad.image + '")';
    var text = part(el, 'ad-text');
    if (ad.badge) {
      var badge = part(text, 'ad-badge', ad.badge);
      badge.style.backgroundColor = ad.ink;
      badge.style.color = ad.background;
    }
    var size = ad.title.length > 36 ? ' ad-title-long' : ad.title.length > 18 ? ' ad-title-medium' : '';
    part(text, 'ad-title' + size, ad.title);
    if (ad.subtitle) part(text, 'ad-subtitle', ad.subtitle);
    return el;
  }

  function preview(box, ad) {
    box.innerHTML = '';
    var el = draw(ad);
    el.style.fontSize = box.clientWidth / 100 + 'px';
    box.appendChild(el);
  }

  function previews() {
    var boxes = document.querySelectorAll('.ad-preview[data-title]');
    for (var i = 0; i < boxes.length; i++) {
      var b = boxes[i];
      preview(b, {
        title: b.getAttribute('data-title'),
        subtitle: b.getAttribute('data-subtitle'),
        badge: b.getAttribute('data-badge'),
        background: b.getAttribute('data-background'),
        ink: b.getAttribute('data-ink'),
        image: b.getAttribute('data-image'),
        fullScreen: b.getAttribute('data-full') === 'true'
      });
    }
  }

  previews();
  window.addEventListener('resize', previews);
  return { draw: draw, preview: preview };
})();
