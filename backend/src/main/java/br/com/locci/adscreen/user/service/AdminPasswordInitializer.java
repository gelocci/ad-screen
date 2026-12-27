package br.com.locci.adscreen.user.service;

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

/** Define a senha do admin inicial a partir de ADMIN_PASSWORD, só enquanto a conta está bloqueada. */
@Component
public class AdminPasswordInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminPasswordInitializer.class);
    private static final String ADMIN_EMAIL = "admin@locci.com.br";
    private static final int MIN_LENGTH = 12;

    private final AppUserRepository appUserRepository;
    private final PasswordEncoder passwordEncoder;
    private final String adminPassword;
    private final CentralLogin centralLogin;

    public AdminPasswordInitializer(
            AppUserRepository appUserRepository,
            PasswordEncoder passwordEncoder,
            @Value("${app.admin.password:}") String adminPassword,
            CentralLogin centralLogin
    ) {
        this.appUserRepository = appUserRepository;
        this.passwordEncoder = passwordEncoder;
        this.adminPassword = adminPassword;
        this.centralLogin = centralLogin;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (centralLogin.enabled()) return; // lá quem administra vem de PLATFORM_ADMINS
        appUserRepository.findByEmail(ADMIN_EMAIL)
                .filter(admin -> admin.isLocked())
                .ifPresent(admin -> {
                    if (adminPassword.isBlank()) {
                        log.warn("O admin inicial está sem senha. Defina ADMIN_PASSWORD e reinicie para liberar o acesso.");
                        return;
                    }
                    if (adminPassword.length() < MIN_LENGTH) {
                        throw new IllegalStateException(
                                "ADMIN_PASSWORD precisa ter pelo menos " + MIN_LENGTH + " caracteres.");
                    }
                    admin.changePassword(passwordEncoder.encode(adminPassword));
                    appUserRepository.save(admin);
                    log.info("Senha do admin inicial definida.");
                });
    }
}
