package br.com.locci.adscreen.login;

import br.com.locci.adscreen.user.entity.AppUser;
import br.com.locci.adscreen.user.repository.AppUserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

/** Liga a conta do Gelocci Auth à pessoa cadastrada aqui, ou cadastra quem chega pela primeira vez. */
@Service
@Transactional
public class AccountService {

    /** O motivo vai para a tela de entrada, no parâmetro "error". */
    public static class RefusedException extends RuntimeException {
        private final String reason;

        RefusedException(String reason) {
            super("Entrada recusada: " + reason);
            this.reason = reason;
        }

        public String reason() { return reason; }
    }

    private final AppUserRepository appUserRepository;
    private final CentralLogin centralLogin;

    public AccountService(AppUserRepository appUserRepository, CentralLogin centralLogin) {
        this.appUserRepository = appUserRepository;
        this.centralLogin = centralLogin;
    }

    public AppUser signIn(String loginId, String rawEmail, boolean emailVerified, String name) {
        // é o e-mail confirmado que prova que a pessoa é a dona do convite
        if (loginId == null || rawEmail == null || !emailVerified) {
            throw new RefusedException("email");
        }
        String email = rawEmail.strip().toLowerCase(Locale.ROOT);
        AppUser user = appUserRepository.findByLoginId(loginId).orElseGet(() -> link(loginId, email, name));

        if (!email.equals(user.getEmail()) && !appUserRepository.existsByEmail(email)) {
            user.changeEmail(email);
        }
        if (!user.getActive()) {
            throw new RefusedException("account");
        }
        // quem administra a plataforma é definido no servidor, e tirar da lista tira o acesso
        boolean admin = centralLogin.isPlatformAdmin(user.getEmail());
        if (admin) {
            user.makeSuperAdmin();
        } else if (user.isSuperAdmin()) {
            throw new RefusedException("account");
        }
        return user;
    }

    private AppUser link(String loginId, String email, String name) {
        AppUser user = appUserRepository.findByEmail(email).orElseGet(() -> appUserRepository.save(
                AppUser.create(name == null || name.isBlank() ? email : name.strip(), email, AppUser.LOCKED_PASSWORD)));
        if (user.getLoginId() != null) {
            throw new RefusedException("account");
        }
        user.linkLogin(loginId);
        return user;
    }
}
