package br.com.locci.adscreen.feeds;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Quanto tempo leva agora, de carro, do endereço da TV até cada região. Vem da TomTom.
 * A TV nunca espera pela consulta: recebe o que já se sabe, e os tempos são atualizados em segundo plano.
 * Cada caminho é uma consulta paga, então só se consulta o que uma TV ligada está pedindo, e a cada meia hora.
 */
@Service
public class RoadService {

    private static final Logger log = LoggerFactory.getLogger(RoadService.class);
    static final Duration REFRESH = Duration.ofMinutes(30);
    private static final Duration RETRY = Duration.ofMinutes(10);
    /** Endereço que a TomTom não achou: perguntar de novo não adianta tão cedo. */
    private static final Duration UNKNOWN = Duration.ofHours(12);
    private static final Duration MAX_AGE = Duration.ofMinutes(70);

    public enum Level { FREE, SLOW, STUCK }

    public record Trip(int minutes, Level level, Instant at) {
    }

    private record Way(String from, String to) {
    }

    private record Point(double latitude, double longitude) {

        @Override
        public String toString() {
            return String.format(Locale.ROOT, "%.5f,%.5f", latitude, longitude);
        }
    }

    private static class NotFound extends IOException {
        private final String address;

        NotFound(String address) {
            super("não achei " + address);
            this.address = address;
        }
    }

    private static class Refused extends IOException {
        Refused(int status) {
            super("chave recusada, resposta " + status);
        }
    }

    private final Map<Way, Trip> known = new ConcurrentHashMap<>();
    /** Por que o último pedido falhou, para dizer a quem fez o anúncio. */
    private final Map<Way, String> problems = new ConcurrentHashMap<>();
    private final Map<Way, Instant> nextCall = new ConcurrentHashMap<>();
    private final Map<Way, Point> points = new ConcurrentHashMap<>();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final JsonMapper mapper;
    private final String url;
    private final String apiKey;

    public RoadService(JsonMapper mapper, @Value("${app.roads.url}") String url, @Value("${app.roads.api-key}") String apiKey) {
        this.mapper = mapper;
        this.url = url;
        this.apiKey = apiKey;
    }

    public boolean isOn() {
        return !apiKey.isBlank();
    }

    /** Por que a TV desse endereço está sem o trânsito. Vazio quando algum caminho tem o tempo, ou quando ainda não se sabe. */
    public Optional<String> problem(String address, Collection<String> places) {
        Instant old = Instant.now().minus(MAX_AGE);
        List<Way> ways = places.stream().map(place -> new Way(address, place)).toList();
        if (ways.stream().map(known::get).anyMatch(trip -> trip != null && trip.at().isAfter(old))) {
            return Optional.empty();
        }
        return ways.stream().map(problems::get).filter(Objects::nonNull).findFirst();
    }

    /** Os lugares que ainda não se sabe, ou que a TomTom não achou, ficam de fora. */
    public Map<String, Trip> from(String address, Collection<String> places) {
        if (apiKey.isBlank() || address == null) {
            return Map.of();
        }
        Instant now = Instant.now();
        List<Way> due = new ArrayList<>();
        Map<String, Trip> trips = new HashMap<>();
        for (String place : places) {
            Way way = new Way(address, place);
            AtomicBoolean mine = new AtomicBoolean();
            nextCall.compute(way, (w, next) -> {
                if (next != null && now.isBefore(next)) {
                    return next;
                }
                mine.set(true);
                return now.plus(RETRY);
            });
            if (mine.get()) {
                due.add(way);
            }
            Optional.ofNullable(known.get(way)).filter(t -> t.at().isAfter(now.minus(MAX_AGE))).ifPresent(t -> trips.put(place, t));
        }
        if (!due.isEmpty()) {
            Thread.ofVirtual().name("roads").start(() -> refresh(due)); // uma de cada vez, por causa do limite por segundo
        }
        return trips;
    }

    private void refresh(List<Way> due) {
        forgetOld();
        for (Way way : due) {
            try {
                Point from = find(new Way(null, way.from()), null);
                Trip trip = ask(from, find(way, from));
                known.put(way, trip);
                problems.remove(way);
                nextCall.put(way, trip.at().plus(REFRESH));
            } catch (NotFound e) {
                log.warn("Trânsito: {}", e.getMessage());
                problems.put(way, "A TomTom não achou o endereço \"" + e.address + "\".");
                nextCall.put(way, Instant.now().plus(UNKNOWN));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (IOException | RuntimeException e) {
                log.warn("Sem o trânsito até {}: {}", way.to(), e.toString());
                problems.put(way, e instanceof Refused ? "A TomTom recusou a chave do AdScreen." : "A TomTom não respondeu. O AdScreen tenta de novo em alguns minutos.");
            }
        }
    }

    /** O que nenhuma TV pede mais. */
    private void forgetOld() {
        Instant old = Instant.now().minus(Duration.ofDays(1));
        nextCall.values().removeIf(next -> next.isBefore(old));
        known.values().removeIf(trip -> trip.at().isBefore(old));
        problems.keySet().retainAll(nextCall.keySet());
        points.keySet().removeIf(way -> way.from() != null && !nextCall.containsKey(way));
    }

    /** near puxa para perto: "Centro" é o centro da cidade da TV. */
    private Point find(Way way, Point near) throws IOException, InterruptedException {
        Point found = points.get(way);
        if (found != null) {
            return found;
        }
        JsonNode results = get("/search/2/geocode/" + encode(way.to().replace('/', ' ')) + ".json?countrySet=BR&limit=1&language=pt-BR"
                + (near == null ? "" : String.format(Locale.ROOT, "&lat=%.5f&lon=%.5f", near.latitude(), near.longitude()))).path("results");
        JsonNode position = results.path(0).path("position");
        if (!position.path("lat").isNumber() || !position.path("lon").isNumber()) {
            throw new NotFound(way.to());
        }
        Point point = new Point(position.path("lat").asDouble(), position.path("lon").asDouble());
        points.put(way, point);
        return point;
    }

    private Trip ask(Point from, Point to) throws IOException, InterruptedException {
        JsonNode summary = get("/routing/1/calculateRoute/" + from + ":" + to
                + "/json?traffic=true&travelMode=car&routeRepresentation=summaryOnly&computeTravelTimeFor=all").path("routes").path(0).path("summary");
        int seconds = summary.path("travelTimeInSeconds").asInt(0);
        if (seconds <= 0) {
            throw new IOException("resposta sem o tempo");
        }
        return new Trip(Math.max(1, Math.round(seconds / 60f)), level(seconds, summary.path("noTrafficTravelTimeInSeconds").asInt(seconds)), Instant.now());
    }

    /** Quanto a mais do que com a rua vazia. */
    static Level level(int now, int empty) {
        double times = (double) now / Math.max(1, empty);
        return times < 1.3 ? Level.FREE : times < 1.8 ? Level.SLOW : Level.STUCK;
    }

    private JsonNode get(String path) throws IOException, InterruptedException {
        // a chave vai no endereço: nada daqui pode ir para o log
        HttpRequest request = HttpRequest.newBuilder(URI.create(url + path + "&key=" + encode(apiKey))).timeout(Duration.ofSeconds(15)).build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() == 401 || response.statusCode() == 403) {
            throw new Refused(response.statusCode());
        }
        if (response.statusCode() != 200) {
            throw new IOException("resposta " + response.statusCode());
        }
        return mapper.readTree(response.body());
    }

    private static String encode(String text) {
        return URLEncoder.encode(text, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
