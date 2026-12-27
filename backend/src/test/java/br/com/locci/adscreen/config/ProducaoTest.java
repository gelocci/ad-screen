package br.com.locci.adscreen.config;

import br.com.locci.adscreen.auth.service.AuthCookies;
import jakarta.servlet.Filter;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** O que muda por estar aberto na internet, atrás do Caddy. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ProducaoTest {

    @Autowired WebApplicationContext context;
    @Autowired RateLimitFilter rateLimitFilter;
    @LocalServerPort int port;

    MockMvc mvc;
    String email;

    @BeforeEach
    void preparo() throws Exception {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        email = UUID.randomUUID() + "@teste.example";
        mvc.perform(post("/register").param("organizationName", "Padaria").param("name", "Bia").param("email", email)
                .param("password", "senha-da-bia").param("points", "0")).andExpect(redirectedUrl("/?success=true"));
    }

    private MockHttpServletRequestBuilder login() {
        return post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"senha-da-bia\"}");
    }

    private MockHttpServletResponse entra() throws Exception {
        return mvc.perform(login()).andExpect(status().isOk()).andReturn().getResponse();
    }

    @Test
    void sessaoContinuaDepoisQueOAcessoVence() throws Exception {
        Cookie sessao = entra().getCookie(AuthCookies.REFRESH);
        // só o cookie da sessão: é o que resta no navegador depois de 15 minutos
        mvc.perform(get("/admin").cookie(sessao)).andExpect(status().isOk())
                .andExpect(cookie().exists(AuthCookies.ACCESS));
        mvc.perform(get("/admin").cookie(new Cookie(AuthCookies.REFRESH, "inventado")))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    void doisAparelhosESairSoDeUm() throws Exception {
        Cookie celular = entra().getCookie(AuthCookies.REFRESH);
        Cookie computador = entra().getCookie(AuthCookies.REFRESH);
        mvc.perform(post("/auth/logout").cookie(celular)).andExpect(status().isNoContent());
        mvc.perform(get("/admin").cookie(celular)).andExpect(status().is3xxRedirection());
        mvc.perform(get("/admin").cookie(computador)).andExpect(status().isOk());
        // um cookie velho não impede de sair
        mvc.perform(post("/auth/logout").cookie(new Cookie(AuthCookies.REFRESH, "velho"))).andExpect(status().isNoContent());
    }

    @Test
    void cookieSoViajaEmHttpsQuandoOSiteEHttps() throws Exception {
        assertFalse(entra().getCookie(AuthCookies.ACCESS).getSecure());
        MockHttpServletResponse seguro = mvc.perform(login().secure(true)).andReturn().getResponse();
        assertTrue(seguro.getCookie(AuthCookies.ACCESS).getSecure());
        assertTrue(seguro.getCookie(AuthCookies.REFRESH).getSecure());
    }

    @Test
    void qrCodeUsaOEnderecoPublicoAtrasDoCaddy() throws Exception {
        // servidor de verdade, porque quem lê os cabeçalhos do proxy é o Tomcat
        HttpResponse<String> tela = HttpClient.newHttpClient().send(HttpRequest.newBuilder(
                        URI.create("http://127.0.0.1:" + port + "/activate"))
                .header("X-Forwarded-Proto", "https").header("X-Forwarded-Host", "adscreen.gelocci.com.br")
                .header("X-Forwarded-For", "203.0.113.9").build(), HttpResponse.BodyHandlers.ofString());
        assertTrue(tela.body().contains("https://adscreen.gelocci.com.br/pair?token="), "endereço do QR");
        assertTrue(tela.headers().firstValue("set-cookie").orElse("").contains("Secure"));
    }

    @Test
    void muitasTentativasDeLoginSaoSeguradas() throws Exception {
        MockMvc comLimite = MockMvcBuilders.webAppContextSetup(context)
                .addFilters((Filter) rateLimitFilter).apply(springSecurity()).build();
        for (int i = 0; i < 20; i++) {
            comLimite.perform(login().with(r -> { r.setRemoteAddr("198.51.100.7"); return r; })).andExpect(status().isOk());
        }
        comLimite.perform(login().with(r -> { r.setRemoteAddr("198.51.100.7"); return r; })).andExpect(status().is(429));
        comLimite.perform(login().with(r -> { r.setRemoteAddr("198.51.100.8"); return r; })).andExpect(status().isOk());
    }
}
