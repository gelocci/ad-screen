package br.com.locci.adscreen.ad.service;

import br.com.locci.adscreen.ad.entity.Ad;
import br.com.locci.adscreen.ad.entity.AdColor;
import br.com.locci.adscreen.ad.entity.AdFormat;
import br.com.locci.adscreen.ad.entity.AdItem;
import br.com.locci.adscreen.points.service.Money;

import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

/** O anúncio como o ad.js desenha, igual na TV e nas prévias do painel. Preços já vêm como texto. */
public record AdView(UUID id, AdFormat format, boolean fullScreen, String title, String subtitle, String badge,
                     String background, String ink, String image, String price, List<Item> items) {

    public record Item(UUID id, String name, String price, String detail, String code,
                       String background, String ink, String image) {
    }

    /** @param ads endereço de onde as fotos saem: /tv/ads na TV e /admin/ads no painel */
    public static AdView of(Ad ad, String ads) {
        String base = ads + "/" + ad.getId();
        return new AdView(ad.getId(), ad.getFormat(), ad.getFormat() == AdFormat.IMAGE,
                ad.getTitle(), ad.getSubtitle(), ad.getBadge(),
                ad.getColor().getBackground(), ad.getColor().getInk(),
                image(base, ad.getImageVersion()), price(ad.getPriceCents()),
                IntStream.range(0, ad.getItems().size())
                        .mapToObj(i -> item(ad.getItems().get(i), ad.getColor().inShowcase(i), base)).toList());
    }

    private static Item item(AdItem item, AdColor color, String base) {
        return new Item(item.getId(), item.getName(), price(item.getPriceCents()), item.getDetail(), item.getCode(),
                color.getBackground(), color.getInk(), image(base + "/items/" + item.getId(), item.getImageVersion()));
    }

    private static String image(String base, UUID version) {
        return version == null ? null : base + "/image?v=" + version;
    }

    static String price(Integer cents) {
        return cents == null ? null : Money.format(cents).replace("R$ ", "");
    }
}
