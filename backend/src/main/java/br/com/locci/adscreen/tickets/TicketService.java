package br.com.locci.adscreen.tickets;

import br.com.locci.adscreen.ad.entity.Ad;
import br.com.locci.adscreen.ad.entity.AdArt;
import br.com.locci.adscreen.ad.service.AdService;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** A fila das senhas chamadas pelo celular. Cada anúncio tem a sua. */
@Service
@Transactional
public class TicketService {

    /** Mais do que isso sem chamar ninguém é outro dia: os números recomeçam e a TV esquece os antigos. */
    static final Duration REST = Duration.ofHours(6);
    private static final int LAST = 999;
    /** Para "Chamar de novo" achar a última de cada guichê. */
    private static final int KEPT = 60;
    private static final int ON_TV = 5;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final JdbcClient jdbc;
    private final AdService adService;

    public TicketService(JdbcClient jdbc, AdService adService) {
        this.jdbc = jdbc;
        this.adService = adService;
    }

    /** serial muda até quando a mesma senha é chamada de novo, para a TV saber que precisa piscar. */
    public record Call(long serial, String number, String desk) {
    }

    /** O que uma TV mostra de um anúncio. */
    public record Board(UUID ad, List<Call> calls) {
    }

    /** O que o celular mostra. priority é nula quando não há fila preferencial. */
    public record Counter(String title, List<String> desks, String regular, String priority, List<Call> calls) {
    }

    private record Queue(UUID ad, int regular, int priority, long serial, List<Call> calls) {
    }

    /** A chave do link, criada no primeiro uso. */
    public String secret(UUID adId) {
        requireDesks(adId);
        jdbc.sql("INSERT INTO ticket_queue (ad_id, secret) VALUES (?, ?) ON CONFLICT (ad_id) DO NOTHING").params(adId, newSecret()).update();
        return jdbc.sql("SELECT secret FROM ticket_queue WHERE ad_id = ?").param(adId).query(String.class).single();
    }

    /** O link antigo deixa de abrir. A fila continua. */
    public void renew(UUID adId) {
        jdbc.sql("UPDATE ticket_queue SET secret = ? WHERE ad_id = ?").params(newSecret(), adId).update();
    }

    @Transactional(readOnly = true)
    public Counter counter(String secret) {
        return counter(find(secret, false));
    }

    public Counter next(String secret, int desk, boolean priority) {
        Queue q = find(secret, true);
        AdArt.Desks desks = requireDesks(q.ad);
        if (priority && !desks.priority()) {
            throw new IllegalArgumentException("Este anúncio não tem fila preferencial.");
        }
        int number = after(priority ? q.priority : q.regular);
        return save(new Queue(q.ad, priority ? q.regular : number, priority ? number : q.priority, q.serial, q.calls),
                written(priority, number), deskName(desks, desk));
    }

    /** Repete a última deste guichê. */
    public Counter again(String secret, int desk) {
        Queue q = find(secret, true);
        String name = deskName(requireDesks(q.ad), desk);
        Call last = q.calls.stream().filter(c -> c.desk().equals(name)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Nenhuma senha chamada aqui ainda."));
        return save(q, last.number(), name);
    }

    /** Uma senha digitada, fora da ordem. Os números da fila não mudam. */
    public Counter call(String secret, int desk, String number) {
        String clean = number.strip().toUpperCase(Locale.ROOT);
        if (!clean.matches("[\\p{L}\\p{N}][\\p{L}\\p{N} -]{0,7}")) {
            throw new IllegalArgumentException("A senha pode ter até 8 letras e números.");
        }
        Queue q = find(secret, true);
        return save(q, clean, deskName(requireDesks(q.ad), desk));
    }

    /** Escolhe os próximos números, para começar o dia ou seguir o rolo de senhas de papel. */
    public Counter restart(String secret, int regular, int priority) {
        if (Stream.of(regular, priority).anyMatch(n -> n < 1 || n > LAST)) {
            throw new IllegalArgumentException("A próxima senha vai de 1 a " + LAST + ".");
        }
        Queue q = find(secret, true);
        jdbc.sql("UPDATE ticket_queue SET regular = ?, priority = ?, calls = ?, called_at = now() WHERE ad_id = ?")
                .params(regular - 1, priority - 1, lines(q.calls), q.ad).update();
        return counter(find(secret, false));
    }

    /** As últimas de cada anúncio, para a TV. Sem nenhuma, a lista vem vazia. */
    @Transactional(readOnly = true)
    public List<Board> boards(Collection<UUID> ads) {
        return ads.isEmpty() ? List.of() : jdbc.sql("SELECT * FROM ticket_queue WHERE ad_id IN (:ads)").param("ads", ads).query(TicketService::queue)
                .list().stream().map(q -> new Board(q.ad, q.calls.stream().limit(ON_TV).toList())).toList();
    }

    private Counter save(Queue q, String number, String desk) {
        long serial = q.serial + 1;
        List<Call> calls = new ArrayList<>(List.of(new Call(serial, number, desk)));
        q.calls.stream().filter(c -> !c.number().equals(number)).limit(KEPT - 1).forEach(calls::add);
        jdbc.sql("UPDATE ticket_queue SET regular = ?, priority = ?, serial = ?, calls = ?, called_at = now() WHERE ad_id = ?")
                .params(q.regular, q.priority, serial, lines(calls), q.ad).update();
        return counter(new Queue(q.ad, q.regular, q.priority, serial, calls));
    }

    private Counter counter(Queue q) {
        AdArt.Desks desks = requireDesks(q.ad);
        return new Counter(desks.title(), desks.names(), written(false, after(q.regular)),
                desks.priority() ? written(true, after(q.priority)) : null, q.calls);
    }

    private Queue find(String secret, boolean lock) {
        return jdbc.sql("SELECT * FROM ticket_queue WHERE secret = ?" + (lock ? " FOR UPDATE" : "")).param(secret)
                .query(TicketService::queue).optional().orElseThrow(TicketService::gone);
    }

    private AdArt.Desks requireDesks(UUID adId) {
        Ad ad = adService.findAd(adId);
        return Optional.ofNullable(ad.getArt()).flatMap(AdArt::desks).orElseThrow(TicketService::gone);
    }

    private static NoSuchElementException gone() {
        return new NoSuchElementException("Este link não abre mais.");
    }

    private static String deskName(AdArt.Desks desks, int desk) {
        if (desk < 1 || desk > desks.count()) {
            throw new IllegalArgumentException("Escolha onde atender.");
        }
        return desks.names().get(desk - 1);
    }

    private static int after(int number) {
        return number >= LAST ? 1 : number + 1;
    }

    private static String written(boolean priority, int number) {
        return "%s%03d".formatted(priority ? "P" : "A", number);
    }

    private static String newSecret() {
        byte[] bytes = new byte[18];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String lines(List<Call> calls) {
        return calls.stream().map(c -> c.serial() + "|" + c.number() + "|" + c.desk()).collect(Collectors.joining("\n"));
    }

    private static Queue queue(ResultSet row, int n) throws SQLException {
        Timestamp at = row.getTimestamp("called_at");
        boolean today = at != null && at.toInstant().isAfter(Instant.now().minus(REST));
        List<Call> calls = !today ? List.of() : row.getString("calls").lines().map(l -> l.split("\\|", 3))
                .map(c -> new Call(Long.parseLong(c[0]), c[1], c[2])).toList();
        return new Queue(row.getObject("ad_id", UUID.class), today ? row.getInt("regular") : 0, today ? row.getInt("priority") : 0,
                row.getLong("serial"), calls);
    }
}
