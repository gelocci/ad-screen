package br.com.locci.adscreen.contact.entity;

import br.com.locci.adscreen.common.entity.BaseAuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

/** O que alguém escreveu no fale conosco, com o e-mail ou WhatsApp para a resposta. */
@Entity
@Table(name = "contact_message")
public class ContactMessage extends BaseAuditableEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "reply_to", nullable = false, length = 160)
    private String replyTo;

    @Column(name = "body", nullable = false, length = 2000)
    private String body;

    @Column(name = "answered", nullable = false)
    private boolean answered;

    /** Só no pedido de anúncio: a TV fica em pé? */
    @Column(name = "ad_standing")
    private Boolean adStanding;

    protected ContactMessage() {
    }

    public static ContactMessage create(String name, String replyTo, String body) {
        ContactMessage message = new ContactMessage();
        message.id = UUID.randomUUID();
        message.name = required(name, 100, "Diga o seu nome.");
        message.replyTo = required(replyTo, 160, "Deixe um e-mail ou WhatsApp para a resposta.");
        if (!isEmail(message.replyTo) && !isPhone(message.replyTo)) {
            throw new IllegalArgumentException("Confira o e-mail ou o WhatsApp. No telefone, inclua o DDD.");
        }
        message.body = required(body, 2000, "Escreva a sua mensagem.");
        return message;
    }

    /** Pedido para a equipe criar um anúncio, feito por quem já é cliente. */
    public static ContactMessage adRequest(String organization, String email, boolean standing, String idea) {
        ContactMessage message = new ContactMessage();
        message.id = UUID.randomUUID();
        message.name = organization.length() > 100 ? organization.substring(0, 100) : organization;
        message.replyTo = email;
        message.body = required(idea, 2000, "Conte o que você quer anunciar.");
        message.adStanding = standing;
        return message;
    }

    private static String required(String value, int max, String whenEmpty) {
        // o navegador manda quebra de linha com dois caracteres, mas o contador da tela conta um
        String clean = value == null ? "" : value.replace("\r\n", "\n").strip();
        if (clean.isEmpty()) throw new IllegalArgumentException(whenEmpty);
        if (clean.length() > max) throw new IllegalArgumentException("Use até " + max + " letras em cada campo.");
        return clean;
    }

    private static boolean isEmail(String value) {
        return value.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+");
    }

    private static boolean isPhone(String value) {
        return value.matches("[+()\\d\\s.-]+") && digits(value).matches("\\d{10,13}");
    }

    private static String digits(String value) {
        return value.replaceAll("\\D", "");
    }

    /** Abre o e-mail ou a conversa no WhatsApp. Telefone sem o código do país é do Brasil. */
    public String getReplyLink() {
        if (isEmail(replyTo)) return "mailto:" + replyTo;
        String number = digits(replyTo);
        return "https://wa.me/" + (number.length() <= 11 ? "55" + number : number);
    }

    public void setAnswered(boolean answered) { this.answered = answered; }

    public UUID getId() { return id; }
    public String getName() { return name; }
    public String getReplyTo() { return replyTo; }
    public String getBody() { return body; }
    public boolean isAnswered() { return answered; }
    public Boolean getAdStanding() { return adStanding; }
}
