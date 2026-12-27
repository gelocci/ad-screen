package br.com.locci.adscreen.news;

import br.com.locci.adscreen.news.Edition.Headline;
import br.com.locci.adscreen.news.Edition.News;
import br.com.locci.adscreen.news.Edition.Topic;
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
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

/**
 * As notícias do dia, do Digest. Usa a edição mais recente, para a TV não ficar vazia de manhã, antes da de hoje sair.
 * A TV nunca espera pela consulta: recebe o que já se sabe, e a edição é atualizada em segundo plano.
 */
@Service
public class NewsService {

    private static final Logger log = LoggerFactory.getLogger(NewsService.class);
    private static final ZoneId BRASILIA = ZoneId.of("America/Sao_Paulo");
    private static final Duration REFRESH = Duration.ofMinutes(15);
    private static final Duration RETRY = Duration.ofMinutes(2);
    /** Manchete maior que isso não dá para ler de longe. */
    private static final int MAX_TITLE = 140;
    private static final int MAX_SOURCE = 40;

    private final AtomicReference<Instant> nextCall = new AtomicReference<>(Instant.MIN);
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final JsonMapper mapper;
    private final String url;
    private volatile Edition known;

    public NewsService(JsonMapper mapper, @Value("${app.news.url}") String url) {
        this.mapper = mapper;
        this.url = url;
    }

    public Optional<Edition> latest() {
        if (url.isBlank()) {
            return Optional.empty();
        }
        Instant now = Instant.now();
        Instant next = nextCall.get();
        if (now.isAfter(next) && nextCall.compareAndSet(next, now.plus(RETRY))) {
            Thread.ofVirtual().name("news").start(this::refresh);
        }
        long clock = LocalDateTime.now(BRASILIA).toInstant(ZoneOffset.UTC).toEpochMilli();
        return Optional.ofNullable(known).filter(e -> e.until() > clock);
    }

    /** A primeira notícia desses assuntos, para as prévias. Sem assunto nenhum, vale qualquer um. */
    public Optional<News> first(Collection<String> topics) {
        return latest().stream().flatMap(e -> e.topics().stream())
                .filter(t -> topics.isEmpty() || topics.contains(t.id())).findFirst().map(NewsService::first);
    }

    public static News first(Topic topic) {
        Headline headline = topic.headlines().getFirst();
        return new News(topic.name(), headline.title(), headline.source(), topic.qr());
    }

    private void refresh() {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(url + "/api/digests/recentes"))
                    .timeout(Duration.ofSeconds(20)).build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new IOException("resposta " + response.statusCode());
            }
            edition(mapper.readTree(response.body())).ifPresent(e -> known = e);
            nextCall.set(Instant.now().plus(REFRESH));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException | RuntimeException e) {
            log.warn("Sem as notícias do Digest: {}", e.toString());
        }
    }

    private Optional<Edition> edition(JsonNode answer) {
        List<Topic> topics = new ArrayList<>();
        Set<String> seen = new HashSet<>(); // a mesma reportagem pode sair em dois assuntos
        for (JsonNode digest : answer.path("digests")) {
            List<Headline> headlines = headlines(digest.path("conteudo_json"), seen);
            String id = digest.path("tema_id").asString("");
            if (!headlines.isEmpty() && !id.isBlank()) {
                topics.add(new Topic(id, digest.path("tema_nome").asString(id),
                        QrCode.of(url + "/digest.html?id=" + digest.path("id").asLong()), headlines));
            }
        }
        if (topics.isEmpty()) {
            return Optional.empty();
        }
        // a edição sai de manhã, e a de ontem vale até a de hoje chegar
        long until = LocalDate.parse(answer.path("data").asString("")).plusDays(2)
                .atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli();
        return Optional.of(new Edition(Long.toHexString(until) + Integer.toHexString(topics.hashCode()), until,
                List.copyOf(topics)));
    }

    /** As de maior impacto primeiro. O conteúdo pode vir como objeto ou como texto com o JSON dentro. */
    private List<Headline> headlines(JsonNode content, Set<String> seen) {
        List<JsonNode> items = new ArrayList<>();
        for (JsonNode section : (content.isString() ? mapper.readTree(content.asString()) : content).path("sections")) {
            section.path("items").forEach(items::add);
        }
        items.sort(Comparator.comparingInt(i -> switch (i.path("impact").asString("")) {
            case "alto" -> 0;
            case "medio" -> 1;
            default -> 2;
        }));
        return items.stream()
                .filter(i -> isShort(i.path("title"), MAX_TITLE) && isShort(i.path("source"), MAX_SOURCE))
                .filter(i -> seen.add(i.path("url").asString(i.path("title").asString())))
                .map(i -> new Headline(i.path("title").asString().strip(), i.path("source").asString().strip()))
                .toList();
    }

    /** Sem a fonte, a notícia não passa. */
    private static boolean isShort(JsonNode text, int max) {
        return text.isString() && !text.asString().isBlank() && text.asString().strip().length() <= max;
    }
}
