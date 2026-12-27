// Mostra a transição escolhida com dois anúncios de exemplo.
(function () {
  const box = document.getElementById('transition-demo');
  if (!box) return;
  const select = document.getElementById('transition');
  const samples = [
    { format: 'TEXT', title: 'Pão quentinho', background: '#d8141c', ink: '#ffffff' },
    { format: 'TEXT', title: 'Café passado', background: '#ffd21a', ink: '#12123a' }
  ];
  let turn = 0;

  function add(className) {
    const el = Ad.draw(samples[turn++ % 2]);
    el.className += ' ' + className;
    el.style.fontSize = box.clientWidth / 100 + 'px';
    box.appendChild(el);
    while (box.querySelectorAll('.ad').length > 2) box.removeChild(box.querySelector('.ad'));
  }

  const play = () => add(select.selectedOptions[0].dataset.css);
  // rodapé com a hora deste computador e uma temperatura de exemplo
  const footer = document.getElementById('footer');
  const city = document.getElementById('city');
  function drawFooter() {
    const on = footer.value === 'INFO';
    const old = box.querySelector('.ad-footer');
    if (old) old.remove();
    box.classList.toggle('with-footer', on);
    document.getElementById('city-group').hidden = !on;
    if (!on) return;
    const now = new Date();
    const place = city.value.replace(/,[^,]*$/, '').trim();
    const el = Ad.footer(now.getTime() - now.getTimezoneOffset() * 60000,
      place ? { city: place, temperature: 27, icon: 'sun' } : {});
    el.style.fontSize = box.clientWidth / 100 + 'px';
    box.appendChild(el);
  }

  let search;
  city.addEventListener('input', () => {
    drawFooter();
    clearTimeout(search);
    search = setTimeout(async () => {
      const answer = await fetch(city.dataset.search + '?q=' + encodeURIComponent(city.value));
      if (!answer.ok) return;
      document.getElementById('cities').replaceChildren(...(await answer.json()).map(name => new Option('', name)));
    }, 200);
  });
  footer.addEventListener('change', drawFooter);

  add('');
  drawFooter();
  select.addEventListener('change', play);
  document.getElementById('transition-play').addEventListener('click', play);
})();
