package br.com.locci.adscreen.ad.entity;

import br.com.locci.adscreen.screen.entity.Transition;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * O desenho do formato livre: a cor de fundo e as peças, da que fica atrás para a que fica na frente.
 * As medidas são em centésimos do lado maior da TV: 100 por 56,25 deitada, e 56,25 por 100 em pé.
 */
public record AdArt(String background, List<Piece> pieces) {

    public static final int MAX_PIECES = 30;
    public static final int MAX_PHOTOS = 12;
    private static final Set<Integer> PHOTO_SECONDS = Set.of(2, 3, 5, 8);
    private static final int MAX_ROUND = 60; // o tempo máximo de um anúncio na TV

    public enum Kind { TEXT, PHOTO, BOX, SHAPE, BAND }

    public enum Shape { CIRCLE, TRIANGLE, STAR, HEART, ARROW, BALLOON, SEAL }

    /** O movimento da peça na tela. ad.css tem cada um. */
    public enum Motion { PULSE, SWING, FLOAT, SPIN, SLIDE }

    /** Como a peça aparece. ad.js tem cada um. NEAR vem da frente da tela e FAR, do fundo. LETTERS é só para texto. */
    public enum Arrive { FADE, DROP, RISE, LEFT, RIGHT, NEAR, FAR, BURST, STAMP, SPIN, FLIP, LETTERS }

    /** Como a peça some. */
    public enum Leave { FADE, DROP, RISE, LEFT, RIGHT, NEAR, FAR, BURST, SPIN, FLIP }

    /** O risco por cima do texto, como no preço antigo. */
    public enum Strike { SLANTED, STRAIGHT }

    /** A velocidade do texto na faixa. ad.js tem cada uma. */
    public enum Speed { SLOW, NORMAL, FAST }

    public enum Align { LEFT, CENTER, RIGHT }

    /**
     * Texto: text, size, bold, align e color; h não conta, porque a altura vem do texto. Também underline,
     * strike com strikeColor, e outline (contorno) e shadow (sombra), os dois em edgeColor.
     * Foto: photo. No quadro que troca, photos tem todas, na ordem, enter é como a nova entra, e cada uma fica
     * photoSeconds. Caixa: color. round é o raio dos cantos, na foto e na caixa.
     * Forma: shape e color.
     * Faixa: text, com uma frase por linha, color, ink (a cor da letra) e speed. Sem speed, o texto fica parado.
     * Em todas, tilt é a inclinação em graus, para a direita.
     * Em todas, arrive e leave são como ela aparece e some, aos arriveAt e leaveAt segundos do anúncio. Nulo: sempre à vista.
     * Em todas, crooked é quantos graus a mais ela começa torta, até endireitar aos straightAt segundos, em straightSeconds.
     * Em todas, menos na faixa, motion é o movimento. Nulo é parada.
     */
    public record Piece(Kind kind, double x, double y, double w, double h, String text, double size, boolean bold,
                        Align align, String color, double round, String photo, Shape shape, Motion motion,
                        boolean underline, Strike strike, String strikeColor, boolean outline, boolean shadow,
                        String edgeColor, String ink, Speed speed, double tilt,
                        List<String> photos, Transition enter, int photoSeconds,
                        Arrive arrive, double arriveAt, Leave leave, double leaveAt,
                        double crooked, double straightAt, double straightSeconds) {

        private static Piece simple(Kind kind, double x, double y, double w, double h, String color, double round,
                                    String photo, Shape shape, Motion motion, double tilt) {
            return new Piece(kind, x, y, w, h, null, 0, false, null, color, round, photo, shape, motion,
                    false, null, null, false, false, null, null, null, tilt, null, null, 0, null, 0, null, 0, 0, 0, 0);
        }

        private Piece checked() {
            if (arrive == Arrive.LETTERS && kind != Kind.TEXT
                    || arrive != null && !within(arriveAt, 0, MAX_ROUND - 1)
                    || leave != null && !within(leaveAt, arrive == null ? 0 : arriveAt + 1, MAX_ROUND - 1)
                    || !within(crooked, -90, 90)
                    || crooked != 0 && (!within(straightSeconds, 0.3, 5) || !within(straightAt, 0, MAX_ROUND - straightSeconds + 0.01))) {
                throw invalid();
            }
            Piece p = shaped();
            return new Piece(p.kind, p.x, p.y, p.w, p.h, p.text, p.size, p.bold, p.align, p.color, p.round, p.photo,
                    p.shape, p.motion, p.underline, p.strike, p.strikeColor, p.outline, p.shadow, p.edgeColor, p.ink,
                    p.speed, p.tilt, p.photos, p.enter, p.photoSeconds,
                    arrive, arrive == null ? 0 : arriveAt, leave, leave == null ? 0 : leaveAt,
                    crooked, crooked == 0 ? 0 : straightAt, crooked == 0 ? 0 : straightSeconds);
        }

        private Piece shaped() {
            if (kind == null || !within(x, -100, 100) || !within(y, -100, 100) || !within(w, 1, 200)
                    || !within(h, 0, 200) || !within(round, 0, 100) || !within(tilt, -90, 90)) {
                throw invalid();
            }
            return switch (kind) {
                case TEXT -> {
                    String words = validText();
                    if (!within(size, 1, 40)) {
                        throw invalid();
                    }
                    yield new Piece(kind, x, y, w, 0, words, size, bold, align == null ? Align.LEFT : align,
                            validColor(color), 0, null, null, motion, underline,
                            strike, strike == null ? null : validColor(strikeColor),
                            outline, shadow, outline || shadow ? validColor(edgeColor) : null, null, null,
                            tilt, null, null, 0, null, 0, null, 0, 0, 0, 0);
                }
                case PHOTO -> {
                    if (photos != null && photos.size() > 1) {
                        yield turning();
                    }
                    if (photo == null) {
                        throw invalid();
                    }
                    yield simple(kind, x, y, w, h, null, round, photo, null, motion, tilt);
                }
                case BOX -> simple(kind, x, y, w, h, validColor(color), round, null, null, motion, tilt);
                case SHAPE -> {
                    if (shape == null) {
                        throw invalid();
                    }
                    yield simple(kind, x, y, w, h, validColor(color), 0, null, shape, motion, tilt);
                }
                case BAND -> {
                    String words = validText();
                    if (h < 1) { // a letra tem metade da altura
                        throw invalid();
                    }
                    yield new Piece(kind, x, y, w, h, words, 0, false, null, validColor(color), 0, null, null, null,
                            false, null, null, false, false, null, validColor(ink), speed,
                            tilt, null, null, 0, null, 0, null, 0, 0, 0, 0);
                }
            };
        }

        private String validText() {
            if (text == null || text.isBlank() || text.length() > 200) {
                throw new IllegalArgumentException("Cada texto precisa ter de 1 a 200 letras.");
            }
            return text.strip();
        }

        private Piece turning() {
            if (enter == null || !PHOTO_SECONDS.contains(photoSeconds) || photos.stream().anyMatch(Objects::isNull)) {
                throw invalid();
            }
            if (roundSeconds() > MAX_ROUND) {
                throw new IllegalArgumentException("Uma volta do quadro pode levar até " + MAX_ROUND
                        + " segundos. Tire uma foto ou diminua o tempo.");
            }
            return new Piece(kind, x, y, w, h, null, 0, false, null, null, round, photos.getFirst(), null, motion,
                    false, null, null, false, false, null, null, null, tilt, List.copyOf(photos), enter, photoSeconds,
                    null, 0, null, 0, 0, 0, 0);
        }

        private int roundSeconds() {
            return photos == null ? 0 : photos.size() * photoSeconds;
        }

        /** Uma volta das fotos, e até a peça acabar de aparecer, de endireitar e de sumir. */
        private int neededSeconds() {
            return Math.max(roundSeconds(), Math.max(arrive == null ? 0 : (int) Math.ceil(arriveAt + 1),
                    Math.max(leave == null ? 0 : (int) Math.ceil(leaveAt + 1),
                            crooked == 0 ? 0 : (int) Math.ceil(straightAt + straightSeconds))));
        }

        private Piece mapPhotos(UnaryOperator<String> change) {
            return kind != Kind.PHOTO ? this : new Piece(kind, x, y, w, h, text, size, bold, align, color, round,
                    change.apply(photo), shape, motion, underline, strike, strikeColor, outline, shadow, edgeColor, ink,
                    speed, tilt, photos == null ? null : photos.stream().map(change).toList(), enter, photoSeconds,
                    arrive, arriveAt, leave, leaveAt, crooked, straightAt, straightSeconds);
        }
    }

