// Criar com IA: pede sugestões ao agente e preenche o formulário com a escolhida. Nada é salvo aqui.
(function () {
  const box = document.getElementById('assistant');
  if (!box) return;
  const form = document.getElementById('ad-form');
  const brief = document.getElementById('brief');
  const button = document.getElementById('suggest');
  const status = document.getElementById('assistant-status');
  const options = document.getElementById('assistant-options');

  const swatch = color => form.querySelector(`[name=color][value=${color}]`);

  function use(suggestion) {
    form.querySelector('[name=fullScreen][value=false]').checked = true;
    form.title.value = suggestion.title;
    form.subtitle.value = suggestion.subtitle;
    form.badge.value = suggestion.badge;
    swatch(suggestion.color).checked = true;
    form.dispatchEvent(new Event('input')); // atualiza a prévia grande
    status.textContent = 'Preenchi o anúncio abaixo. Confira preço e data antes de salvar, ou peça um ajuste aqui em cima.';
    form.scrollIntoView({ behavior: 'smooth' });
  }

  function show(suggestions) {
    options.replaceChildren();
    suggestions.forEach(s => {
      const option = document.createElement('button');
      option.type = 'button';
      option.className = 'ad-card';
      option.setAttribute('aria-label', `Usar: ${s.title}. ${s.subtitle} ${s.badge}`);
      const preview = document.createElement('div');
      preview.className = 'ad-preview';
      const label = document.createElement('strong');
      label.textContent = 'Usar este';
      option.append(preview, label);
      option.addEventListener('click', () => use(s));
      options.append(option);
      const { background, ink } = swatch(s.color).dataset;
      option.draw = () => Ad.preview(preview, { ...s, background, ink });
      option.draw();
    });
  }

  async function suggest() {
    const organization = box.dataset.organization || form.organizationId.value;
    if (!organization) {
      status.textContent = 'Escolha o cliente antes.';
      form.organizationId.focus();
      return;
    }
    if (!brief.value.trim()) {
      status.textContent = 'Conte o que você quer anunciar.';
      brief.focus();
      return;
    }
    button.disabled = true;
    options.replaceChildren();
    status.textContent = 'Criando as opções. Pode levar até um minuto e meio.';
    try {
      const response = await fetch('/admin/ads/suggestions', {
        method: 'POST',
        body: new URLSearchParams({
          organizationId: organization,
          brief: brief.value,
          // na imagem própria o título é só um nome interno, não um texto a ajustar
          title: form.querySelector('[name=fullScreen]:checked').value === 'true' ? '' : form.title.value,
          subtitle: form.subtitle.value,
          badge: form.badge.value,
          color: form.querySelector('[name=color]:checked').value
        })
      });
      if (response.redirected) {
        status.textContent = 'Sua sessão acabou. Entre de novo para continuar.';
        return;
      }
      const result = await response.json();
      show(result.suggestions);
      status.textContent = result.message || 'Escolha uma opção. Dá para mudar tudo depois.';
    } catch (e) {
      status.textContent = 'Não consegui falar com o assistente. Tente de novo.';
    } finally {
      button.disabled = false;
    }
  }

  button.addEventListener('click', suggest);
  window.addEventListener('resize', () => [...options.children].forEach(o => o.draw()));
})();
