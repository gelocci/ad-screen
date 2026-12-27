package br.com.locci.adscreen.news;

import br.com.locci.adscreen.ad.entity.Ad;
import br.com.locci.adscreen.ad.entity.AdFormat;
import br.com.locci.adscreen.ad.service.AdService;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.service.OrganizationService;
import br.com.locci.adscreen.qr.QrCode;
import br.com.locci.adscreen.screen.entity.Screen;
import br.com.locci.adscreen.screen.service.ScreenService;
import br.com.locci.adscreen.user.entity.AppUser;
import br.com.locci.adscreen.user.entity.OrganizationUserRole;
import br.com.locci.adscreen.user.service.AppUserService;
import br.com.locci.adscreen.user.service.OrganizationUserService;
import com.sun.net.httpserver.HttpServer;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** As notícias do Digest na TV e no formulário. */
@SpringBootTest
class NoticiasTest {

    static final LocalDate HOJE = LocalDate.now(ZoneId.of("America/Sao_Paulo"));
    static final JsonMapper JSON = new JsonMapper();
    static HttpServer digest;
    static String endereco;

    @DynamicPropertySource
    static void digestDeMentira(DynamicPropertyRegistry registry) throws IOException {
        digest = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        digest.createContext("/api/digests/recentes", exchange -> {
            byte[] body = edicao(HOJE.minusDays(1)).getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        digest.start();
        endereco = "http://127.0.0.1:" + digest.getAddress().getPort();
        registry.add("app.news.url", () -> endereco);
    }

    /** O conteúdo do primeiro assunto vem como texto, e o do segundo, como objeto: o Digest já devolveu dos dois jeitos. */
    private static String edicao(LocalDate dia) {
        Map<String, Object> brasil = Map.of("sections", List.of(
                Map.of("items", List.of(
                        noticia("Pequena", "Jornal A", "baixo", "a"),
                        noticia("Sem fonte", "", "alto", "b"),
                        noticia("Comprida ".repeat(20), "Jornal A", "alto", "c"))),
                Map.of("items", List.of(noticia("Importante", "Jornal B", "alto", "d")))));
        Map<String, Object> mundo = Map.of("sections", List.of(Map.of("items", List.of(
                noticia("Importante, de novo", "Jornal B", "alto", "d"),
                noticia("Lá fora", "Jornal C", "medio", "e")))));
        Map<String, Object> vazio = Map.of("sections", List.of());
        return JSON.writeValueAsString(Map.of("data", dia.toString(), "digests", List.of(
                Map.of("id", 7, "tema_id", "brasil", "tema_nome", "Brasil", "conteudo_json", JSON.writeValueAsString(brasil)),
                Map.of("id", 8, "tema_id", "mundo", "tema_nome", "Mundo", "conteudo_json", mundo),
                Map.of("id", 9, "tema_id", "vazio", "tema_nome", "Vazio", "conteudo_json", vazio))));
    }

    private static Map<String, String> noticia(String titulo, String fonte, String impacto, String url) {
        return Map.of("title", titulo, "source", fonte, "impact", impacto, "url", "https://jornal.example/" + url);
    }

    @AfterAll
    static void desligaODigest() {
        digest.stop(0);
    }

    @Autowired WebApplicationContext context;
    @Autowired OrganizationService organizationService;
    @Autowired AppUserService appUserService;
    @Autowired OrganizationUserService organizationUserService;
    @Autowired ScreenService screenService;
    @Autowired AdService adService;
    @Autowired NewsService newsService;

    MockMvc mvc;
    Organization loja;
    RequestPostProcessor dono;
    Screen tv;

    @BeforeEach
    void lojaComTvENoticias() throws Exception {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        String slug = "loja-" + UUID.randomUUID();
        Organization org = Organization.create(slug, slug);
        org.changeScreenLimit(5);
        loja = organizationService.create(org);
        AppUser u = appUserService.create(AppUser.create("Teste", UUID.randomUUID() + "@teste.example", "!"));
        organizationUserService.linkUserToOrganization(loja.getId(), u.getId(), OrganizationUserRole.OWNER);
        dono = user(u.getEmail()).roles("USER");
        tv = screenService.assignOrganization(screenService.createPending("Recepção", null).getId(), loja.getId());
        for (int i = 0; i < 100 && newsService.latest().isEmpty(); i++) {
            Thread.sleep(50); // a primeira consulta roda em segundo plano
        }
    }

    private ResultActions naTv(String caminho) throws Exception {
        return mvc.perform(get(caminho).cookie(new Cookie("screenId", tv.getId().toString())));
    }

    private ResultActions cria(String... assuntos) throws Exception {
        var pedido = post("/admin/ads").with(dono).param("organizationId", loja.getId().toString())
                .param("format", "NEWS").param("title", "Notícias da recepção").param("color", "RED");
        return mvc.perform(assuntos.length == 0 ? pedido : pedido.param("topics", assuntos));
    }

    @Test
    void aTvRecebeAsNoticiasComFonteEAsMaisImportantesPrimeiro() throws Exception {
        Edition edicao = newsService.latest().orElseThrow();
        naTv("/tv/info").andExpect(jsonPath("$.news").value(edicao.version()));
        naTv("/tv/news").andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(edicao.version()))
                .andExpect(jsonPath("$.topics[*].name", contains("Brasil", "Mundo")))
                // fora: a sem fonte, a comprida demais e a que já saiu em outro assunto
                .andExpect(jsonPath("$.topics[0].headlines[*].title", contains("Importante", "Pequena")))
                .andExpect(jsonPath("$.topics[0].headlines[0].source").value("Jornal B"))
                .andExpect(jsonPath("$.topics[1].headlines[*].title", contains("Lá fora")));
        assertEquals(QrCode.of(endereco + "/digest.html?id=7"), edicao.topics().getFirst().qr());
        // a edição de ontem vale até o fim de hoje
        assertEquals(HOJE.plusDays(1).atStartOfDay().toInstant(java.time.ZoneOffset.UTC).toEpochMilli(), edicao.until());
    }

    @Test
    void quemNaoEhTvNaoRecebeNoticias() throws Exception {
        mvc.perform(get("/tv/news")).andExpect(status().isNotFound());
    }

    @Test
    void escolheOsAssuntos() throws Exception {
        cria("mundo", "economia-de-ontem").andExpect(flash().attributeExists("success"));
        Ad ad = adService.findByOrganization(loja.getId()).getFirst();
        assertEquals(AdFormat.NEWS, ad.getFormat());
        assertEquals(List.of("mundo", "economia-de-ontem"), ad.getTopics());

        adService.place(ad.getId(), tv.getId(), 10);
        naTv("/tv/playlist").andExpect(jsonPath("$.slides[0].topics", contains("mundo", "economia-de-ontem")));

        mvc.perform(get("/admin/ads/{id}", ad.getId()).with(dono)).andExpect(status().isOk())
                .andExpect(content().string(containsString("economia de ontem (sem notícias hoje)")));
        mvc.perform(get("/admin/ads").with(dono)).andExpect(content().string(containsString("Lá fora")));
    }

    @Test
    void semEscolherPassamTodos() throws Exception {
        cria().andExpect(flash().attributeExists("success"));
        assertTrue(adService.findByOrganization(loja.getId()).getFirst().getTopics().isEmpty());
    }

    @Test
    void recusaAssuntoInvalido() throws Exception {
        cria("Assunto_inventado").andExpect(flash().attribute("error", containsString("assuntos da lista")));
        assertTrue(adService.findByOrganization(loja.getId()).isEmpty());
    }
}
