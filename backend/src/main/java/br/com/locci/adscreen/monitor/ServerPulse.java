package br.com.locci.adscreen.monitor;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;

/** Guarda até quando o servidor esteve no ar, para não culpar as TVs pelo tempo em que era ele que estava parado. */
@Component
public class ServerPulse {

    private static final Duration SLACK = Duration.ofMinutes(2);

    private final JdbcTemplate jdbc;
    private volatile Instant stopped;
    private volatile Instant started;

    public ServerPulse(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
        Instant now = Instant.now();
        restarted(jdbc.query("select seen_at from server_pulse", (row, i) -> row.getTimestamp(1).toInstant())
                .stream().findFirst().orElse(now), now);
    }

    /** O servidor parou em stopped e voltou em started. */
    void restarted(Instant stopped, Instant started) {
        this.stopped = stopped;
        this.started = started;
    }

    @Scheduled(fixedRate = 30_000)
    void beat() {
        jdbc.update("insert into server_pulse (id, seen_at) values (1, ?) on conflict (id) do update set seen_at = excluded.seen_at",
                Timestamp.from(Instant.now()));
    }

    /** Desde quando a TV está em silêncio. A que dava sinal até o servidor parar só conta a partir da volta dele. */
    public Instant silentSince(Instant seenAt) {
        return seenAt.isBefore(stopped.minus(SLACK)) || seenAt.isAfter(started) ? seenAt : started;
    }
}
