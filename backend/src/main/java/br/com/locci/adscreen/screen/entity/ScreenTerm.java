package br.com.locci.adscreen.screen.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

/** Uma TV paga e até quando ela vale. Se a TV for excluída, o tempo pago fica para a próxima. */
@Entity
@Table(name = "screen_term")
public class ScreenTerm {

    public static final ZoneId BRASILIA = ZoneId.of("America/Sao_Paulo");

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

    /** O tempo contratado, que a renovação automática repete. */
    @Column(name = "months", nullable = false)
    private int months;

    /** O dia do vencimento: quem contratou no dia 31 vence em 28/02 e volta para 31/03. */
    @Column(name = "due_day", nullable = false)
    private int dueDay;

    /** O cartão da renovação automática. Nulo quando a pessoa renova por conta própria. */
    @Column(name = "renew_card_id")
    private UUID renewCardId;

    /** O vencimento que já foi avisado por e-mail. */
    @Column(name = "notified_for")
    private LocalDate notifiedFor;

    protected ScreenTerm() {
    }

    public ScreenTerm(UUID organizationId, int months) {
        this.id = UUID.randomUUID();
        this.organizationId = organizationId;
        this.dueDay = today().getDayOfMonth();
        this.months = months;
        this.paidUntil = today().plusMonths(months);
    }

    public static LocalDate today() {
        return LocalDate.now(BRASILIA);
    }

    public void assignTo(UUID screenId) {
        this.screenId = screenId;
    }

    /** A TV saiu. O tempo pago fica para a próxima, e o cartão não é mais cobrado. */
    public void vacate() {
        this.screenId = null;
        this.renewCardId = null;
    }

    /** O dia do vencimento ainda é pago. */
    public boolean isExpired() {
        return paidUntil.isBefore(today());
    }

    /** Até quando ela valeria renovando agora: soma ao que falta, ou conta de hoje quando já venceu. */
    public LocalDate renewedUntil(int months) {
        return isExpired() ? today().plusMonths(months) : next(months);
    }

    public void renew(int months) {
        LocalDate until = renewedUntil(months);
        if (isExpired()) {
            this.dueDay = today().getDayOfMonth();
        }
        this.paidUntil = until;
        this.months = months;
    }

    /** A cobrança automática conta do vencimento, mesmo se ela sair com atraso. */
    public void renewAutomatically() {
        this.paidUntil = next(months);
    }

    private LocalDate next(int months) {
        LocalDate next = paidUntil.plusMonths(months);
        return next.withDayOfMonth(Math.min(dueDay, next.lengthOfMonth()));
    }

    public void renewWith(UUID cardId) {
        this.renewCardId = cardId;
    }

    public boolean isAutomatic() {
        return renewCardId != null;
    }

    public void notified() {
        this.notifiedFor = paidUntil;
    }

    public boolean isNotified() {
        return paidUntil.equals(notifiedFor);
    }

    public UUID getOrganizationId() { return organizationId; }
    public UUID getRenewCardId() { return renewCardId; }
    public int getMonths() { return months; }

    public UUID getScreenId() { return screenId; }
    public LocalDate getPaidUntil() { return paidUntil; }
}
