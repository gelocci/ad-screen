package br.com.locci.adscreen.screen.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDate;
import java.util.UUID;

/** Uma TV paga e até quando ela vale. Se a TV for excluída, o tempo pago fica para a próxima. */
@Entity
@Table(name = "screen_term")
public class ScreenTerm {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    /** Nulo enquanto nenhuma TV ativa usa este tempo. */
    @Column(name = "screen_id")
    private UUID screenId;

    @Column(name = "paid_until", nullable = false)
    private LocalDate paidUntil;

    protected ScreenTerm() {
    }

    public ScreenTerm(UUID organizationId, LocalDate paidUntil) {
        this.id = UUID.randomUUID();
        this.organizationId = organizationId;
        this.paidUntil = paidUntil;
    }

    public void assignTo(UUID screenId) {
        this.screenId = screenId;
    }

    public UUID getScreenId() { return screenId; }
    public LocalDate getPaidUntil() { return paidUntil; }
}
