package br.com.locci.adscreen.team;

import br.com.locci.adscreen.common.Mailer;
import org.springframework.stereotype.Component;

/** Manda o convite por e-mail. Sem MAIL_HOST o painel mostra o link para a pessoa mandar. */
@Component
class InviteMailer {

    private final Mailer mailer;

    InviteMailer(Mailer mailer) {
        this.mailer = mailer;
    }

    boolean enabled() {
        return mailer.enabled();
    }

    boolean send(OrganizationInvite invite, String link) {
        String organization = invite.getOrganization().getName().replaceAll("\\s+", " ");
        return mailer.send(invite.getEmail(), organization + " convidou você para o AdScreen", """
                Olá, %s!

                %s convidou você para cuidar das TVs dela no AdScreen.
                Para aceitar, abra o link e crie a sua senha:

                %s

                O link vale por 7 dias e só serve para este e-mail. Se você não esperava este convite, é só ignorar.
                """.formatted(invite.getName(), organization, link));
    }
}
