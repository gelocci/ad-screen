package br.com.locci.adscreen.ad.entity;

import br.com.locci.adscreen.feeds.ApiAddress;
import br.com.locci.adscreen.feeds.LotteryService;
import br.com.locci.adscreen.qr.Links;
import br.com.locci.adscreen.screen.entity.Transition;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * O desenho do formato livre: a cor de fundo e as peças, da que fica atrás para a que fica na frente.
 * figure é o desenho sobre a cor de fundo, também nas telas do quadro e nos conteúdos automáticos. Nulo: o de sempre.
 * As medidas são em centésimos do lado maior da TV: 100 por 56,25 deitada, e 56,25 por 100 em pé.
 */
public record AdArt(String background, AdFigure figure, List<Piece> pieces) {

    public static final int MAX_PIECES = 30;
    public static final int MAX_PHOTOS = 12;
    private static final int MAX_SCREENS = 8;
    private static final int MAX_ROUTES = 5;
    private static final int MAX_GOALS = 4;
    private static final int MAX_RANKED = 20;
    private static final int MAX_PRICES = 60;
    private static final int MAX_PLANS = 40;
    private static final int MAX_DESKS = 30;
    /** A senha entra por cima de qualquer anúncio da TV, assim que é chamada. */
    private static final String OVER = "OVER";
    private static final int MAX_ANSWERS = 5;
    /** As barras com o resultado aparecem na TV. */
    private static final String RESULTS = "RESULTS";
    private static final String MURAL_PHOTO = "PHOTO";
    private static final String MURAL_TEXT = "TEXT";
    private static final Set<String> MURAL_SHOWS = Set.of(MURAL_PHOTO, MURAL_TEXT);
    private static final Set<String> SCORE_UNITS = Set.of("MONEY", "NUMBER");
    private static final int MAX_QUESTIONS = 20;
    /** Por quantos segundos a resposta certa fica acesa. O mesmo ANSWER do ad.js. */
    private static final int QUIZ_ANSWER = 4;
    private static final Set<Integer> PHOTO_SECONDS = Set.of(2, 3, 5, 8);
    private static final int MAX_ROUND = 60; // o tempo máximo de um anúncio na TV

    private static final String BAND_TEXT = "TEXT";
    /** O que pode passar na faixa, no anúncio e no rodapé da TV. */
    public static final Set<String> BAND_SHOWS = Set.of(BAND_TEXT, "CLOCK", "NEWS", "MARKET", "HOLIDAYS", "BIRTHDAYS",
            "PHRASE", "TRIVIA", "HISTORY");

    private static final Set<String> GAMES = Stream.of(LotteryService.Game.values()).map(Enum::name).collect(Collectors.toUnmodifiableSet());
    private static final String OWN_PHRASES = "OWN";

    public enum Kind { TEXT, PHOTO, BOX, SHAPE, BAND, FEED, BOARD, VIDEO }

    /** O que a peça FEED mostra. Quem desenha cada um é o ad.js. */
    public enum What { NEWS, BIRTHDAYS, CLOCK, HOLIDAYS, MARKET, QR, COUNTDOWN, COUNTER, PHRASE, TRIVIA, HISTORY, TRAFFIC, QUIZ, LOTTERY, UV, SUN, GOAL, RANKING, PRICES, AGENDA, TICKET, POLL, MURAL, REVIEWS }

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
     * De onde vêm os valores que entram no lugar de cada {campo} do texto. every: de quantos em quantos segundos.
     * Para fora do editor, no lugar do endereço vai um apelido, porque ele pode ter uma chave.
     */
    public record Api(String address, int every) {

        private static final Set<Integer> EVERY = Set.of(5, 60, 600);

        public Api checked() {
            if (!EVERY.contains(every)) {
                throw invalid();
            }
            return new Api(ApiAddress.checked(address), every);
        }
    }

