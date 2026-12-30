package br.com.locci.adscreen.ad.service;

import br.com.locci.adscreen.ad.entity.AdColor;
import br.com.locci.adscreen.ad.entity.AdFigure;
import br.com.locci.adscreen.ad.entity.AdFormat;
import br.com.locci.adscreen.ad.entity.AdMotion;
import br.com.locci.adscreen.ad.entity.AdNeon;
import br.com.locci.adscreen.screen.entity.Transition;

import org.springframework.core.io.InputStreamSource;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** O que a pessoa preencheu no formulário do anúncio. transition nula segue a TV. */
public record AdDraft(AdFormat format, String title, String subtitle, String badge, AdColor color, String price,
                      List<Item> items, byte[] image, boolean removeImage, Transition transition,
                      Details details, boolean standing, String customColor, AdFigure figure) {

    /** Para TV deitada, com uma cor da lista e o fundo do formato. */
    public AdDraft(AdFormat format, String title, String subtitle, String badge, AdColor color, String price,
                   List<Item> items, byte[] image, boolean removeImage, Transition transition, Details details) {
        this(format, title, subtitle, badge, color, price, items, image, removeImage, transition, details, false, null, null);
    }

    /** O que só um dos formatos usa: oferta relâmpago, QR code, aviso, notícias, formato livre, cardápio, o vídeo, o anúncio animado e o letreiro neon. */
    public record Details(String oldPrice, LocalDateTime endsAt, String link, LocalDate eventDate,
                          List<String> topics, Free free, Integer itemSeconds, Video video, AdMotion motion, AdNeon neon, String imageCredit) {

        public static final Details NONE = new Details(null, null, null, null, List.of(), null);

        public Details(String oldPrice, LocalDateTime endsAt, String link, LocalDate eventDate, List<String> topics, Free free) {
            this(oldPrice, endsAt, link, eventDate, topics, free, null, null, null, null, null);
        }
    }

    /** art é o JSON de AdArt. photos são as fotos novas, com o nome que o desenho dá a cada uma. */
    public record Free(String art, Map<String, byte[]> photos) {
    }

    /** Um vídeo novo. Só o endereço do arquivo, porque ele é grande demais para a memória. */
    public record Video(InputStreamSource source, long size) {
    }

    /** Os campos vêm como foram digitados. O id identifica um produto que já existia, para ele manter a foto. */
    public record Item(UUID id, String name, String price, String detail, String code, byte[] image,
                       boolean removeImage) {

        boolean isBlank() {
            return (name == null || name.isBlank()) && (price == null || price.isBlank());
        }
    }

    /** Só título e cor. */
    public static AdDraft text(String title, AdColor color) {
        return new AdDraft(AdFormat.TEXT, title, null, null, color, null, List.of(), null, false, null, Details.NONE);
    }

    /** A imagem do cliente em tela cheia. */
    public static AdDraft image(String name, AdColor color, byte[] image) {
        return new AdDraft(AdFormat.IMAGE, name, null, null, color, null, List.of(), image, false, null, Details.NONE);
    }
}
