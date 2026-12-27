package br.com.locci.adscreen.user.service;

import br.com.locci.adscreen.auth.service.RefreshTokenService;
import br.com.locci.adscreen.login.CentralLogin;
import br.com.locci.adscreen.user.entity.AppUser;
import br.com.locci.adscreen.user.repository.AppUserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

/**
 * Quem administra o AdScreen com o login por senha: ADMIN_EMAIL e ADMIN_PASSWORD, aplicados na subida.
 * Mudou o valor e reiniciou, mudou a conta.
 */
@Component
public class AdminPasswordInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminPasswordInitializer.class);
    private static final String SEED_EMAIL = "admin@locci.com.br";
    private static final int MIN_LENGTH = 8;
    // o BCrypt só considera os primeiros 72 bytes
    private static final int MAX_BYTES = 72;

    private final AppUserRepository appUserRepository;
    private final PasswordEncoder passwordEncoder;
    private final String adminEmail;
    private final String adminPassword;
    private final CentralLogin centralLogin;
    private final RefreshTokenService refreshTokenService;

    public AdminPasswordInitializer(
            AppUserRepository appUserRepository,
            PasswordEncoder passwordEncoder,
            @Value("${app.admin.email:admin@locci.com.br}") String adminEmail,
            @Value("${app.admin.password:}") String adminPassword,
            CentralLogin centralLogin,
            RefreshTokenService refreshTokenService
    ) {
        this.appUserRepository = appUserRepository;
        this.passwordEncoder = passwordEncoder;
        this.adminEmail = adminEmail.strip().toLowerCase();
        this.adminPassword = adminPassword;
        this.centralLogin = centralLogin;
        this.refreshTokenService = refreshTokenService;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (centralLogin.enabled()) return; // lá quem administra vem de PLATFORM_ADMINS
        if (adminPassword.isBlank()) {
            log.warn("ADMIN_PASSWORD está vazio: a senha do admin inicial não muda.");
            return;
        }
        // um valor ruim no .env não pode derrubar o site inteiro
        if (adminPassword.length() < MIN_LENGTH || adminPassword.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            log.error("ADMIN_PASSWORD precisa ter de {} a {} caracteres. A senha do admin não mudou.", MIN_LENGTH, MAX_BYTES);
            return;
        }
        Optional<AppUser> seed = appUserRepository.findByEmail(SEED_EMAIL);
        appUserRepository.findByEmail(adminEmail).or(() -> seed).ifPresent(admin -> {
            setUp(admin);
            // o e-mail já era de outra conta: ela assumiu a administração e a inicial deixa de entrar
            seed.filter(old -> old != admin && !old.isLocked()).ifPresent(old -> {
                old.changePassword(AppUser.LOCKED_PASSWORD);
                refreshTokenService.revokeAll(old);
            });
        });
    }

    private void setUp(AppUser admin) {
        boolean upToDate = adminEmail.equals(admin.getEmail()) && admin.isSuperAdmin()
                && passwordEncoder.matches(adminPassword, admin.getPasswordHash());
        if (upToDate) return;
        // a senha é trocada junto: quem tinha cadastrado este e-mail antes não herda a administração
        admin.acceptInvite(passwordEncoder.encode(adminPassword));
        admin.changeEmail(adminEmail);
        admin.makeSuperAdmin();
        refreshTokenService.revokeAll(admin);
        log.info("Conta de administração definida a partir de ADMIN_EMAIL e ADMIN_PASSWORD.");
    }
}
