package br.com.locci.adscreen.reviews;

import br.com.locci.adscreen.qr.QrCode;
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
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * A nota e as avaliações de uma loja no Google, da Places API. Ela manda no máximo 5 avaliações, as que o Google acha mais relevantes.
 * O Google não deixa guardar o que ela responde: nada vai para o banco, só o id da loja e a escolha de quem fez o anúncio.
 * Fica na memória por pouco tempo, o que está nas TVs agora. Cada consulta é paga, então só se consulta o que uma TV ligada está pedindo.
 */
@Service
public class ReviewService {

    private static final Logger log = LoggerFactory.getLogger(ReviewService.class);
    private static final Duration REFRESH = Duration.ofHours(1);
    private static final Duration RETRY = Duration.ofMinutes(10);
    private static final Duration MAX_AGE = Duration.ofMinutes(90);
    private static final String ID = "[\\w-]{5,300}";

    /** Uma loja que a busca achou. */
    public record Found(String id, String name, String address) {
    }

    /** qr abre a página de avaliar. */
    public record Place(double score, int total, QrCode qr, List<Review> reviews) {

        /** Só as que passam na TV. */
        public Place only(List<String> ids) {
            return new Place(score, total, qr, reviews.stream().filter(r -> ids.contains(r.id())).toList());
        }
    }

    /** when é como o Google escreve: "há 2 semanas". photo é o endereço da foto do autor, que pode faltar. */
    public record Review(String id, String text, String name, String photo, int stars, String when) {
    }

    private record Known(Place place, Instant at) {
    }

    /** O motivo é o que a pessoa lê. */
    public static class Unavailable extends Exception {
        Unavailable(String reason) {
            super(reason);
        }
    }

    private final Map<String, Known> known = new ConcurrentHashMap<>();
    private final Map<String, Instant> nextCall = new ConcurrentHashMap<>();
    private final Map<String, String> problems = new ConcurrentHashMap<>();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final JsonMapper mapper;
    private final String url;
    private final String apiKey;

    public ReviewService(JsonMapper mapper, @Value("${app.reviews.url}") String url, @Value("${app.reviews.api-key}") String apiKey) {
        this.mapper = mapper;
        this.url = url;
        this.apiKey = apiKey;
    }

    public boolean isOn() {
        return !apiKey.isBlank();
    }

