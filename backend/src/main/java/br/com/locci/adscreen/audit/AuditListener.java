package br.com.locci.adscreen.audit;

import br.com.locci.adscreen.audit.Change.Kind;
import jakarta.annotation.PostConstruct;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.hibernate.engine.spi.SharedSessionContractImplementor;
import org.hibernate.engine.spi.TransactionCompletionCallbacks.AfterCompletionCallback;
import org.hibernate.engine.spi.TransactionCompletionCallbacks.BeforeCompletionCallback;
import org.hibernate.event.service.spi.EventListenerRegistry;
import org.hibernate.event.spi.*;
import org.hibernate.persister.entity.EntityPersister;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Ouve tudo o que o Hibernate grava. As mudanças de uma mesma transação viram poucas frases, escritas logo antes de ela
 * terminar e junto com ela.
 */
@Component
public class AuditListener implements PostInsertEventListener, PostUpdateEventListener, PostDeleteEventListener {

    private final EntityManagerFactory factory;
    private final Map<SharedSessionContractImplementor, AuditBatch> open = new ConcurrentHashMap<>();

    public AuditListener(EntityManagerFactory factory) {
        this.factory = factory;
    }

    @PostConstruct
    void listen() {
        EventListenerRegistry registry = factory.unwrap(SessionFactoryImplementor.class).getEventEngine().getListenerRegistry();
        registry.appendListeners(EventType.POST_INSERT, this);
        registry.appendListeners(EventType.POST_UPDATE, this);
        registry.appendListeners(EventType.POST_DELETE, this);
    }

    @Override
    public void onPostInsert(PostInsertEvent e) {
        add(Kind.INSERT, e.getEntity(), e.getId(), null, e.getState(), e.getPersister(), e.getSession());
    }

    @Override
    public void onPostUpdate(PostUpdateEvent e) {
        if (e.getOldState() != null) add(Kind.UPDATE, e.getEntity(), e.getId(), e.getOldState(), e.getState(), e.getPersister(), e.getSession());
    }

    @Override
    public void onPostDelete(PostDeleteEvent e) {
        add(Kind.DELETE, e.getEntity(), e.getId(), e.getDeletedState(), null, e.getPersister(), e.getSession());
    }

    private void add(Kind kind, Object entity, Object id, Object[] before, Object[] after, EntityPersister persister,
                     SharedSessionContractImplementor session) {
        if (!AuditBatch.cares(entity)) return;
        String[] names = persister.getPropertyNames();
        open.computeIfAbsent(session, this::start)
                .add(new Change(kind, entity, id, Change.named(names, before), Change.named(names, after), session));
    }

    private AuditBatch start(SharedSessionContractImplementor session) {
        var queue = ((EventSource) session).getActionQueue();
        queue.registerCallback((BeforeCompletionCallback) s -> {
            AuditBatch batch = open.remove(session);
            if (batch != null) {
                s.doWork(connection -> batch.write(new JdbcTemplate(new SingleConnectionDataSource(connection, true))));
            }
        });
        queue.registerCallback((AfterCompletionCallback) (success, s) -> open.remove(session));
        return new AuditBatch();
    }

    @Override
    public boolean requiresPostCommitHandling(EntityPersister persister) {
        return false;
    }
}
