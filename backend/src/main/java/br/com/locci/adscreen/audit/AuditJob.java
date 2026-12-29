package br.com.locci.adscreen.audit;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Uma vez por dia. A TV vence pela própria data, sem ninguém mexer nela, então é aqui que isso é anotado. */
@Component
public class AuditJob {

    private final JdbcTemplate jdbc;

    public AuditJob(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    @Scheduled(cron = "${app.audit.cron}", zone = "America/Sao_Paulo")
    public void run() {
        jdbc.update("""
                insert into audit_entry (happened_at, who_name, organization_id, organization_name, kind, text, detail, subject_id)
                select e.expired_at, 'AdScreen', o.id, o.name, 'MONEY', left('A TV ' || s.name || ' venceu', 300), 'Ficou inativa', s.id
                from (select t.*, ((t.paid_until + 1)::timestamp at time zone 'America/Sao_Paulo') as expired_at from screen_term t) e
                join screen s on s.id = e.screen_id join organization o on o.id = e.organization_id
                where e.expired_at between now() - interval '7 days' and now()
                  and not exists (select 1 from audit_entry a where a.subject_id = s.id and a.happened_at = e.expired_at)
                """);
        jdbc.update("delete from audit_entry where happened_at < now() - interval '13 months'");
        jdbc.update("delete from screen_outage where ended_at < now() - interval '13 months'");
        jdbc.update("delete from screen_play where day < current_date - 90");
    }
}
