package br.com.locci.adscreen.audit;

import br.com.locci.adscreen.monitor.Browser;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Escreve na auditoria. O que muda pelas entidades é anotado sozinho, pelo AuditListener. Aqui fica o que não passa
 * por elas: as entradas e os comandos que apagam direto no banco.
 */
@Component
public class AuditTrail {

    private static final ThreadLocal<Set<UUID>> QUIET = ThreadLocal.withInitial(HashSet::new);

    private final JdbcTemplate jdbc;

    public AuditTrail(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Vale junto com a transação de quem chama: se ela for desfeita, a anotação também é. */
    public void record(AuditKind kind, UUID organizationId, String text, String detail, UUID subjectId) {
        write(jdbc, actor(), kind, organizationId, text, detail, subjectId);
    }

    /** Até o fim da transação, as mudanças destas TVs não são anotadas: quem chama já disse o que aconteceu. */
    public void quiet(UUID... subjects) {
        QUIET.get().addAll(List.of(subjects));
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) { QUIET.remove(); }
        });
    }

    static boolean isQuiet(UUID subject) {
        return subject != null && QUIET.get().contains(subject);
    }

    /** Alguém entrou no painel. A organização só é anotada quando a pessoa é de uma só. */
    public void signedIn(String email, HttpServletRequest request) {
        List<UUID> organizations = jdbc.queryForList("""
                select ou.organization_id from organization_user ou join app_user u on u.id = ou.user_id where u.email = ?""", UUID.class, email);
        write(jdbc, email, AuditKind.LOGIN, organizations.size() == 1 ? organizations.getFirst() : null, "Entrou",
                Browser.deviceOf(request.getHeader(HttpHeaders.USER_AGENT)), null);
    }

    /** O e-mail de quem está usando o painel. Nulo nas tarefas automáticas e em quem ainda não entrou. */
    static String actor() {
        Authentication person = SecurityContextHolder.getContext().getAuthentication();
        // na volta do login central, o nome ainda é o código da conta lá, e não o e-mail
        return person == null || person instanceof AnonymousAuthenticationToken || !person.getName().contains("@") ? null : person.getName();
    }

    static void write(JdbcOperations jdbc, String email, AuditKind kind, UUID organizationId, String text, String detail, UUID subjectId) {
        jdbc.update("""
                insert into audit_entry (happened_at, who_name, who_email, organization_id, organization_name, kind, text, detail, subject_id)
                values (?, coalesce((select name from app_user where email = ?), ?, 'AdScreen'), ?, ?,
                    (select name from organization where id = ?), ?, ?, ?, ?)
                """, Timestamp.from(Instant.now()), email, email, email, organizationId, organizationId, kind.name(),
                text.length() > 300 ? text.substring(0, 299) + "…" : text, detail, subjectId);
    }
}
