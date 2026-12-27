package br.com.locci.adscreen.points;

import br.com.locci.adscreen.ad.entity.AdColor;
import br.com.locci.adscreen.ad.entity.AdFormat;
import br.com.locci.adscreen.ad.service.AdDraft;
import br.com.locci.adscreen.ad.service.AdService;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.service.OrganizationService;
import br.com.locci.adscreen.points.entity.PeriodDiscounts;
import br.com.locci.adscreen.points.entity.PointPricing;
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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.List;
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

    static final PeriodDiscounts PRAZOS = new PeriodDiscounts(0, 5, 10, 15);

    @Autowired WebApplicationContext context;
    @Autowired PointService pointService;
    @Autowired OrganizationService organizationService;
    @Autowired br.com.locci.adscreen.user.repository.AppUserRepository appUserRepository;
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
        pointService.changePricing(5000, 3, 10, PRAZOS);
    }

    @AfterEach
    void devolvePreco() {
        pointService.changePricing(precoAntes.getMonthlyCents(), precoAntes.getDiscountEvery(), precoAntes.getDiscountPercent(), precoAntes.getPeriods());
    }

    private RequestPostProcessor dono() { return user(email).roles("USER"); }
    private RequestPostProcessor adscreen() { return user("admin@locci.com.br").roles("SUPERADMIN"); }

    private Organization cadastra(int pontos) throws Exception {
        mvc.perform(post("/register").param("organizationName", "Pet Shop").param("name", "Bia").param("email", email)
                        .param("password", "senha-da-bia"))
                .andExpect(redirectedUrl("/admin"));
        Organization org = organizationAccessService.findOrganizationsByUserEmail(email).get(0);
        assertEquals(0, liberados(org));
        if (pontos > 0) pointService.contract(org.getId(), email, 0, pontos, 1);
        return org;
    }

    private int liberados(Organization org) {
        return organizationService.findById(org.getId()).getScreenLimit();
    }

    @Test
    void descontoValeParaCadaGrupoCompleto() {
        PointPricing p = pointService.pricing();
        assertEquals(5000, p.priceFor(1, 1).total());
        assertEquals(10000, p.priceFor(2, 1).total());
        assertEquals(13500, p.priceFor(3, 1).total());
        assertEquals(18500, p.priceFor(4, 1).total());
        assertEquals(32000, p.priceFor(7, 1).total());
        // os dois descontos somam: 10% + 15% de R$ 1.800,00
        assertEquals(new PointPricing.Price(180000, 18000, 27000), p.priceFor(3, 12));
        assertEquals(135000, p.priceFor(3, 12).total());
        assertThrows(IllegalArgumentException.class, () -> p.priceFor(1, 2));
        pointService.changePricing(5000, 3, 60, new PeriodDiscounts(50, 0, 0, 0));
        assertEquals(0, pointService.pricing().priceFor(3, 1).total()); // nunca negativo
        pointService.changePricing(null, 3, 10, PRAZOS);
        assertNull(pointService.pricing().priceFor(3, 1));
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
    void pontosValemNaHoraSemNinguemLiberar() throws Exception {
        Organization org = cadastra(3);
        assertEquals(3, liberados(org));
        assertNotNull(screenService.assignOrganization(screenService.createPending("TV", null).getId(), org.getId())
                .getOrganization());

        // mais um ponto: 4 no total
        pointService.contract(org.getId(), email, 3, 1, 1);
        assertEquals(4, liberados(org));
        mvc.perform(get("/admin/points").with(dono())).andExpect(redirectedUrl("/admin/screens"));
        mvc.perform(get("/admin/account").with(dono())).andExpect(content().string(containsString("Vence em ")));
        mvc.perform(get("/platform/points").with(adscreen())).andExpect(content().string(containsString("Pet Shop")));

        mvc.perform(post("/platform/points/pricing").with(dono())
                .param("price", "1").param("discountEvery", "3").param("discountPercent", "0")).andExpect(status().isForbidden());
        assertEquals(4, liberados(org));
    }

    @Test
    void cadaEstabelecimentoPodeTerOSeuPreco() throws Exception {
        Organization org = cadastra(3);
        combina(adscreen(), org, "30,00", "", "").andExpect(redirectedUrl("/platform/organizations/" + org.getId()));
        assertEquals(8100, pointService.pricingFor(org.getId()).priceFor(3, 1).total()); // desconto padrão, preço dele
        assertEquals(13500, pointService.pricing().priceFor(3, 1).total()); // o padrão não muda
        mvc.perform(get("/platform/organizations").with(adscreen()))
                .andExpect(content().string(containsString("(só dele)")));
        mvc.perform(get("/platform/organizations/{id}", org.getId()).with(adscreen()))
                .andExpect(content().string(containsString("R$ 81,00")));

        assertEquals(8550, pointService.contract(org.getId(), 3, 1, 3).getQuotedCents());

        // valor fora do limite não grava, e o dono não muda o próprio preço
        combina(adscreen(), org, "30,00", "1", "");
        combina(adscreen(), org, "0", "", "");
        combina(dono(), org, "1,00", "", "").andExpect(status().isForbidden());
        assertEquals(3000, pointService.pricingFor(org.getId()).getMonthlyCents());
        assertEquals(3, pointService.pricingFor(org.getId()).getDiscountEvery());

        // desconto zero é dele; em branco volta ao padrão
        combina(adscreen(), org, "", "", "0");
        assertEquals(15000, pointService.pricingFor(org.getId()).priceFor(3, 1).total());
        combina(adscreen(), org, "", "", "");
        assertTrue(pointService.ownPricing(org.getId()).isEmpty());

        // o desconto por tempo também pode ser só dele
        mvc.perform(post("/platform/organizations/{id}/pricing", org.getId()).with(adscreen()).param("price", "")
                .param("discountEvery", "").param("discountPercent", "").param("month1", "").param("months3", "").param("months6", "").param("months12", "20"));
        assertEquals(new PeriodDiscounts(0, 5, 10, 20), pointService.pricingFor(org.getId()).getPeriods());
        combina(adscreen(), org, "", "", "");
        assertTrue(pointService.ownPricing(org.getId()).isEmpty());
        assertEquals(13500, pointService.pricingFor(org.getId()).priceFor(3, 1).total());
    }

    @Test
    void aPlataformaMudaATarifaPadrao() throws Exception {
        mvc.perform(post("/platform/points/pricing").with(adscreen()).param("price", "40,00").param("discountEvery", "4").param("discountPercent", "20")
                .param("month1", "0").param("months3", "7").param("months6", "8").param("months12", "9")).andExpect(flash().attributeExists("success"));
        assertEquals(new PeriodDiscounts(0, 7, 8, 9), pointService.pricing().getPeriods());
        mvc.perform(get("/platform/points").with(adscreen())).andExpect(content().string(containsString("4 TVs")))
                .andExpect(content().string(containsString("R$ 1.363,20"))); // 4 TVs por 12 meses, menos 29%
        mvc.perform(post("/platform/points/pricing").with(adscreen()).param("price", "40,00").param("discountEvery", "4").param("discountPercent", "20")
                .param("month1", "0").param("months3", "101").param("months6", "8").param("months12", "9")).andExpect(flash().attributeExists("error"));
        assertEquals(7, pointService.pricing().getPeriods().months3());
    }

    @Test
    void menuMostraQuemEstaLogado() throws Exception {
        cadastra(1);
        mvc.perform(get("/admin/account").with(dono()))
                .andExpect(content().string(containsString("<strong>Bia</strong>")))
                .andExpect(content().string(containsString("title=\"" + email + "\"")));
    }

    private ResultActions combina(RequestPostProcessor quem, Organization org, String preco, String aCada, String desconto) throws Exception {
        return mvc.perform(post("/platform/organizations/{id}/pricing", org.getId()).with(quem)
                .param("price", preco).param("discountEvery", aCada).param("discountPercent", desconto));
    }

    @Test
    void cliqueDuploNaoContrataEmDobro() throws Exception {
        Organization org = cadastra(0);
        var cliques = IntStream.range(0, 6).mapToObj(i -> (Callable<Object>) () -> {
            try {
                return pointService.contract(org.getId(), 0, 2, 1);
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
    void cadastroComErroNaoGravaNada() throws Exception {
        cadastra(0);
        int antes = organizationService.findAll().size();
        mvc.perform(post("/register").param("organizationName", "Repetida").param("name", "Bia").param("email", email)
                        .param("password", "outra-senha"))
                .andExpect(content().string(containsString("já tem conta")));
        mvc.perform(post("/register").param("organizationName", "Errada").param("name", "Bia")
                        .param("email", "x" + email).param("password", "senha-da-bia").param("address", "admin"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("é reservado")));
        assertFalse(appUserRepository.existsByEmail("x" + email));
        assertEquals(antes, organizationService.findAll().size());
    }

    @Test
    void imagemPropriaETransicaoChegamNaTv() throws Exception {
        Organization org = cadastra(1);
        Screen tv = screenService.assignOrganization(screenService.createPending("TV", null).getId(), org.getId());

        assertThrows(IllegalArgumentException.class,
                () -> adService.create(org, AdDraft.image("Banner", AdColor.BLUE, null)));
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(32, 18, BufferedImage.TYPE_INT_RGB), "png", png);
        UUID banner = adService.create(org, AdDraft.image("Banner", AdColor.BLUE, png.toByteArray())).getId();
        assertThrows(IllegalArgumentException.class,
                () -> adService.update(banner,
                        new AdDraft(AdFormat.IMAGE, "Banner", null, null, AdColor.BLUE, null, List.of(), null, true, null, AdDraft.Details.NONE)));
        adService.place(banner, tv.getId(), 10);

        mvc.perform(post("/admin/screens/{id}/ads", tv.getId()).with(dono())
                .param("transition", "ARCHES")).andExpect(status().isFound());
        assertEquals(Transition.ARCHES, screenService.findById(tv.getId()).getTransition());
        mvc.perform(get("/tv/playlist").cookie(new Cookie("screenId", tv.getId().toString())))
                .andExpect(jsonPath("$.slides[0].transition").value("ad-enter-arches"))
                .andExpect(jsonPath("$.slides[0].fullScreen").value(true));
        for (String url : new String[]{"/admin", "/admin/account", "/admin/ads/" + banner, "/admin/screens/" + tv.getId()}) {
            mvc.perform(get(url).with(dono())).andExpect(status().isOk());
        }
    }
}
