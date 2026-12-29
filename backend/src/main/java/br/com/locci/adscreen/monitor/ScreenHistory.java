package br.com.locci.adscreen.monitor;

import br.com.locci.adscreen.common.Moments;
import br.com.locci.adscreen.screen.entity.Screen;
import br.com.locci.adscreen.screen.entity.ScreenSignal;
import br.com.locci.adscreen.weather.Cities;
import br.com.locci.adscreen.weather.City;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** O histórico de uma TV: quando ficou no ar, as quedas, o que passou e como está o aparelho. */
@Service
@Transactional(readOnly = true)
public class ScreenHistory {

    public static final ZoneId BRASILIA = ZoneId.of("America/Sao_Paulo");
    private static final Duration SILENCE = SignalService.SILENCE;
    private static final int DAYS = 30;
    private static final int CHART_DAYS = 7;
    private static final List<String> WEEK = List.of("Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom");

    private final JdbcTemplate jdbc;
    private final Cities cities;
    private final ServerPulse pulse;

    public ScreenHistory(JdbcTemplate jdbc, Cities cities, ServerPulse pulse) {
        this.jdbc = jdbc;
        this.cities = cities;
        this.pulse = pulse;
    }

    /** period é a que se refere o tempo no ar, ou nulo enquanto a TV não deu nenhum sinal. longest é nulo sem nenhuma queda. */
    public record History(String period, List<Day> week, List<String> hours, String uptime, List<Fall> falls, String longest,
                          List<Play> plays, List<Fact> device) {
    }

    /** Um dia do gráfico. says é o que o leitor de tela fala. */
    public record Day(String name, String says, List<Piece> pieces) {
    }

    /** kind: up, down ou none, que é quando não há o que contar. share é o tamanho, em minutos. */
    public record Piece(String kind, long share, String title) {
    }

    /** back e reason dizem respeito à volta: a queda que ainda não acabou tem open. */
    public record Fall(String when, String back, String took, String reason, String detail, boolean open) {
    }

    public record Play(String title, int times) {
    }

    public record Fact(String name, String value) {
    }

    private record Span(Instant from, Instant to) {
        Duration length() { return Duration.between(from, to); }
    }

    /** O horário em que a TV deve estar no ar. Sem horário, o dia todo. */
    private record Hours(LocalTime opens, LocalTime closes, ZoneId zone) {

        Span on(LocalDate day) {
            LocalDate end = opens != null && opens.isBefore(closes) ? day : day.plusDays(1);
            return new Span(day.atTime(opens == null ? LocalTime.MIN : opens).atZone(zone).toInstant(),
                    end.atTime(opens == null ? LocalTime.MIN : closes).atZone(zone).toInstant());
        }

        /** A parte de um período que cai dentro do horário. */
        List<Span> within(Instant from, Instant to) {
            if (!from.isBefore(to)) return List.of();
            if (opens == null) return List.of(new Span(from, to));
            List<Span> spans = new ArrayList<>();
            LocalDate last = LocalDate.ofInstant(to, zone);
            for (LocalDate day = LocalDate.ofInstant(from, zone).minusDays(1); !day.isAfter(last); day = day.plusDays(1)) {
                clip(on(day), from, to).ifPresent(spans::add);
            }
            return spans;
        }
    }

    private static Optional<Span> clip(Span span, Instant from, Instant to) {
        Instant start = span.from().isAfter(from) ? span.from() : from;
        Instant end = span.to().isBefore(to) ? span.to() : to;
        return start.isBefore(end) ? Optional.of(new Span(start, end)) : Optional.empty();
    }

    private static Duration sum(List<Span> spans) {
        return spans.stream().map(Span::length).reduce(Duration.ZERO, Duration::plus);
    }

    /** Uma queda, só com o tempo em que a TV devia estar no ar. reason é nulo na que ainda não acabou. */
    private record Outage(UUID screenId, List<Span> down, Instant to, Reason reason) {
        Instant from() { return down.getFirst().from(); }
        boolean lasted() { return sum(down).compareTo(SILENCE) >= 0; }
    }

    private Hours hoursOf(Screen lead) {
        return new Hours(lead.getOpensAt(), lead.getClosesAt(), zoneOf(lead));
    }

    public ZoneId zoneOf(Screen lead) {
        return cities.find(lead.getCity()).map(City::zone).orElse(BRASILIA);
    }

    /** Quanto tempo a TV passou em silêncio quando devia estar no ar, desde o último sinal. */
    public Duration silence(Screen lead, ScreenSignal signal, Instant now) {
        return sum(hoursOf(lead).within(pulse.silentSince(signal.getSeenAt()), now));
    }

