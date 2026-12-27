package br.com.locci.adscreen.login;

import br.com.locci.adscreen.login.AccountService.RefusedException;
import br.com.locci.adscreen.organization.service.EstablishmentService;
import br.com.locci.adscreen.user.entity.AppUser;
import br.com.locci.adscreen.user.repository.AppUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "app.login.central=true", "app.login.client-secret=teste", "app.login.issuer=https://auth.exemplo/realms/gelocci",
        "app.login.internal-url=http://keycloak:8080", "app.login.platform-admins=Chefe@teste.example, outro@teste.example"
})
class LoginCentralTest {

    @Autowired WebApplicationContext context;
    @Autowired AccountService accountService;
    @Autowired EstablishmentService establishmentService;
    @Autowired AppUserRepository appUserRepository;
    @Autowired CentralLogin centralLogin;

    MockMvc mvc;
    String email;
    String conta;

    @BeforeEach
    void preparo() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        email = UUID.randomUUID() + "@teste.example";
        conta = UUID.randomUUID().toString();
    }

    @Test
    void donoConvidadoELigadoPeloEmailConfirmado() {
        establishmentService.register("Mercado", 2, "Zé", email);
        RefusedException semConfirmar = assertThrows(RefusedException.class,
                () -> accountService.signIn(conta, email, false, "Intruso"));
        assertEquals("email", semConfirmar.reason());
        assertFalse(appUserRepository.findByEmail(email).orElseThrow().hasAccess());

        AppUser dono = accountService.signIn(conta, email.toUpperCase(), true, "José");
        assertEquals("Zé", dono.getName());
        assertTrue(dono.hasAccess());
        // outra conta com o mesmo e-mail não toma o lugar da primeira
        assertThrows(RefusedException.class, () -> accountService.signIn("outra", email, true, "Intruso"));
    }

    @Test
    void trocarOEmailNaContaNaoCriaOutraPessoa() {
        UUID id = accountService.signIn(conta, email, true, "Bia").getId();
        AppUser depois = accountService.signIn(conta, "nova-" + email, true, "Bia");
        assertEquals(id, depois.getId());
        assertEquals("nova-" + email, depois.getEmail());
    }

    @Test
    void administradorSoQuemEstaNaListaDoServidor() {
        assertTrue(centralLogin.isPlatformAdmin("chefe@teste.example"));
        assertFalse(accountService.signIn(conta, email, true, "Bia").isSuperAdmin());
        // o admin que vem no banco não é tomado por quem tiver aquele e-mail
        assertThrows(RefusedException.class,
                () -> accountService.signIn(conta + "x", "admin@locci.com.br", true, "Intruso"));
    }

    @Test
    void entradaVaiAoGelocciAuthComPkce() throws Exception {
        mvc.perform(get("/admin")).andExpect(redirectedUrl("/login/start?redirect=%2Fadmin"));
        mvc.perform(get("/login")).andExpect(redirectedUrl("/login/start?redirect=%2Fadmin"));
        // o motivo de uma entrada recusada aparece, em vez de tentar de novo sem parar
        mvc.perform(get("/login").param("error", "email")).andExpect(content().string(containsString("Confirme o seu e-mail")));
        mvc.perform(get("/platform/login")).andExpect(redirectedUrl("/login/start?redirect=/platform"));
        mvc.perform(get("/platform/ads")).andExpect(redirectedUrl("/login/start?redirect=%2Fplatform%2Fads"));
        mvc.perform(get("/register")).andExpect(redirectedUrl("/login/start?new=1&redirect=/register"));
        mvc.perform(get("/oauth2/authorization/gelocci").param("new", "1").param("email", email))
                .andExpect(header().string("Location", allOf(
                        startsWith("https://auth.exemplo/realms/gelocci/protocol/openid-connect/auth?"),
                        containsString("code_challenge_method=S256"), containsString("prompt=create"),
                        containsString("login_hint="))));
        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"a\",\"password\":\"b\"}")).andExpect(status().isNotFound());
    }

    @Test
    void voltaSoParaPaginasDesteSite() throws Exception {
        for (String fora : new String[]{"//evil.example", "https://evil.example", "/\\evil.example", "/\t/evil.example"}) {
            MockHttpSession sessao = new MockHttpSession();
            mvc.perform(get("/login/start").param("redirect", fora).session(sessao)).andExpect(status().isFound());
            assertEquals("/admin", sessao.getAttribute(CentralLoginHandler.TARGET), fora);
        }
    }

    @Test
    void quemTemContaCadastraAEmpresa() throws Exception {
        accountService.signIn(conta, email, true, "Bia");
        var bia = user(email).roles("USER");
        mvc.perform(get("/admin").with(bia)).andExpect(redirectedUrl("/register"));
        mvc.perform(get("/register").with(bia)).andExpect(content().string(not(containsString("type=\"password\""))));
        mvc.perform(post("/register/company").with(bia).param("organizationName", "Padaria"))
                .andExpect(redirectedUrl("/admin/screens/new"));
        mvc.perform(get("/admin").with(bia)).andExpect(status().isOk());
        mvc.perform(post("/register/company").param("organizationName", "Anônima"))
                .andExpect(redirectedUrlPattern("/login/start*"));
    }
}
