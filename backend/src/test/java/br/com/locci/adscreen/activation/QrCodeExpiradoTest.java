package br.com.locci.adscreen.activation;

import br.com.locci.adscreen.activation.entity.ActivationSession;
import br.com.locci.adscreen.activation.service.ActivationSessionService;
import br.com.locci.adscreen.screen.entity.Screen;
import br.com.locci.adscreen.screen.service.ScreenService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

@SpringBootTest
class QrCodeExpiradoTest {

    @Autowired WebApplicationContext context;
    @Autowired ScreenService screenService;
    @Autowired ActivationSessionService activationSessionService;
    @Autowired JdbcTemplate jdbc;

    MockMvc mvc;
    Screen screen;
    ActivationSession session;

    @BeforeEach
    void telaComQrCode() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        screen = screenService.createPendingScreen("TV de teste", null);
        session = activationSessionService.createPending(screen.getId());
    }

    private void venceQrCode() {
        jdbc.update("update activation_session set expires_at = expires_at - interval '1 hour' where id = ?",
                session.getId());
    }

    @Test
    void mantemOMesmoQrCodeEnquantoValido() throws Exception {
        mvc.perform(get("/activate").cookie(new Cookie("screenId", screen.getId().toString())))
                .andExpect(content().string(containsString(session.getToken())));
        mvc.perform(get("/activate/status").param("token", session.getToken()))
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void avisaATvQuandoOQrCodeVence() throws Exception {
        venceQrCode();
        mvc.perform(get("/activate/status").param("token", session.getToken()))
                .andExpect(jsonPath("$.status").value("EXPIRED"));
    }

    @Test
    void mostraUmQrCodeNovoDepoisDeVencer() throws Exception {
        venceQrCode();
        mvc.perform(get("/activate").cookie(new Cookie("screenId", screen.getId().toString())))
                .andExpect(content().string(not(containsString(session.getToken()))))
                .andExpect(content().string(containsString("/pair?token=")));
    }
}
