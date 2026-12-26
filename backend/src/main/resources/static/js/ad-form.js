(function () {
  const form = document.getElementById('ad-form');
  const live = document.getElementById('live');
  const file = document.getElementById('image');
  const remove = document.getElementById('removeImage');
  const MAX_SIDE = 1920;
  let chosen = null;

  function refresh() {
    const color = form.querySelector('[name=color]:checked');
    Ad.preview(live, {
      title: form.title.value || 'Seu título aqui',
      subtitle: form.subtitle.value,
      badge: form.badge.value,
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
      const type = original.type === 'image/png' ? 'image/png' : 'image/jpeg';
      const blob = await new Promise(done => canvas.toBlob(done, type, 0.88));
      return new File([blob], 'foto', { type });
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
