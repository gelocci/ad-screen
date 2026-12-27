package br.com.locci.adscreen.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/** Os e-mails do AdScreen. Sem MAIL_HOST, nada sai. */
@Component
public class Mailer {

    private static final Logger log = LoggerFactory.getLogger(Mailer.class);

    private final JavaMailSender sender;
    private final boolean enabled;
    private final String from;

    Mailer(JavaMailSender sender, @Value("${spring.mail.host}") String host, @Value("${app.mail.from}") String from) {
        this.sender = sender;
        this.enabled = !host.isBlank() && !from.isBlank();
        this.from = from;
    }

    public boolean enabled() {
        return enabled;
    }

    /** Falso quando o e-mail não saiu. */
    public boolean send(String to, String subject, String text) {
        if (!enabled) return false;
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom("AdScreen <" + from + ">");
        message.setTo(to);
        message.setSubject(subject.replaceAll("\\s+", " "));
        message.setText(text);
        try {
            sender.send(message);
            return true;
        } catch (MailException e) {
            log.warn("Um e-mail não saiu: {}", e.getMessage());
            return false;
        }
    }
}
