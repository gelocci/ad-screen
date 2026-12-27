package br.com.locci.adscreen.ad;

import br.com.locci.adscreen.ad.entity.*;
import br.com.locci.adscreen.ad.service.AdService;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.service.OrganizationService;
import br.com.locci.adscreen.screen.entity.Screen;
import br.com.locci.adscreen.screen.entity.ScreenFooter;
import br.com.locci.adscreen.screen.entity.Transition;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Preço gigante, tabela, vitrine e o rodapé da TV. */
@SpringBootTest
class FormatosTest {

    static final AtomicInteger consultas = new AtomicInteger();
    static HttpServer openWeather;

    @DynamicPropertySource
    static void climaDeMentira(DynamicPropertyRegistry registry) throws IOException {
        openWeather = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        openWeather.createContext("/", exchange -> {
            consultas.incrementAndGet();
            boolean certa = exchange.getRequestURI().getQuery().endsWith("lat=-22.91&lon=-43.21&units=metric&appid=chave");
            byte[] body = "{\"weather\":[{\"icon\":\"10d\"}],\"main\":{\"temp\":26.6}}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(certa ? 200 : 401, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        openWeather.start();
        registry.add("app.weather.url", () -> "http://127.0.0.1:" + openWeather.getAddress().getPort() + "/");
        registry.add("app.weather.api-key", () -> "chave");
    }

    @AfterAll
    static void desligaOClima() {
        openWeather.stop(0);
    }

    @Autowired WebApplicationContext context;
    @Autowired OrganizationService organizationService;
    @Autowired AppUserService appUserService;
    @Autowired OrganizationUserService organizationUserService;
    @Autowired ScreenService screenService;
    @Autowired AdService adService;

    MockMvc mvc;
    Organization loja;
    RequestPostProcessor dono;
    Screen tv;

    @BeforeEach
    void lojaComTv() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        loja = novaLoja();
        dono = donoDe(loja);
        tv = screenService.assignOrganization(screenService.createPending("Balcão", null).getId(), loja.getId());
    }

    private Organization novaLoja() {
        String slug = "loja-" + UUID.randomUUID();
        Organization org = Organization.create(slug, slug);
        org.changeScreenLimit(5);
        return organizationService.create(org);
    }

    private RequestPostProcessor donoDe(Organization org) {
        AppUser u = appUserService.create(AppUser.create("Teste", UUID.randomUUID() + "@teste.example", "!"));
        organizationUserService.linkUserToOrganization(org.getId(), u.getId(), OrganizationUserRole.OWNER);
        return user(u.getEmail()).roles("USER");
    }

    private static MockMultipartFile foto(String campo) throws IOException {
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(20, 10, BufferedImage.TYPE_INT_RGB), "png", png);
        return new MockMultipartFile(campo, "foto.png", "image/png", png.toByteArray());
    }

    private ResultActions envia(AbstractMockHttpServletRequestBuilder<?> pedido, Map<String, String> campos) throws Exception {
        campos.forEach(pedido::param);
        return mvc.perform(pedido.param("organizationId", loja.getId().toString()).param("color", "BLUE").with(dono));
    }

    private Ad unico() {
        return adService.findByOrganization(loja.getId()).getFirst();
    }

    private void recusa(Map<String, String> campos, String motivo) throws Exception {
        envia(post("/admin/ads"), campos).andExpect(redirectedUrl("/admin/ads/new"))
                .andExpect(flash().attribute("error", containsString(motivo)));
        assertTrue(adService.findByOrganization(loja.getId()).isEmpty());
    }

    private ResultActions naTv(String endereco) throws Exception {
        return mvc.perform(get(endereco).cookie(new Cookie("screenId", tv.getId().toString())));
    }

