package br.com.locci.adscreen.weather;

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
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * O índice UV de cada hora do dia, por cidade, do currentuvindex.com. São até 500 consultas por dia, e a licença pede o crédito na tela.
 * Ninguém espera pela consulta: vale o que já se sabe, e a previsão é atualizada em segundo plano.
 */
@Service
public class UvService {

    private static final Logger log = LoggerFactory.getLogger(UvService.class);
    private static final Duration REFRESH = Duration.ofHours(4);
    private static final Duration RETRY = Duration.ofMinutes(20);
    private static final Duration MAX_AGE = Duration.ofHours(24);

    private record Known(Map<Instant, Double> hours, Instant at) {
    }

    private final Map<City, Known> known = new ConcurrentHashMap<>();
    private final Map<City, Instant> nextCall = new ConcurrentHashMap<>();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final JsonMapper mapper;
    private final String url;

    public UvService(JsonMapper mapper, @Value("${app.uv.url}") String url) {
        this.mapper = mapper;
        this.url = url;
    }

    /** As 24 horas do dia do lugar. Vazio enquanto não se sabe a hora de agora. */
    public Optional<List<Integer>> today(City city, ZonedDateTime now) {
        if (url.isBlank()) {
            return Optional.empty();
        }
        Instant instant = now.toInstant();
        AtomicBoolean mine = new AtomicBoolean();
        nextCall.compute(city, (c, next) -> {
            if (next != null && instant.isBefore(next)) {
                return next;
            }
            mine.set(true);
            return instant.plus(RETRY);
        });
        if (mine.get()) {
            Thread.ofVirtual().name("uv").start(() -> refresh(city));
        }
        Known found = known.get(city);
        if (found == null || found.at().isBefore(instant.minus(MAX_AGE)) || !found.hours().containsKey(instant.truncatedTo(ChronoUnit.HOURS))) {
            return Optional.empty();
        }
        Instant midnight = now.truncatedTo(ChronoUnit.DAYS).toInstant();
        // a fonte esquece as horas que já passaram: enquanto não se sabe, vale a previsão de amanhã para a mesma hora
        return Optional.of(IntStream.range(0, 24).mapToObj(h -> midnight.plus(h, ChronoUnit.HOURS))
                .map(h -> found.hours().getOrDefault(h, found.hours().getOrDefault(h.plus(24, ChronoUnit.HOURS), 0.0)))
                .map(value -> (int) Math.round(value)).toList());
    }

    void refresh(City city) {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(String.format(Locale.ROOT, "%s?latitude=%.2f&longitude=%.2f",
                    url, city.latitude(), city.longitude()))).timeout(Duration.ofSeconds(15)).build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new IOException("resposta " + response.statusCode());
            }
            JsonNode answer = mapper.readTree(response.body());
            Map<Instant, Double> hours = new HashMap<>();
            Known before = known.get(city);
            if (before != null) {
                hours.putAll(before.hours());
                hours.keySet().removeIf(h -> h.isBefore(Instant.now().minus(MAX_AGE)));
            }
            Stream.of("history", "forecast").flatMap(part -> answer.path(part).valueStream()).forEach(hour -> read(hour, hours));
            read(answer.path("now"), hours);
            Instant now = Instant.now();
            if (!hours.containsKey(now.truncatedTo(ChronoUnit.HOURS))) {
                throw new IOException("resposta sem a hora de agora");
            }
            known.put(city, new Known(hours, now));
            nextCall.put(city, now.plus(REFRESH));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException | RuntimeException e) {
            log.warn("Sem o índice UV de {}: {}", city.label(), e.toString());
        }
    }

    private static void read(JsonNode hour, Map<Instant, Double> hours) {
        double value = hour.path("uvi").asDouble(-1);
        if (value >= 0 && value < 30) {
            hours.put(Instant.parse(hour.path("time").asString()).truncatedTo(ChronoUnit.HOURS), value);
        }
    }
}