    public List<Found> search(String text) throws Unavailable {
        String body = mapper.writeValueAsString(Map.of("textQuery", text, "languageCode", "pt-BR", "regionCode", "BR", "pageSize", 5));
        JsonNode places = call(request("/v1/places:searchText", "places.id,places.displayName,places.formattedAddress")
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body))).path("places");
        List<Found> found = new ArrayList<>();
        for (JsonNode place : places) {
            String id = place.path("id").asString("");
            if (id.matches(ID)) {
                found.add(new Found(id, place.path("displayName").path("text").asString(""), place.path("formattedAddress").asString("")));
            }
        }
        return found;
    }

    /** Para quem está montando o anúncio, que espera a resposta. */
    public Place read(String id) throws Unavailable {
        Optional<Place> now = peek(id);
        return now.isPresent() ? now.get() : refresh(id);
    }

    /** Para a TV, que não espera: vazio até a primeira resposta chegar. */
    public Optional<Place> forTv(String id) {
        if (isOn()) {
            Instant now = Instant.now();
            AtomicBoolean mine = new AtomicBoolean();
            nextCall.compute(id, (i, next) -> {
                if (next != null && now.isBefore(next)) {
                    return next;
                }
                mine.set(true);
                return now.plus(RETRY);
            });
            if (mine.get()) {
                Thread.ofVirtual().name("reviews").start(() -> {
                    try {
                        refresh(id);
                    } catch (Unavailable e) {
                        log.warn("Avaliações do Google: {}", e.getMessage());
                    }
                });
            }
        }
        return peek(id);
    }

    /** O que já está na memória, sem consultar. */
    public Optional<Place> peek(String id) {
        Instant old = Instant.now().minus(MAX_AGE);
        known.values().removeIf(k -> k.at().isBefore(old));
        return Optional.ofNullable(known.get(id)).map(Known::place);
    }

    /** Por que a TV está sem as avaliações. Vazio quando elas vieram, ou quando ainda não se sabe. */
    public Optional<String> problem(String id) {
        return peek(id).isPresent() ? Optional.empty() : Optional.ofNullable(problems.get(id));
    }

    private Place refresh(String id) throws Unavailable {
        Instant old = Instant.now().minus(Duration.ofDays(1));
        nextCall.values().removeIf(next -> next.isBefore(old));
        problems.keySet().retainAll(nextCall.keySet());
        nextCall.putIfAbsent(id, Instant.now().plus(RETRY));
        try {
            Place place = placeOf(call(request("/v1/places/" + id + "?languageCode=pt-BR&regionCode=BR",
                    "rating,userRatingCount,reviews,googleMapsLinks.writeAReviewUri").GET()));
            Instant now = Instant.now();
            known.put(id, new Known(place, now));
            problems.remove(id);
            nextCall.put(id, now.plus(REFRESH));
            return place;
        } catch (Unavailable e) {
            problems.put(id, e.getMessage());
            throw e;
        }
    }

    private static Place placeOf(JsonNode place) throws Unavailable {
        if (!place.path("rating").isNumber()) {
            throw new Unavailable("Esta loja ainda não tem avaliações no Google.");
        }
        List<Review> reviews = new ArrayList<>();
        for (JsonNode review : place.path("reviews")) {
            String text = review.path("text").path("text").asString("").replaceAll("\\s+", " ").strip();
            JsonNode author = review.path("authorAttribution");
            String photo = author.path("photoUri").asString("");
            if (text.isEmpty() || review.path("name").asString("").isEmpty()) {
                continue; // só as estrelas, sem nada escrito
            }
            String spoken = review.path("text").path("languageCode").asString("");
            boolean translated = !spoken.equals(review.path("originalText").path("languageCode").asString(spoken));
            reviews.add(new Review(shortId(review.path("name").asString()), text, author.path("displayName").asString("Cliente"),
                    photo.startsWith("https://") ? photo : null, review.path("rating").asInt(0),
                    review.path("relativePublishTimeDescription").asString("") + (translated ? " · traduzida" : "")));
        }
        String link = place.path("googleMapsLinks").path("writeAReviewUri").asString("");
        return new Place(place.path("rating").asDouble(), place.path("userRatingCount").asInt(0), link.isEmpty() ? null : QrCode.of(link), List.copyOf(reviews));
    }

    /** O nome da avaliação no Google é comprido demais para guardar no anúncio. */
    static String shortId(String name) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(name.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(Arrays.copyOf(hash, 12));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private HttpRequest.Builder request(String path, String fields) {
        return HttpRequest.newBuilder(URI.create(url + path)).timeout(Duration.ofSeconds(10)).header("X-Goog-Api-Key", apiKey).header("X-Goog-FieldMask", fields);
    }

    private JsonNode call(HttpRequest.Builder request) throws Unavailable {
        if (!isOn()) {
            throw new Unavailable("As avaliações do Google ainda não estão ligadas no AdScreen.");
        }
        try {
            HttpResponse<String> response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
            int status = response.statusCode();
            if (status == 200) {
                return mapper.readTree(response.body());
            }
            log.warn("O Google respondeu {} às avaliações", status);
            // chave errada também vem como 400
            throw new Unavailable(status == 401 || status == 403 || status == 400 && response.body().contains("API key") ? "O Google recusou a chave do AdScreen."
                    : status == 400 || status == 404 ? "O Google não achou mais esta loja. Procure de novo."
                    : status == 429 ? "Acabaram as consultas do AdScreen ao Google por agora." : "O Google não respondeu. Tente de novo em alguns minutos.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new Unavailable("A busca foi interrompida.");
        } catch (IOException | RuntimeException e) {
            log.warn("Sem as avaliações do Google: {}", e.toString());
            throw new Unavailable("O Google não respondeu. Tente de novo em alguns minutos.");
        }
    }
}
