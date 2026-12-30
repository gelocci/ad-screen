package br.com.locci.adscreen.ad.service;

import br.com.locci.adscreen.qr.QrCode;
import br.com.locci.adscreen.ad.entity.Ad;
import br.com.locci.adscreen.ad.entity.AdArt;
import br.com.locci.adscreen.ad.entity.AdColor;
import br.com.locci.adscreen.ad.entity.AdFigure;
import br.com.locci.adscreen.ad.entity.AdFormat;
import br.com.locci.adscreen.ad.entity.AdItem;
import br.com.locci.adscreen.ad.entity.AdMotion;
import br.com.locci.adscreen.ad.entity.AdNeon;
import br.com.locci.adscreen.agenda.Agenda;
import br.com.locci.adscreen.feeds.Feeds;
import br.com.locci.adscreen.news.Edition.News;
import br.com.locci.adscreen.points.service.Money;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.TextStyle;
import java.util.Locale;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

/**
 * O anúncio como o ad.js desenha, igual na TV e nas prévias do painel. Preços já vêm como texto.
 * topics: os assuntos das notícias, ou vazio para todos. news só vem nas prévias: a TV escolhe a dela em /tv/news.
 * standing: feito para TV em pé.
 * figure: o desenho de fundo. Nulo é o de sempre do formato.
 * itemSeconds: no cardápio, quanto tempo o destaque fica em cada produto.
 * agenda só vem nos aniversariantes, e feeds, no formato livre com peças que se atualizam.
 * credit: de quem é a foto do modelo pronto, que a TV mostra pequeno.
 * endsAt é a hora da loja em milissegundos, para ler como UTC, igual ao relógio de /tv/info.
 */
public record AdView(UUID id, AdFormat format, boolean fullScreen, boolean standing, String title, String subtitle, String badge,
                     String background, String ink, AdFigure figure, String image, String video, String price, String oldPrice,
                     Long endsAt, QrCode qr, String day, String month, List<String> topics, News news,
                     Agenda agenda, List<Item> items, Integer itemSeconds, AdArt art, Feeds feeds, AdMotion motion, AdNeon neon, String credit) {

    public record Item(UUID id, String name, String price, String detail, String code,
                       String background, String ink, String image) {
    }

    /** @param ads endereço de onde as fotos saem: /tv/ads na TV e /admin/ads no painel */
    public static AdView of(Ad ad, String ads) {
        String base = ads + "/" + ad.getId();
        return new AdView(ad.getId(), ad.getFormat(), ad.getFormat() == AdFormat.IMAGE, ad.isStanding(),
                ad.getTitle(), ad.getSubtitle(), ad.getBadge(),
                ad.getArt() == null ? ad.getBackground() : ad.getArt().background(), ad.getInk(), ad.getFigure(),
                image(base, ad.getImageVersion()),
                ad.getVideoVersion() == null ? null : base + "/video?v=" + ad.getVideoVersion(), price(ad.getPriceCents()),
                price(ad.getOldPriceCents()),
                ad.getEndsAt() == null ? null : ad.getEndsAt().toInstant(ZoneOffset.UTC).toEpochMilli(),
                ad.getLink() == null ? null : QrCode.of(ad.getLink()), day(ad.getEventDate()), month(ad.getEventDate()),
                ad.getTopics(), null, null,
                IntStream.range(0, ad.getItems().size())
                        .mapToObj(i -> item(ad, i, base)).toList(), ad.getItemSeconds(),
                ad.getArt() == null ? null : ad.getArt().withAddresses(base + "/photos/").withoutAddresses(), null,
                ad.getMotion(), ad.getNeon(), ad.getImageCredit());
    }

    public AdView withNews(News news) {
        return new AdView(id, format, fullScreen, standing, title, subtitle, badge, background, ink, figure, image, video, price, oldPrice,
                endsAt, qr, day, month, topics, news, agenda, items, itemSeconds, art, feeds, motion, neon, credit);
    }

    public AdView withAgenda(Agenda agenda) {
        return new AdView(id, format, fullScreen, standing, title, subtitle, badge, background, ink, figure, image, video, price, oldPrice,
                endsAt, qr, day, month, topics, news, agenda, items, itemSeconds, art, feeds, motion, neon, credit);
    }

    public AdView withFeeds(Feeds feeds) {
        return new AdView(id, format, fullScreen, standing, title, subtitle, badge, background, ink, figure, image, video, price, oldPrice,
                endsAt, qr, day, month, topics, news, agenda, items, itemSeconds, art, feeds, motion, neon, credit);
    }

    /** Na vitrine, a cor escolhida é a do primeiro produto. */
    private static Item item(Ad ad, int position, String base) {
        AdItem item = ad.getItems().get(position);
        AdColor color = ad.getColor().inShowcase(position);
        return new Item(item.getId(), item.getName(), price(item.getPriceCents()), item.getDetail(), item.getCode(),
                position == 0 ? ad.getBackground() : color.getBackground(), position == 0 ? ad.getInk() : color.getInk(),
                image(base + "/items/" + item.getId(), item.getImageVersion()));
    }

    private static String image(String base, UUID version) {
        return version == null ? null : base + "/image?v=" + version;
    }

    private static String day(LocalDate date) {
        return date == null ? null : date.getDayOfMonth() == 1 ? "1º" : String.valueOf(date.getDayOfMonth());
    }

    private static String month(LocalDate date) {
        return date == null ? null : date.getMonth().getDisplayName(TextStyle.FULL, Locale.of("pt", "BR"));
    }

    static String price(Integer cents) {
        return cents == null ? null : Money.format(cents).replace("R$ ", "");
    }
}
