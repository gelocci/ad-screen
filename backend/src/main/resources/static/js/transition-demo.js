// Mostra a transição escolhida com dois anúncios de exemplo.
(function () {
  const box = document.getElementById('transition-demo');
  if (!box) return;
  const select = document.getElementById('transition');
  const samples = [
    { title: 'Pão quentinho', background: '#d8141c', ink: '#ffffff' },
    { title: 'Café passado', background: '#ffd21a', ink: '#12123a' }
  ];
  let turn = 0;

  function add(className) {
    const el = Ad.draw(samples[turn++ % 2]);
    el.className += ' ' + className;
    el.style.fontSize = box.clientWidth / 100 + 'px';
    box.appendChild(el);
    while (box.children.length > 2) box.removeChild(box.firstChild);
  }

  const play = () => add(select.selectedOptions[0].dataset.css);
  add('');
  select.addEventListener('change', play);
  document.getElementById('transition-play').addEventListener('click', play);
})();
