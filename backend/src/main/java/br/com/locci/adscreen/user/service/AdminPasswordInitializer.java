package br.com.locci.adscreen.user.service;

import br.com.locci.adscreen.auth.service.RefreshTokenService;
import br.com.locci.adscreen.login.CentralLogin;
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

/** Define a senha do admin inicial a partir de ADMIN_PASSWORD, na subida. Mudou o valor e reiniciou, mudou a senha. */
@Component
public class AdminPasswordInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminPasswordInitializer.class);
    private static final String ADMIN_EMAIL = "admin@locci.com.br";
    private static final int MIN_LENGTH = 8;
    // o BCrypt só considera os primeiros 72 bytes
    private static final int MAX_BYTES = 72;

    private final AppUserRepository appUserRepository;
    private final PasswordEncoder passwordEncoder;
    private final String adminPassword;
    private final CentralLogin centralLogin;
    private final RefreshTokenService refreshTokenService;

    public AdminPasswordInitializer(
            AppUserRepository appUserRepository,
            PasswordEncoder passwordEncoder,
            @Value("${app.admin.password:}") String adminPassword,
            CentralLogin centralLogin,
            RefreshTokenService refreshTokenService
    ) {
        this.appUserRepository = appUserRepository;
        this.passwordEncoder = passwordEncoder;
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
        appUserRepository.findByEmail(ADMIN_EMAIL)
                .filter(admin -> !passwordEncoder.matches(adminPassword, admin.getPasswordHash()))
                .ifPresent(admin -> {
                    admin.changePassword(passwordEncoder.encode(adminPassword));
                    refreshTokenService.revokeAll(admin);
                    log.info("Senha do admin inicial definida a partir de ADMIN_PASSWORD.");
                });
    }
}
