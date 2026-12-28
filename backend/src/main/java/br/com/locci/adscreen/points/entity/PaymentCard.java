package br.com.locci.adscreen.points.entity;

import br.com.locci.adscreen.common.entity.BaseAuditableEntity;
import br.com.locci.adscreen.organization.entity.Organization;
import jakarta.persistence.*;

import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

/** Cartão salvo do estabelecimento. Por enquanto só existem os de teste, e nada é cobrado. */
@Entity
@Table(name = "payment_card")
public class PaymentCard extends BaseAuditableEntity {

    public enum Sample {
        VISA("Visa", "4242", "08/29"),
        MASTERCARD("Mastercard", "5454", "11/30"),
        ELO("Elo", "7117", "02/31"),
        REFUSED("Mastercard", "0002", "11/30");

        private final String brand;
        private final String lastDigits;
        private final String expires;

        Sample(String brand, String lastDigits, String expires) {
            this.brand = brand;
            this.lastDigits = lastDigits;
            this.expires = expires;
        }

        public String getLabel() { return brand + " final " + lastDigits; }

        public String getLastDigits() { return lastDigits; }
        public String getExpires() { return expires; }

        /** O que serve para ver um cartão recusado. */
        public boolean isRefused() { return this == REFUSED; }
    }

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "organization_id", nullable = false)
    private Organization organization;

    @Column(name = "brand", nullable = false, length = 20)
    private String brand;

    @Column(name = "last_digits", nullable = false, length = 4)
    private String lastDigits;

    @Column(name = "expires", nullable = false, length = 5)
    private String expires;

    /** O que paga a mensalidade. Sem nenhum em uso, vale o Pix. */
    @Column(name = "in_use", nullable = false)
    private boolean inUse;

    protected PaymentCard() {
    }

    public static PaymentCard of(Organization organization, Sample sample) {
        PaymentCard card = new PaymentCard();
        card.id = UUID.randomUUID();
        card.organization = organization;
        card.brand = sample.brand;
        card.lastDigits = sample.lastDigits;
        card.expires = sample.expires;
        return card;
    }

    /** O cartão vale até o fim do mês impresso nele. */
    public boolean isExpired(YearMonth month) {
        return YearMonth.parse(expires, DateTimeFormatter.ofPattern("MM/yy")).isBefore(month);
    }

    public boolean isRefused() { return getLabel().equals(Sample.REFUSED.getLabel()); }

    public void use(boolean inUse) { this.inUse = inUse; }

    public boolean isInUse() { return inUse; }
    public UUID getId() { return id; }
    public String getExpires() { return expires; }
    public String getLabel() { return brand + " final " + lastDigits; }
}
