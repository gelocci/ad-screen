package br.com.locci.adscreen.points;

import br.com.locci.adscreen.ad.entity.AdColor;
import br.com.locci.adscreen.ad.service.AdService;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.service.OrganizationService;
import br.com.locci.adscreen.points.entity.PointPricing;
import br.com.locci.adscreen.points.entity.PointRequest;
import br.com.locci.adscreen.points.service.Money;
import br.com.locci.adscreen.points.service.PointService;
import br.com.locci.adscreen.screen.entity.Screen;
import br.com.locci.adscreen.screen.entity.Transition;
import br.com.locci.adscreen.screen.service.ScreenService;
import br.com.locci.adscreen.user.service.OrganizationAccessService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
class SelfServiceTest {

    @Autowired WebApplicationContext context;
    @Autowired PointService pointService;
    @Autowired OrganizationService organizationService;
    @Autowired OrganizationAccessService organizationAccessService;
    @Autowired ScreenService screenService;
    @Autowired AdService adService;

    MockMvc mvc;
    String email;
    PointPricing precoAntes;

    @BeforeEach
    void preparo() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        email = UUID.randomUUID() + "@teste.example";
        precoAntes = pointService.pricing();
        pointService.changePricing(5000, 3, 10);
    }

    @AfterEach
    void devolvePreco() {
        pointService.changePricing(precoAntes.getMonthlyCents(), precoAntes.getDiscountEvery(), precoAntes.getDiscountPercent());
    }

    private RequestPostProcessor dono() { return user(email).roles("USER"); }
    private RequestPostProcessor adscreen() { return user("admin@locci.com.br").roles("SUPERADMIN"); }

    private Organization cadastra(int pontos) throws Exception {
        mvc.perform(post("/register").param("organizationName", "Pet Shop").param("name", "Bia").param("email", email)
                        .param("password", "senha-da-bia").param("points", String.valueOf(pontos)))
                .andExpect(redirectedUrl("/login?success=true"));
        return organizationAccessService.findOrganizationsByUserEmail(email).get(0);
    }

    private int liberados(Organization org) {
        return organizationService.findById(org.getId()).getScreenLimit();
    }

    @Test
    void descontoValeParaCadaGrupoCompleto() {
        PointPricing p = pointService.pricing();
        assertEquals(5000, p.monthlyFor(1));
        assertEquals(10000, p.monthlyFor(2));
        assertEquals(13500, p.monthlyFor(3));
        assertEquals(18500, p.monthlyFor(4));
        assertEquals(32000, p.monthlyFor(7));
        pointService.changePricing(null, 3, 10);
        assertNull(pointService.pricing().monthlyFor(3));
    }

    @Test
    void precoEscritoComoNoBrasil() {
        assertEquals(4990, Money.parse("49,90"));
        assertEquals(4990, Money.parse("R$ 49.90"));
        assertEquals(125000, Money.parse("1.250,00"));
        assertNull(Money.parse(" "));
        assertThrows(IllegalArgumentException.class, () -> Money.parse("caro"));
        assertThrows(IllegalArgumentException.class, () -> Money.parse("1,999"));
        assertEquals("R$ 1.250,00", Money.format(125000));
    }

    @Test
    void empresaSeCadastraEPontosEntramQuandoLiberados() throws Exception {
        Organization org = cadastra(3);
        PointRequest pedido = pointService.latestFor(org.getId()).orElseThrow();
        assertEquals(13500, pedido.getQuotedCents());
        assertEquals(0, liberados(org));

        mvc.perform(post("/admin/point-requests/{id}", pedido.getId()).with(dono())
                .param("approve", "true").param("quantity", "3")).andExpect(status().isForbidden());
        mvc.perform(post("/admin/point-requests/pricing").with(dono())
                .param("price", "1").param("discountEvery", "3").param("discountPercent", "0")).andExpect(status().isForbidden());
        mvc.perform(get("/admin/point-requests").with(adscreen())).andExpect(content().string(containsString("Pet Shop")));
        mvc.perform(post("/admin/point-requests/{id}", pedido.getId()).with(adscreen())
                .param("approve", "true").param("quantity", "3")).andExpect(status().isFound());
        assertEquals(3, liberados(org));

        // mais um ponto: 4 no total
        mvc.perform(post("/admin/points").with(dono()).param("organizationId", org.getId().toString())
                .param("quantity", "1")).andExpect(status().isFound());
        assertEquals(18500, pointService.latestFor(org.getId()).orElseThrow().getQuotedCents());
        mvc.perform(get("/admin/points").with(dono())).andExpect(content().string(containsString("R$ 185,00")));
    }

    @Test
    void cliqueDuploNaoLiberaEmDobro() throws Exception {
        Organization org = cadastra(2);
        UUID pedido = pointService.latestFor(org.getId()).orElseThrow().getId();
        var cliques = IntStream.range(0, 6).mapToObj(i -> (Callable<Object>) () -> {
            try {
                return pointService.approve(pedido, 2);
            } catch (IllegalArgumentException e) {
                return e;
            }
        }).toList();
        try (var pool = Executors.newFixedThreadPool(6)) {
            for (var f : pool.invokeAll(cliques)) f.get();
        }
        assertEquals(2, liberados(org));
    }

    @Test
    void pedidoTrocadoOuCanceladoNaoELiberado() throws Exception {
        Organization org = cadastra(1);
        UUID antigo = pointService.latestFor(org.getId()).orElseThrow().getId();
        UUID novo = pointService.request(org.getId(), 5).getId();
        assertThrows(IllegalArgumentException.class, () -> pointService.approve(antigo, 1));
        assertThrows(IllegalArgumentException.class, () -> pointService.approve(novo, 1));
        pointService.cancel(org.getId());
        assertThrows(IllegalArgumentException.class, () -> pointService.approve(novo, 5));
        assertEquals(0, liberados(org));

        String outro = UUID.randomUUID() + "@teste.example";
        mvc.perform(post("/admin/points").with(user(outro).roles("USER"))
                .param("organizationId", org.getId().toString()).param("quantity", "1")).andExpect(status().isForbidden());
    }

    @Test
    void cadastroComErroNaoGravaNada() throws Exception {
        cadastra(0);
        int antes = organizationService.findAll().size();
        mvc.perform(post("/register").param("organizationName", "Repetida").param("name", "Bia").param("email", email)
                        .param("password", "senha-da-bia").param("points", "1"))
                .andExpect(content().string(containsString("já tem conta")));
        for (String pontos : new String[]{"101", "-1", "muitos"}) {
            mvc.perform(post("/register").param("organizationName", "Errada").param("name", "Bia")
                            .param("email", "x" + email).param("password", "senha-da-bia").param("points", pontos))
                    .andExpect(status().isOk()).andExpect(content().string(containsString("0 a 100")));
        }
        assertEquals(antes, organizationService.findAll().size());
    }

    @Test
    void imagemPropriaETransicaoChegamNaTv() throws Exception {
        Organization org = cadastra(1);
        pointService.approve(pointService.latestFor(org.getId()).orElseThrow().getId(), 1);
        Screen tv = screenService.assignOrganization(screenService.createPending("TV", null).getId(), org.getId());

        assertThrows(IllegalArgumentException.class,
                () -> adService.create(org, "Banner", null, null, AdColor.BLUE, true, null));
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(32, 18, BufferedImage.TYPE_INT_RGB), "png", png);
        UUID banner = adService.create(org, "Banner", null, null, AdColor.BLUE, true, png.toByteArray()).getId();
        assertThrows(IllegalArgumentException.class,
                () -> adService.update(banner, "Banner", null, null, AdColor.BLUE, true, null, true));
        adService.place(banner, tv.getId(), 10);

        mvc.perform(post("/admin/screens/{id}", tv.getId()).with(dono())
                .param("name", "TV da vitrine").param("transition", "ARCHES")).andExpect(status().isFound());
        assertEquals(Transition.ARCHES, screenService.findById(tv.getId()).getTransition());
        mvc.perform(get("/tv/playlist").cookie(new Cookie("screenId", tv.getId().toString())))
                .andExpect(jsonPath("$.transition").value("ad-enter-arches"))
                .andExpect(jsonPath("$.slides[0].fullScreen").value(true));
        for (String url : new String[]{"/admin", "/admin/points", "/admin/ads/" + banner, "/admin/screens/" + tv.getId()}) {
            mvc.perform(get(url).with(dono())).andExpect(status().isOk());
        }
    }
}