    /**
     * Texto: text, size, bold, align e color; h não conta, porque a altura vem do texto. Também underline,
     * strike com strikeColor, e outline (contorno) e shadow (sombra), os dois em edgeColor.
     * Foto: photo. No quadro que troca, photos tem todas, na ordem, enter é como a nova entra, e cada uma fica
     * photoSeconds. Caixa: color. round é o raio dos cantos, na foto e na caixa.
     * Forma: shape e color.
     * Faixa: text, com uma frase por linha, color, ink (a cor da letra) e speed. Sem speed, o texto fica parado.
     * Em show, o que passa nela, de BAND_SHOWS. Nulo é só o texto.
     * No texto, na faixa, na meta, no ranking, no cardápio e na agenda, api é de onde vêm os valores do texto. Nulo quando ele não usa nenhuma.
     * Conteúdo que se atualiza (FEED): what, color (o fundo) e round. enter e photoSeconds são a troca de uma notícia ou página
     * para a outra, e count, quantas passam. show são os assuntos das notícias, ou o que aparece da bolsa e dos feriados.
     * Nas frases (PHRASE) e nas curiosidades (TRIVIA), show são os assuntos. Com OWN, valem também as frases de text, uma por linha.
     * No quiz (QUIZ), show são os assuntos, e com OWN valem as perguntas de text, uma por linha: "Pergunta|certa|outra|outra|outra".
     * photoSeconds inclui os QUIZ_ANSWER segundos da resposta.
     * Nas loterias (LOTTERY), show são os jogos, e count é quantos são. O índice UV (UV) e o sol (SUN) são os da cidade da TV.
     * Na meta (GOAL), text tem uma por linha: "Vendas do mês|86.400|120.000", o nome, o valor de agora e o da meta. No ranking (RANKING),
     * a primeira linha é o título, e as outras, "Ana|42". Em show, MONEY ou NUMBER. Com api, os valores podem ser {campo}, e no ranking
     * "{equipe.*.nome}|{equipe.*.vendas}" vale por todas as pessoas da lista.
     * No cardápio (PRICES), a primeira linha é o título, e as outras, "produto|preço|seção|descrição". Com api, que também pode ser uma
     * planilha do Google, "{*.nome}|{*.preco}|{*.secao}|{*.descricao}" vale por todas as linhas dela.
     * Na agenda (AGENDA), a primeira linha é o título, e as outras, "09:00|10:00|Reunião|Sala 2|12345": início, fim, nome, lugar e os
     * dias, de 1, segunda, a 7, domingo. Com api, que também pode ser uma planilha ou uma agenda em iCal, os cinco são {campo}.
     * Na chamada de senha (TICKET), a primeira linha é o título. Sem api, a outra é "Guichê|3|P": o nome do lugar, quantos são e o P da
     * fila preferencial, e quem chama usa o celular. Com api, é "{senha}|{guiche}". Em show, OVER ou nada.
     * Na enquete (POLL), a primeira linha é a pergunta, e as outras, as respostas. Em show, RESULTS ou nada.
     * Nas fotos e recados (MURAL), text é o convite, count é quantos passam, e em show o que a TV aceita, de MURAL_SHOWS.
     * Nas avaliações (REVIEWS), text é "id|nome" da loja no Google, count é quantas passam, e show, os ids das que podem passar.
     * No trânsito (TRAFFIC), text tem um destino por linha: "Zona Sul|Copacabana", o nome que aparece e o lugar de verdade.
     * Em text, o endereço do QR code ou a frase da contagem, que vai até until (ou, no COUNTER, conta desde until).
     * As notícias e a história levam o QR code de onde ler mais, menos com plain.
     * Com veil, o fundo do conteúdo deixa ver o que está atrás: é quanto a cor cobre, de 0,1 a 0,95. Zero cobre tudo.
     * Quadro com telas (BOARD): screens, enter e round. Cada tela é um desenho de 100 de largura, com o tempo dela.
     * Vídeo (VIDEO): round. Só um, fora do quadro com telas, e o arquivo é o vídeo do anúncio.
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
                        double crooked, double straightAt, double straightSeconds,
                        What what, int count, List<String> show, String until, List<Screen> screens, Api api, boolean plain, AdFigure figure, double veil) {

        private static Piece simple(Kind kind, double x, double y, double w, double h, String color, double round,
                                    String photo, Shape shape, Motion motion, double tilt) {
            return new Piece(kind, x, y, w, h, null, 0, false, null, color, round, photo, shape, motion,
                    false, null, null, false, false, null, null, null, tilt, null, null, 0, null, 0, null, 0, 0, 0, 0, null, 0, null, null, null, null, false, null, 0);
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
                    crooked, crooked == 0 ? 0 : straightAt, crooked == 0 ? 0 : straightSeconds,
                    p.what, p.count, p.show, p.until, p.screens, p.api, p.plain, p.figure, p.veil);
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
                            tilt, null, null, 0, null, 0, null, 0, 0, 0, 0, null, 0, null, null, null, api == null ? null : api.checked(), false, null, 0);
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
                    boolean free = show != null && !show.isEmpty();
                    boolean written = !free || show.contains(BAND_TEXT);
                    String words = written ? validText() : null;
                    if (h < 1 || free && !BAND_SHOWS.containsAll(show)) { // a letra tem metade da altura
                        throw invalid();
                    }
                    yield new Piece(kind, x, y, w, h, words, 0, false, null, validColor(color), 0, null, null, null,
                            false, null, null, false, false, null, validColor(ink), speed,
                            tilt, null, null, 0, null, 0, null, 0, 0, 0, 0, null, 0, free ? show.stream().distinct().toList() : null,
                            null, null, written && api != null ? api.checked() : null, false, null, 0);
                }
                case VIDEO -> simple(kind, x, y, w, h, null, round, null, null, motion, tilt);
                case FEED -> feed();
                case BOARD -> {
                    if (enter == null || screens == null || screens.isEmpty() || screens.size() > MAX_SCREENS || screens.contains(null)) {
                        throw invalid();
                    }
                    List<Screen> clean = screens.stream().map(Screen::checked).toList();
                    if (clean.stream().mapToInt(Screen::seconds).sum() > MAX_ROUND) {
                        throw new IllegalArgumentException("As telas do quadro podem somar até " + MAX_ROUND + " segundos.");
                    }
                    yield new Piece(kind, x, y, w, h, null, 0, false, null, null, round, null, null, motion,
                            false, null, null, false, false, null, null, null, tilt, null, enter, 0,
                            null, 0, null, 0, 0, 0, 0, null, 0, null, null, clean, null, false, null, 0);
                }
            };
        }

        private Piece feed() {
            if (what == null || h < 1) {
                throw invalid();
            }
            boolean counted = switch (what) {
                case NEWS, HOLIDAYS, PHRASE, TRIVIA, HISTORY, QUIZ, LOTTERY, MURAL, REVIEWS -> true;
                default -> false;
            };
            boolean several = counted || what == What.BIRTHDAYS || what == What.PRICES;
            if (several && (enter == null || !(what == What.QUIZ ? within(photoSeconds, QUIZ_ANSWER + 3, QUIZ_ANSWER + 20) : within(photoSeconds, 2, 10))) || counted && !within(count, 1, 6)
                    || show != null && (show.size() > 30 || show.stream().anyMatch(s -> s == null || !s.matches("[\\w-]{1,60}")))) {
                throw invalid();
            }
            if (what == What.LOTTERY && (show == null || show.isEmpty() || count != show.size() || Set.copyOf(show).size() != count || !GAMES.containsAll(show))) {
                throw invalid();
            }
            if ((what == What.TICKET || what == What.POLL) && show != null && !Set.of(what == What.POLL ? RESULTS : OVER).containsAll(show)) {
                throw invalid();
            }
            if (what == What.MURAL && (show == null || show.isEmpty() || !MURAL_SHOWS.containsAll(show))) {
                throw invalid();
            }
            if (veil != 0 && !within(veil, 0.1, 0.95)) {
                throw invalid();
            }
            boolean scored = what == What.GOAL || what == What.RANKING;
            if (scored && (show == null || show.size() != 1 || !SCORE_UNITS.contains(show.getFirst()))) {
                throw invalid();
            }
            String words = switch (what) {
                case GOAL, RANKING -> validScores();
                case PRICES -> validPrices();
                case AGENDA -> validPlans();
                case TICKET -> validTickets();
                case POLL -> validPoll();
                case MURAL -> validInvite();
                case REVIEWS -> validPlace();
                case QR -> validLink();
                case COUNTDOWN, COUNTER -> text == null || text.isBlank() ? null : validText();
                case PHRASE -> show != null && show.contains(OWN_PHRASES) ? validPhrases() : null;
                case TRAFFIC -> validRoutes();
                case QUIZ -> show != null && show.contains(OWN_PHRASES) ? validQuestions() : null;
                default -> null;
            };
            return new Piece(kind, x, y, w, h, words, 0, false, null, validColor(color), round, null, null, motion,
                    false, null, null, false, false, null, null, null, tilt, null, several ? enter : null, several ? photoSeconds : 0,
                    null, 0, null, 0, 0, 0, 0, what, counted ? count : 0, show == null ? List.of() : List.copyOf(show), validUntil(), null, (scored || what == What.PRICES || what == What.AGENDA || what == What.TICKET) && api != null ? api.checked() : null,
                    plain && (what == What.NEWS || what == What.HISTORY), what == What.QR ? null : figure, what == What.QR ? 0 : veil);
        }

        private String validScores() {
            boolean goal = what == What.GOAL;
            List<String> lines = (text == null ? "" : text).lines().map(String::strip).toList();
            String title = goal || lines.isEmpty() ? "" : lines.getFirst();
            if (!goal && (title.isEmpty() || title.length() > 40 || title.contains("|"))) {
                throw new IllegalArgumentException("Escreva o título do ranking, com até 40 letras.");
            }
            List<String> rows = lines.stream().skip(goal ? 0 : 1).filter(l -> !l.replace("|", "").isBlank()).map(line -> {
                String[] parts = line.split("\\|", -1);
                if (parts.length != (goal ? 3 : 2) || parts[0].isBlank() || Stream.of(parts).skip(1).anyMatch(p -> !validScore(p))
                        || goal && !parts[2].contains("{") && !parts[2].matches(".*[1-9].*")) {
                    throw new IllegalArgumentException(goal ? "Cada meta precisa do nome, do valor de agora e do valor da meta."
                            : "No ranking, cada linha precisa do nome e do valor.");
                }
                if (Stream.of(parts).anyMatch(p -> p.length() > 100) || !(api != null && parts[0].contains("{")) && parts[0].strip().length() > 30) {
                    throw new IllegalArgumentException("Cada nome pode ter até 30 letras.");
                }
                return Stream.of(parts).map(String::strip).collect(Collectors.joining("|"));
            }).toList();
            int most = goal ? MAX_GOALS : MAX_RANKED;
            if (rows.isEmpty() || rows.size() > most) {
                throw new IllegalArgumentException(goal ? "Escreva de 1 a " + most + " metas." : "O ranking pode ter de 1 a " + most + " linhas.");
            }
            return (goal ? "" : title + "\n") + String.join("\n", rows);
        }

        private String validPrices() {
            List<String> lines = (text == null ? "" : text).lines().map(String::strip).toList();
            String title = lines.isEmpty() ? "" : lines.getFirst();
            if (title.isEmpty() || title.length() > 40 || title.contains("|")) {
                throw new IllegalArgumentException("Escreva o título do cardápio, com até 40 letras.");
            }
            int most = api == null ? 40 : 100;
            List<String> rows = lines.stream().skip(1).filter(l -> !l.replace("|", "").isBlank()).map(line -> {
                List<String> parts = Stream.of(line.split("\\|", -1)).map(String::strip).toList();
                if (parts.size() > 4 || parts.getFirst().isEmpty() || parts.stream().anyMatch(p -> p.length() > most)) {
                    throw new IllegalArgumentException("Cada linha do cardápio precisa do nome do produto, com até 40 letras.");
                }
                return String.join("|", parts);
            }).toList();
            if (rows.isEmpty() || rows.size() > MAX_PRICES) {
                throw new IllegalArgumentException("O cardápio pode ter de 1 a " + MAX_PRICES + " produtos.");
            }
            return title + "\n" + String.join("\n", rows);
        }

        private String validPlans() {
            List<String> lines = (text == null ? "" : text).lines().map(String::strip).toList();
            String title = lines.isEmpty() ? "" : lines.getFirst();
            if (title.isEmpty() || title.length() > 40 || title.contains("|")) {
                throw new IllegalArgumentException("Escreva o título da agenda, com até 40 letras.");
            }
            List<String> rows = lines.stream().skip(1).map(l -> Stream.of(l.split("\\|", -1)).map(String::strip).toList())
                    .filter(p -> p.stream().limit(4).anyMatch(v -> !v.isEmpty())).map(parts -> {
                        if (parts.size() < 3 || parts.size() > 5 || parts.get(2).isEmpty()) {
                            throw new IllegalArgumentException("Cada compromisso precisa de um nome.");
                        }
                        boolean valid = api != null ? parts.stream().allMatch(p -> p.length() <= 100)
                                : parts.stream().limit(2).allMatch(p -> p.matches("(([01]\\d|2[0-3]):[0-5]\\d)?"))
                                && parts.get(2).length() <= 60 && (parts.size() < 4 || parts.get(3).length() <= 40)
                                && (parts.size() < 5 || parts.get(4).matches("[1-7]{0,7}"));
                        if (!valid) {
                            throw new IllegalArgumentException("Na agenda, o nome pode ter até 60 letras, e o lugar, 40.");
                        }
                        return String.join("|", parts);
                    }).toList();
            if (rows.isEmpty() || rows.size() > MAX_PLANS) {
                throw new IllegalArgumentException("A agenda pode ter de 1 a " + MAX_PLANS + " compromissos.");
            }
            return title + "\n" + String.join("\n", rows);
        }

        private String validPoll() {
            List<String> lines = (text == null ? "" : text).lines().map(String::strip).toList();
            String question = lines.isEmpty() ? "" : lines.getFirst();
            if (question.isEmpty() || question.length() > 80) {
                throw new IllegalArgumentException("Escreva a pergunta da enquete, com até 80 letras.");
            }
            List<String> answers = lines.stream().skip(1).filter(l -> !l.isEmpty()).toList();
            if (answers.size() < 2 || answers.size() > MAX_ANSWERS || answers.stream().anyMatch(a -> a.length() > 30 || a.contains("|"))) {
                throw new IllegalArgumentException("A enquete precisa de 2 a " + MAX_ANSWERS + " respostas, com até 30 letras cada.");
            }
            if (answers.stream().map(String::toLowerCase).distinct().count() < answers.size()) {
                throw new IllegalArgumentException("A enquete tem duas respostas iguais.");
            }
            return question + "\n" + String.join("\n", answers);
        }

        private String validPlace() {
            String[] parts = (text == null ? "" : text).strip().split("\\|", -1);
            if (parts.length != 2 || !parts[0].matches("[\\w-]{5,300}") || parts[1].isBlank() || parts[1].length() > 200) {
                throw new IllegalArgumentException("Procure a loja das avaliações do Google.");
            }
            return parts[0] + "|" + parts[1].strip();
        }

        private String validInvite() {
            String invite = text == null ? "" : text.strip();
            if (invite.isEmpty() || invite.length() > 40 || invite.contains("\n")) {
                throw new IllegalArgumentException("Escreva o convite das fotos e recados, com até 40 letras.");
            }
            return invite;
        }

        private String validTickets() {
            List<String> lines = (text == null ? "" : text).lines().map(String::strip).toList();
            String title = lines.isEmpty() ? "" : lines.getFirst();
            if (title.isEmpty() || title.length() > 40 || title.contains("|")) {
                throw new IllegalArgumentException("Escreva o título da chamada de senha, com até 40 letras.");
            }
            String row = lines.size() == 2 ? lines.getLast() : "";
            if (api != null) {
                String[] parts = row.split("\\|", -1);
                if (parts.length != 2 || parts[0].isBlank() || row.length() > 200) {
                    throw new IllegalArgumentException("Escolha o campo da API que tem a senha.");
                }
                return title + "\n" + parts[0].strip() + "|" + parts[1].strip();
            }
            if (!row.matches("[^|]{1,20}\\|\\d{1,2}\\|P?") || !within(Desks.of(text).count(), 1, MAX_DESKS)) {
                throw new IllegalArgumentException("A chamada de senha pode ter de 1 a " + MAX_DESKS + " lugares de atendimento.");
            }
            return title + "\n" + row;
        }

        private boolean validScore(String value) {
            return value.contains("{") ? api != null : value.strip().matches("(R\\$)?\\s*-?[\\d.,]*\\d");
        }

        private String validRoutes() {
            List<String> routes = (text == null ? "" : text).lines().map(l -> l.split("\\|", -1))
                    .filter(r -> !String.join("", r).isBlank())
                    .map(r -> {
                        if (r.length != 2 || r[0].isBlank() || r[1].isBlank() || r[0].length() > 20 || r[1].length() > 120) {
                            throw new IllegalArgumentException("No trânsito, cada destino precisa do nome na TV e do bairro ou endereço.");
                        }
                        return r[0].strip() + "|" + r[1].strip();
                    }).toList();
            if (routes.isEmpty() || routes.size() > MAX_ROUTES) {
                throw new IllegalArgumentException("Escolha de 1 a " + MAX_ROUTES + " destinos para o trânsito.");
            }
            return String.join("\n", routes);
        }

        private String validQuestions() {
            List<String> questions = (text == null ? "" : text).lines().filter(l -> !l.replace("|", "").isBlank()).map(line -> {
                String[] parts = line.split("\\|", -1);
                List<String> answers = Stream.of(parts).skip(1).map(String::strip).filter(a -> !a.isEmpty()).toList();
                if (parts[0].isBlank() || parts.length < 3 || parts.length > 5 || parts[1].isBlank() || answers.size() < 2) {
                    throw new IllegalArgumentException("No quiz, cada pergunta precisa da resposta certa e de pelo menos outra.");
                }
                if (parts[0].strip().length() > 90 || answers.stream().anyMatch(a -> a.length() > 30)) {
                    throw new IllegalArgumentException("No quiz, a pergunta pode ter até 90 letras, e cada resposta, 30.");
                }
                return parts[0].strip() + "|" + String.join("|", answers);
            }).toList();
            if (questions.isEmpty() || questions.size() > MAX_QUESTIONS) {
                throw new IllegalArgumentException("Escreva de 1 a " + MAX_QUESTIONS + " perguntas para o quiz.");
            }
            return String.join("\n", questions);
        }

        private String validPhrases() {
            String phrases = text == null ? "" : text.lines().map(String::strip).filter(l -> !l.isEmpty()).collect(Collectors.joining("\n"));
            if (phrases.isEmpty()) {
                throw new IllegalArgumentException("Escreva pelo menos uma frase.");
            }
            if (phrases.length() > 2000 || phrases.lines().anyMatch(l -> l.length() > 200)) {
                throw new IllegalArgumentException("Cada frase pode ter até 200 letras, e todas juntas, 2000.");
            }
            return phrases;
        }

        private String validLink() {
            String link = Links.normalize(text);
            if (link == null) {
                throw new IllegalArgumentException("Escreva o endereço que o QR code abre.");
            }
            return link;
        }

        private String validUntil() {
            try {
                return switch (what) {
                    case COUNTDOWN -> LocalDateTime.parse(until).toString();
                    case COUNTER -> LocalDate.parse(until).toString();
                    default -> null;
                };
            } catch (DateTimeParseException | NullPointerException e) {
                throw new IllegalArgumentException("Escolha a data da contagem.");
            }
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
                    null, 0, null, 0, 0, 0, 0, null, 0, null, null, null, null, false, null, 0);
        }

        private int roundSeconds() {
            return screens != null ? screens.stream().mapToInt(Screen::seconds).sum() : photos == null ? count * photoSeconds : photos.size() * photoSeconds;
        }

        /** Uma volta das fotos, das notícias ou das telas, e até a peça acabar de aparecer, de endireitar e de sumir. */
        private int neededSeconds() {
            return Math.max(roundSeconds(), Math.max(arrive == null ? 0 : (int) Math.ceil(arriveAt + 1),
                    Math.max(leave == null ? 0 : (int) Math.ceil(leaveAt + 1),
                            crooked == 0 ? 0 : (int) Math.ceil(straightAt + straightSeconds))));
        }

