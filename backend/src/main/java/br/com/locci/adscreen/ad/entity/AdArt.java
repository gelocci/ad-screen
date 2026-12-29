package br.com.locci.adscreen.ad.entity;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * O desenho do formato livre: a cor de fundo e as peças, da que fica atrás para a que fica na frente.
 * As medidas são em centésimos do lado maior da TV: 100 por 56,25 deitada, e 56,25 por 100 em pé.
 */
public record AdArt(String background, List<Piece> pieces) {

    public static final int MAX_PIECES = 30;
    public static final int MAX_PHOTOS = 6;

    public enum Kind { TEXT, PHOTO, BOX, SHAPE, BAND }

    public enum Shape { CIRCLE, TRIANGLE, STAR, HEART, ARROW, BALLOON, SEAL }

    /** O movimento da peça na tela. ad.css tem cada um. */
    public enum Motion { PULSE, SWING, FLOAT, SPIN, SLIDE }

    /** O risco por cima do texto, como no preço antigo. */
    public enum Strike { SLANTED, STRAIGHT }

    /** A velocidade do texto na faixa. ad.js tem cada uma. */
    public enum Speed { SLOW, NORMAL, FAST }

    public enum Align { LEFT, CENTER, RIGHT }

    /**
     * Texto: text, size, bold, align e color; h não conta, porque a altura vem do texto. Também underline,
     * strike com strikeColor, e outline (contorno) e shadow (sombra), os dois em edgeColor.
     * Foto: photo. Caixa: color. round é o raio dos cantos, na foto e na caixa.
     * Forma: shape e color.
     * Faixa: text, com uma frase por linha, color, ink (a cor da letra) e speed. Sem speed, o texto fica parado.
     * Em todas, menos na faixa, motion é o movimento. Nulo é parada.
     */
    public record Piece(Kind kind, double x, double y, double w, double h, String text, double size, boolean bold,
                        Align align, String color, double round, String photo, Shape shape, Motion motion,
                        boolean underline, Strike strike, String strikeColor, boolean outline, boolean shadow,
                        String edgeColor, String ink, Speed speed) {

        private static Piece simple(Kind kind, double x, double y, double w, double h, String color, double round,
                                    String photo, Shape shape, Motion motion) {
            return new Piece(kind, x, y, w, h, null, 0, false, null, color, round, photo, shape, motion,
                    false, null, null, false, false, null, null, null);
        }

        private Piece checked() {
            if (kind == null || !within(x, -100, 100) || !within(y, -100, 100) || !within(w, 1, 200)
                    || !within(h, 0, 200) || !within(round, 0, 100)) {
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
                            outline, shadow, outline || shadow ? validColor(edgeColor) : null, null, null);
                }
                case PHOTO -> {
                    if (photo == null) {
                        throw invalid();
                    }
                    yield simple(kind, x, y, w, h, null, round, photo, null, motion);
                }
                case BOX -> simple(kind, x, y, w, h, validColor(color), round, null, null, motion);
                case SHAPE -> {
                    if (shape == null) {
                        throw invalid();
                    }
                    yield simple(kind, x, y, w, h, validColor(color), 0, null, shape, motion);
                }
                case BAND -> {
                    String words = validText();
                    if (h < 1) { // a letra tem metade da altura
                        throw invalid();
                    }
                    yield new Piece(kind, x, y, w, h, words, 0, false, null, validColor(color), 0, null, null, null,
                            false, null, null, false, false, null, validColor(ink), speed);
                }
            };
        }

        private String validText() {
            if (text == null || text.isBlank() || text.length() > 200) {
                throw new IllegalArgumentException("Cada texto precisa ter de 1 a 200 letras.");
            }
            return text.strip();
        }

        private Piece withPhoto(String id) {
            return new Piece(kind, x, y, w, h, text, size, bold, align, color, round, id, shape, motion,
                    underline, strike, strikeColor, outline, shadow, edgeColor, ink, speed);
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
        return new AdArt(background, pieces.stream().map(p -> {
            if (p.kind() != Kind.PHOTO) {
                return p;
            }
            UUID id = ids.get(p.photo());
            if (id == null) {
                throw new IllegalArgumentException("Uma das fotos não chegou. Coloque-a de novo.");
            }
            return p.withPhoto(id.toString());
        }).toList());
    }

    /** Para desenhar: no lugar do id de cada foto, o endereço dela. */
    public AdArt withAddresses(String base) {
        return new AdArt(background, pieces.stream()
                .map(p -> p.kind() == Kind.PHOTO ? p.withPhoto(base + p.photo()) : p).toList());
    }

    public Set<String> photos() {
        return pieces.stream().map(Piece::photo).filter(p -> p != null).collect(Collectors.toSet());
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