    /** Confere o que veio do navegador e devolve só o que cada peça usa. */
    public AdArt checked() {
        if (pieces == null || pieces.isEmpty()) {
            throw new IllegalArgumentException("Coloque pelo menos um texto ou uma foto.");
        }
        if (pieces.size() > MAX_PIECES) {
            throw new IllegalArgumentException("O anúncio pode ter até " + MAX_PIECES + " peças.");
        }
        AdArt art = new AdArt(validColor(background), pieces.stream().map(p -> {
            if (p == null) {
                throw invalid();
            }
            return p.checked();
        }).toList());
        if (art.photos().size() > MAX_PHOTOS) {
            throw new IllegalArgumentException("O anúncio pode ter até " + MAX_PHOTOS + " fotos.");
        }
        return art;
    }

    /** Troca o nome que o navegador deu a cada foto nova pelo id dela. */
    public AdArt withPhotos(Map<String, UUID> ids) {
        return mapPhotos(key -> {
            UUID id = ids.get(key);
            if (id == null) {
                throw new IllegalArgumentException("Uma das fotos não chegou. Coloque-a de novo.");
            }
            return id.toString();
        });
    }

    /** Para desenhar: no lugar do id de cada foto, o endereço dela. */
    public AdArt withAddresses(String base) {
        return mapPhotos(id -> base + id);
    }

    private AdArt mapPhotos(UnaryOperator<String> change) {
        return new AdArt(background, pieces.stream().map(p -> p.mapPhotos(change)).toList());
    }

    public Set<String> photos() {
        return pieces.stream().filter(p -> p.photo() != null)
                .flatMap(p -> p.photos() == null ? Stream.of(p.photo()) : p.photos().stream()).collect(Collectors.toSet());
    }

    /** O tempo da peça mais demorada: todas as fotos do quadro, ou até aparecer, endireitar e sumir. Zero sem nenhuma. */
    int neededSeconds() {
        return pieces.stream().mapToInt(Piece::neededSeconds).max().orElse(0);
    }

    private static boolean within(double value, double min, double max) {
        return value >= min && value <= max; // NaN também não passa
    }

    static String validColor(String value) {
        if (value == null || !value.matches("#[0-9a-fA-F]{6}")) {
            throw new IllegalArgumentException("Escolha uma cor da lista.");
        }
        return value.toLowerCase();
    }

    private static IllegalArgumentException invalid() {
        return new IllegalArgumentException("Não consegui ler o desenho do anúncio. Tente de novo.");
    }
}
