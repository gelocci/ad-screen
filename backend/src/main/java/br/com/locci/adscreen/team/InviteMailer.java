package br.com.locci.adscreen.team;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/** Manda o convite por e-mail. Sem MAIL_HOST o painel mostra o link para a pessoa mandar. */
@Component
class InviteMailer {

    private static final Logger log = LoggerFactory.getLogger(InviteMailer.class);

    private final JavaMailSender sender;
    private final boolean enabled;
    private final String from;

    InviteMailer(JavaMailSender sender, @Value("${spring.mail.host}") String host, @Value("${app.mail.from}") String from) {
        this.sender = sender;
        this.enabled = !host.isBlank() && !from.isBlank();
        this.from = from;
    }

    boolean enabled() {
        return enabled;
    }

    boolean send(OrganizationInvite invite, String link) {
        if (!enabled) return false;
        String organization = invite.getOrganization().getName().replaceAll("\\s+", " ");
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom("AdScreen <" + from + ">");
        message.setTo(invite.getEmail());
        message.setSubject(organization + " convidou você para o AdScreen");
        message.setText("""
                Olá, %s!

                %s convidou você para cuidar das TVs dela no AdScreen.
                Para aceitar, abra o link e crie a sua senha:

                %s

                O link vale por 7 dias e só serve para este e-mail. Se você não esperava este convite, é só ignorar.
                """.formatted(invite.getName(), organization, link));
        try {
            sender.send(message);
            return true;
        } catch (MailException e) {
            log.warn("O convite não saiu por e-mail: {}", e.getMessage());
            return false;
        }
    }
}
