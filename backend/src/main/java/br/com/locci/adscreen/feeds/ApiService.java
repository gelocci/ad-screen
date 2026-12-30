package br.com.locci.adscreen.feeds;

import jakarta.annotation.PreDestroy;
import org.apache.hc.client5.http.SystemDefaultDnsResolver;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.http.ClassicHttpResponse;
import org.apache.hc.core5.http.Header;
import org.apache.hc.core5.util.Timeout;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;

/**
 * Lê as APIs dos clientes para os textos dos anúncios e o rodapé.
 * A TV nunca espera: vale o último valor, e o próximo é buscado em segundo plano, uma vez para todas as TVs.
 */
@Service
public class ApiService {

    private static final Logger log = LoggerFactory.getLogger(ApiService.class);
    private static final Duration TIMEOUT = Duration.ofSeconds(8);
    private static final Duration MAX_AGE = Duration.ofMinutes(5); // além do intervalo: uma senha velha confunde mais do que ajuda
    private static final Duration FORGET = Duration.ofMinutes(15);
    private static final int MAX_BYTES = 512 * 1024;
    private static final int MAX_CALENDAR = 3 * 1024 * 1024; // vem com tudo o que já passou
    private static final int MAX_FIELDS = 800; // um cardápio de 200 linhas
    private static final int MAX_VALUE = 200;
    private static final int MAX_REDIRECTS = 3;

    private static final class Known {
        private Map<String, String> fields = Map.of();
        private Instant readAt = Instant.MIN;
        private Instant nextCall = Instant.MIN;
        private Instant askedAt;
        private int failures;
    }

    private final Map<String, Known> known = new ConcurrentHashMap<>();
    private final Semaphore calls = new Semaphore(20);
    private final JsonMapper mapper;
    private final boolean local;
    private final CloseableHttpClient http;

    /** @param local só nos testes: deixa ler um endereço da própria máquina */
    public ApiService(JsonMapper mapper, @Value("${app.apis.local:false}") boolean local) {
        this.mapper = mapper;
        this.local = local;
        this.http = HttpClients.custom()
                .setConnectionManager(PoolingHttpClientConnectionManagerBuilder.create()
                        .setDnsResolver(new PublicOnly())
                        .setMaxConnTotal(40)
                        .setDefaultConnectionConfig(ConnectionConfig.custom().setConnectTimeout(Timeout.ofSeconds(4))
                                .setSocketTimeout(Timeout.ofSeconds(5)).build()).build())
                .setDefaultRequestConfig(RequestConfig.custom().setResponseTimeout(Timeout.ofSeconds(5))
                        .setConnectionRequestTimeout(Timeout.ofSeconds(2)).build())
                .disableRedirectHandling().disableAutomaticRetries().disableCookieManagement().disableAuthCaching()
                .setUserAgent("AdScreen").build();
    }

    @PreDestroy
    void close() throws IOException {
        http.close();
    }

    /** O IP conferido é o mesmo em que ele conecta: não dá para trocar de um para o outro no meio. */
    private final class PublicOnly extends SystemDefaultDnsResolver {
        @Override
        public InetAddress[] resolve(String host) throws UnknownHostException {
            InetAddress[] all = super.resolve(host);
            for (InetAddress ip : all) {
                if (!local && !ApiAddress.isPublic(ip)) {
                    throw new UnknownHostException("endereço interno");
                }
            }
            return all;
        }
    }

    /** O que se sabe agora. Vazio enquanto a primeira resposta não chega e quando a API para de responder. */
    public Map<String, String> now(String address, int every) {
        Instant now = Instant.now();
        known.values().removeIf(k -> k.askedAt.isBefore(now.minus(FORGET)));
        Known k = known.computeIfAbsent(address, a -> {
            Known fresh = new Known();
            fresh.askedAt = now;
            return fresh;
        });
        synchronized (k) {
            k.askedAt = now;
            if (!now.isBefore(k.nextCall)) {
                k.nextCall = now.plusSeconds(Math.max(every, TIMEOUT.toSeconds() * 2));
                Thread.ofVirtual().name("api").start(() -> refresh(address, k, every));
            }
            return k.readAt.isBefore(now.minusSeconds(every).minus(MAX_AGE)) ? Map.of() : k.fields;
        }
    }

    private void refresh(String address, Known k, int every) {
        Map<String, String> fields = null;
        try {
            fields = call(address);
        } catch (IOException | RuntimeException e) {
            log.debug("API sem resposta: {}", e.toString()); // sem o endereço, que pode ter uma chave
        }
        synchronized (k) {
            Instant now = Instant.now();
            if (fields != null) {
                k.fields = fields;
                k.readAt = now;
                k.failures = 0;
                k.nextCall = now.plusSeconds(every).minusMillis(500);
            } else { // espera cada vez mais, até cinco minutos
                k.failures = Math.min(k.failures + 1, 6);
                k.nextCall = now.plusSeconds(Math.max(every, Math.min(300, 5L << k.failures)));
            }
        }
    }

