package br.com.locci.adscreen.support.entity;

import br.com.locci.adscreen.common.entity.BaseAuditableEntity;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/** Conversa do fale conosco. Começa com o agente; quando vai para uma pessoa, o agente não responde mais. */
@Entity
@Table(name = "support_conversation")
public class SupportConversation extends BaseAuditableEntity {

    /** WAITING espera uma pessoa do AdScreen; ANSWERED espera o visitante. */
    public enum Status { AGENT, WAITING, ANSWERED, CLOSED }

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "token_hash", nullable = false, updatable = false, length = 64)
    private String tokenHash;

    @Column(name = "name", length = 100)
    private String name;

    @Column(name = "contact", length = 150)
    private String contact;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private Status status;

    @Column(name = "escalation_reason", length = 200)
    private String escalationReason;

    @Column(name = "agent_conversation_id", length = 100)
    private String agentConversationId;

    @Column(name = "answering_since")
    private Instant answeringSince;

    protected SupportConversation() {
    }

    public static SupportConversation create(String tokenHash, String contact) {
        SupportConversation conversation = new SupportConversation();
        conversation.id = UUID.randomUUID();
        conversation.tokenHash = tokenHash;
        conversation.contact = contact;
        conversation.status = Status.AGENT;
        return conversation;
    }

    public void startAnswering() {
        answeringSince = Instant.now();
    }

    public void stopAnswering() {
        answeringSince = null;
    }

    /** O servidor pode ter reiniciado no meio de uma resposta: depois desse tempo ela não vem mais. */
    public boolean answerIsLost(Duration limit) {
        return answeringSince != null && answeringSince.isBefore(Instant.now().minus(limit));
    }

    public void continueAs(String agentConversationId) {
        this.agentConversationId = agentConversationId;
    }

    public void waitForPerson(String reason) {
        status = Status.WAITING;
        answeringSince = null;
        if (reason != null) escalationReason = reason;
    }

    public void answeredByPerson() {
        status = Status.ANSWERED;
        answeringSince = null;
    }

    public void close() {
        status = Status.CLOSED;
        answeringSince = null;
    }

    public void identify(String name, String contact) {
        this.name = name;
        this.contact = contact;
    }

    public UUID getId() { return id; }
    public String getName() { return name; }
    public String getContact() { return contact; }
    public Status getStatus() { return status; }
    public String getEscalationReason() { return escalationReason; }
    public String getAgentConversationId() { return agentConversationId; }
    public boolean isAnswering() { return answeringSince != null; }
}