    /**
     * lead é a TV que manda no horário e na cidade. signal é nulo quando ela nunca deu sinal.
     * watched: ela deveria estar no ar, então o silêncio de agora conta como queda. mates são as outras TVs do local, com o nome.
     */
    public History of(Screen screen, Screen lead, ScreenSignal signal, boolean watched, Map<UUID, String> mates, long matesOn) {
        Instant now = Instant.now();
        Hours hours = hoursOf(lead);
        LocalDate today = LocalDate.ofInstant(now, hours.zone());
        Instant since = jdbc.query("select monitored_since from screen where id = ?",
                (row, i) -> row.getTimestamp(1), screen.getId()).stream().filter(Objects::nonNull).map(Timestamp::toInstant).findFirst().orElse(null);
        if (since == null) {
            return new History(null, List.of(), List.of(), null, List.of(), null, List.of(), List.of());
        }
        Instant month = now.minus(Duration.ofDays(DAYS));
        Instant begin = since.isAfter(month) ? since : month;

        List<Outage> all = outages(mates.keySet(), screen.getId(), hours.zone(), begin);
        List<Outage> own = new ArrayList<>(all.stream().filter(o -> o.screenId().equals(screen.getId())).toList());
        if (watched && signal != null && !signal.isLive(now)) {
            Outage current = new Outage(screen.getId(), hours.within(pulse.silentSince(signal.getSeenAt()), now), null, null);
            if (!current.down().isEmpty() && current.lasted()) own.addFirst(current);
        }

        List<Fall> falls = own.stream().map(o -> fall(o, all, mates, matesOn, today, hours.zone())).toList();
        Duration open = sum(hours.within(begin, now));
        Duration down = own.stream().map(o -> sum(o.down().stream().map(s -> clip(s, begin, now)).flatMap(Optional::stream).toList()))
                .reduce(Duration.ZERO, Duration::plus);
        String longest = own.stream().map(o -> sum(o.down())).max(Comparator.naturalOrder()).map(Moments::took).orElse(null);
        return new History(since.isAfter(month) ? "desde " + Moments.when(since.atZone(hours.zone()), today).toLowerCase(Locale.ROOT) : "em " + DAYS + " dias", week(own, hours, since, now, today), axis(hours),
                uptime(open, down), falls, longest, plays(screen.getId(), today), signal == null ? List.of() : device(signal, now, hours.zone()));
    }

    private List<Outage> outages(Collection<UUID> mates, UUID own, ZoneId zone, Instant from) {
        Set<UUID> ids = new HashSet<>(mates);
        ids.add(own);
        return jdbc.query("select screen_id, started_at, ended_at, reason, opens_at, closes_at from screen_outage where screen_id in ("
                        + String.join(",", Collections.nCopies(ids.size(), "?")) + ") and ended_at > ? order by ended_at desc",
                (row, i) -> {
                    Hours then = new Hours(row.getObject("opens_at", LocalTime.class), row.getObject("closes_at", LocalTime.class), zone);
                    Instant to = row.getTimestamp("ended_at").toInstant();
                    return new Outage(row.getObject("screen_id", UUID.class), then.within(row.getTimestamp("started_at").toInstant(), to),
                            to, Reason.valueOf(row.getString("reason")));
                }, java.util.stream.Stream.concat(ids.stream(), java.util.stream.Stream.of(Timestamp.from(from))).toArray())
                .stream().filter(o -> !o.down().isEmpty() && o.lasted()).toList();
    }

    private static Fall fall(Outage o, List<Outage> all, Map<UUID, String> mates, long matesOn, LocalDate today, ZoneId zone) {
        String when = Moments.when(o.from().atZone(zone), today);
        String took = Moments.took(sum(o.down()));
        if (o.reason() == null) {
            return new Fall(when, "Ainda não voltou", took, "Só dá para saber quando ela voltar",
                    matesOn == 0 ? null : matesOn == 1 ? "A outra TV da loja continua no ar, então a internet está funcionando."
                            : "As outras " + matesOn + " TVs da loja continuam no ar, então a internet está funcionando.", true);
        }
        ZonedDateTime back = o.to().atZone(zone);
        boolean sameDay = back.toLocalDate().equals(LocalDate.ofInstant(o.from(), zone));
        String detail = o.reason().getDetail();
        String together = together(o, all, mates);
        return new Fall(when, "Voltou " + (sameDay ? Moments.at(back.toLocalTime()) : Moments.since(back, today)), took, o.reason().getLabel(),
                together == null ? detail : detail == null ? together : detail + " " + together, false);
    }

    /** "Balcão e Salão caíram juntas.": as que saíram do ar com menos de 2 minutos de diferença. */
    private static String together(Outage o, List<Outage> all, Map<UUID, String> mates) {
        List<String> names = all.stream().filter(other -> !other.screenId().equals(o.screenId()))
                .filter(other -> Duration.between(other.from(), o.from()).abs().compareTo(SILENCE) < 0)
                .map(other -> mates.get(other.screenId())).filter(Objects::nonNull).distinct().sorted().toList();
        if (names.isEmpty()) return null;
        return names.size() == 1 ? names.getFirst() + " também caiu."
                : String.join(", ", names.subList(0, names.size() - 1)) + " e " + names.getLast() + " caíram juntas.";
    }