    @Test
    void precoGigante() throws Exception {
        recusa(Map.of("format", "PRICE", "title", "Pão de queijo"), "Escreva o preço");
        recusa(Map.of("format", "PRICE", "title", "Pão de queijo", "price", "0"), "O preço vai de");
        recusa(Map.of("format", "PRICE", "title", "Pão de queijo", "price", "doze"), "49,90");
        envia(post("/admin/ads"), Map.of("format", "PRICE", "title", "Pão de queijo", "price", "1.234,5"))
                .andExpect(flash().attributeExists("success"));
        adService.place(unico().getId(), tv.getId(), 10);
        naTv("/tv/playlist").andExpect(jsonPath("$.slides[0].format").value("PRICE"))
                .andExpect(jsonPath("$.slides[0].price").value("1.234,50"))
                .andExpect(jsonPath("$.slides[0].seconds").value(10));
        mvc.perform(get("/admin/ads/" + unico().getId()).with(dono)).andExpect(content().string(containsString("1.234,50")));
    }

    @Test
    void tabelaDePrecos() throws Exception {
        recusa(Map.of("format", "TABLE", "title", "Feira"), "pelo menos um produto");
        recusa(Map.of("format", "TABLE", "title", "Feira", "items[0].name", "Tomate"), "Falta o preço de Tomate");
        envia(post("/admin/ads"), Map.of("format", "TABLE", "title", "Feira",
                "items[0].name", "Tomate", "items[0].price", "7,49", "items[0].detail", "kg",
                "items[1].name", "", "items[1].price", "",
                "items[4].name", "Alface", "items[4].price", "3,50")).andExpect(flash().attributeExists("success"));
        adService.place(unico().getId(), tv.getId(), 10);
        naTv("/tv/playlist").andExpect(jsonPath("$.slides[0].items.length()").value(2))
                .andExpect(jsonPath("$.slides[0].items[0].detail").value("kg"))
                .andExpect(jsonPath("$.slides[0].items[1].name").value("Alface"))
                .andExpect(jsonPath("$.slides[0].items[1].price").value("3,50"));

        // trocar de formato larga os produtos
        envia(post("/admin/ads/" + unico().getId()), Map.of("format", "TEXT", "title", "Feira"));
        assertTrue(unico().getItems().isEmpty());
    }

    @Test
    void vitrineGuardaAFotoDeCadaProduto() throws Exception {
        envia(multipart("/admin/ads").file(foto("items[1].image")), Map.of("format", "SHOWCASE", "title", "Lanches",
                "items[0].name", "Café", "items[0].price", "6,50", "items[0].code", "12",
                "items[1].name", "Bolo", "items[1].price", "9,90")).andExpect(flash().attributeExists("success"));
        Ad ad = unico();
        AdItem cafe = ad.getItems().get(0);
        AdItem bolo = ad.getItems().get(1);
        assertNull(cafe.getImageVersion());
        String endereco = "/ads/" + ad.getId() + "/items/" + bolo.getId() + "/image";
        naTv("/tv" + endereco).andExpect(status().isNotFound());
        adService.place(ad.getId(), tv.getId(), 10);
        naTv("/tv" + endereco).andExpect(status().isOk()).andExpect(content().contentType("image/png"));
        naTv("/tv/playlist").andExpect(jsonPath("$.slides[0].items[0].code").value("12"))
                .andExpect(jsonPath("$.slides[0].items[0].background").value(AdColor.BLUE.getBackground()))
                .andExpect(jsonPath("$.slides[0].items[1].background").value(AdColor.YELLOW.getBackground()))
                .andExpect(jsonPath("$.slides[0].items[1].image", containsString("/tv" + endereco + "?v=")));
        mvc.perform(get("/admin" + endereco).with(dono)).andExpect(status().isOk());
        mvc.perform(get("/admin" + endereco).with(donoDe(novaLoja()))).andExpect(status().isForbidden());

        // o bolo sobe para o primeiro lugar com a mesma foto, e o café sai
        envia(post("/admin/ads/" + ad.getId()), Map.of("format", "SHOWCASE", "title", "Lanches",
                "items[0].id", bolo.getId().toString(), "items[0].name", "Bolo de cenoura", "items[0].price", "8"));
        assertEquals(1, unico().getItems().size());
        assertEquals(bolo.getImageVersion(), unico().getItems().getFirst().getImageVersion());
        envia(post("/admin/ads/" + ad.getId()), Map.of("format", "SHOWCASE", "title", "Lanches",
                "items[0].id", bolo.getId().toString(), "items[0].name", "Bolo", "items[0].price", "8",
                "items[0].removeImage", "true"));
        naTv("/tv" + endereco).andExpect(status().isNotFound());

        recusa4Produtos();
    }

