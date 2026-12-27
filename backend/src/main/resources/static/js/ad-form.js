(function () {
  const form = document.getElementById('ad-form');
  const live = document.getElementById('live');
  const file = document.getElementById('image');
  const remove = document.getElementById('removeImage');
  const MAX_SIDE = 1920;
  const MAX_BYTES = 4.5 * 1024 * 1024;
  let chosen = null;

  // na imagem própria, o título só identifica o anúncio no painel
  function applyFormat(full) {
    form.querySelectorAll('[data-only-template]').forEach(el => { el.hidden = full; });
    if (full && remove) remove.checked = false;
    document.getElementById('title-label').textContent = full ? 'Nome do anúncio (não aparece na TV)' : 'Título';
    document.getElementById('image-label').textContent = full ? 'Imagem (JPG ou PNG)' : 'Foto (JPG ou PNG, até 5 MB)';
    document.getElementById('image-help').hidden = !full;
    file.required = full && !live.dataset.savedImage;
  }

  function refresh() {
    const full = form.querySelector('[name=fullScreen]:checked').value === 'true';
    applyFormat(full);
    const color = form.querySelector('[name=color]:checked');
    Ad.preview(live, {
      fullScreen: full,
      title: (!full && form.title.value) || (full ? 'Escolha a imagem' : 'Seu título aqui'),
      subtitle: full ? '' : form.subtitle.value,
      badge: full ? '' : form.badge.value,
      background: color.dataset.background,
      ink: color.dataset.ink,
      image: chosen || (remove && remove.checked ? null : live.dataset.savedImage)
    });
  }

  // Foto de celular vem enorme: reduz aqui. O canvas também acerta a rotação e descarta os dados de localização.
  async function shrink(original) {
    const url = URL.createObjectURL(original);
    try {
      const img = new Image();
      img.src = url;
      await img.decode();
      const scale = Math.min(1, MAX_SIDE / Math.max(img.naturalWidth, img.naturalHeight));
      const canvas = document.createElement('canvas');
      canvas.width = Math.round(img.naturalWidth * scale);
      canvas.height = Math.round(img.naturalHeight * scale);
      canvas.getContext('2d').drawImage(img, 0, 0, canvas.width, canvas.height);
      const encode = type => new Promise(done => canvas.toBlob(done, type, 0.88));
      let blob = await encode(original.type === 'image/png' ? 'image/png' : 'image/jpeg');
      if (blob.size > MAX_BYTES) blob = await encode('image/jpeg'); // PNG de foto passa do limite
      return new File([blob], 'foto', { type: blob.type });
    } finally {
      URL.revokeObjectURL(url);
    }
  }

  file.addEventListener('change', async () => {
    if (chosen) URL.revokeObjectURL(chosen);
    chosen = null;
    file.setCustomValidity('');
    if (file.files[0]) {
      const button = form.querySelector('button');
      button.disabled = true;
      try {
        const small = await shrink(file.files[0]);
        const transfer = new DataTransfer();
        transfer.items.add(small);
        file.files = transfer.files;
        chosen = URL.createObjectURL(small);
      } catch (e) {
        file.setCustomValidity('Não consegui abrir esta foto. Use JPG ou PNG.');
        file.reportValidity();
      }
      button.disabled = false;
    }
    refresh();
  });

  form.addEventListener('input', refresh);
  window.addEventListener('resize', refresh);
  refresh();
})();