    /** Com uma casa, sem arredondar para cima: só é 100% quando não houve queda nenhuma. */
    private static String uptime(Duration open, Duration down) {
        if (open.isZero()) return "100%";
        long tenths = Math.max(0, 1000 - (long) Math.ceil(1000.0 * down.toSeconds() / open.toSeconds()));
        return tenths == 1000 ? "100%" : tenths / 10 + "," + tenths % 10 + "%";
    }

    private static List<Day> week(List<Outage> outages, Hours hours, Instant since, Instant now, LocalDate today) {
        List<Day> days = new ArrayList<>();
        for (int back = CHART_DAYS - 1; back >= 0; back--) {
            LocalDate day = today.minusDays(back);
            Span whole = hours.on(day);
            List<Span> down = outages.stream().flatMap(o -> o.down().stream()).map(s -> clip(s, whole.from(), whole.to()))
                    .flatMap(Optional::stream).sorted(Comparator.comparing(Span::from)).toList();
            List<Piece> pieces = new ArrayList<>();
            Instant at = whole.from();
            Instant start = since.isAfter(at) ? since.isBefore(whole.to()) ? since : whole.to() : at;
            at = add(pieces, "none", at, start, hours.zone());
            for (Span s : down) {
                at = add(pieces, "up", at, s.from(), hours.zone());
                at = add(pieces, "down", at, s.to(), hours.zone());
            }
            Instant end = now.isBefore(whole.to()) ? now : whole.to();
            at = add(pieces, "up", at, end, hours.zone());
            add(pieces, "none", at, whole.to(), hours.zone());
            String name = back == 0 ? "Hoje" : WEEK.get(day.getDayOfWeek().getValue() - 1) + " " + day.format(DateTimeFormatter.ofPattern("dd/MM"));
            String says = down.isEmpty() ? pieces.stream().anyMatch(p -> p.kind().equals("up")) ? "no ar" : "sem histórico"
                    : "fora do ar " + String.join(", ", down.stream().map(s -> range(s.from(), s.to(), hours.zone())).toList());
            days.add(new Day(name, says, pieces));
        }
        return days;
    }

    private static Instant add(List<Piece> pieces, String kind, Instant from, Instant to, ZoneId zone) {
        if (!from.isBefore(to)) return from;
        String title = kind.equals("none") ? null : (kind.equals("up") ? "No ar, " : "Fora do ar, ") + range(from, to, zone);
        pieces.add(new Piece(kind, Math.max(1, Duration.between(from, to).toMinutes()), title));
        return to;
    }

    private static String range(Instant from, Instant to, ZoneId zone) {
        LocalTime a = LocalTime.ofInstant(from, zone);
        LocalTime b = LocalTime.ofInstant(to, zone);
        return (a.getHour() == 1 || a.getHour() == 0 ? "da " : "das ") + Moments.hour(a) + (b.getHour() < 2 ? " à " : " às ") + Moments.hour(b);
    }

    /** Cinco horas espalhadas pelo dia do gráfico. */
    private static List<String> axis(Hours hours) {
        Span day = hours.on(LocalDate.of(2026, 1, 5));
        List<String> marks = new ArrayList<>();
        for (int i = 0; i <= 4; i++) {
            LocalTime time = LocalTime.ofInstant(day.from().plus(day.length().multipliedBy(i).dividedBy(4)), hours.zone());
            marks.add(i == 4 && hours.opens() == null ? "24h" : Moments.hour(time));
        }
        return marks;
    }

    private List<Play> plays(UUID screenId, LocalDate today) {
        return jdbc.query("select a.title, p.times from screen_play p join ad a on a.id = p.ad_id where p.screen_id = ? and p.day = ? "
                + "order by p.times desc, a.title", (row, i) -> new Play(row.getString(1), row.getInt(2)), screenId, Date.valueOf(today));
    }

    private static List<Fact> device(ScreenSignal signal, Instant now, ZoneId zone) {
        LocalDate today = LocalDate.ofInstant(now, zone);
        boolean live = signal.isLive(now);
        List<Fact> facts = new ArrayList<>();
        facts.add(new Fact("Último sinal", live ? "há " + Math.max(1, Duration.between(signal.getSeenAt(), now).toSeconds()) + " s"
                : Moments.since(signal.getSeenAt().atZone(zone), today)));
        if (live && signal.getTripMs() != null) {
            int ms = signal.getTripMs();
            facts.add(new Fact("Internet da loja", (ms < 400 ? "boa" : ms < 1500 ? "lenta" : "muito lenta") + ", " + ms + " ms"));
        }
        if (signal.getOpenedAt() != null) {
            facts.add(new Fact("Página aberta desde", Moments.since(signal.getOpenedAt().atZone(zone), today)));
        }
        if (signal.getBrowser() != null) facts.add(new Fact("Navegador", Browser.nameOf(signal.getBrowser())));
        if (signal.getSize() != null) facts.add(new Fact("Tela", signal.getSize()));
        return facts;
    }
}
