/*
 * Os modelos prontos. Cada um tem os mesmos campos do formulário de anúncio; art é o nome da figura em
 * /img/templates, que a pessoa troca pela foto dela. Preços e textos são exemplos.
 */
const Templates = (function () {
  const GROUPS = [
    ['food', 'Restaurante e bar'], ['bakery', 'Padaria e café'], ['market', 'Mercado'], ['pharmacy', 'Farmácia'], ['clinic', 'Clínica'], ['gym', 'Academia'],
    ['beauty', 'Estética e beleza'], ['pet', 'Pet shop'], ['store', 'Moda e presentes'], ['house', 'Casa e construção'], ['auto', 'Oficina e carros'],
    ['school', 'Escola'], ['office', 'Empresa'], ['condo', 'Condomínio'], ['hotel', 'Hotel'], ['any', 'Qualquer negócio']
  ];
  const KINDS = [
    ['animated', 'Animados'], ['still', 'Parados'], ['offer', 'Ofertas'], ['notice', 'Avisos'], ['news', 'Notícias'], ['clock', 'Hora e tempo'], ['market', 'Bolsa'],
    ['holidays', 'Feriados'], ['birthdays', 'Aniversariantes'], ['countdown', 'Contagem'], ['qr', 'QR code'], ['board', 'Quadro com telas']
  ];

  // Peças do formato livre, como em AdArt.java. free é o desenho para TV deitada e tall, para TV em pé. figure é o nome da figura.
  const text = (content, x, y, w, size, color, extra) =>
    ({ kind: 'TEXT', text: content, x, y, w, size, color, bold: true, align: 'LEFT', ...extra });
  const box = (x, y, w, h, color, round = 0) => ({ kind: 'BOX', x, y, w, h, color, round });
  const figure = (name, x, y, w, h, round = 0) => ({ kind: 'PHOTO', x, y, w, h, round, url: '/img/templates/' + name + '.svg' });
  const shape = (name, x, y, w, h, color) => ({ kind: 'SHAPE', shape: name, x, y, w, h, color });
  const DARK = '#12123a';

  const item = (name, price, extra) => ({ name, price, ...extra });

  const ALL = [
    ...FreeTemplates,
    // sample: a foto do modelo, que vai junto até a pessoa trocar. credit: de quem ela é, quando a licença pede. cutout: a foto não tem fundo.
    { id: 'motion-price', group: 'market', format: 'MOTION', color: 'GREEN', title: 'Melancia', subtitle: 'O quilo, geladinha', price: '2,99', sample: 'melancia.webp', cutout: true, motion: ['PRICE', 'DROP', 'FAST'] },
    { id: 'motion-rain', group: 'bakery', format: 'MOTION', color: 'RED', title: 'Pão quente', subtitle: 'Saindo agora', price: '9,90', sample: 'croissants.webp', credit: 'Foto: jules, CC BY 2.0', cutout: true, motion: ['RAIN', 'FAST', 'FAST'] },
    { id: 'motion-letter', group: 'market', format: 'MOTION', color: 'BLUE', title: 'Laranja', subtitle: 'O quilo', price: '4,99', sample: 'laranja.jpg', credit: 'Foto: kellywritershouse, CC BY 2.0', motion: ['LETTER', 'DROP', 'SPIN'] },
    { id: 'motion-jump', group: 'bakery', format: 'MOTION', customColor: '#ff4d8d', title: 'Bolo', subtitle: 'A fatia', price: '16,90', sample: 'bolo.webp', credit: 'Foto: Ralph Daily, CC BY 2.0', cutout: true, motion: ['JUMP', 'DROP', 'PULSE'] },
    { id: 'motion-cross', group: 'gym', format: 'MOTION', color: 'YELLOW', title: 'Corre', subtitle: 'Grupo de corrida, 6h30', badge: '1ª aula grátis', sample: 'corredora.webp', cutout: true, motion: ['CROSS', 'DROP', 'FAST'] },
    { id: 'motion-bubbles', group: 'pet', format: 'MOTION', customColor: '#12c2e9', title: 'Banho!', subtitle: 'Hoje, sem hora marcada', price: '59,90', sample: 'banho.webp', cutout: true, motion: ['BUBBLES', 'RISE', 'DROP'] },
    { id: 'motion-slices', group: 'bakery', format: 'MOTION', customColor: '#4a1c00', title: 'Saiu do forno', subtitle: 'Todo dia, às 7h e às 17h', sample: 'baguetes.jpg', credit: 'Foto: Yukiko Matsuoka, CC BY 2.0', motion: ['SLICES', 'RISE', 'FAST'] },
    { id: 'motion-cover', group: 'pet', format: 'MOTION', color: 'PURPLE', title: 'Sorriso de banho', subtitle: 'Banho e tosa', price: '99,90', sample: 'sorriso.jpg', credit: 'Foto: Thamy Cavassani, CC BY 2.0', motion: ['COVER', 'FAST', 'SPIN'] },

    { id: 'free-training', group: 'gym', format: 'FREE', title: 'Bora treinar', free: { background: DARK, pieces: [
      box(56, 0, 44, 56.25, '#ffd21a'), figure('kettlebell', 60, 7, 34, 42.25, 5),
      text('Bora treinar?', 6, 7, 48, 9.5, '#ffd21a'),
      text('Primeira aula grátis para quem vier hoje', 6, 30, 44, 3.2, '#ffffff', { bold: false }),
      box(6, 41, 32, 9, '#d8141c', 4.5), text('Fale na recepção', 6, 43.6, 32, 3.2, '#ffffff', { align: 'CENTER' })] },
      tall: { background: DARK, pieces: [
      box(0, 0, 56.25, 48, '#ffd21a'), figure('kettlebell', 11, 3.5, 34, 42.25, 5),
      text('Bora treinar?', 4, 52, 48, 9.5, '#ffd21a'),
      text('Primeira aula grátis para quem vier hoje', 4, 74.5, 46, 3.2, '#ffffff', { bold: false }),
      box(4, 86, 34, 9, '#d8141c', 4.5), text('Fale na recepção', 4, 88.6, 34, 3.2, '#ffffff', { align: 'CENTER' })] } },
    { id: 'free-moving', group: 'food', format: 'FREE', title: 'Combo que se mexe', free: { background: '#d8141c', pieces: [
      { ...figure('cut/hamburguer', 50, 5, 46, 46), motion: 'FLOAT' }, text('Combo da casa', 6, 7, 46, 9.5, '#ffffff', { motion: 'SLIDE' }),
      { ...shape('SEAL', 7, 31, 32, 21, '#ffd21a'), motion: 'PULSE' }, text('R$ 29,90', 7, 38.5, 32, 5, DARK, { align: 'CENTER', motion: 'PULSE' })] },
      tall: { background: '#d8141c', pieces: [
      { ...figure('cut/hamburguer', 4, 28, 48.25, 48.25), motion: 'FLOAT' }, text('Combo da casa', 4, 6, 48.25, 10, '#ffffff', { align: 'CENTER', motion: 'SLIDE' }),
      { ...shape('SEAL', 8, 73, 40.25, 24, '#ffd21a'), motion: 'PULSE' }, text('R$ 29,90', 8, 81.5, 40.25, 6.4, DARK, { align: 'CENTER', motion: 'PULSE' })] } },
    { id: 'free-half', group: 'store', format: 'FREE', title: 'Segunda peça', free: { background: '#6a1fe0', pieces: [
      box(27, 5.1, 46, 46, '#ffd21a', 23), text('50%', 25, 11, 50, 17, DARK, { align: 'CENTER' }),
      text('na segunda peça', 27, 32, 46, 4, DARK, { align: 'CENTER' }),
      text('Só até sábado', 4, 24, 20, 4.6, '#ffffff'), text('Peça no caixa', 77, 24, 20, 4.6, '#ffffff', { align: 'RIGHT' })] },
      tall: { background: '#6a1fe0', pieces: [
      text('Só até sábado', 4, 11, 48.25, 6.4, '#ffffff', { align: 'CENTER' }),
      shape('SEAL', 2, 24, 52.25, 52.25, '#ffd21a'), text('50%', 3, 36, 50.25, 17, DARK, { align: 'CENTER' }),
      text('na segunda peça', 5, 56, 46.25, 4, DARK, { align: 'CENTER' }),
      text('Peça no caixa', 4, 84, 48.25, 6, '#ffffff', { align: 'CENTER' })] } },
    { id: 'free-lunch', group: 'food', format: 'FREE', title: 'Combo da casa', free: { background: '#ffe1c2', pieces: [
      figure('hamburguer', 4, 4, 30, 30, 3), figure('pizza', 35, 4, 30, 30, 3), figure('suco', 66, 4, 30, 30, 3),
      text('Monte seu combo', 4, 37, 60, 6.4, DARK), text('Escolha dois e ganhe o suco', 4, 46.5, 56, 3, DARK, { bold: false }),
      box(66, 37.5, 30, 14, '#d8141c', 3), text('R$ 39,90', 66, 41.3, 30, 6, '#ffffff', { align: 'CENTER' })] },
      tall: { background: '#ffe1c2', pieces: [
      figure('hamburguer', 4, 4, 48.25, 36, 3), figure('pizza', 4, 42, 23, 20, 3), figure('suco', 29.25, 42, 23, 20, 3),
      text('Monte seu combo', 4, 65.5, 50, 5, DARK), text('Escolha dois e ganhe o suco', 4, 73, 48, 3, DARK, { bold: false }),
      box(4, 81, 48.25, 15, '#d8141c', 3), text('R$ 39,90', 4, 84, 48.25, 8, '#ffffff', { align: 'CENTER' })] } },
    { id: 'free-calm', group: 'beauty', format: 'FREE', title: 'Seu momento', free: { background: '#ffffff', pieces: [
      figure('lotus', 0, 0, 48, 56.25), text('Seu momento começa aqui', 53, 12, 44, 6.4, '#0b7a3c'),
      text('Massagem, limpeza de pele e drenagem', 53, 36, 42, 3, DARK, { bold: false }),
      text('Agende na recepção', 53, 46, 42, 3, '#0b7a3c')] },
      tall: { background: '#ffffff', pieces: [
      figure('lotus', 0, 0, 56.25, 52), text('Seu momento começa aqui', 4, 57, 48, 6.4, '#0b7a3c'),
      text('Massagem, limpeza de pele e drenagem', 4, 80, 48, 3, DARK, { bold: false }),
      text('Agende na recepção', 4, 91, 48, 3, '#0b7a3c')] } },

    { id: 'gym-plan', group: 'gym', format: 'PRICE', color: 'YELLOW', title: 'Plano mensal', subtitle: 'Musculação e aulas, sem taxa de matrícula', price: '99,90', art: 'halter' },
    { id: 'gym-class', group: 'gym', format: 'TEXT', color: 'BLUE', figure: 'STRIPES', title: 'Aula de funcional', subtitle: 'Terças e quintas, às 7h e às 19h', badge: 'Vagas abertas', art: 'kettlebell' },
    { id: 'gym-schedule', group: 'gym', format: 'NOTICE', color: 'PURPLE', title: 'Traga um amigo no sábado', subtitle: 'O treino dele é por nossa conta', weekday: 6 },
    { id: 'gym-shop', group: 'gym', format: 'SHOWCASE', color: 'RED', title: 'Loja da academia', items: [
      item('Garrafa', '39,90', { art: 'garrafa' }), item('Halter 5 kg', '89,90', { art: 'halter' }), item('Kettlebell 16 kg', '199,00', { art: 'kettlebell' })] },
    { id: 'gym-flash', group: 'gym', format: 'FLASH', color: 'RED', figure: 'STRIPES', title: 'Matrícula com desconto', subtitle: 'Só hoje, na recepção', price: '49,90', oldPrice: '99,90', art: 'tenis' },

    { id: 'beauty-facial', group: 'beauty', format: 'PRICE', color: 'PURPLE', title: 'Limpeza de pele', subtitle: 'Sessão de uma hora', price: '149,00', art: 'creme' },
    { id: 'beauty-table', group: 'beauty', format: 'TABLE', color: 'PURPLE', title: 'Serviços', subtitle: 'Agende na recepção', items: [
      item('Limpeza de pele', '149,00'), item('Drenagem', '120,00'), item('Massagem relaxante', '130,00'), item('Design de sobrancelha', '45,00'), item('Manicure', '35,00')] },
    { id: 'beauty-relax', group: 'beauty', format: 'TEXT', color: 'GREEN', figure: 'WAVES', title: 'Uma hora só sua', subtitle: 'Massagem relaxante com hora marcada', badge: 'R$ 130,00', art: 'lotus' },
    { id: 'beauty-hair', group: 'beauty', format: 'TEXT', color: 'ORANGE', figure: 'CIRCLES', title: 'Corte e escova', subtitle: 'De terça a quinta, sem fila', badge: 'R$ 89,90', art: 'tesoura' },

    { id: 'clinic-welcome', group: 'clinic', format: 'TEXT', color: 'BLUE', figure: 'CIRCLES', title: 'Cuide do coração', subtitle: 'Faça seu check-up uma vez por ano', art: 'coracao' },
    { id: 'clinic-vaccine', group: 'clinic', format: 'TEXT', color: 'GREEN', figure: 'DOTS', title: 'Vacina em dia?', subtitle: 'Traga a carteirinha e pergunte na recepção', art: 'vacina' },
    { id: 'clinic-documents', group: 'clinic', format: 'NOTICE', color: 'BLUE', figure: 'PLAIN', title: 'Tenha em mãos', subtitle: 'Documento com foto, carteirinha do convênio e pedido médico' },
    { id: 'clinic-booking', group: 'clinic', format: 'QR', color: 'BLUE', figure: 'WAVES', title: 'Marque o retorno', subtitle: 'Aponte a câmera e escolha o horário' },

    { id: 'pharmacy-pressure', group: 'pharmacy', format: 'TEXT', color: 'RED', figure: 'CIRCLES', title: 'Meça a pressão aqui', subtitle: 'Peça no balcão', art: 'pressao' },
    { id: 'pharmacy-sun', group: 'pharmacy', format: 'PRICE', color: 'BLUE', title: 'Protetor solar', subtitle: 'Fator 50, 200 ml', price: '59,90', art: 'protetor' },
    { id: 'pharmacy-care', group: 'pharmacy', format: 'SHOWCASE', color: 'BLUE', title: 'Cuidados', items: [
      item('Protetor solar', '59,90', { art: 'protetor' }), item('Sabonete líquido', '18,90', { art: 'sabonete' }), item('Creme hidratante', '34,90', { art: 'creme' })] },
    { id: 'pharmacy-delivery', group: 'pharmacy', format: 'QR', color: 'GREEN', figure: 'DOTS', title: 'Entregamos em casa', subtitle: 'Aponte a câmera e faça o pedido' },

    { id: 'bakery-breakfast', group: 'bakery', format: 'TEXT', color: 'YELLOW', title: 'Café da manhã', subtitle: 'Pão na chapa e café com leite até as 11h', badge: 'R$ 14,90', art: 'cafe' },
    { id: 'bakery-showcase', group: 'bakery', format: 'SHOWCASE', color: 'BLUE', title: 'Lanches', items: [
      item('Café com leite', '6,50', { art: 'cafe', code: '12' }), item('Pão na chapa', '7,90', { art: 'pao', code: '27' }), item('Fatia de bolo', '9,90', { art: 'bolo', code: '31' })] },
    { id: 'bakery-board', group: 'bakery', format: 'MENU', color: 'ORANGE', title: 'Cardápio do balcão', items: [
      item('Café com leite', '6,50', { art: 'cut/cafe' }), item('Pão na chapa', '7,90', { art: 'cut/pao' }), item('Fatia de bolo', '9,90', { art: 'cut/bolo' }), item('Suco', '8,90', { art: 'cut/suco' })] },
    { id: 'bakery-cake', group: 'bakery', format: 'FLASH', color: 'PURPLE', title: 'Bolo pela metade', subtitle: 'Até o fim da tarde', price: '4,95', oldPrice: '9,90', art: 'bolo' },
    { id: 'bakery-bread', group: 'bakery', format: 'PRICE', color: 'RED', figure: 'RAYS', title: 'Pão quentinho', subtitle: 'O quilo, saindo do forno', price: '16,90', art: 'pao' },

    { id: 'market-produce', group: 'market', format: 'TABLE', color: 'GREEN', title: 'Feira do dia', subtitle: 'Preços de hoje', items: [
      item('Banana prata', '5,99', { detail: 'kg' }), item('Tomate', '7,49', { detail: 'kg' }), item('Laranja pera', '4,29', { detail: 'kg' }), item('Batata', '5,49', { detail: 'kg' }), item('Alface', '3,50', { detail: 'un.' })] },
    { id: 'market-tomato', group: 'market', format: 'PRICE', color: 'GREEN', title: 'Tomate', subtitle: 'O quilo', price: '7,49', art: 'tomate' },
    { id: 'market-showcase', group: 'market', format: 'SHOWCASE', color: 'YELLOW', title: 'Ofertas da semana', items: [
      item('Banana prata', '5,99', { art: 'banana' }), item('Leite 1 litro', '4,79', { art: 'leite' }), item('Tomate', '7,49', { art: 'tomate' })] },
    { id: 'market-wednesday', group: 'market', format: 'TEXT', color: 'ORANGE', figure: 'RAYS', title: 'Quarta da feira', subtitle: 'Frutas e verduras com preço especial o dia todo', art: 'cesta' },

    { id: 'food-lunch', group: 'food', format: 'PRICE', color: 'RED', figure: 'CIRCLES', title: 'Prato do dia', subtitle: 'Arroz, feijão, carne e salada', price: '24,90', art: 'prato' },
    { id: 'food-board', group: 'food', format: 'MENU', color: 'RED', title: 'Cardápio', items: [
      item('Hambúrguer', '29,90', { art: 'cut/hamburguer' }), item('Pizza', '39,90', { art: 'cut/pizza' }), item('Prato do dia', '24,90', { art: 'cut/prato' }),
      item('Suco', '9,90', { art: 'cut/suco' }), item('Bolo', '12,90', { art: 'cut/bolo' }), item('Café', '6,90', { art: 'cut/cafe' })] },
    { id: 'food-showcase', group: 'food', format: 'SHOWCASE', color: 'ORANGE', title: 'Mais pedidos', items: [
      item('Hambúrguer', '29,90', { art: 'hamburguer', code: '10' }), item('Fatia de pizza', '12,90', { art: 'pizza', code: '11' }), item('Suco de laranja', '9,90', { art: 'suco', code: '12' })] },
    { id: 'food-menu', group: 'food', format: 'QR', color: 'YELLOW', figure: 'STRIPES', title: 'Cardápio no celular', subtitle: 'Aponte a câmera e escolha' },
    { id: 'food-combo', group: 'food', format: 'FLASH', color: 'YELLOW', title: 'Combo do almoço', subtitle: 'Hambúrguer e suco', price: '32,90', oldPrice: '39,80', art: 'hamburguer' },

    { id: 'any-gift', group: 'any', format: 'TEXT', color: 'RED', figure: 'CONFETTI', title: 'Vale-presente', subtitle: 'Para quem você não sabe o que dar', badge: 'A partir de R$ 50', art: 'presente' },
    { id: 'any-holiday', group: 'any', format: 'NOTICE', color: 'GREEN', title: 'Horário especial', subtitle: 'Nesse dia, abrimos das 9h às 13h', days: 5 },
    { id: 'any-social', group: 'any', format: 'QR', color: 'PURPLE', figure: 'CIRCLES', title: 'Siga a gente', subtitle: 'Novidades e promoções toda semana' },
    { id: 'any-clock', group: 'any', format: 'CLOCK', color: 'BLUE', title: 'Hora e tempo' },
    { id: 'any-birthdays', group: 'any', format: 'BIRTHDAYS', color: 'YELLOW', title: 'Aniversariantes' },
    { id: 'any-news', group: 'any', format: 'NEWS', color: 'BLUE', title: 'Notícias do dia' },
    { id: 'any-caption', group: 'any', format: 'PHOTO', color: 'RED', title: 'Chegou agora', subtitle: 'Venha conhecer', art: 'presente' },
    { id: 'any-image', group: 'any', format: 'IMAGE', color: 'BLUE', title: 'Minha imagem' }
  ];

  // As cenas de premium.js. O recorte sem fundo fica melhor no palco e na vitrine.
  const PREMIUM = [
    { id: 'premium-sky', format: 'SKY', title: 'Tempo vivo' },
    { id: 'premium-stage', format: 'STAGE', color: 'RED', title: 'Smash duplo', subtitle: 'Só hoje, no balcão', oldPrice: '39,90', price: '29,90', art: 'cut/hamburguer' },
    { id: 'premium-fireworks', format: 'FIREWORKS', title: '' },
    { id: 'premium-flaps', format: 'FLAPS', title: 'Saindo do forno', items: [item('Pão francês', '0,90'), item('Croissant', '8,50'), item('Bolo de fubá', '12,00'), item('Café coado', '4,50')] },
    { id: 'premium-carousel', format: 'CAROUSEL', color: 'PURPLE', title: 'Vitrine que gira', items: [item('Tênis de corrida', '249,90', { art: 'cut/tenis' }),
      item('Camiseta', '59,90', { art: 'cut/camiseta' }), item('Kettlebell', '139,90', { art: 'cut/kettlebell' }), item('Garrafa', '44,90', { art: 'cut/garrafa' })] },
    { id: 'premium-neon', format: 'NEON', title: 'Aberto', subtitle: 'Happy hour até as 20h', badge: '2 por R$ 25', neon: 'BEER' }
  ];
  // Em dezembro, a contagem é para o ano novo. No resto do ano, para daqui a uma semana.
  const party = () => new Date().getMonth() === 11 ? { title: 'Falta pouco para ' + (new Date().getFullYear() + 1), endsAt: new Date().getFullYear() + 1 + '-01-01T00:00' }
    : { title: 'A festa vai começar', endsAt: dateIn(7) + 'T19:00' };

  // o formato que não pede texto já vem com nome
  const NAMES = { NEWS: 'Notícias do dia', CLOCK: 'Hora e tempo', BIRTHDAYS: 'Aniversariantes', MARKET: 'Bolsa e moedas', HOLIDAYS: 'Feriados', MENU: 'Cardápio',
    PHRASE: 'Frase do dia', TRIVIA: 'Curiosidade', HISTORY: 'Hoje na história', QUIZ: 'Quiz', LOTTERY: 'Loterias', UV: 'Índice UV', SUN: 'Nascer e pôr do sol', GOAL: 'Meta', RANKING: 'Ranking', PRICES: 'Cardápio e preços', AGENDA: 'Agenda do dia', TICKET: 'Chamada de senha', POLL: 'Enquete', MURAL: 'Fotos e recados', REVIEWS: 'Avaliações do Google', TRAFFIC: 'Trânsito' };
  const BLANK_FREE = { format: 'FREE', color: 'BLUE', title: '', items: [], free: { background: '#0a4fe0', pieces: [
    text('Escreva aqui', 10, 22, 80, 10, '#ffffff', { align: 'CENTER' })] },
    tall: { background: '#0a4fe0', pieces: [text('Escreva aqui', 4, 40, 48.25, 9, '#ffffff', { align: 'CENTER' })] } };
  // Os conteúdos automáticos já abrem no formato livre, na tela toda.
  const FEEDS = {
    NEWS: { color: DARK, count: 3, photoSeconds: 4, enter: 'SLIDE' }, CLOCK: { color: '#0a4fe0' }, MARKET: { color: DARK, show: ['DOLLAR', 'EURO', 'IBOV', 'SELIC'] },
    HOLIDAYS: { color: '#6a1fe0', count: 3, photoSeconds: 4, enter: 'SLIDE', show: ['HOLIDAY'] }, BIRTHDAYS: { color: '#d8141c', photoSeconds: 4, enter: 'SLIDE' },
    PHRASE: { color: '#ff8a00', count: 1, photoSeconds: 8, enter: 'SLIDE', show: ['SAYINGS', 'MOTIVATION', 'AUTHORS'] },
    QUIZ: { color: '#6a1fe0', count: 2, photoSeconds: 12, enter: 'SLIDE', show: ['GENERAL', 'BRAZIL', 'SPORTS', 'FOOD', 'SCIENCE'] },
    LOTTERY: { color: '#0b7a3c', photoSeconds: 8, count: 3, enter: 'SLIDE', show: ['MEGA', 'QUINA', 'LOTOFACIL'] }, UV: { color: '#12123a' }, SUN: { color: '#0a4fe0' },
    GOAL: { color: '#0a4fe0', text: 'Vendas do mês|86.400|120.000', show: ['MONEY'] },
    RANKING: { color: '#6a1fe0', text: 'Vendas da semana\nAna|42\nBruno|37\nCarla|31\nDiego|28\nElisa|22\nFábio|17', show: ['NUMBER'] },
    TICKET: { color: '#0b7a3c', text: 'Atendimento\nGuichê|3|P', show: ['OVER'] },
    MURAL: { color: '#ff8a00', count: 3, photoSeconds: 5, enter: 'SLIDE', text: 'Sua foto na TV', show: ['PHOTO', 'TEXT'] },
    REVIEWS: { color: '#ffd21a', count: 3, photoSeconds: 8, enter: 'SLIDE', text: '|', show: [] },
    POLL: { color: '#d8141c', text: 'Qual sabor novo você quer aqui?\nPistache\nMaracujá\nDoce de leite\nLimão', show: ['RESULTS'] },
    AGENDA: { color: '#0a4fe0', text: 'Agenda de hoje\n08:00|09:00|Reunião de equipe|Sala 2|1234567\n10:00|11:30|Treinamento de vendas|Auditório|1234567\n12:00|13:00|Almoço||1234567\n14:00|15:00|Visita do fornecedor|Recepção|1234567\n16:30|17:30|Fechamento do dia|Sala 1|1234567' },
    PRICES: { color: DARK, photoSeconds: 8, enter: 'SLIDE', text: 'Cardápio\nCafé expresso|7,00|Bebidas\nCappuccino|12,00|Bebidas\nSuco de laranja|11,00|Bebidas\nPão de queijo|8,50|Salgados\nMisto quente|16,00|Salgados\nBolo do dia|14,00|Doces\nBrigadeiro|5,00|Doces' },
    TRAFFIC: { color: DARK, text: 'Zona Sul|Copacabana\nCentro|Praça Mauá\nZona Norte|Tijuca' },
    TRIVIA: { color: '#6a1fe0', count: 1, photoSeconds: 8, enter: 'SLIDE', show: ['ANIMALS', 'SCIENCE', 'FOOD', 'BRAZIL', 'SPORTS'] }, HISTORY: { color: '#12123a', count: 1, photoSeconds: 8, enter: 'SLIDE' }
  };
  const alone = (what, w, h) => ({ background: FEEDS[what].color, pieces: [{ kind: 'FEED', what, x: 0, y: 0, w, h, ...FEEDS[what] }] });

  const pad = n => String(n).padStart(2, '0');

  function dateIn(days) {
    const date = new Date();
    date.setDate(date.getDate() + days);
    return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
  }

  // de 1 a 7 dias à frente, para a data não ser a de hoje
  const next = weekday => (weekday - new Date().getDay() + 6) % 7 + 1;

  // As datas contam de hoje, para o modelo nunca nascer vencido. in: em quantos dias a contagem termina, ou há quantos começou.
  function dated(design) {
    const on = ({ in: days, hour, ...p }) => days === undefined ? p : { ...p, until: dateIn(days) + (p.what === 'COUNTDOWN' ? 'T' + hour : '') };
    return design && { ...design, pieces: design.pieces.map(on) };
  }

  const inner = pieces => pieces.flatMap(p => p.screens ? [p, ...p.screens.flatMap(s => s.pieces)] : p);

  // Em quais filtros ele entra: parte pelas peças que usa, parte pelo que foi marcado em tags.
  function kindsOf({ format, free, price, motion, tags = [], items = [] }) {
    const pieces = free ? inner(free.pieces) : [];
    const moves = ['MOTION', 'MENU'].includes(format) || pieces.some(p => p.arrive || p.motion || p.crooked || p.speed);
    const own = { NOTICE: ['notice'], NEWS: ['news'], CLOCK: ['clock'], BIRTHDAYS: ['birthdays'], QR: ['qr'], FLASH: ['countdown'] }[format] || [];
    return [moves ? 'animated' : 'still', ...tags, ...own, ...(price || items.length ? ['offer'] : []), ...pieces.filter(p => p.what || p.kind === 'BOARD')
      .map(p => p.kind === 'BOARD' ? 'board' : p.what === 'COUNTER' ? 'countdown' : p.what.toLowerCase())];
  }

  function fresh(template) {
    const [effect, title, badge] = template.motion || [];
    return {
      items: [], color: 'BLUE', ...template, free: dated(template.free), tall: dated(template.tall), kinds: kindsOf(template),
      motion: template.motion && { effect, title, badge, cutout: !!template.cutout },
      sample: template.sample && '/img/photos/' + template.sample,
      eventDate: template.days ? dateIn(template.days) : template.weekday ? dateIn(next(template.weekday)) : '',
      endsAt: template.format === 'FLASH' ? dateIn(new Date().getHours() < 17 ? 0 : 1) + 'T20:00' : '',
      ...(template.format === 'FIREWORKS' && party())
    };
  }

  return {
    groups: GROUPS,
    kinds: KINDS,
    all: () => ALL.map(fresh),
    premium: () => PREMIUM.map(fresh),
    find: id => [...ALL, ...PREMIUM].filter(t => t.id === id).map(fresh)[0],
    blank: format => format === 'FREE' ? BLANK_FREE : FEEDS[format] ? { ...BLANK_FREE, title: NAMES[format], free: alone(format, 100, 56.25), tall: alone(format, 56.25, 100) } : format === 'MOTION' ? { ...fresh(ALL[0]), title: '', subtitle: '', price: '' } : fresh({ format, title: NAMES[format] || '' }),
    // no lugar da imagem que a pessoa ainda não enviou
    imageSample: standing => ({ format: 'FREE', standing, background: '#cdeee9', ink: DARK, items: [], art: { background: '#cdeee9', pieces: standing
      ? [box(6, 6, 44.25, 88, '#ffffff', 3), text('Sua imagem', 6, 41, 44.25, 6, DARK, { align: 'CENTER' }), text('1080 x 1920', 6, 52, 44.25, 4, DARK, { bold: false, align: 'CENTER' })]
      : [box(6, 6, 88, 44.25, '#ffffff', 3), text('Sua imagem', 6, 18, 88, 9, DARK, { align: 'CENTER' }), text('1920 x 1080', 6, 31, 88, 5, DARK, { bold: false, align: 'CENTER' })] } }),
    // para o ad.js, que lê o endereço da foto em photo
    drawable: function drawable(free) {
      return { ...free, pieces: free.pieces.map(p => ({ ...p, photo: p.url, ...(p.screens && { screens: p.screens.map(drawable) }) })) };
    },
    artUrl: name => name ? '/img/templates/' + name + '.svg' : null
  };
})();
