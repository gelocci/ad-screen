package br.com.locci.adscreen.user;

import br.com.locci.adscreen.auth.service.RefreshTokenService;
import br.com.locci.adscreen.login.CentralLogin;
import br.com.locci.adscreen.user.repository.AppUserRepository;
import br.com.locci.adscreen.user.service.AdminPasswordInitializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class AdminPasswordTest {

    @Autowired AppUserRepository users;
    @Autowired PasswordEncoder encoder;
    @Autowired CentralLogin centralLogin;
    @Autowired RefreshTokenService refreshTokens;

    private void sobeCom(String senha) {
        new AdminPasswordInitializer(users, encoder, senha, centralLogin, refreshTokens).run(null);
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
}
