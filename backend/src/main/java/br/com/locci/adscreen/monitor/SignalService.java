package br.com.locci.adscreen.monitor;

import br.com.locci.adscreen.weather.Cities;
import br.com.locci.adscreen.weather.City;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.UUID;

/** Recebe os sinais das TVs e, quando uma volta depois de um silêncio, guarda a queda e o motivo. */
@Service
public class SignalService {

    /** Folga para uma internet ruim: menos que isso não é queda. */
    static final Duration SILENCE = Duration.ofMinutes(2);
    private static final long BEAT_MS = 15_000;
    private static final int MAX_PLAYS = 5_000;

    private final JdbcTemplate jdbc;
    private final ServerPulse pulse;
    private final Cities cities;
    private final ScreenTest test;

    public SignalService(JdbcTemplate jdbc, ServerPulse pulse, Cities cities, ScreenTest test) {
        this.jdbc = jdbc;
        this.pulse = pulse;
        this.cities = cities;
        this.test = test;
    }

    /**
     * O que a TV conta. page muda quando a página é aberta de novo, há up milissegundos; closed diz que a anterior foi
     * fechada, e não cortada. failed e refused são os avisos que não saíram e os que o servidor recusou desde o último
     * que deu certo. plays são os anúncios que passaram. Tudo é opcional: a página antiga só manda o anúncio.
     */
    public record Signal(UUID adId, String page, Long up, boolean closed, int failed, int refused, Integer tripMs,
                         String size, String browser, Map<UUID, Integer> plays) {
    }

    private record Last(Instant seenAt, String page) {
    }

    /** Falso quando a TV não existe ou não tem dono. */
    @Transactional
    public boolean record(UUID screenId, Signal signal) {
        Instant now = Instant.now();
        Last last = jdbc.query("select seen_at, page from screen_signal where screen_id = ? for update",
                (row, i) -> new Last(row.getTimestamp(1).toInstant(), row.getString(2)), screenId).stream().findFirst().orElse(null);
        String page = cut(signal.page(), 40);
        Timestamp opened = page == null || signal.up() == null ? null
                : Timestamp.from(now.minusMillis(Math.clamp(signal.up(), 0, Duration.ofDays(400).toMillis())));
        int saved = jdbc.update("""
                insert into screen_signal (screen_id, seen_at, ad_id, shown_since, page, opened_at, browser, size, trip_ms)
                select s.id, cast(? as timestamptz), cast(? as uuid), cast(? as timestamptz), ?, cast(? as timestamptz), ?, ?, cast(? as integer)
                from screen s where s.id = ? and s.organization_id is not null
                on conflict (screen_id) do update set seen_at = excluded.seen_at, ad_id = excluded.ad_id,
                    shown_since = case when screen_signal.ad_id is distinct from excluded.ad_id or screen_signal.shown_since is null
                        then excluded.shown_since else screen_signal.shown_since end,
                    opened_at = case when screen_signal.page is distinct from excluded.page
                        then excluded.opened_at else screen_signal.opened_at end,
                    page = excluded.page, browser = excluded.browser, size = excluded.size,
                    trip_ms = coalesce(excluded.trip_ms, screen_signal.trip_ms), alerted_at = null
                """, Timestamp.from(now), signal.adId(), Timestamp.from(now), page, opened, cut(signal.browser(), 300),
                cut(signal.size(), 20), signal.tripMs(), screenId);
        if (saved == 0) {
            return false;
        }
        test.heard(screenId, now);
        jdbc.update("update screen set monitored_since = ? where id = ? and monitored_since is null", Timestamp.from(now), screenId);
        if (last != null) {
            Instant from = pulse.silentSince(last.seenAt());
            if (Duration.between(from, now).compareTo(SILENCE) > 0) {
                saveOutage(screenId, from, now, reason(last, page, signal, Duration.between(from, now)));
            }
        }
        savePlays(screenId, signal.plays(), now);
        return true;
    }

    private static Reason reason(Last last, String page, Signal signal, Duration gap) {
        if (page == null || last.page() == null) return Reason.UNKNOWN;
        if (!page.equals(last.page())) return signal.closed() ? Reason.CLOSED : Reason.POWER;
        // a página continuou aberta: ou os avisos dela não chegaram, ou ela dormiu junto com a TV
        long tried = (long) (signal.failed() + signal.refused()) * BEAT_MS;
        if (tried < gap.toMillis() / 2) return Reason.STANDBY;
        return signal.refused() > signal.failed() ? Reason.SERVER : Reason.INTERNET;
    }

    /** A TV vencida ou sem cadastro não tem o que passar, então o silêncio dela não é queda. */
    private void saveOutage(UUID screenId, Instant from, Instant to, Reason reason) {
        jdbc.update("""
                insert into screen_outage (screen_id, started_at, ended_at, reason, opens_at, closes_at)
                select s.id, cast(? as timestamptz), cast(? as timestamptz), ?, l.opens_at, l.closes_at from screen s
                left join wall w on w.id = s.wall_id join screen l on l.id = coalesce(w.lead_screen_id, s.id)
                where s.id = ? and s.status = 'ACTIVE' and not exists
                    (select 1 from screen_term t where t.screen_id = s.id and t.paid_until < ?)
                """, Timestamp.from(from), Timestamp.from(to), reason.name(), screenId,
                Date.valueOf(LocalDate.ofInstant(from, ScreenHistory.BRASILIA)));
    }

    private void savePlays(UUID screenId, Map<UUID, Integer> plays, Instant now) {
        if (plays.isEmpty()) return;
        String city = jdbc.queryForObject("""
                select l.city from screen s left join wall w on w.id = s.wall_id
                join screen l on l.id = coalesce(w.lead_screen_id, s.id) where s.id = ?""", String.class, screenId);
        ZoneId zone = cities.find(city).map(City::zone).orElse(ScreenHistory.BRASILIA);
        Date today = Date.valueOf(LocalDate.ofInstant(now, zone));
        plays.forEach((adId, times) -> {
            if (times < 1) return;
            jdbc.update("""
                    insert into screen_play (screen_id, ad_id, day, times) select ?, a.id, ?, ? from ad a where a.id = ?
                    on conflict (screen_id, ad_id, day) do update set times = screen_play.times + excluded.times
                    """, screenId, today, Math.min(times, MAX_PLAYS), adId);
        });
    }

    private static String cut(String text, int max) {
        return text == null || text.isBlank() ? null : text.length() > max ? text.substring(0, max) : text;
    }
}
