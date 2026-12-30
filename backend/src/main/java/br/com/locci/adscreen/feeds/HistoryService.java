package br.com.locci.adscreen.feeds;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.MonthDay;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * O que aconteceu neste dia em outros anos, do artigo da data na Wikipédia, como "29 de dezembro".
 * Ninguém espera pela consulta: vale o que já se sabe, e o dia seguinte é buscado de véspera.
 * Tragédia, guerra e política ficam de fora, porque a TV está em um lugar de trabalho.
 */
@Service
public class HistoryService {

    private static final Logger log = LoggerFactory.getLogger(HistoryService.class);
    private static final Locale BRAZIL = Locale.of("pt", "BR");
    private static final Duration RETRY = Duration.ofMinutes(10);
    /** Texto maior que isso não dá para ler de longe. */
    private static final int MAX_TEXT = 150;
    private static final int MIN_TEXT = 20;
    private static final int MAX_FACTS = 12;

    private static final Pattern SECTION = Pattern.compile("^=+\\s*(.*?)\\s*=+$");
    /** "1908 — É fundada...". Quando o ano tem vários fatos, ele vem sozinho na linha, e os fatos, nas de baixo. */
    private static final Pattern FACT = Pattern.compile("^(\\d{1,4})(?:\\s*[—–-]\\s*(.*))?$");
    private static final Pattern ANOTHER_YEAR = Pattern.compile("^\\d.*");
    /** O começo das palavras que tiram o fato da lista, sem acento. */
    private static final Pattern SAD = Pattern.compile("\\b(?:"
            + "guerr|batalh|combat|mort|morr|faleci|assassin|execut|execuc|atentad|massacr|chacin|genoc|holocaust|golpe|ditad|nazi|fascis"
            + "|terror|bomb|ataqu|ataca|atacou|invad|invas|conquist|ocupa|explos|explod|acident|desastr|catastrof|tragedi|terremot|sismo"
            + "|tsunami|maremot|furac|ciclon|tufao|tornad|tempestad|enchent|inunda|incendi|fogo|naufrag|afund|colid|colis|descarril|desab"
            + "|cai\\b|caem\\b|caiu|queda|erupc|vitim|ferid|matar|mata\\b|matam\\b|matou|sequestr|refem|refens|epidem|pandem|peste|virus|doenc"
            + "|fome|escrav|tropa|exercit|militar|soldad|rebel|revolt|revoluc|motim|cerco|rend[ei]|armad|armas?\\b|armist|nuclear|atomic|missil"
            + "|misseis|suicid|estupr|abus|conden|prisa|prision|preso|presa\\b|prend|crime|crimin|julgad|julgam|enforc|decapit|guilhotin|martir"
            + "|hereg|inquisi|crucif|tortur|derrot|perseg|refugiad|deport|exil|expuls|protest|greve"
            + "|president|eleit|eleic|eleg|impeach|partido|ministr|parlament|senad|deputad|renunci|depost|depoe|embargo|sancoes|separatis|referend"
            + ")");

    private final Map<MonthDay, List<Saying>> known = new ConcurrentHashMap<>();
    private final AtomicReference<Instant> nextCall = new AtomicReference<>(Instant.MIN);
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final JsonMapper mapper;
    private final String url;
    private final String agent;

    public HistoryService(JsonMapper mapper, @Value("${app.history.url}") String url, @Value("${app.history.agent}") String agent) {
        this.mapper = mapper;
        this.url = url;
        this.agent = agent;
    }

    /** Vazio enquanto não se sabe, ou quando não sobrou nenhum fato. */
    public List<Saying> on(LocalDate today) {
        if (url.isBlank()) {
            return List.of();
        }
        List<MonthDay> wanted = Stream.of(today, today.plusDays(1)).map(MonthDay::from).toList();
        if (!known.keySet().containsAll(wanted)) {
            Instant now = Instant.now();
            Instant next = nextCall.get();
            if (now.isAfter(next) && nextCall.compareAndSet(next, now.plus(RETRY))) {
                Thread.ofVirtual().name("history").start(() -> refresh(today));
            }
        }
        return known.getOrDefault(wanted.getFirst(), List.of());
    }

    /** O artigo do dia, para ler no celular. */
    public static String page(LocalDate date) {
        return "https://pt.wikipedia.org/wiki/" + title(date).replace(' ', '_');
    }

    /** O artigo do primeiro dia do mês é "1 de janeiro", sem o ordinal. */
    private static String title(LocalDate date) {
        return date.getDayOfMonth() + " de " + date.getMonth().getDisplayName(TextStyle.FULL, BRAZIL);
    }

    void refresh(LocalDate today) {
        // a véspera fica, porque no Acre e no Amazonas o dia vira depois
        known.keySet().retainAll(Stream.of(-1, 0, 1).map(today::plusDays).map(MonthDay::from).toList());
        boolean all = true;
        for (LocalDate date : List.of(today, today.plusDays(1))) {
            all &= known.containsKey(MonthDay.from(date)) || read(date);
        }
        if (all) {
            nextCall.set(Instant.MIN);
        }
    }

    private boolean read(LocalDate date) {
        String title = title(date);
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(url
                            + "?action=query&prop=extracts&explaintext=1&redirects=1&format=json&formatversion=2&titles="
                            + URLEncoder.encode(title, StandardCharsets.UTF_8)))
                    .header("User-Agent", agent).timeout(Duration.ofSeconds(15)).build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new IOException("resposta " + response.statusCode());
            }
            String article = mapper.readTree(response.body()).path("query").path("pages").path(0).path("extract").asString("");
            if (article.isBlank()) {
                throw new IOException("resposta sem o artigo");
            }
            List<Saying> facts = facts(article);
            log.info("Hoje na história, {}: {} fatos", title, facts.size());
            known.put(MonthDay.from(date), facts);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException | RuntimeException e) {
            log.warn("Sem a história de {}: {}", title, e.toString());
        }
        return false;
    }

    /** Os fatos mais recentes que servem para a TV, do mais novo para o mais antigo. */
    static List<Saying> facts(String article) {
        List<Saying> facts = new ArrayList<>();
        boolean events = false;
        Integer year = null;
        for (String line : article.lines().map(String::strip).filter(l -> !l.isEmpty()).toList()) {
            Matcher section = SECTION.matcher(line);
            if (section.matches()) {
                if (!line.startsWith("===")) { // os séculos são partes da mesma lista
                    events = plain(section.group(1)).startsWith("eventos") || plain(section.group(1)).startsWith("acontecimentos");
                }
                year = null;
                continue;
            }
            if (!events) {
                continue;
            }
            Matcher fact = FACT.matcher(line);
            String text = line;
            if (fact.matches()) {
                year = Integer.valueOf(fact.group(1));
                text = fact.group(2) == null ? "" : fact.group(2);
            } else if (ANOTHER_YEAR.matcher(line).matches()) { // "44 a.C." e o que mais começar com número
                year = null;
            }
            if (year != null && fits(text)) {
                facts.add(new Saying(null, text, null, year));
            }
        }
        return facts.reversed().stream().limit(MAX_FACTS).toList();
    }

    private static boolean fits(String text) {
        return text.length() >= MIN_TEXT && text.length() <= MAX_TEXT && !text.endsWith(":") && !SAD.matcher(plain(text)).find();
    }

    private static String plain(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(BRAZIL);
    }
}