        /** Troca o nome das fotos e o endereço das APIs, também dentro das telas. */
        private Piece map(UnaryOperator<String> photoChange, UnaryOperator<String> apiChange) {
            return new Piece(kind, x, y, w, h, text, size, bold, align, color, round,
                    photo == null ? null : photoChange.apply(photo), shape, motion, underline, strike, strikeColor, outline,
                    shadow, edgeColor, ink, speed, tilt, photos == null ? null : photos.stream().map(photoChange).toList(),
                    enter, photoSeconds, arrive, arriveAt, leave, leaveAt, crooked, straightAt, straightSeconds,
                    what, count, show, until,
                    screens == null ? null : screens.stream().map(s -> new Screen(s.background, s.figure, s.seconds,
                            s.pieces.stream().map(p -> p.map(photoChange, apiChange)).toList())).toList(),
                    api == null ? null : new Api(apiChange.apply(api.address), api.every), plain, figure, veil);
        }

        private boolean shows(What wanted) {
            return what == wanted || kind == Kind.BAND && show != null && show.contains(wanted.name());
        }
    }

    /** Onde se atende, na chamada de senha pelo celular. */
    public record Desks(String title, String name, int count, boolean priority) {

        private static Desks of(String text) {
            String[] parts = text.lines().skip(1).findFirst().orElseThrow().strip().split("\\|", -1);
            return new Desks(text.lines().findFirst().orElseThrow(), parts[0].strip(), Integer.parseInt(parts[1]), "P".equals(parts[2]));
        }

        public List<String> names() {
            return IntStream.rangeClosed(1, count).mapToObj(n -> count == 1 ? name : name + " " + n).toList();
        }
    }

    /** O convite das fotos e recados, e o que a TV aceita. */
    public record Mural(String title, boolean photos, boolean messages) {
    }

    public record Poll(String question, List<String> answers) {
    }

    /** Uma tela do quadro. As medidas das peças são em centésimos da largura dele. */
    public record Screen(String background, AdFigure figure, int seconds, List<Piece> pieces) {

        private Screen checked() {
            if (!within(seconds, 3, MAX_ROUND) || pieces == null || pieces.size() > MAX_PIECES
                    || pieces.stream().anyMatch(p -> p == null || p.kind == Kind.BOARD || p.kind == Kind.VIDEO)) {
                throw invalid();
            }
            return new Screen(validColor(background), figure, seconds, pieces.stream().map(Piece::checked).toList());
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
        AdArt art = new AdArt(validColor(background), figure, pieces.stream().map(p -> {
            if (p == null) {
                throw invalid();
            }
            return p.checked();
        }).toList());
        if (art.photos().size() > MAX_PHOTOS) {
            throw new IllegalArgumentException("O anúncio pode ter até " + MAX_PHOTOS + " fotos.");
        }
        if (art.pieces.stream().filter(p -> p.kind == Kind.VIDEO).count() > 1) {
            throw new IllegalArgumentException("O anúncio pode ter um vídeo.");
        }
        if (art.all().filter(p -> p.what == What.TICKET).count() > 1) {
            throw new IllegalArgumentException("O anúncio pode ter uma chamada de senha.");
        }
        if (art.all().filter(p -> p.what == What.POLL).count() > 1) {
            throw new IllegalArgumentException("O anúncio pode ter uma enquete.");
        }
        if (art.all().filter(p -> p.what == What.MURAL).count() > 1) {
            throw new IllegalArgumentException("O anúncio pode ter um mural de fotos e recados.");
        }
        return art;
    }

    /** Os lugares da chamada de senha pelo celular. Vazio sem ela, ou quando as senhas vêm de uma API. */
    public Optional<Desks> desks() {
        return all().filter(p -> p.what == What.TICKET && p.api == null).map(p -> Desks.of(p.text)).findFirst();
    }

    public Optional<Poll> poll() {
        return all().filter(p -> p.what == What.POLL).map(p -> p.text.lines().toList())
                .map(l -> new Poll(l.getFirst(), l.subList(1, l.size()))).findFirst();
    }

    public Optional<Mural> mural() {
        return all().filter(p -> p.what == What.MURAL)
                .map(p -> new Mural(p.text, p.show.contains(MURAL_PHOTO), p.show.contains(MURAL_TEXT))).findFirst();
    }

    public boolean hasVideo() {
        return pieces.stream().anyMatch(p -> p.kind == Kind.VIDEO);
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
        return new AdArt(background, figure, pieces.stream().map(p -> p.map(change, UnaryOperator.identity())).toList());
    }

    /** Para fora do editor: no lugar do endereço de cada API, o apelido. */
    public AdArt withoutAddresses() {
        return new AdArt(background, figure, pieces.stream().map(p -> p.map(UnaryOperator.identity(), ApiAddress::alias)).toList());
    }

    /** Os textos que usam uma API. */
    public Stream<Piece> fromApis() {
        return all().filter(p -> p.api() != null);
    }

    /** As peças do anúncio e as de dentro das telas. */
    private Stream<Piece> all() {
        return pieces.stream().flatMap(p -> p.screens() == null ? Stream.of(p) : p.screens().stream().flatMap(s -> s.pieces().stream()));
    }

    public boolean shows(What what) {
        return all().anyMatch(p -> p.shows(what));
    }

    /** Os lugares para onde o trânsito é medido. */
    public Set<String> places() {
        return all().filter(p -> p.what() == What.TRAFFIC).flatMap(p -> p.text().lines())
                .map(l -> l.substring(l.indexOf('|') + 1)).collect(Collectors.toSet());
    }

    /** Os endereços dos QR codes. */
    public Set<String> links() {
        return all().filter(p -> p.what() == What.QR).map(Piece::text).collect(Collectors.toSet());
    }

    /** O id de cada loja das avaliações do Google, com as avaliações que podem passar. */
    public Map<String, List<String>> reviewed() {
        return all().filter(p -> p.what() == What.REVIEWS).collect(Collectors.toMap(p -> p.text().split("\\|")[0], Piece::show,
                (a, b) -> Stream.concat(a.stream(), b.stream()).distinct().toList()));
    }

    /** Os assuntos que as notícias mostram. Vazio quando alguma delas mostra todos. */
    public Set<String> topics() {
        List<Piece> news = all().filter(p -> p.shows(What.NEWS)).toList();
        return news.stream().anyMatch(p -> p.kind() == Kind.BAND || p.show().isEmpty()) ? Set.of()
                : news.stream().flatMap(p -> p.show().stream()).collect(Collectors.toSet());
    }

    public Set<String> photos() {
        return all().filter(p -> p.photo() != null)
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
