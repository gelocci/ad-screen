package br.com.locci.adscreen.user;

import br.com.locci.adscreen.auth.service.RefreshTokenService;
import br.com.locci.adscreen.login.CentralLogin;
import br.com.locci.adscreen.user.entity.AppUser;
import br.com.locci.adscreen.user.repository.AppUserRepository;
import br.com.locci.adscreen.user.service.AdminPasswordInitializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class AdminPasswordTest {

    @Autowired AppUserRepository users;
    @Autowired PasswordEncoder encoder;
    @Autowired CentralLogin centralLogin;
    @Autowired RefreshTokenService refreshTokens;

    private void sobeCom(String senha) {
        sobeCom("admin@locci.com.br", senha);
    }

    private void sobeCom(String email, String senha) {
        new AdminPasswordInitializer(users, encoder, email, senha, centralLogin, refreshTokens).run(null);
    }

    private boolean entraCom(String senha) {
        return encoder.matches(senha, users.findByEmail("admin@locci.com.br").orElseThrow().getPasswordHash());
    }

    @Test
    void mudarNoEnvMudaASenhaESenhaRuimNaoDerrubaOApp() {
        sobeCom("primeira-senha");
        assertTrue(entraCom("primeira-senha"));

        sobeCom("segunda1");
        assertTrue(entraCom("segunda1"));
        assertFalse(entraCom("primeira-senha"));

        sobeCom("curta");
        sobeCom("ç".repeat(40));
        sobeCom("");
        assertTrue(entraCom("segunda1"));
    }

    @Test
    void adminMudaDeEmailMantendoAConta() {
        sobeCom("primeira-senha");
        AppUser admin = users.findByEmail("admin@locci.com.br").orElseThrow();
        String novo = UUID.randomUUID() + "@teste.example";
        sobeCom(novo, "primeira-senha");
        assertSame(admin, users.findByEmail(novo).orElseThrow());
        assertTrue(admin.isSuperAdmin());
        assertTrue(encoder.matches("primeira-senha", admin.getPasswordHash()));
        assertTrue(users.findByEmail("admin@locci.com.br").isEmpty());
    }

    @Test
    void emailJaCadastradoAssumeSoComASenhaDoEnv() {
        sobeCom("primeira-senha");
        String email = UUID.randomUUID() + "@teste.example";
        AppUser cliente = users.save(AppUser.create("Cliente", email, encoder.encode("senha-antiga")));
        sobeCom(email, "senha-do-env");
        assertTrue(cliente.isSuperAdmin());
        assertTrue(encoder.matches("senha-do-env", cliente.getPasswordHash()));
        assertFalse(encoder.matches("senha-antiga", cliente.getPasswordHash()));
        assertTrue(users.findByEmail("admin@locci.com.br").orElseThrow().isLocked());
    }
}
