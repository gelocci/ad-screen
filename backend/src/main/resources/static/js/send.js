// A página de mandar foto e recado, aberta pelo QR code da TV.
(() => {
  const find = id => document.getElementById(id);
  const form = find('send');
  const file = find('photo');
  const text = find('text');
  const say = message => { find('note').textContent = message; };
  let photo = null;
  let turn = 0;

  // Foto de celular vem enorme: reduz aqui. O canvas também acerta a rotação e descarta os dados de localização.
  async function shrink(original) {
    const url = URL.createObjectURL(original);
    try {
      const img = new Image();
      img.src = url;
      await img.decode();
      const scale = Math.min(1, 1600 / Math.max(img.naturalWidth, img.naturalHeight));
      const canvas = document.createElement('canvas');
      canvas.width = Math.round(img.naturalWidth * scale);
      canvas.height = Math.round(img.naturalHeight * scale);
      const paper = canvas.getContext('2d');
      paper.fillStyle = '#fff';
      paper.fillRect(0, 0, canvas.width, canvas.height);
      paper.drawImage(img, 0, 0, canvas.width, canvas.height);
      return await new Promise((done, fail) => canvas.toBlob(blob => blob ? done(blob) : fail(), 'image/jpeg', 0.86));
    } finally {
      URL.revokeObjectURL(url);
    }
  }

  function show() {
    const old = find('frame').querySelector('img');
    if (old) {
      URL.revokeObjectURL(old.src);
      old.remove();
    }
    find('frame').querySelector('span').hidden = !!photo;
    if (photo) find('frame').append(Object.assign(new Image(), { src: URL.createObjectURL(photo), alt: 'A foto escolhida. Toque para trocar.' }));
  }

  if (file) file.addEventListener('change', async () => {
    if (!file.files[0]) return;
    const mine = ++turn;
    const button = form.querySelector('button');
    button.disabled = true;
    say('');
    try {
      const small = await shrink(file.files[0]);
      if (mine === turn) photo = small;
    } catch (e) {
      if (mine === turn) {
        photo = null;
        say('Não consegui abrir esta foto. Tente outra.');
      }
    }
    if (mine !== turn) return;
    file.value = ''; // escolher a mesma de novo também vale
    button.disabled = false;
    show();
  });

  form.addEventListener('submit', async e => {
    e.preventDefault();
    if (!photo && !(text && text.value.trim())) return say(!text ? 'Escolha uma foto.' : file ? 'Escolha uma foto ou escreva um recado.' : 'Escreva um recado.');
    const body = new FormData();
    if (photo) body.append('photo', photo, 'foto.jpg');
    if (text) body.append('text', text.value);
    body.append('name', find('name').value);
    const button = form.querySelector('button');
    button.disabled = true;
    button.textContent = 'Enviando';
    say('');
    const response = await fetch(location.pathname, { method: 'POST', body }).catch(() => null);
    button.disabled = false;
    button.textContent = 'Enviar';
    if (!response) return say('Sem resposta. Confira a internet e tente de novo.');
    if (response.status === 410) return location.reload();
    if (!response.ok) return say([400, 429].includes(response.status) ? await response.text() : 'Não consegui enviar. Tente de novo.');
    form.hidden = true;
    find('done').hidden = false;
    find('done').querySelector('p').focus();
  });

  find('another').addEventListener('click', () => {
    photo = null;
    if (file) show();
    if (text) text.value = '';
    find('done').hidden = true;
    form.hidden = false;
  });
})();