    private void recusa4Produtos() throws Exception {
        envia(post("/admin/ads"), Map.of("format", "SHOWCASE", "title", "Demais",
                "items[0].name", "A", "items[0].price", "1", "items[1].name", "B", "items[1].price", "1",
                "items[2].name", "C", "items[2].price", "1", "items[3].name", "D", "items[3].price", "1"))
                .andExpect(flash().attribute("error", containsString("até 3 produtos")));
    }

    @Test
    void mudarSoOPrecoDeUmProdutoTambemPedeAprovacaoDeNovo() throws Exception {
        Organization local = novaLoja();
        Screen tvDoLocal = screenService.assignOrganization(
                screenService.createPending("Vitrine", null).getId(), local.getId());
        screenService.configure(tvDoLocal.getId(), "Vitrine", true, Transition.FADE);
        Map<String, String> campos = Map.of("format", "TABLE", "title", "Feira",
                "items[0].name", "Tomate", "items[0].price", "7,49");
        envia(post("/admin/ads"), campos);
        AdPlacement pedido = adService.place(unico().getId(), tvDoLocal.getId(), 10);
        String visto = unico().getUpdatedAt().toString();

        envia(post("/admin/ads/" + unico().getId()), Map.of("format", "TABLE", "title", "Feira",
                "items[0].id", unico().getItems().getFirst().getId().toString(),
                "items[0].name", "Tomate", "items[0].price", "70,49"));
        mvc.perform(post("/admin/approvals/{id}", pedido.getId()).with(donoDe(local))
                .param("approve", "true").param("seen", visto));
        assertEquals(PlacementStatus.PENDING, adService.findPlacement(pedido.getId()).getStatus());
    }

    @Test
    void rodapeComHoraDiaETemperatura() throws Exception {
        naTv("/tv/info").andExpect(jsonPath("$.footer").value(false));
        mvc.perform(get("/tv/info")).andExpect(status().isGone());
        mvc.perform(get("/admin/cities").param("q", "sao paulo").with(dono))
                .andExpect(jsonPath("$[0]").value("São Paulo, SP"));

        mvc.perform(post("/admin/screens/{id}", tv.getId()).with(dono).param("name", "Balcão")
                        .param("transition", "FADE").param("footer", "INFO").param("city", "Atlântida"))
                .andExpect(flash().attribute("error", containsString("Não achei essa cidade")));
        mvc.perform(post("/admin/screens/{id}", tv.getId()).with(dono).param("name", "Balcão")
                        .param("transition", "FADE").param("footer", "INFO").param("city", "rio de janeiro,rj"))
                .andExpect(flash().attributeExists("success"));
        assertEquals("Rio de Janeiro, RJ", screenService.findById(tv.getId()).getCity());

        // a primeira resposta não espera pela consulta
        long fim = System.currentTimeMillis() + 10_000;
        while (!naTv("/tv/info").andReturn().getResponse().getContentAsString().contains("\"temperature\":27")) {
            assertTrue(System.currentTimeMillis() < fim, "a temperatura não chegou");
            Thread.sleep(50);
        }
        naTv("/tv/info").andExpect(jsonPath("$.footer").value(true)).andExpect(jsonPath("$.icon").value("rain"))
                .andExpect(jsonPath("$.city").value("Rio de Janeiro"));
        assertEquals(1, consultas.get());

        // fuso do Acre: duas horas a menos que o Rio
        long rio = relogio();
        screenService.changeFooter(tv.getId(), ScreenFooter.INFO, "Rio Branco, AC");
        assertEquals(2 * 3_600_000, rio - relogio(), 5_000);
    }

    private long relogio() throws Exception {
        String json = naTv("/tv/info").andReturn().getResponse().getContentAsString();
        return Long.parseLong(json.replaceAll(".*\"clock\":(\\d+).*", "$1"));
    }
}
