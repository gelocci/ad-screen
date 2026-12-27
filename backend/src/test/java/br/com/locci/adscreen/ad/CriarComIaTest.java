package br.com.locci.adscreen.ad;

import br.com.locci.adscreen.ad.service.AdService;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.service.OrganizationService;
import br.com.locci.adscreen.user.entity.AppUser;
import br.com.locci.adscreen.user.entity.OrganizationUserRole;
import br.com.locci.adscreen.user.service.AppUserService;
import br.com.locci.adscreen.user.service.OrganizationUserService;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** O quadro "Criar com IA", com um Agents de mentira do outro lado. */
@SpringBootTest
class CriarComIaTest {

    static final ObjectMapper JSON = new ObjectMapper();
    static final HttpServer AGENTS = agentsDeMentira();
    static volatile int statusHttp;
    static volatile String resposta;
    static volatile String recebido;
    static volatile String chave;
    static volatile String caminho;

    @Autowired WebApplicationContext context;
    @Autowired OrganizationService organizationService;
    @Autowired AppUserService appUserService;
    @Autowired OrganizationUserService organizationUserService;
    @Autowired AdService adService;

    MockMvc mvc;
    Organization padaria;

    static HttpServer agentsDeMentira() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", exchange -> {
                caminho = exchange.getRequestURI().getPath();
                chave = exchange.getRequestHeaders().getFirst("Authorization");
                recebido = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                byte[] corpo = resposta.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
                exchange.sendResponseHeaders(statusHttp, corpo.length);
                exchange.getResponseBody().write(corpo);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void agents(DynamicPropertyRegistry registry) {
        registry.add("app.agents.url", () -> "http://127.0.0.1:" + AGENTS.getAddress().getPort() + "/");
        registry.add("app.agents.api-key", () -> "ga_teste");
        registry.add("app.agents.content.daily-limit", () -> "2");
    }

    @AfterAll
    static void desliga() {
        AGENTS.stop(0);
    }

    @BeforeEach
    void preparo() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        String slug = "org-" + UUID.randomUUID();
        padaria = organizationService.create(Organization.create("Padaria " + slug, slug));
        recebido = null;
        responde("""
                {"anuncios": [
                  {"title": "Pão quentinho às 17h", "subtitle": "Saindo do forno", "badge": "R$ 14,90 o quilo", "color": "ORANGE"},
                  {"title": "Hoje tem pão", "subtitle": "", "badge": "", "color": "red"}]}""");
    }

    private void responde(String answer) {
        statusHttp = 200;
        resposta = JSON.writeValueAsString(Map.of("status", "completed", "conversation_id", "api-1", "run_id", "r1",
                "answer", answer, "files", new String[0], "usage", Map.of("input_tokens", 1)));
    }

    private String usuario(OrganizationUserRole role) {
        AppUser u = appUserService.create(AppUser.create("Teste", UUID.randomUUID() + "@teste.example", "!"));
        organizationUserService.linkUserToOrganization(padaria.getId(), u.getId(), role);
        return u.getEmail();
    }

    private ResultActions pede(String email, String brief) throws Exception {
        return mvc.perform(post("/admin/ads/suggestions").with(user(email).roles("USER"))
                .param("organizationId", padaria.getId().toString()).param("brief", brief)
                .param("title", "Pão").param("color", "BLUE"));
    }

    @Test
    void devolveOpcoesSemGravarNada() throws Exception {
        pede(usuario(OrganizationUserRole.EDITOR), "pão \"francês\" às 17h").andExpect(status().isOk())
                .andExpect(jsonPath("$.suggestions.length()").value(2))
                .andExpect(jsonPath("$.suggestions[0].title").value("Pão quentinho às 17h"))
                .andExpect(jsonPath("$.suggestions[1].color").value("RED"));

        assertEquals("/api/v1/agents/criador-de-anuncios/chat", caminho);
        assertEquals("Bearer ga_teste", chave);
        String mensagem = JSON.readTree(recebido).path("message").asString();
        assertTrue(mensagem.contains(padaria.getName()));
        assertTrue(mensagem.contains("pão \\\"francês\\\" às 17h"));
        assertTrue(mensagem.contains("anuncio_atual"));
        assertTrue(adService.findByOrganization(padaria.getId()).isEmpty());
    }

    @Test
    void aceitaJsonDentroDeTextoEDescartaOQueNaoCabe() throws Exception {
        responde("Aqui vai:\n```json\n{\"anuncios\": [{\"title\": \"" + "x".repeat(61) + "\", \"color\": \"RED\"},"
                + "{\"title\": \"Sem cor\", \"color\": \"PINK\"}, {\"title\": \"Cabe\", \"color\": \"GREEN\"}]}\n```");
        pede(usuario(OrganizationUserRole.OWNER), "pão").andExpect(status().isOk())
                .andExpect(jsonPath("$.suggestions.length()").value(1))
                .andExpect(jsonPath("$.suggestions[0].title").value("Cabe"));
    }

    @Test
    void mostraAPerguntaDoAgente() throws Exception {
        resposta = """
                {"status": "needs_input", "conversation_id": "api-1", "run_id": "r1", "answer": null,
                 "question": {"kind": "input", "from": "criador", "text": "Qual é o produto?", "how_to_answer": ""}}""";
        pede(usuario(OrganizationUserRole.OWNER), "promoção").andExpect(status().isOk())
                .andExpect(jsonPath("$.suggestions").isEmpty())
                .andExpect(jsonPath("$.message").value("Qual é o produto?"));
    }

    @Test
    void falhaDoAgenteViraAvisoSemDetalheInterno() throws Exception {
        String dono = usuario(OrganizationUserRole.OWNER);
        statusHttp = 401;
        resposta = "{\"error\": {\"code\": \"api.key_revoked\", \"message\": \"segredo\"}}";
        pede(dono, "pão").andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.message").value(containsString("fora do ar")));
        responde("não sei");
        pede(dono, "pão").andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.message").value(containsString("se atrapalhou")));
    }

    @Test
    void limiteDiarioPorEstabelecimento() throws Exception {
        String dono = usuario(OrganizationUserRole.OWNER);
        pede(dono, "um").andExpect(status().isOk());
        pede(dono, "dois").andExpect(status().isOk());
        recebido = null;
        pede(dono, "três").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("pedidos de hoje")));
        assertNull(recebido);
    }

    @Test
    void soQuemEditaPede() throws Exception {
        pede(usuario(OrganizationUserRole.VIEWER), "pão").andExpect(status().isForbidden());
        pede(UUID.randomUUID() + "@teste.example", "pão").andExpect(status().isForbidden());
        pede(usuario(OrganizationUserRole.OWNER), "  ").andExpect(status().isBadRequest());
        pede(usuario(OrganizationUserRole.OWNER), "x".repeat(601)).andExpect(status().isBadRequest());
        assertNull(recebido);
    }

    @Test
    void quadroApareceSoParaQuemEdita() throws Exception {
        mvc.perform(get("/admin/ads/new").with(user(usuario(OrganizationUserRole.OWNER)).roles("USER")))
                .andExpect(content().string(containsString("Criar com IA")));
        mvc.perform(get("/admin/ads/new").with(user(usuario(OrganizationUserRole.VIEWER)).roles("USER")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Criar com IA"))));
    }
}
