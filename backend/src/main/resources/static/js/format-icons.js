/* O desenho de cada formato nos cartões de "Criar anúncio", em um quadro de 100 por 56,25. */
const FormatIcons = (function () {
  const ICONS = {
    FREE: ['#6a1fe0', '<circle cx="24" cy="22" r="13" fill="#ffd21a"/><rect x="52" y="10" width="34" height="18" rx="3" fill="#ff8a00"/><rect x="40" y="38" width="48" height="7" rx="1.5" fill="#fff" fill-opacity="1"/>'],
    TEXT: ['#0a4fe0', '<rect x="8" y="18" width="38" height="9" rx="1.5" fill="#fff" fill-opacity="1"/><rect x="8" y="32" width="28" height="4" rx="1.5" fill="#fff" fill-opacity="0.8"/><rect x="56" y="0" width="44" height="56" fill="#cdeee9"/><circle cx="78" cy="28" r="12" fill="#ff8a00"/>'],
    PRICE: ['#d8141c', '<rect x="8" y="7" width="34" height="5" rx="1.5" fill="#fff" fill-opacity="1"/><text x="8" y="48" font-size="30" font-weight="800" fill="#fff">9,90</text>'],
    TABLE: ['#0b7a3c', '<rect x="6" y="24" width="20" height="6" rx="1.5" fill="#fff" fill-opacity="1"/><rect x="33" y="0" width="67" height="56" fill="#fff"/><rect x="40" y="10" width="28" height="4" rx="1" fill="#12123a"/><rect x="80" y="10" width="13" height="4" rx="1" fill="#0b7a3c"/><rect x="40" y="22" width="28" height="4" rx="1" fill="#12123a"/><rect x="80" y="22" width="13" height="4" rx="1" fill="#0b7a3c"/><rect x="40" y="34" width="28" height="4" rx="1" fill="#12123a"/><rect x="80" y="34" width="13" height="4" rx="1" fill="#0b7a3c"/><rect x="40" y="46" width="28" height="4" rx="1" fill="#12123a"/><rect x="80" y="46" width="13" height="4" rx="1" fill="#0b7a3c"/>'],
    SHOWCASE: ['#12123a', '<rect x="0" y="0" width="33.4" height="56" fill="#0a4fe0"/><circle cx="16.6" cy="20" r="10" fill="#fff"/><rect x="6" y="40" width="21" height="5" rx="1.5" fill="#fff" fill-opacity="1"/><rect x="33.3" y="0" width="33.4" height="56" fill="#d8141c"/><circle cx="49.9" cy="20" r="10" fill="#fff"/><rect x="39.3" y="40" width="21" height="5" rx="1.5" fill="#fff" fill-opacity="1"/><rect x="66.6" y="0" width="33.4" height="56" fill="#0b7a3c"/><circle cx="83.19999999999999" cy="20" r="10" fill="#fff"/><rect x="72.6" y="40" width="21" height="5" rx="1.5" fill="#fff" fill-opacity="1"/>'],
    PHOTO: ['#cdeee9', '<circle cx="50" cy="20" r="13" fill="#ff8a00"/><rect x="0" y="38" width="100" height="19" fill="#d8141c"/><rect x="8" y="44" width="50" height="7" rx="1.5" fill="#fff" fill-opacity="1"/>'],
    FLASH: ['#d8141c', '<path d="M76 0L58 32h12L62 57 88 24H76L86 0z" fill="#ff8a00"/><rect x="8" y="8" width="36" height="5" rx="1.5" fill="#fff" fill-opacity="1"/><text x="8" y="44" font-size="22" font-weight="800" fill="#fff">12:45</text>'],
    QR: ['#6a1fe0', '<rect x="8" y="20" width="34" height="8" rx="1.5" fill="#fff" fill-opacity="1"/><rect x="8" y="33" width="24" height="4" rx="1.5" fill="#fff" fill-opacity="0.8"/><rect x="56" y="9" width="38" height="38" rx="4" fill="#fff"/><path d="M61 14h10v10H61zM79 14h10v10H79zM61 32h10v10H61zM76 29h6v6h-6zM84 36h5v6h-5z" fill="#12123a"/>'],
    NOTICE: ['#ff8a00', '<rect x="10" y="12" width="28" height="32" rx="3" fill="#fff"/><rect x="10" y="12" width="28" height="9" rx="3" fill="#d8141c"/><text x="17" y="39" font-size="16" font-weight="800" fill="#12123a">5</text><rect x="48" y="20" width="42" height="7" rx="1.5" fill="#fff" fill-opacity="1"/><rect x="48" y="32" width="30" height="4" rx="1.5" fill="#fff" fill-opacity="0.8"/>'],
    CLOCK: ['#0a4fe0', '<text x="7" y="36" font-size="22" font-weight="800" fill="#fff">10:30</text><circle cx="84" cy="16" r="10" fill="#ffd21a"/>'],
    NEWS: ['#12123a', '<rect x="8" y="8" width="24" height="7" rx="3" fill="#ffd21a"/><rect x="8" y="22" width="80" height="6" rx="1.5" fill="#fff" fill-opacity="1"/><rect x="8" y="32" width="66" height="6" rx="1.5" fill="#fff" fill-opacity="1"/><rect x="8" y="44" width="24" height="3" rx="1.5" fill="#fff" fill-opacity="0.7"/>'],
    BIRTHDAYS: ['#d8141c', '<path d="M30 30h40v18H30z" fill="#fff"/><path d="M30 36q5 6 10 0t10 0 10 0 10 0v-6H30z" fill="#ffd21a"/><path d="M40 20v10M50 20v10M60 20v10" stroke="#fff" stroke-width="3"/><path d="M40 12v4M50 12v4M60 12v4" stroke="#ffd21a" stroke-width="3" stroke-linecap="round"/>'],
    IMAGE: ['#e8ebf0', '<rect x="24" y="8" width="52" height="40" rx="4" fill="none" stroke="#5b6472" stroke-width="3"/><circle cx="39" cy="21" r="5" fill="#5b6472"/><path d="M27 45l16-15 10 9 8-7 13 13z" fill="#5b6472"/>']
  };

  return format => {
    const [background, drawing] = ICONS[format];
    return `<svg class="format-icon" viewBox="0 0 100 56.25" aria-hidden="true" style="background: ${background}">${drawing}</svg>`;
  };
})();
