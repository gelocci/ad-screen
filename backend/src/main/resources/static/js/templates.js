/*
 * Os modelos prontos. Cada um tem os mesmos campos do formulário de anúncio; art é o nome da figura em
 * /img/templates, que a pessoa troca pela foto dela. Preços e textos são exemplos.
 */
const Templates = (function () {
  const GROUPS = [
    ['gym', 'Academia'], ['beauty', 'Estética e beleza'], ['clinic', 'Clínica'], ['pharmacy', 'Farmácia'],
    ['bakery', 'Padaria e café'], ['market', 'Mercado'], ['food', 'Restaurante'], ['any', 'Qualquer loja']
  ];

  const item = (name, price, extra) => ({ name, price, ...extra });

  const ALL = [
    { id: 'gym-plan', group: 'gym', format: 'PRICE', color: 'YELLOW', title: 'Plano mensal', subtitle: 'Musculação e aulas, sem taxa de matrícula', price: '99,90', art: 'halter' },
    { id: 'gym-class', group: 'gym', format: 'TEXT', color: 'BLUE', title: 'Aula de funcional', subtitle: 'Terças e quintas, às 7h e às 19h', badge: 'Vagas abertas', art: 'kettlebell' },
    { id: 'gym-schedule', group: 'gym', format: 'NOTICE', color: 'PURPLE', title: 'Traga um amigo no sábado', subtitle: 'O treino dele é por nossa conta', weekday: 6 },
    { id: 'gym-shop', group: 'gym', format: 'SHOWCASE', color: 'RED', title: 'Loja da academia', items: [
      item('Garrafa', '39,90', { art: 'garrafa' }), item('Halter 5 kg', '89,90', { art: 'halter' }), item('Kettlebell 16 kg', '199,00', { art: 'kettlebell' })] },
    { id: 'gym-flash', group: 'gym', format: 'FLASH', color: 'RED', title: 'Matrícula com desconto', subtitle: 'Só hoje, na recepção', price: '49,90', oldPrice: '99,90', art: 'tenis' },

    { id: 'beauty-facial', group: 'beauty', format: 'PRICE', color: 'PURPLE', title: 'Limpeza de pele', subtitle: 'Sessão de uma hora', price: '149,00', art: 'creme' },
    { id: 'beauty-table', group: 'beauty', format: 'TABLE', color: 'PURPLE', title: 'Serviços', subtitle: 'Agende na recepção', items: [
      item('Limpeza de pele', '149,00'), item('Drenagem', '120,00'), item('Massagem relaxante', '130,00'), item('Design de sobrancelha', '45,00'), item('Manicure', '35,00')] },
    { id: 'beauty-relax', group: 'beauty', format: 'TEXT', color: 'GREEN', title: 'Uma hora só sua', subtitle: 'Massagem relaxante com hora marcada', badge: 'R$ 130,00', art: 'lotus' },
    { id: 'beauty-hair', group: 'beauty', format: 'TEXT', color: 'ORANGE', title: 'Corte e escova', subtitle: 'De terça a quinta, sem fila', badge: 'R$ 89,90', art: 'tesoura' },

    { id: 'clinic-welcome', group: 'clinic', format: 'TEXT', color: 'BLUE', title: 'Cuide do coração', subtitle: 'Faça seu check-up uma vez por ano', art: 'coracao' },
    { id: 'clinic-vaccine', group: 'clinic', format: 'TEXT', color: 'GREEN', title: 'Vacina em dia?', subtitle: 'Traga a carteirinha e pergunte na recepção', art: 'vacina' },
    { id: 'clinic-documents', group: 'clinic', format: 'NOTICE', color: 'BLUE', title: 'Tenha em mãos', subtitle: 'Documento com foto, carteirinha do convênio e pedido médico' },
    { id: 'clinic-booking', group: 'clinic', format: 'QR', color: 'BLUE', title: 'Marque o retorno', subtitle: 'Aponte a câmera e escolha o horário' },

    { id: 'pharmacy-pressure', group: 'pharmacy', format: 'TEXT', color: 'RED', title: 'Meça a pressão aqui', subtitle: 'Peça no balcão', art: 'pressao' },
    { id: 'pharmacy-sun', group: 'pharmacy', format: 'PRICE', color: 'BLUE', title: 'Protetor solar', subtitle: 'Fator 50, 200 ml', price: '59,90', art: 'protetor' },
    { id: 'pharmacy-care', group: 'pharmacy', format: 'SHOWCASE', color: 'BLUE', title: 'Cuidados', items: [
      item('Protetor solar', '59,90', { art: 'protetor' }), item('Sabonete líquido', '18,90', { art: 'sabonete' }), item('Creme hidratante', '34,90', { art: 'creme' })] },
    { id: 'pharmacy-delivery', group: 'pharmacy', format: 'QR', color: 'GREEN', title: 'Entregamos em casa', subtitle: 'Aponte a câmera e faça o pedido' },

    { id: 'bakery-breakfast', group: 'bakery', format: 'TEXT', color: 'YELLOW', title: 'Café da manhã', subtitle: 'Pão na chapa e café com leite até as 11h', badge: 'R$ 14,90', art: 'cafe' },
    { id: 'bakery-showcase', group: 'bakery', format: 'SHOWCASE', color: 'BLUE', title: 'Lanches', items: [
      item('Café com leite', '6,50', { art: 'cafe', code: '12' }), item('Pão na chapa', '7,90', { art: 'pao', code: '27' }), item('Fatia de bolo', '9,90', { art: 'bolo', code: '31' })] },
    { id: 'bakery-cake', group: 'bakery', format: 'FLASH', color: 'PURPLE', title: 'Bolo pela metade', subtitle: 'Até o fim da tarde', price: '4,95', oldPrice: '9,90', art: 'bolo' },
    { id: 'bakery-bread', group: 'bakery', format: 'PRICE', color: 'RED', title: 'Pão quentinho', subtitle: 'O quilo, saindo do forno', price: '16,90', art: 'pao' },

    { id: 'market-produce', group: 'market', format: 'TABLE', color: 'GREEN', title: 'Feira do dia', subtitle: 'Preços de hoje', items: [
      item('Banana prata', '5,99', { detail: 'kg' }), item('Tomate', '7,49', { detail: 'kg' }), item('Laranja pera', '4,29', { detail: 'kg' }), item('Batata', '5,49', { detail: 'kg' }), item('Alface', '3,50', { detail: 'un.' })] },
    { id: 'market-tomato', group: 'market', format: 'PRICE', color: 'GREEN', title: 'Tomate', subtitle: 'O quilo', price: '7,49', art: 'tomate' },
    { id: 'market-showcase', group: 'market', format: 'SHOWCASE', color: 'YELLOW', title: 'Ofertas da semana', items: [
      item('Banana prata', '5,99', { art: 'banana' }), item('Leite 1 litro', '4,79', { art: 'leite' }), item('Tomate', '7,49', { art: 'tomate' })] },
    { id: 'market-wednesday', group: 'market', format: 'TEXT', color: 'ORANGE', title: 'Quarta da feira', subtitle: 'Frutas e verduras com preço especial o dia todo', art: 'cesta' },

    { id: 'food-lunch', group: 'food', format: 'PRICE', color: 'RED', title: 'Prato do dia', subtitle: 'Arroz, feijão, carne e salada', price: '24,90', art: 'prato' },
    { id: 'food-showcase', group: 'food', format: 'SHOWCASE', color: 'ORANGE', title: 'Mais pedidos', items: [
      item('Hambúrguer', '29,90', { art: 'hamburguer', code: '10' }), item('Fatia de pizza', '12,90', { art: 'pizza', code: '11' }), item('Suco de laranja', '9,90', { art: 'suco', code: '12' })] },
    { id: 'food-menu', group: 'food', format: 'QR', color: 'YELLOW', title: 'Cardápio no celular', subtitle: 'Aponte a câmera e escolha' },
    { id: 'food-combo', group: 'food', format: 'FLASH', color: 'YELLOW', title: 'Combo do almoço', subtitle: 'Hambúrguer e suco', price: '32,90', oldPrice: '39,80', art: 'hamburguer' },

    { id: 'any-gift', group: 'any', format: 'TEXT', color: 'RED', title: 'Vale-presente', subtitle: 'Para quem você não sabe o que dar', badge: 'A partir de R$ 50', art: 'presente' },
    { id: 'any-holiday', group: 'any', format: 'NOTICE', color: 'GREEN', title: 'Horário especial', subtitle: 'Nesse dia, abrimos das 9h às 13h', days: 5 },
    { id: 'any-social', group: 'any', format: 'QR', color: 'PURPLE', title: 'Siga a gente', subtitle: 'Novidades e promoções toda semana' },
    { id: 'any-clock', group: 'any', format: 'CLOCK', color: 'BLUE', title: 'Hora e tempo' }
  ];

  const pad = n => String(n).padStart(2, '0');

  function dateIn(days) {
    const date = new Date();
    date.setDate(date.getDate() + days);
    return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
  }

  // de 1 a 7 dias à frente, para a data não ser a de hoje
  const next = weekday => (weekday - new Date().getDay() + 6) % 7 + 1;

  // As datas contam de hoje, para o modelo nunca nascer vencido.
  function fresh(template) {
    return {
      items: [], ...template,
      eventDate: template.days ? dateIn(template.days) : template.weekday ? dateIn(next(template.weekday)) : '',
      endsAt: template.format === 'FLASH' ? dateIn(new Date().getHours() < 17 ? 0 : 1) + 'T20:00' : ''
    };
  }

  return {
    groups: GROUPS,
    all: () => ALL.map(fresh),
    find: id => ALL.filter(t => t.id === id).map(fresh)[0],
    artUrl: name => name ? '/img/templates/' + name + '.svg' : null
  };
})();
