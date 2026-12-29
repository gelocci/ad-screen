/*
 * Os modelos em formato livre. Cada função monta um desenho para a TV deitada (free) e outro para a TV em pé (tall), com os
 * textos, as cores e as figuras que recebe. As peças são as de AdArt.java. Empresas, preços e textos são exemplos.
 */
const FreeTemplates = (function () {
  const DARK = '#12123a', WHITE = '#ffffff', YELLOW = '#ffd21a', RED = '#d8141c', BLUE = '#0a4fe0', GREEN = '#0b7a3c', PURPLE = '#6a1fe0',
    ORANGE = '#ff8a00', CREAM = '#ffe1c2', MINT = '#cdeee9', BROWN = '#4a1c00', PINK = '#ff4d8d', NAVY = '#0b2b4a', SKY = '#12a5d8';

  // ── Peças ──

  const inkOn = color => [WHITE, YELLOW, ORANGE, CREAM, MINT, PINK, SKY].includes(color) ? DARK : WHITE;
  const fx = (arrive, arriveAt, more) => ({ arrive, arriveAt, ...more });
  const box = (x, y, w, h, color, more) => ({ kind: 'BOX', x, y, w, h, color, ...more });
  const shape = (name, x, y, w, h, color, more) => ({ kind: 'SHAPE', shape: name, x, y, w, h, color, ...more });
  // Estas figuras têm sobra em volta, e crescem para ficar do tamanho das outras.
  const LOOSE = { bolo: 1.4, cafe: 1.4, hamburguer: 1.2, pao: 1.35, pizza: 1.15, prato: 1.2, suco: 1.35 };
  function pic(name, x, y, w, h, more) {
    const grow = LOOSE[name] || 1;
    const cents = n => Math.round(n * 100) / 100;
    return { kind: 'PHOTO', url: '/img/templates/cut/' + name + '.svg', x: cents(x - w * (grow - 1) / 2), y: cents(y - h * (grow - 1) / 2), w: cents(w * grow), h: cents(h * grow), ...more };
  }
  const feed = (what, x, y, w, h, color, more) => ({ kind: 'FEED', what, x, y, w, h, color, round: w >= 56 && (x === 0) ? 0 : 2,
    ...(['NEWS', 'BIRTHDAYS', 'HOLIDAYS'].includes(what) && { photoSeconds: 4, enter: 'SLIDE' }), ...(['NEWS', 'HOLIDAYS'].includes(what) && { count: 3 }),
    ...(what === 'HOLIDAYS' && { show: ['HOLIDAY'] }), ...more });
  const band = (content, y, w, h, color, more) => ({ kind: 'BAND', text: content, x: 0, y, w, h, color, ink: inkOn(color), speed: 'NORMAL', ...more });

  // A largura de cada letra da Lexend em negrito, em centésimos do tamanho dela. O que falta aqui conta como 68.
  const WIDTHS = [[32, " \u00a0ijlíI,.:!'’"], [44, 'ftr-s'], [56, '127çzI?'], [60, '35689evxLéê'], [66, 'dhknouyEFST$óõôúÉc'], [76, 'BRVXDKUÚ'], [84, 'GHNOQÓw'], [100, 'mMW%']];
  const wide = word => [...word].reduce((sum, c) => sum + (WIDTHS.findLast(([, letters]) => letters.includes(c)) || [68])[0], 0) / 100 * 1.04;

  // Em quantas linhas o texto quebra.
  function linesOf(content, w, size) {
    const room = w / size;
    let lines = 1;
    let used = 0;
    content.split(' ').forEach(word => {
      const length = wide(word);
      if (used && used + 0.33 + length > room) { lines++; used = length; } else used += (used ? 0.33 : 0) + length;
      if (length > room) lines += 99;
    });
    return lines;
  }

  // O texto no maior tamanho, até max, que cabe no espaço. at: onde ele encosta quando sobra altura (0 em cima, 1 embaixo).
  function text(content, x, y, w, h, max, color, more = {}, at = 0.5) {
    let size = max;
    while (size > 1.5 && linesOf(content, w, size) * size * 1.1 > h) size *= 0.97;
    size = Math.floor(size * 10) / 10;
    const free = h - linesOf(content, w, size) * size * 1.1;
    return { kind: 'TEXT', text: content, x, y: Math.round((y + free * at) * 100) / 100, w, size, color, bold: true, align: 'LEFT', ...more };
  }
  const mid = { align: 'CENTER' };
  const thin = { bold: false };

  function button(content, x, y, w, h, color, more) {
    return [box(x, y, w, h, color, { round: h / 2, ...more }), text(content, x + 2, y + h * 0.2, w - 4, h * 0.6, h * 0.42, inkOn(color), { ...mid, ...more })];
  }

  const both = (background, free, tall) => ({ free: { background, pieces: free.flat(Infinity).filter(Boolean) }, tall: { background, pieces: tall.flat(Infinity).filter(Boolean) } });

  // Sem os efeitos: o anúncio parado.
  const still = design => {
    const stop = pieces => pieces.map(({ arrive, arriveAt, leave, leaveAt, crooked, straightAt, straightSeconds, motion, ...p }) => p.kind === 'BAND' ? { ...p, speed: null } : p);
    return { free: { ...design.free, pieces: stop(design.free.pieces) }, tall: { ...design.tall, pieces: stop(design.tall.pieces) } };
  };

  // ── Desenhos ──

  // Cor de um lado com a figura, e o convite do outro.
  function split({ bg, side, art, title, line, call, callColor, enter = 'LETTERS' }) {
    const ink = inkOn(bg);
    return both(bg, [
      box(57, 0, 43, 56.25, side, fx('RIGHT', 0.3)), pic(art, 61.5, 11, 34, 34, { motion: 'FLOAT', ...fx('DROP', 0.9) }),
      text(title, 5, 5, 49, 23, 10, ink, fx(enter, 0.6)), text(line, 5, 29.5, 48, 9, 3.6, ink, { ...thin, ...fx('FADE', 1.8) }),
      button(call, 5, 41.5, 36, 9.5, callColor, fx('RISE', 2.2))
    ], [
      box(0, 0, 56.25, 46, side, fx('DROP', 0.3)), pic(art, 9, 4, 38, 38, { motion: 'FLOAT', ...fx('DROP', 0.9) }),
      text(title, 4, 49, 48.25, 22, 10, ink, fx(enter, 0.6)), text(line, 4, 72.5, 48.25, 10, 3.6, ink, { ...thin, ...fx('FADE', 1.8) }),
      button(call, 4, 86, 40, 9.5, callColor, fx('RISE', 2.2))
    ]);
  }

  // O preço de antes riscado, o novo carimbado e o produto que cai torto e endireita.
  function deal({ bg, art, title, old, price, note, star = YELLOW }) {
    const ink = inkOn(bg);
    const spin = at => ({ motion: 'SPIN', ...fx('BURST', at) });
    const drop = { crooked: 24, straightAt: 1.6, straightSeconds: 0.9, ...fx('DROP', 0.7) };
    return both(bg, [
      shape('STAR', 54, 2, 7, 7, star, spin(1.7)), shape('STAR', 90, 43, 7, 7, star, spin(2.1)), shape('STAR', 91, 4, 5, 5, WHITE, spin(1.9)),
      text(title, 5, 5, 46, 21, 9.5, ink, fx('NEAR', 0.3), 0), text(`De R$ ${old}`, 5, 28, 40, 5, 3.8, ink, { strike: 'SLANTED', strikeColor: star, ...fx('FADE', 1.5) }),
      text(`R$ ${price}`, 5, 33.5, 49, 12, 11, star, fx('STAMP', 2.1)), text(note, 5, 47.5, 46, 5, 3, ink, { ...thin, ...fx('FADE', 2.6) }),
      pic(art, 54, 7, 41, 41, drop)
    ], [
      shape('STAR', 4, 28, 7, 7, star, spin(1.7)), shape('STAR', 46, 58, 7, 7, star, spin(2.1)), shape('STAR', 47, 27, 5, 5, WHITE, spin(1.9)),
      text(title, 4, 4, 48.25, 21, 9.5, ink, { ...mid, ...fx('NEAR', 0.3) }), pic(art, 8, 25.5, 40, 40, drop),
      text(`De R$ ${old}`, 4, 68, 48.25, 5, 3.8, ink, { ...mid, strike: 'SLANTED', strikeColor: star, ...fx('FADE', 1.5) }),
      text(`R$ ${price}`, 3, 74, 50.25, 13, 11, star, { ...mid, ...fx('STAMP', 2.1) }), text(note, 4, 89, 48.25, 6, 3, ink, { ...thin, ...mid, ...fx('FADE', 2.6) })
    ]);
  }

  // Um número enorme dentro do selo, com uma figura de cada lado.
  function seal({ bg, big, small, left, right, arts, color = YELLOW }) {
    const ink = inkOn(bg);
    const inner = inkOn(color);
    const beat = at => ({ motion: 'PULSE', ...fx('BURST', at) });
    return both(bg, [
      shape('SEAL', 25.5, 3.5, 49, 49, color, beat(0.6)), text(big, 30, 13, 40, 17, 17, inner, { ...mid, ...beat(0.6) }),
      text(small, 32, 30.5, 36, 9, 4.2, inner, { ...mid, ...beat(0.6) }),
      pic(arts[0], 3, 8, 21, 21, { motion: 'SWING', ...fx('LEFT', 1) }), text(left, 2, 33, 23, 14, 5, ink, { ...mid, ...fx('LEFT', 1.2) }),
      pic(arts[1] || arts[0], 76, 8, 21, 21, { motion: 'SWING', ...fx('RIGHT', 1) }), text(right, 75, 33, 23, 14, 5, ink, { ...mid, ...fx('RIGHT', 1.2) })
    ], [
      text(left, 4, 2.5, 48.25, 15, 7, ink, { ...mid, ...fx('LEFT', 1.2) }, 0),
      shape('SEAL', 2, 21, 52.25, 52.25, color, beat(0.6)), text(big, 7, 32, 42.25, 18, 17, inner, { ...mid, ...beat(0.6) }),
      text(small, 11, 50.5, 34.25, 10, 4.2, inner, { ...mid, ...beat(0.6) }),
      pic(arts[0], 5, 74, 18, 18, { motion: 'SWING', ...fx('LEFT', 1) }), text(right, 25, 75, 28, 16, 5, ink, fx('RIGHT', 1.2))
    ]);
  }

  // Tabela de preços com a figura ao lado. A linha entra uma de cada vez.
  function prices({ bg, side, art, title, items, foot }) {
    const ink = inkOn(bg);
    const row = (x, y, w, h, [name, price], i) => {
      const at = fx('RIGHT', 0.6 + i * 0.3);
      return [box(x, y, w, h - 1, i % 2 ? side : WHITE, { round: 1.5, ...at }), text(name, x + 2, y, w - 21, h - 1, 3.6, i % 2 ? inkOn(side) : DARK, at),
        text(price.replace(' ', '\u00a0'), x + w - 19, y, 17, h - 1, 4, i % 2 ? inkOn(side) : DARK, { align: 'RIGHT', ...at })];
    };
    const high = Math.min(9.5, 48 / items.length);
    const from = (56.25 - high * items.length + 1) / 2;
    return both(bg, [
      text(title, 4, 4, 33, 15, 7, ink, fx('LEFT', 0.3), 0), pic(art, 7, 19, 26, 26, { motion: 'FLOAT', ...fx('BURST', 0.8) }), text(foot, 4, 47, 34, 6, 2.8, ink, { ...thin, ...fx('FADE', 2.4) }),
      items.map((item, i) => row(41, from + i * high, 55, high, item, i))
    ], [
      text(title, 4, 4, 31, 18, 7, ink, fx('LEFT', 0.3)), pic(art, 36, 4, 17, 17, { motion: 'FLOAT', ...fx('BURST', 0.8) }),
      items.map((item, i) => row(4, 26 + i * Math.min(12, 62 / items.length), 48.25, Math.min(12, 62 / items.length), item, i)), text(foot, 4, 90, 48.25, 7, 2.8, ink, { ...thin, ...mid, ...fx('FADE', 2.4) })
    ]);
  }

  // Três produtos em cartões.
  function trio({ bg, title, items, call, cards = [CREAM, YELLOW, MINT] }) {
    const ink = inkOn(bg);
    return both(bg, [
      text(title, 4, 2.5, 92, 9, 6.4, ink, { ...mid, ...fx('DROP', 0.3) }),
      items.map(([art, name, price], i) => {
        const [x, at] = [4 + i * 31.5, 0.7 + i * 0.4];
        const word = inkOn(cards[i]);
        return [box(x, 12.5, 29, 32, cards[i], { round: 2.5, ...fx('RISE', at) }), pic(art, x + 6, 13.5, 17, 17, { motion: 'FLOAT', ...fx('BURST', at + 0.5) }),
          text(name, x + 1.5, 30.5, 26, 5, 3, word, { ...mid, ...fx('RISE', at) }), text(price, x + 1.5, 35.5, 26, 7.5, 5.4, cards[i] === RED ? YELLOW : word === DARK ? RED : YELLOW, { ...mid, ...fx('STAMP', at + 0.7) })];
      }), band(call, 47, 100, 9.25, RED === bg ? DARK : RED)
    ], [
      text(title, 4, 2.5, 48.25, 11, 6, ink, { ...mid, ...fx('DROP', 0.3) }),
      items.map(([art, name, price], i) => {
        const [y, at] = [14.5 + i * 25, 0.7 + i * 0.4];
        const word = inkOn(cards[i]);
        return [box(4, y, 48.25, 23, cards[i], { round: 2.5, ...fx('RISE', at) }), pic(art, 6, y + 2, 19, 19, { motion: 'FLOAT', ...fx('BURST', at + 0.5) }),
          text(name, 26.5, y + 3, 24.5, 8, 3.4, word, fx('RISE', at)), text(price, 26.5, y + 11.5, 24.5, 8, 5.4, word === DARK ? RED : YELLOW, fx('STAMP', at + 0.7))];
      }), band(call, 91, 56.25, 9, RED === bg ? DARK : RED)
    ]);
  }

  // Um aviso, com um desenho grande no lado colorido.
  function notice({ bg = WHITE, side, art, mark, title, line, foot }) {
    const ink = inkOn(bg);
    const icon = (x, y, size) => art ? pic(art, x, y, size, size, { motion: 'SWING', ...fx('BURST', 0.9) })
      : [shape('SEAL', x, y, size, size, WHITE, { motion: 'PULSE', ...fx('BURST', 0.9) }), text(mark, x, y, size, size, size * 0.56, side, { ...mid, motion: 'PULSE', ...fx('BURST', 0.9) })];
    return both(bg, [
      box(0, 0, 35, 56.25, side, fx('LEFT', 0.3)), icon(5.5, 16, 24),
      text(title, 40, 6, 56, 22, 8, ink, fx('NEAR', 0.7)), text(line, 40, 29.5, 55, 13, 3.6, ink, { ...thin, ...fx('FADE', 1.6) }, 0), text(foot, 40, 45, 55, 6, 3.4, side === YELLOW || side === MINT ? DARK : side, fx('FADE', 2.2))
    ], [
      box(0, 0, 56.25, 38, side, fx('DROP', 0.3)), icon(14.1, 5, 28),
      text(title, 4, 41, 48.25, 24, 8, ink, fx('NEAR', 0.7)), text(line, 4, 67, 48.25, 17, 3.6, ink, { ...thin, ...fx('FADE', 1.6) }, 0), text(foot, 4, 87, 48.25, 8, 3.4, side === YELLOW || side === MINT ? DARK : side, fx('FADE', 2.2))
    ]);
  }

  // O mural: um quadro que troca de tela, um conteúdo fixo ao lado e uma faixa.
  function mural({ bg, title, screens, extra, call, color = ORANGE }) {
    const board = (x, y, w) => ({ kind: 'BOARD', enter: 'SLIDE', x, y, w, h: w * 0.5625, round: 2, screens });
    return both(bg, [
      text(title, 4, 2, 92, 8.5, 5.4, inkOn(bg), fx('LETTERS', 0.3)), board(4, 11.5, 60), feed(extra[0], 66, 11.5, 30, 33.75, extra[1], extra[2]), band(call, 48, 100, 8.25, color)
    ], [
      text(title, 4, 2.5, 48.25, 13, 5.4, inkOn(bg), { ...mid, ...fx('LETTERS', 0.3) }), board(4, 17, 48.25), feed(extra[0], 4, 46.5, 48.25, 42, extra[1], extra[2]), band(call, 91, 56.25, 9, color)
    ]);
  }

  // Uma tela do quadro, com 100 de largura.
  const page = (background, title, line, art, seconds = 6) => ({ background, seconds, pieces: [
    text(title, 6, 7, art ? 54 : 88, 25, 10, inkOn(background), fx('LEFT', 0.6)), text(line, 6, 34, art ? 52 : 88, 15, 4.6, inkOn(background), { ...thin, ...fx('FADE', 1.2) }, 0),
    ...(art ? [pic(art, 62, 11, 34, 34, { motion: 'FLOAT', ...fx('DROP', 0.8) })] : [])] });
  const whole = (what, color, seconds, more) => ({ background: color, seconds, pieces: [feed(what, 0, 0, 100, 56.25, color, more)] });

  // Um conteúdo grande e dois menores, com ou sem faixa. Cada um é [o quê, cor, mais].
  function panel({ bg = DARK, main, first, second, call, color = YELLOW }) {
    const [high, tall] = call ? [47, 90] : [56.25, 100];
    const half = (high - 6) / 2;
    return both(bg, [
      feed(main[0], 0, 0, 58, high, main[1], main[2]), feed(first[0], 60, 2, 38, half + 1, first[1], first[2]), feed(second[0], 60, half + 5, 38, half - 1, second[1], second[2]),
      call && band(call, 47, 100, 9.25, color)
    ], [
      feed(main[0], 0, 0, 56.25, tall * 0.44, main[1], main[2]), feed(first[0], 2, tall * 0.44 + 2, 52.25, tall * 0.28 - 3, first[1], first[2]), feed(second[0], 2, tall * 0.72 + 1, 52.25, tall * 0.28 - 3, second[1], second[2]),
      call && band(call, 90, 56.25, 10, color)
    ]);
  }

  // Um conteúdo que se atualiza ao lado de uma oferta ou de um recado.
  function besides({ bg, main, side, art, title, price, line, call }) {
    const ink = inkOn(side);
    const small = price ? text(price, 64, 34, 34, 9, 7, ink === DARK ? RED : YELLOW, { ...mid, motion: 'PULSE', ...fx('STAMP', 1.8) }) : text(line, 65, 34, 32, 10, 3, ink, { ...mid, ...thin, ...fx('FADE', 1.8) });
    const large = price ? text(price, 27, 76, 26, 10, 7, ink === DARK ? RED : YELLOW, { ...mid, motion: 'PULSE', ...fx('STAMP', 1.8) }) : text(line, 27, 74, 26, 12, 3, ink, { ...thin, ...fx('FADE', 1.8) });
    return both(bg, [
      feed(main[0], 0, 0, 62, 47, main[1], main[2]), box(62, 0, 38, 47, side), pic(art, 70, 3, 22, 22, { motion: 'FLOAT', ...fx('DROP', 0.6) }),
      text(title, 64, 26, 34, 8, 4.2, ink, { ...mid, ...fx('FADE', 1.2) }), small, band(call, 47, 100, 9.25, RED)
    ], [
      feed(main[0], 0, 0, 56.25, 58, main[1], main[2]), box(0, 58, 56.25, 32, side), pic(art, 3, 63, 22, 22, { motion: 'FLOAT', ...fx('DROP', 0.6) }),
      text(title, 27, 62, 27, 12, 4.2, ink, fx('FADE', 1.2)), large, band(call, 90, 56.25, 10, RED)
    ]);
  }

  // A contagem até um dia, com duas figuras.
  function countdown({ bg, color, art, title, label, days, hour = '18:00', call, callColor = RED }) {
    const ink = inkOn(bg);
    const until = { text: label, in: days, hour };
    return both(bg, [
      text(title, 4, 3, 66, 14, 8, ink, fx('NEAR', 0.3)), feed('COUNTDOWN', 4, 18.5, 62, 26, color, { round: 3, ...until, ...fx('RISE', 0.8) }),
      pic(art, 69, 11, 28, 28, { motion: 'SWING', ...fx('DROP', 1.2) }), band(call, 47, 100, 9.25, callColor)
    ], [
      text(title, 4, 4, 48.25, 19, 8, ink, { ...mid, ...fx('NEAR', 0.3) }), pic(art, 13, 24, 30, 30, { motion: 'SWING', ...fx('DROP', 1.2) }),
      feed('COUNTDOWN', 4, 58, 48.25, 28, color, { round: 3, ...until, ...fx('RISE', 0.8) }), band(call, 90, 56.25, 10, callColor)
    ]);
  }

  // O número grande que cresce sozinho todo dia.
  function counter({ bg, color, title, label, ago, years, call, art }) {
    const ink = inkOn(bg);
    const since = { text: label, in: -ago, show: [years ? 'YEARS' : 'DAYS'] };
    return both(bg, [
      text(title, 4, 3, 92, 10, 6, ink, { ...mid, ...fx('DROP', 0.3) }), feed('COUNTER', 16, 14.5, 68, 30, color, { round: 3, ...since, ...fx('BURST', 0.7) }),
      art && pic(art, 1.5, 24, 13, 13, { motion: 'FLOAT', ...fx('LEFT', 1.2) }), art && pic(art, 85.5, 24, 13, 13, { motion: 'FLOAT', ...fx('RIGHT', 1.2) }), band(call, 47, 100, 9.25, DARK === bg ? YELLOW : DARK)
    ], [
      text(title, 4, 5, 48.25, 18, 6.6, ink, { ...mid, ...fx('DROP', 0.3) }), art && pic(art, 18, 25, 20, 20, { motion: 'FLOAT', ...fx('LEFT', 1.2) }),
      feed('COUNTER', 3, art ? 48 : 34, 50.25, 36, color, { round: 3, ...since, ...fx('BURST', 0.7) }), band(call, 90, 56.25, 10, DARK === bg ? YELLOW : DARK)
    ]);
  }

  // O QR code grande e o que ele abre.
  function scan({ bg, color, art, title, line, call }) {
    const ink = inkOn(bg);
    const code = { text: 'www.sualoja.com.br', round: 3 };
    return both(bg, [
      feed('QR', 61, 7, 34, 34, color, { ...code, ...fx('BURST', 0.9) }), text(call, 58, 43, 40, 7, 3.8, ink, { ...mid, ...fx('RISE', 1.6) }),
      text(title, 5, 5, 51, 23, 9, ink, fx('LEFT', 0.3)), text(line, 5, 29, 34, 13, 3.6, ink, { ...thin, ...fx('FADE', 1.3) }, 0), pic(art, 38, 31, 20, 20, { motion: 'FLOAT', ...fx('DROP', 1.1) }),
      shape('ARROW', 7, 43.5, 26, 8, color === WHITE ? YELLOW : color, { motion: 'SLIDE', ...fx('LEFT', 1.8) })
    ], [
      text(title, 4, 4, 48.25, 20, 9, ink, { ...mid, ...fx('LEFT', 0.3) }), text(line, 4, 25, 48.25, 9, 3.4, ink, { ...mid, ...thin, ...fx('FADE', 1.3) }),
      feed('QR', 8, 36, 40.25, 40.25, color, { ...code, ...fx('BURST', 0.9) }), pic(art, 4, 79, 17, 17, { motion: 'FLOAT', ...fx('DROP', 1.1) }), text(call, 23, 79, 30, 17, 4.4, ink, fx('RISE', 1.6))
    ]);
  }

  // Três passos numerados.
  function steps({ bg, color, title, items, call }) {
    const ink = inkOn(bg);
    const step = (x, y, w, h, line, i) => {
      const at = fx('LEFT', 0.8 + i * 0.6);
      return [box(x, y, w, h, WHITE, { round: 2, ...at }), shape('CIRCLE', x + 1.5, y + h / 2 - 4, 8, 8, color, at), text(String(i + 1), x + 1.5, y + h / 2 - 4, 8, 8, 5, inkOn(color), { ...mid, ...at }), text(line, x + 11.5, y, w - 13, h, 3.7, DARK, at)];
    };
    return both(bg, [
      text(title, 4, 2, 92, 9, 6, ink, { ...mid, ...fx('DROP', 0.3) }), items.map((line, i) => step(10, 12 + i * 11.4, 80, 10.4, line, i)), band(call, 47.5, 100, 8.75, color)
    ], [
      text(title, 4, 4, 48.25, 16, 7, ink, { ...mid, ...fx('DROP', 0.3) }), items.map((line, i) => step(4, 23 + i * 22, 48.25, 19, line, i)), band(call, 91, 56.25, 9, color)
    ]);
  }

  // Faixas atravessadas que correm, com a palavra no meio.
  function ribbons({ bg, colors, word, line, phrases }) {
    const run = (content, x, y, w, h, color, tilt, speed) => ({ kind: 'BAND', text: content, x, y, w, h, color, ink: inkOn(color), speed, tilt });
    const ink = inkOn(bg);
    const pop = at => ({ ...fx('NEAR', at) });
    return both(bg, [
      run(phrases, 0, 3, 100, 7, colors[0], -5, 'NORMAL'), run(phrases, 0, 46, 100, 7, colors[1], -5, 'SLOW'),
      text(word, 4, 12, 92, 20, 18, ink, { ...mid, shadow: true, edgeColor: colors[0], motion: 'PULSE', ...pop(0.4) }), text(line, 10, 37, 80, 7, 5, ink, { ...mid, ...fx('FADE', 1.2) })
    ], [
      run(phrases, 0, 9, 56.25, 8, colors[0], -10, 'NORMAL'), run(phrases, 0, 82, 56.25, 8, colors[1], -10, 'SLOW'),
      text(word, 3, 28, 50.25, 24, 20, ink, { ...mid, shadow: true, edgeColor: colors[0], motion: 'PULSE', ...pop(0.4) }), text(line, 5, 54, 46.25, 16, 5, ink, { ...mid, ...fx('FADE', 1.2) })
    ]);
  }

  // Uma frase com o conteúdo que se atualiza embaixo.
  function hello({ bg, title, main, call, color = YELLOW, art }) {
    const ink = inkOn(bg);
    return both(bg, [
      text(title, 4, 2.5, 92, 11, 7.4, ink, fx('LETTERS', 0.3)), feed(main[0], 4, 14.5, 64, 32, main[1], { round: 3, ...main[2] }), pic(art, 71, 17, 26, 26, { motion: 'SWING', ...fx('DROP', 1) }), band(call, 48, 100, 8.25, color)
    ], [
      text(title, 4, 4, 48.25, 17, 7.4, ink, { ...mid, ...fx('LETTERS', 0.3) }), pic(art, 19, 22, 18, 18, { motion: 'SWING', ...fx('DROP', 1) }),
      feed(main[0], 4, 42, 48.25, 45, main[1], { round: 3, ...main[2] }), band(call, 90, 56.25, 10, color)
    ]);
  }

  // ── Modelos ──

  const model = (id, title, design, kinds) => ({ id, group: id.split('-')[0], format: 'FREE', title, ...design, tags: kinds || [] });
  const NOTICE = ['notice'], OFFER = ['offer'];

  return [
    model('gym-start', 'Bora treinar', split({ bg: DARK, side: YELLOW, art: 'kettlebell', title: 'Bora treinar?', line: 'Primeira aula grátis para quem vier hoje', call: 'Fale na recepção', callColor: RED })),
    model('gym-challenge', 'Desafio de 30 dias', countdown({ bg: BLUE, color: YELLOW, art: 'halter', title: 'Desafio de 30 dias', label: 'Começa em', days: 5, hour: '07:00', call: 'Inscrições na recepção\nTraga um amigo' })),
    model('gym-summer', 'Plano de verão', deal({ bg: BLUE, art: 'garrafa', title: 'Plano de verão', old: '129,90', price: '89,90', note: 'Por mês, no plano de seis meses' }), OFFER),
    model('gym-panel', 'Painel da academia', panel({ main: ['NEWS', BLUE], first: ['CLOCK', ORANGE], second: ['COUNTDOWN', PURPLE, { text: 'Aulão de sábado em', in: 4, hour: '09:00' }], call: 'Guarde os pesos depois de usar\nBeba água' })),
    model('gym-classes', 'Aulas de hoje', prices({ bg: DARK, side: ORANGE, art: 'tenis', title: 'Aulas de hoje', items: [['Funcional', '7h'], ['Pilates', '9h'], ['Spinning', '18h'], ['Dança', '19h'], ['Boxe', '20h']], foot: 'Reserve na recepção' })),

    model('beauty-calm', 'Seu momento', split({ bg: WHITE, side: MINT, art: 'lotus', title: 'Seu momento começa aqui', line: 'Massagem, limpeza de pele e drenagem', call: 'Agende hoje', callColor: GREEN, enter: 'FADE' })),
    model('beauty-half', 'Segunda sessão', seal({ bg: PURPLE, big: '50%', small: 'na segunda sessão', left: 'Traga uma amiga', right: 'Até sábado', arts: ['creme', 'flor'] }), OFFER),
    model('beauty-prices', 'Tabela do salão', prices({ bg: PINK, side: DARK, art: 'tesoura', title: 'Salão', items: [['Corte', 'R$ 60'], ['Escova', 'R$ 50'], ['Coloração', 'R$ 140'], ['Manicure', 'R$ 35'], ['Sobrancelha', 'R$ 45']], foot: 'Com ou sem hora marcada' }), OFFER),
    model('beauty-follow', 'Siga o salão', scan({ bg: DARK, color: WHITE, art: 'flor', title: 'Veja o antes e depois', line: 'Fotos novas toda semana', call: 'Aponte a câmera' })),
    model('beauty-kit', 'Kit de cuidados', trio({ bg: PURPLE, title: 'Leve para casa', items: [['creme', 'Creme facial', 'R$ 69,90'], ['sabonete', 'Sabonete', 'R$ 24,90'], ['protetor', 'Protetor', 'R$ 59,90']], call: 'Leve três e ganhe a necessaire' }), OFFER),

    model('clinic-wait', 'Sala de espera', panel({ bg: MINT, main: ['NEWS', GREEN], first: ['CLOCK', BLUE], second: ['HOLIDAYS', PURPLE], call: 'Documento com foto e carteirinha em mãos\nChamamos pelo nome', color: DARK })),
    model('clinic-checkup', 'Check-up', split({ bg: BLUE, side: WHITE, art: 'coracao', title: 'Cuide do coração', line: 'O check-up do ano leva menos de uma hora', call: 'Marque o seu', callColor: YELLOW, enter: 'LEFT' })),
    model('clinic-steps', 'Como funciona', steps({ bg: BLUE, color: GREEN, title: 'Chegou? É simples', items: ['Retire a senha na entrada', 'Apresente o documento na recepção', 'Aguarde ser chamado pelo nome'], call: 'Prioridade para idosos, gestantes e pessoas com deficiência' }), NOTICE),
    model('clinic-shot', 'Campanha de vacina', notice({ side: GREEN, art: 'vacina', title: 'Vacina em dia?', line: 'Traga a carteirinha e atualize na mesma visita.', foot: 'De segunda a sexta, das 8h às 17h' }), NOTICE),
    model('clinic-return', 'Marque o retorno', scan({ bg: GREEN, color: WHITE, art: 'esteto', title: 'Marque o retorno', line: 'Escolha o dia e a hora', call: 'Aponte a câmera' })),

    model('pharmacy-week', 'Semana da saúde', trio({ bg: BLUE, title: 'Semana da saúde', items: [['protetor', 'Protetor solar', 'R$ 49,90'], ['sabonete', 'Sabonete líquido', 'R$ 15,90'], ['creme', 'Hidratante', 'R$ 29,90']], call: 'Ofertas até domingo\nCadastre-se e ganhe mais desconto' }), OFFER),
    model('pharmacy-two', 'Leve 3, pague 2', seal({ bg: RED, big: '3 por 2', small: 'em higiene e beleza', left: 'Misture os produtos', right: 'Só esta semana', arts: ['sabonete', 'creme'] }), OFFER),
    model('pharmacy-pressure-news', 'Pressão e notícias', besides({ bg: DARK, main: ['NEWS', BLUE], side: YELLOW, art: 'pressao', title: 'Meça a pressão', line: 'Peça no balcão, leva dois minutos', call: 'Entregamos em casa\nPergunte sobre os genéricos' })),
    model('pharmacy-sunny', 'Protetor solar', deal({ bg: GREEN, art: 'protetor', title: 'Sol sem susto', old: '69,90', price: '49,90', note: 'Protetor fator 50, 200 ml' }), OFFER),
    model('pharmacy-order', 'Peça pelo celular', scan({ bg: BLUE, color: YELLOW, art: 'coracao', title: 'Peça sem sair de casa', line: 'Entregamos no bairro todo', call: 'Aponte a câmera' })),

    model('bakery-hot', 'Saiu do forno', besides({ bg: DARK, main: ['CLOCK', ORANGE], side: CREAM, art: 'pao', title: 'Pão quentinho', price: 'R$ 16,90', call: 'Saiu agora do forno\nO quilo, até o fim do dia' }), OFFER),
    model('bakery-tea', 'Café da tarde', deal({ bg: BROWN, art: 'cafe', title: 'Café com bolo', old: '19,90', price: '14,90', note: 'Das 15h às 17h' }), OFFER),
    model('bakery-orders', 'Encomendas', countdown({ bg: CREAM, color: BROWN, art: 'bolo', title: 'Encomende seu bolo', label: 'Pedidos até sexta. Faltam', days: 3, call: 'Chocolate, cenoura e laranja\nPeça no balcão' })),
    model('bakery-counter', 'Balcão da padaria', trio({ bg: ORANGE, title: 'Do balcão', items: [['cafe', 'Café com leite', 'R$ 6,50'], ['pao', 'Pão na chapa', 'R$ 7,90'], ['bolo', 'Fatia de bolo', 'R$ 9,90']], call: 'Café da manhã até as 11h' }), OFFER),
    model('bakery-years', 'Anos de padaria', counter({ bg: BROWN, color: CREAM, title: 'Pão fresco todo dia', label: 'no mesmo bairro', ago: 9200, years: true, call: 'Obrigado por fazer parte', art: 'pao' })),

    model('market-basket', 'Ofertas da feira', trio({ bg: GREEN, title: 'Quarta da feira', items: [['banana', 'Banana prata, kg', 'R$ 4,99'], ['tomate', 'Tomate, kg', 'R$ 6,49'], ['leite', 'Leite, 1 litro', 'R$ 4,79']], call: 'Só hoje, enquanto durar o estoque' }), OFFER),
    model('market-tomato-deal', 'Oferta do tomate', deal({ bg: PURPLE, art: 'tomate', title: 'Tomate da roça', old: '8,99', price: '5,99', note: 'O quilo, só hoje' }), OFFER),
    model('market-ribbons', 'Liquida tudo', ribbons({ bg: RED, colors: [YELLOW, DARK], word: 'Oferta!', line: 'Hortifruti com até 40% de desconto', phrases: 'Só hoje\nCorre que acaba' }), OFFER),
    model('market-list', 'Lista de preços', prices({ bg: YELLOW, side: GREEN, art: 'cesta', title: 'Ofertas do dia', items: [['Arroz, 5 kg', 'R$ 24,90'], ['Feijão, 1 kg', 'R$ 7,49'], ['Café, 500 g', 'R$ 18,90'], ['Óleo, 900 ml', 'R$ 6,99'], ['Açúcar, 1 kg', 'R$ 4,29']], foot: 'Enquanto durar o estoque' }), OFFER),
    model('market-news', 'Fila do caixa', besides({ bg: DARK, main: ['NEWS', PURPLE], side: YELLOW, art: 'leite', title: 'Leite, 1 litro', price: 'R$ 4,79', call: 'Traga sua sacola\nEntregamos compras acima de R$ 150' }), OFFER),

    model('food-smash', 'Hambúrguer', deal({ bg: RED, art: 'hamburguer', title: 'Smash duplo', old: '39,90', price: '29,90', note: 'Com batata e molho da casa' }), OFFER),
    model('food-pizza', 'Terça da pizza', seal({ bg: DARK, big: '2 por 1', small: 'em todas as pizzas', left: 'Terça da pizza', right: 'Das 18h às 22h', arts: ['pizza', 'chope'] }), OFFER),
    model('food-happy', 'Happy hour', countdown({ bg: PURPLE, color: YELLOW, art: 'chope', title: 'Happy hour', label: 'Começa em', days: 1, hour: '18:00', call: 'Chope em dobro até as 20h\nReserve sua mesa' })),
    model('food-day', 'Prato do dia', besides({ bg: DARK, main: ['NEWS', DARK], side: RED, art: 'prato', title: 'Prato do dia', price: 'R$ 24,90', call: 'Suco por mais R$ 5\nPeça no balcão' }), OFFER),
    model('food-ice', 'Sorveteria', trio({ bg: PINK, title: 'Refresque o dia', items: [['sorvete', 'Casquinha', 'R$ 8,90'], ['suco', 'Suco natural', 'R$ 9,90'], ['bolo', 'Bolo com sorvete', 'R$ 18,90']], call: 'Mais de 20 sabores' }), OFFER),
    model('food-phone', 'Cardápio no celular', scan({ bg: ORANGE, color: WHITE, art: 'hamburguer', title: 'Cardápio no celular', line: 'Escolha e peça da mesa', call: 'Aponte a câmera' })),

    model('pet-bath', 'Banho e tosa', split({ bg: SKY, side: YELLOW, art: 'pata', title: 'Dia de banho', line: 'Banho e tosa com hora marcada', call: 'Agende aqui', callColor: DARK, enter: 'DROP' })),
    model('pet-snack', 'Petiscos', deal({ bg: GREEN, art: 'osso', title: 'Petisco em dobro', old: '29,90', price: '19,90', note: 'Pacote de 500 g' }), OFFER),
    model('pet-shot', 'Vacina do pet', notice({ side: ORANGE, art: 'vacina', title: 'Seu pet está em dia?', line: 'Traga a carteirinha. A vacina leva poucos minutos.', foot: 'Veterinário de segunda a sábado' }), NOTICE),
    model('pet-prices', 'Tabela do pet shop', prices({ bg: PURPLE, side: YELLOW, art: 'pata', title: 'Banho e tosa', items: [['Porte pequeno', 'R$ 60'], ['Porte médio', 'R$ 80'], ['Porte grande', 'R$ 110'], ['Tosa higiênica', 'R$ 45']], foot: 'Busca em casa sob consulta' }), OFFER),

    model('auto-check', 'Revisão', split({ bg: DARK, side: ORANGE, art: 'carro', title: 'Vai viajar?', line: 'Revisão de freios, óleo e pneus no mesmo dia', call: 'Peça o orçamento', callColor: RED, enter: 'LEFT' })),
    model('auto-prices', 'Serviços da oficina', prices({ bg: BLUE, side: YELLOW, art: 'chave', title: 'Serviços', items: [['Troca de óleo', 'R$ 149'], ['Alinhamento', 'R$ 90'], ['Balanceamento', 'R$ 60'], ['Higienização', 'R$ 120']], foot: 'Mão de obra inclusa' }), OFFER),
    model('auto-wash', 'Lavagem', seal({ bg: BLUE, big: 'Grátis', small: 'na quinta lavagem', left: 'Lave o carro aqui', right: 'Peça seu cartão', arts: ['carro'] }), OFFER),
    model('auto-panel', 'Espera da oficina', panel({ main: ['NEWS', DARK], first: ['MARKET', BLUE, { show: ['DOLLAR', 'IBOV'] }], second: ['CLOCK', ORANGE], call: 'Café por nossa conta\nAvisamos quando seu carro estiver pronto' })),

    model('school-enroll', 'Matrículas abertas', countdown({ bg: YELLOW, color: BLUE, art: 'livro', title: 'Matrículas abertas', label: 'Encerram em', days: 15, call: 'Visite a escola\nFale na secretaria' })),
    model('school-board', 'Mural da escola', mural({ bg: BLUE, title: 'Mural da escola', screens: [page(YELLOW, 'Reunião de pais', 'Quinta, às 18h, no auditório', 'livro'), page(GREEN, 'Passeio ao museu', 'Autorização até sexta', 'mala'), whole('HOLIDAYS', PURPLE, 8, { count: 2 })],
      extra: ['CLOCK', DARK], call: 'Uniforme completo todos os dias\nBiblioteca aberta até as 18h' }), NOTICE),
    model('school-week', 'Semana de provas', steps({ bg: PURPLE, color: ORANGE, title: 'Semana de provas', items: ['Durma cedo na véspera', 'Chegue dez minutos antes', 'Traga lápis, caneta e borracha'], call: 'Boa prova!' }), NOTICE),
    model('school-dates', 'Calendário escolar', hello({ bg: GREEN, title: 'Próximos feriados', main: ['HOLIDAYS', DARK, { count: 5 }], call: 'Confira o calendário completo na secretaria', art: 'livro' })),

    model('office-board', 'Mural da equipe', mural({ bg: DARK, title: 'Bom dia, equipe!', screens: [whole('NEWS', BLUE, 12, { enter: 'FADE' }), page(YELLOW, 'Festa de fim de ano', 'Quarta, às 17h, no pátio', 'presente'), whole('BIRTHDAYS', PURPLE, 8)],
      extra: ['CLOCK', GREEN], call: 'Crachá sempre à vista\nVacinação no térreo até sexta' }), NOTICE),
    model('office-safety', 'Dias sem acidentes', counter({ bg: GREEN, color: WHITE, title: 'Segurança em primeiro lugar', label: 'sem acidentes', ago: 87, call: 'Use sempre o equipamento de proteção\nViu um risco? Avise' }), NOTICE),
    model('office-market', 'Painel do mercado', panel({ main: ['MARKET', DARK, { show: ['DOLLAR', 'EURO', 'IBOV', 'SELIC'] }], first: ['NEWS', BLUE, { count: 5, enter: 'FADE' }], second: ['CLOCK', PURPLE] })),
    model('office-parties', 'Aniversariantes da equipe', hello({ bg: YELLOW, title: 'Parabéns pra você!', main: ['BIRTHDAYS', RED], call: 'Bolo às 16h na copa', color: PURPLE, art: 'bolo' })),
    model('office-launch', 'Lançamento', countdown({ bg: DARK, color: PURPLE, art: 'presente', title: 'Vem novidade aí', label: 'Lançamento em', days: 10, hour: '10:00', call: 'Fique de olho\nTodos convidados', callColor: ORANGE })),
    model('office-notice', 'Aviso de manutenção', notice({ side: ORANGE, mark: '!', title: 'Elevador em manutenção', line: 'Hoje, das 14h às 17h. Use a escada ou o elevador do bloco B.', foot: 'Dúvidas na portaria' }), NOTICE),
    model('office-welcome', 'Boas-vindas', split({ bg: PURPLE, side: YELLOW, art: 'flor', title: 'Bem-vinda, Marina!', line: 'Ela chega hoje para o time de atendimento', call: 'Diga um oi', callColor: ORANGE })),

    model('condo-lobby', 'Portaria', mural({ bg: NAVY, title: 'Residencial Exemplo', screens: [page(YELLOW, 'Coleta seletiva', 'Terça e quinta, até as 8h', 'casa'), whole('HOLIDAYS', PURPLE, 8, { count: 2 }), whole('NEWS', BLUE, 12, { enter: 'FADE' })],
      extra: ['CLOCK', SKY], call: 'Entregas pela rua lateral\nPiscina fechada para limpeza na segunda' }), NOTICE),
    model('condo-meeting', 'Assembleia', countdown({ bg: NAVY, color: ORANGE, art: 'casa', title: 'Assembleia geral', label: 'No salão de festas, em', days: 6, hour: '19:30', call: 'Sua presença faz diferença\nPauta com a administração' }), NOTICE),
    model('condo-water', 'Falta de água', notice({ side: BLUE, mark: '!', title: 'Limpeza da caixa-d’água', line: 'Sexta, das 9h às 15h. Guarde um pouco de água.', foot: 'Obrigado pela compreensão' }), NOTICE),
    model('condo-rules', 'Regras da piscina', steps({ bg: SKY, color: BLUE, title: 'Na piscina', items: ['Tome uma ducha antes de entrar', 'Crianças sempre com um adulto', 'Nada de vidro na área molhada'], call: 'Aberta das 8h às 20h' }), NOTICE),

    model('hotel-hello', 'Recepção do hotel', panel({ bg: NAVY, main: ['CLOCK', SKY], first: ['NEWS', DARK, { enter: 'FADE' }], second: ['MARKET', PURPLE, { show: ['DOLLAR', 'EURO'] }], call: 'Café da manhã das 6h às 10h\nCheck-out até o meio-dia' })),
    model('hotel-breakfast', 'Café da manhã', split({ bg: CREAM, side: BROWN, art: 'cafe', title: 'Bom dia!', line: 'Café da manhã servido das 6h às 10h', call: 'No térreo', callColor: BROWN, enter: 'LETTERS' })),
    model('hotel-wifi', 'Guia do hóspede', scan({ bg: NAVY, color: WHITE, art: 'mala', title: 'Tudo na sua mão', line: 'Serviços, passeios e wi-fi', call: 'Aponte a câmera' })),

    model('store-sale', 'Liquidação', ribbons({ bg: PURPLE, colors: [YELLOW, PINK], word: 'Liquida', line: 'Peças com até 60% de desconto', phrases: 'Últimas peças\nTodas as numerações' }), OFFER),
    model('store-second', 'Segunda peça', seal({ bg: GREEN, big: '50%', small: 'na segunda peça', left: 'Só até sábado', right: 'Peça no caixa', arts: ['camiseta', 'tenis'] }), OFFER),
    model('store-gift', 'Vale-presente', split({ bg: WHITE, side: PURPLE, art: 'presente', title: 'Vale-presente', line: 'Para quem você não sabe o que dar', call: 'A partir de R$ 50', callColor: PURPLE, enter: 'NEAR' })),
    model('store-shoes', 'Tênis em oferta', deal({ bg: DARK, art: 'tenis', title: 'Pisa leve', old: '299,90', price: '199,90', note: 'Em até 5 vezes sem juros' }), OFFER),
    model('store-flowers', 'Floricultura', split({ bg: GREEN, side: CREAM, art: 'flor', title: 'Hoje pede flores', line: 'Buquês prontos e entrega no mesmo dia', call: 'Escolha o seu', callColor: PINK, enter: 'RISE' })),

    model('house-paint', 'Tintas', deal({ bg: NAVY, art: 'tinta', title: 'Tinta acrílica', old: '399,90', price: '319,90', note: 'Lata de 18 litros' }), OFFER),
    model('house-tools', 'Ferramentas', prices({ bg: ORANGE, side: DARK, art: 'chave', title: 'Ferramentas', items: [['Furadeira', 'R$ 249'], ['Jogo de chaves', 'R$ 89'], ['Trena, 5 m', 'R$ 24'], ['Martelo', 'R$ 39']], foot: 'Garantia de um ano' }), OFFER),
    model('house-open', 'Imóveis', split({ bg: BLUE, side: MINT, art: 'casa', title: 'Sua casa nova', line: 'Dois e três quartos, com visita no sábado', call: 'Agende a visita', callColor: YELLOW, enter: 'LEFT' })),

    model('any-holiday-hours', 'Horário de feriado', hello({ bg: YELLOW, title: 'No feriado, das 9h às 13h', main: ['HOLIDAYS', PURPLE], call: 'Nos outros dias, das 8h às 18h', color: RED, art: 'mala' }), NOTICE),
    model('any-black-friday', 'Grande promoção', countdown({ bg: DARK, color: RED, art: 'presente', title: 'A maior do ano', label: 'Começa em', days: 7, hour: '08:00', call: 'Prepare a lista\nDescontos na loja toda', callColor: YELLOW }), OFFER),
    model('any-dates', 'Datas do comércio', hello({ bg: RED, title: 'Já escolheu o presente?', main: ['HOLIDAYS', DARK, { show: ['DATE'] }], call: 'Embrulho grátis\nTrocas em até 30 dias', art: 'flor' })),
    model('any-review', 'Avalie a loja', scan({ bg: YELLOW, color: BLUE, art: 'coracao', title: 'Gostou? Conte pra gente', line: 'Sua opinião leva um minuto', call: 'Aponte a câmera' })),
    model('any-years', 'Aniversário da loja', counter({ bg: PURPLE, color: YELLOW, title: 'A festa é sua', label: 'atendendo você', ago: 3700, years: true, call: 'Obrigado pela confiança', art: 'presente' })),

    model('gym-plans-still', 'Planos', still(prices({ bg: YELLOW, side: DARK, art: 'halter', title: 'Planos', items: [['Mensal', 'R$ 99'], ['Trimestral', 'R$ 89'], ['Semestral', 'R$ 79'], ['Anual', 'R$ 69']], foot: 'Valor por mês' })), OFFER),
    model('clinic-silence-still', 'Silêncio', still(notice({ side: PURPLE, art: 'coracao', title: 'Silêncio, por favor', line: 'Há pessoas em atendimento. Deixe o celular no silencioso.', foot: 'Agradecemos a sua ajuda' })), NOTICE),
    model('bakery-cake-still', 'Bolo do dia', still(split({ bg: PINK, side: CREAM, art: 'bolo', title: 'Bolo do dia', line: 'Chocolate com cobertura', call: 'R$ 9,90 a fatia', callColor: DARK })), OFFER),
    model('food-lunch-still', 'Almoço executivo', still(trio({ bg: DARK, title: 'Almoço executivo', items: [['pizza', 'Pizza e salada', 'R$ 27,90'], ['prato', 'Prato do dia', 'R$ 24,90'], ['hamburguer', 'Hambúrguer', 'R$ 29,90']], call: 'Das 11h às 15h' })), OFFER),
    model('store-arrived-still', 'Chegou agora', still(split({ bg: BLUE, side: YELLOW, art: 'camiseta', title: 'Chegou agora', line: 'A coleção nova já está na vitrine', call: 'Venha provar', callColor: RED }))),
    model('office-visit-still', 'Visitantes', still(steps({ bg: MINT, color: BLUE, title: 'Visitantes', items: ['Identifique-se na recepção', 'Retire o crachá', 'Devolva na saída'], call: 'Bem-vindo' })), NOTICE),
    model('auto-club-still', 'Clube da oficina', still(seal({ bg: DARK, big: '10%', small: 'para quem volta', left: 'Clube da oficina', right: 'Peça no balcão', arts: ['chave', 'carro'], color: ORANGE })), OFFER)
  ];
})();
