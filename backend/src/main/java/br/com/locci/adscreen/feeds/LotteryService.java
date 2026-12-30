package br.com.locci.adscreen.feeds;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

/**
 * O último resultado de cada loteria, do portal da Caixa ou, quando ele recusa o servidor, de uma cópia aberta dos mesmos resultados.
 * Nenhum dos dois tem garantia, então tudo é conferido antes de valer.
 * Ninguém espera pela consulta: vale o que já se sabe, e os resultados são atualizados em segundo plano.
 */
@Service
public class LotteryService {

    private static final Logger log = LoggerFactory.getLogger(LotteryService.class);
    private static final Duration REFRESH = Duration.ofMinutes(30);
    private static final Duration RETRY = Duration.ofMinutes(10);
    /** Um resultado mais velho que isso quer dizer que a consulta parou de funcionar. A Mega-Sena fica mais de duas semanas sem sorteio antes da Mega da Virada. */
    private static final int MAX_DAYS = 20;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /** O nome no ad.js, o nome no endereço da Caixa, quantas dezenas são sorteadas e a maior delas. */
    public enum Game {
        MEGA("megasena", 6, 60), QUINA("quina", 5, 80), LOTOFACIL("lotofacil", 15, 25);

        private final String path;
        private final int balls;
        private final int highest;

        Game(String path, int balls, int highest) {
            this.path = path;
            this.balls = balls;
            this.highest = highest;
        }
    }

    /** nextPrize, em reais, e nextDate são nulos quando a Caixa ainda não informou. */
    public record Draw(Game game, int number, LocalDate date, List<Integer> balls, boolean rolled, Long nextPrize, LocalDate nextDate) {
    }

    private final Map<Game, Draw> known = new ConcurrentHashMap<>();
    private final AtomicReference<Instant> nextCall = new AtomicReference<>(Instant.MIN);
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final JsonMapper mapper;
    private final List<String> urls;

    public LotteryService(JsonMapper mapper, @Value("${app.lottery.url}") String url) {
        this.mapper = mapper;
        this.urls = Stream.of(url.split(",")).map(String::strip).filter(u -> !u.isEmpty()).toList();
    }

    public List<Draw> latest(LocalDate today) {
        if (urls.isEmpty()) {
            return List.of();
        }
        Instant now = Instant.now();
        Instant next = nextCall.get();
        if (now.isAfter(next) && nextCall.compareAndSet(next, now.plus(RETRY))) {
            Thread.ofVirtual().name("lottery").start(this::refresh);
        }
        return Stream.of(Game.values()).map(known::get).filter(Objects::nonNull)
                .filter(d -> d.date().isAfter(today.minusDays(MAX_DAYS))).toList();
    }

    void refresh() {
        boolean all = true;
        for (Game game : Game.values()) {
            all &= urls.stream().anyMatch(url -> read(game, url));
        }
        if (all) {
            nextCall.set(Instant.now().plus(REFRESH));
        }
    }

    private boolean read(Game game, String url) {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(url.replace("*", game.path)))
                    .header("Accept", "application/json").timeout(Duration.ofSeconds(15)).build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new IOException("resposta " + response.statusCode());
            }
            known.put(game, draw(game, mapper.readTree(response.body())));
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException | RuntimeException e) {
            log.warn("Sem o resultado de {} em {}: {}", game, URI.create(url.replace("*", game.path)).getHost(), e.toString());
        }
        return false;
    }

    private static Draw draw(Game game, JsonNode answer) {
        List<Integer> balls = new ArrayList<>();
        either(answer, "listaDezenas", "dezenas").forEach(ball -> balls.add(Integer.valueOf(ball.asString().strip())));
        List<Integer> sorted = balls.stream().distinct().sorted().toList();
        int number = either(answer, "numero", "concurso").asInt(0);
        if (number < 1 || balls.size() != game.balls || sorted.size() != game.balls || sorted.getFirst() < 1 || sorted.getLast() > game.highest) {
            throw new IllegalStateException("resposta sem o resultado");
        }
        long prize = (long) answer.path("valorEstimadoProximoConcurso").asDouble(0);
        return new Draw(game, number, LocalDate.parse(either(answer, "dataApuracao", "data").asString(""), DATE), sorted,
                either(answer, "acumulado", "acumulou").asBoolean(false), prize > 0 ? prize : null, date(answer.path("dataProximoConcurso").asString("")));
    }

    /** A Caixa e a cópia dão nomes diferentes às mesmas coisas. */
    private static JsonNode either(JsonNode answer, String caixa, String copy) {
        return answer.has(caixa) ? answer.path(caixa) : answer.path(copy);
    }

    private static LocalDate date(String text) {
        try {
            return LocalDate.parse(text, DATE);
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
