package br.com.locci.adscreen.audit;

import br.com.locci.adscreen.common.Moments;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.*;
import java.util.*;

/** O menu Auditoria: o que aconteceu, do mais novo para o mais antigo. */
@Service
public class AuditLog {

    private static final ZoneId BRASILIA = ZoneId.of("America/Sao_Paulo");
    static final int PAGE = 100;
    /** Quem não tem e-mail: as tarefas automáticas. */
    static final String SYSTEM = "adscreen";

    private final JdbcTemplate jdbc;

    public AuditLog(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** O que vem nulo não filtra. */
    public record Filter(UUID organizationId, String who, int days, AuditKind kind) {
    }

    /** older é a página seguinte, ou nulo quando não há mais nada. */
    public record Page(List<Day> days, Integer older) {
    }

    public record Day(String title, List<Row> rows) {
    }

    public record Row(String time, String who, String organization, String text, List<String> details) {
    }

    public record Person(String email, String name) {
    }

    private record Found(ZonedDateTime when, Row row) {
    }

    @Transactional(readOnly = true)
    public Page page(Filter filter, int page) {
        List<Object> values = new ArrayList<>(List.of(Timestamp.from(Instant.now().minus(Duration.ofDays(filter.days())))));
        StringBuilder where = new StringBuilder("happened_at > ?");
        if (filter.organizationId() != null) {
            where.append(" and organization_id = ?");
            values.add(filter.organizationId());
        }
        if (SYSTEM.equals(filter.who())) {
            where.append(" and who_email is null");
        } else if (filter.who() != null) {
            where.append(" and who_email = ?");
            values.add(filter.who());
        }
        if (filter.kind() != null) {
            where.append(" and kind = ?");
            values.add(filter.kind().name());
        }
        values.add(PAGE + 1);
        values.add((long) page * PAGE);
        List<Found> found = jdbc.query("select * from audit_entry where " + where + " order by happened_at desc, id desc limit ? offset ?", (row, i) -> {
            ZonedDateTime when = row.getTimestamp("happened_at").toInstant().atZone(BRASILIA);
            String detail = row.getString("detail");
            return new Found(when, new Row(Moments.hour(when.toLocalTime()), row.getString("who_name"), row.getString("organization_name"),
                    row.getString("text"), detail == null ? List.of() : detail.lines().toList()));
        }, values.toArray());
        LocalDate today = LocalDate.now(BRASILIA);
        Map<LocalDate, List<Row>> days = new LinkedHashMap<>();
        found.stream().limit(PAGE).forEach(f -> days.computeIfAbsent(f.when().toLocalDate(), d -> new ArrayList<>()).add(f.row()));
        return new Page(days.entrySet().stream().map(d -> {
            String title = Moments.day(d.getKey(), today);
            return new Day(Character.toUpperCase(title.charAt(0)) + title.substring(1), d.getValue());
        }).toList(), found.size() > PAGE ? page + 1 : null);
    }

    /** Quem fez alguma coisa no período, para o filtro. */
    @Transactional(readOnly = true)
    public List<Person> people(int days) {
        return jdbc.query("""
                select who_email, max(who_name) as name from audit_entry where happened_at > ? group by who_email order by lower(max(who_name))""",
                (row, i) -> new Person(row.getString(1) == null ? SYSTEM : row.getString(1), row.getString(2)),
                Timestamp.from(Instant.now().minus(Duration.ofDays(days))));
    }
}
