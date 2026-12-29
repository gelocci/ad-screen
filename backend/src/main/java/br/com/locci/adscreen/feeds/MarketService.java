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
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

/**
 * Dólar, Ibovespa e Selic, do Digest, e euro e inflação, do Banco Central.
 * Ninguém espera pela consulta: vale o que já se sabe, e os valores são atualizados em segundo plano.
 */
@Service
public class MarketService {

    private static final Logger log = LoggerFactory.getLogger(MarketService.class);
    private static final Duration REFRESH = Duration.ofMinutes(15);
    private static final Duration RETRY = Duration.ofMinutes(2);
    private static final Duration MAX_AGE = Duration.ofHours(12);
    private static final List<String> ORDER = List.of("DOLLAR", "EURO", "IBOV", "SELIC", "IPCA");

    /** Valor e variação já como texto. change é nula quando não faz sentido, como na Selic. */
    public record Quote(String id, String name, String value, String change) {
    }

    private record Known(Quote quote, Instant at) {
    }

    private final Map<String, Known> known = new ConcurrentHashMap<>();
    private final AtomicReference<Instant> nextCall = new AtomicReference<>(Instant.MIN);
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final JsonMapper mapper;
    private final String digest;
    private final String bank;

    public MarketService(JsonMapper mapper, @Value("${app.news.url}") String digest, @Value("${app.market.url}") String bank) {
        this.mapper = mapper;
        this.digest = digest;
        this.bank = bank;
    }

    public List<Quote> now() {
        Instant now = Instant.now();
        Instant next = nextCall.get();
        if (now.isAfter(next) && nextCall.compareAndSet(next, now.plus(RETRY))) {
            Thread.ofVirtual().name("market").start(this::refresh);
        }
        return ORDER.stream().map(known::get).filter(Objects::nonNull)
                .filter(k -> k.at().isAfter(now.minus(MAX_AGE))).map(Known::quote).toList();
    }

    void refresh() {
        boolean all = Stream.of(
                read(digest, "/api/indicadores", this::readDigest),
                read(bank, "/dados/serie/bcdata.sgs.21619/dados/ultimos/2?formato=json", this::readEuro),
                read(bank, "/dados/serie/bcdata.sgs.13522/dados/ultimos/1?formato=json", this::readInflation)
        ).reduce(true, Boolean::logicalAnd);
        if (all) {
            nextCall.set(Instant.now().plus(REFRESH));
        }
    }

    private interface Reader {
        void read(JsonNode answer);
    }

    private boolean read(String base, String path, Reader reader) {
        if (base.isBlank()) {
            return true;
        }
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(base + path)).timeout(Duration.ofSeconds(15)).build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new IOException("resposta " + response.statusCode());
            }
            reader.read(mapper.readTree(response.body()));
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException | RuntimeException e) {
            log.warn("Sem os indicadores de {}: {}", base + path, e.toString());
        }
        return false;
    }

    private void readDigest(JsonNode answer) {
        put("DOLLAR", "Dólar", answer.path("dolar"));
        put("IBOV", "Ibovespa", answer.path("ibovespa"));
        put("SELIC", "Selic", answer.path("selic"));
    }

    /** O Digest manda um traço quando não sabe o valor. */
    private void put(String id, String name, JsonNode node) {
        String value = node.path("valor").asString("");
        if (value.matches(".*\\d.*") && value.length() <= 20) {
            String change = node.path("variacao").asString("");
            put(id, name, value, change.matches("[+-]\\d+,\\d+%") ? change : null);
        }
    }

    private void readEuro(JsonNode days) {
        double today = number(days.path(days.size() - 1));
        double before = days.size() > 1 ? number(days.path(days.size() - 2)) : today;
        put("EURO", "Euro", "R$ " + text("%.2f", today), text("%+.2f%%", (today / before - 1) * 100));
    }

    private void readInflation(JsonNode months) {
        put("IPCA", "IPCA em 12 meses", text("%.2f%%", number(months.path(months.size() - 1))), null);
    }

    private static double number(JsonNode day) {
        double value = Double.parseDouble(day.path("valor").asString());
        if (value == 0) {
            throw new IllegalStateException("resposta sem valor");
        }
        return value;
    }

    private static String text(String format, double value) {
        return String.format(Locale.ROOT, format, value).replace('.', ',');
    }

    private void put(String id, String name, String value, String change) {
        known.put(id, new Known(new Quote(id, name, value, change), Instant.now()));
    }
}