    /** Para o editor, que espera a resposta. */
    public Map<String, String> read(String text) {
        String address = ApiAddress.checked(text);
        try {
            Map<String, String> fields = call(address);
            if (fields.isEmpty()) {
                throw new IllegalArgumentException("Essa API respondeu, mas sem nenhum texto ou número.");
            }
            return fields;
        } catch (IOException e) {
            if (CalendarFile.isCalendar(address)) {
                throw new IllegalArgumentException("Não consegui ler essa agenda. Confira se o link é o do formato iCal ou ICS.");
            }
            if (Sheet.isGoogle(address)) {
                throw new IllegalArgumentException("Não consegui ler essa planilha. Compartilhe com \"Qualquer pessoa com o link\" e confira se a primeira linha tem o nome das colunas.");
            }
            throw new IllegalArgumentException("Não consegui ler esse endereço. Ele precisa abrir sem senha e responder em JSON.");
        }
    }

    private Map<String, String> call(String address) throws IOException {
        if (!calls.tryAcquire()) {
            throw new IOException("muitas consultas ao mesmo tempo");
        }
        try {
            Instant limit = Instant.now().plus(TIMEOUT);
            URI uri = URI.create(CalendarFile.download(Sheet.download(address)));
            for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
                if (!local && !ApiAddress.isPortAllowed(uri)) {
                    throw new IOException("porta não permitida");
                }
                HttpGet request = new HttpGet(uri);
                request.setHeader("Accept", "application/json, text/csv;q=0.9, text/calendar;q=0.9");
                Object answer = http.execute(request, response -> read(response, limit));
                if (answer instanceof byte[] body) {
                    return fields(body);
                }
                if (answer instanceof Sheet sheet) {
                    return sheet.fields(MAX_FIELDS, ApiService::text);
                }
                if (answer instanceof CalendarFile calendar) {
                    return calendar.fields(MAX_FIELDS, ApiService::text, Instant.now());
                }
                uri = URI.create(ApiAddress.checked(uri.resolve((String) answer).toString()));
            }
            throw new IOException("redirecionamentos demais");
        } catch (IllegalArgumentException e) {
            throw new IOException("endereço inválido", e);
        } finally {
            calls.release();
        }
    }

    /** O conteúdo, a planilha, a agenda ou o endereço para onde ela mandou. */
    private static Object read(ClassicHttpResponse response, Instant limit) throws IOException {
        Header location = response.getFirstHeader("Location");
        if (response.getCode() / 100 == 3 && location != null) {
            return location.getValue();
        }
        if (response.getCode() != 200 || response.getEntity() == null) {
            throw new IOException("resposta " + response.getCode());
        }
        Header header = response.getFirstHeader("Content-Type");
        String type = header == null ? "" : header.getValue().toLowerCase();
        int most = type.startsWith("text/calendar") ? MAX_CALENDAR : MAX_BYTES;
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        InputStream in = response.getEntity().getContent();
        byte[] part = new byte[8192];
        for (int n; (n = in.read(part)) >= 0; ) {
            body.write(part, 0, n);
            if (body.size() > most || Instant.now().isAfter(limit)) {
                throw new IOException("resposta grande ou lenta demais");
            }
        }
        boolean calendar = type.startsWith("text/calendar") || body.size() < MAX_BYTES && body.toString(StandardCharsets.UTF_8).startsWith("BEGIN:VCALENDAR");
        return calendar ? new CalendarFile(body.toString(StandardCharsets.UTF_8))
                : type.startsWith("text/csv") ? new Sheet(body.toString(StandardCharsets.UTF_8)) : body.toByteArray();
    }

    /** Cada texto ou número da resposta, com o caminho até ele: {"fila":{"senha":"A047"}} vira fila.senha. */
    Map<String, String> fields(byte[] json) throws IOException {
        Map<String, String> fields = new LinkedHashMap<>();
        try {
            collect("", mapper.readTree(json), fields);
        } catch (RuntimeException e) {
            throw new IOException("não é JSON", e);
        }
        return fields;
    }

    private static void collect(String path, JsonNode node, Map<String, String> fields) {
        if (fields.size() >= MAX_FIELDS) {
            return;
        }
        if (node.isObject()) {
            node.properties().forEach(e -> collect(path.isEmpty() ? e.getKey() : path + "." + e.getKey(), e.getValue(), fields));
        } else if (node.isArray()) {
            for (int i = 0; i < node.size() && fields.size() < MAX_FIELDS; i++) {
                collect(path.isEmpty() ? String.valueOf(i) : path + "." + i, node.get(i), fields);
            }
        } else if (node.isNumber() || node.isString()) {
            String name = path.isEmpty() ? "valor" : path;
            String value = node.isNumber() ? number(node.decimalValue()) : text(node.asString());
            if (!value.isEmpty() && name.length() <= 80 && !name.matches("(?s).*[{}\\n].*")) {
                fields.put(name, value);
            }
        }
    }

    private static String text(String value) {
        String clean = value.replaceAll("\\s+", " ").strip();
        if (clean.matches("-?\\d{1,12}\\.\\d{1,12}")) { // número que veio como texto, como "5.6812"
            return clean.matches(".*\\.\\d{1,2}") ? clean.replace('.', ',') : number(new BigDecimal(clean));
        }
        return clean.length() > MAX_VALUE ? clean.substring(0, MAX_VALUE - 1) + "…" : clean;
    }

    /** Com vírgula e até duas casas. O que é menor que um centésimo mostra o que tem. */
    private static String number(BigDecimal value) {
        if (value.precision() - value.scale() > 30 || value.scale() > 30) {
            return "";
        }
        BigDecimal shown = value.scale() <= 2 ? value : value.setScale(2, RoundingMode.HALF_UP);
        return (shown.signum() == 0 && value.signum() != 0 ? value : shown).toPlainString().replace('.', ',');
    }
}
