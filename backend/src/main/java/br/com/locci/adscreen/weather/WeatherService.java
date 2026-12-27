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
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tempo de agora e dos próximos dias, do OpenWeather, com a mesma chave do Digest.
 * A TV nunca espera pela consulta: recebe o que já se sabe, e a cidade é atualizada em segundo plano.
 */
@Service
public class WeatherService {

    private static final Logger log = LoggerFactory.getLogger(WeatherService.class);
    private static final Duration REFRESH = Duration.ofMinutes(30);
    private static final Duration RETRY = Duration.ofMinutes(5);
    private static final Duration MAX_AGE = Duration.ofHours(3);

    /** icon: sun, moon, partly, cloud, rain ou storm. */
    public record Weather(int temperature, String icon, List<Day> days, Instant at) {
    }

    public record Day(LocalDate date, int high, int low, String icon) {
    }

    private final Map<String, Weather> known = new ConcurrentHashMap<>();
    private final Map<String, Instant> nextCall = new ConcurrentHashMap<>();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final JsonMapper mapper;
    private final String url;
    private final String apiKey;

    public WeatherService(JsonMapper mapper, @Value("${app.weather.url}") String url,
                          @Value("${app.weather.api-key}") String apiKey) {
        this.mapper = mapper;
        this.url = url;
        this.apiKey = apiKey;
    }

    /** Falso enquanto o servidor não tem a chave do OpenWeather (deploy/ligar-clima.sh). */
    public boolean isOn() {
        return !apiKey.isBlank();
    }

    public Optional<Weather> now(City city) {
        if (!isOn()) {
            return Optional.empty();
        }
        Instant now = Instant.now();
        boolean[] mine = {false};
        nextCall.compute(city.label(), (label, next) -> {
            mine[0] = next == null || now.isAfter(next);
            return mine[0] ? now.plus(RETRY) : next;
        });
        if (mine[0]) {
            Thread.ofVirtual().name("weather").start(() -> refresh(city));
        }
        return Optional.ofNullable(known.get(city.label())).filter(w -> w.at().isAfter(now.minus(MAX_AGE)));
    }

    private void refresh(City city) {
        try {
            JsonNode now = ask("/weather", city);
            List<Day> days = List.of();
            try {
                days = days(ask("/forecast", city), city.zone());
            } catch (IOException | RuntimeException e) {
                log.warn("Sem a previsão de {}: {}", city.label(), e.toString());
            }
            known.put(city.label(), new Weather(degrees(now.path("main").path("temp")), icon(now), days, Instant.now()));
            nextCall.put(city.label(), Instant.now().plus(REFRESH));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException | RuntimeException e) {
            log.warn("Sem a temperatura de {}: {}", city.label(), e.toString());
        }
    }

    private JsonNode ask(String path, City city) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(String.format(Locale.ROOT,
                        "%s%s?lat=%.2f&lon=%.2f&units=metric&appid=%s",
                        url, path, city.latitude(), city.longitude(), apiKey)))
                .timeout(Duration.ofSeconds(10)).build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new IOException("resposta " + response.statusCode()); // sem o endereço, que leva a chave
        }
        return mapper.readTree(response.body());
    }

    /** A previsão vem de três em três horas: junta por dia da cidade, com o ícone da hora mais perto do meio-dia. */
    private static List<Day> days(JsonNode answer, ZoneId zone) {
        Map<LocalDate, List<JsonNode>> byDate = new TreeMap<>();
        for (JsonNode slot : answer.path("list")) {
            byDate.computeIfAbsent(time(slot, zone).toLocalDate(), date -> new ArrayList<>()).add(slot);
        }
        return byDate.entrySet().stream().map(e -> new Day(e.getKey(),
                e.getValue().stream().mapToInt(s -> degrees(s.path("main").path("temp_max"))).max().orElseThrow(),
                e.getValue().stream().mapToInt(s -> degrees(s.path("main").path("temp_min"))).min().orElseThrow(),
                icon(e.getValue().stream()
                        .min(Comparator.comparingInt(s -> Math.abs(time(s, zone).getHour() - 12))).orElseThrow())
        )).toList();
    }

    private static ZonedDateTime time(JsonNode slot, ZoneId zone) {
        return Instant.ofEpochSecond(slot.path("dt").asLong()).atZone(zone);
    }

    private static int degrees(JsonNode temperature) {
        if (!temperature.isNumber()) {
            throw new IllegalStateException("resposta sem temperatura");
        }
        return (int) Math.round(temperature.asDouble());
    }

    private static String icon(JsonNode answer) {
        return icon(answer.path("weather").path(0).path("icon").asString(""));
    }

    /** Códigos em openweathermap.org/weather-conditions, como 01d (céu limpo de dia). */
    private static String icon(String code) {
        return switch (code) {
            case "01d" -> "sun";
            case "01n" -> "moon";
            case "02d", "02n" -> "partly";
            case "09d", "09n", "10d", "10n", "13d", "13n" -> "rain";
            case "11d", "11n" -> "storm";
            default -> "cloud";
        };
    }
}
