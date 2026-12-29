package br.com.locci.adscreen.admin;

import br.com.locci.adscreen.ad.entity.*;
import br.com.locci.adscreen.ad.service.AdDraft;
import br.com.locci.adscreen.ad.service.AdService;
import br.com.locci.adscreen.admin.service.DashboardService;
import br.com.locci.adscreen.admin.service.DashboardService.*;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.service.OrganizationService;
import br.com.locci.adscreen.screen.entity.*;
import br.com.locci.adscreen.screen.service.ScreenService;
import br.com.locci.adscreen.screen.service.WallService;
import br.com.locci.adscreen.user.entity.AppUser;
import br.com.locci.adscreen.user.entity.OrganizationUserRole;
import br.com.locci.adscreen.user.service.AppUserService;
import br.com.locci.adscreen.user.service.OrganizationUserService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** O que o estabelecimento vê ao entrar no painel. */
@SpringBootTest
class DashboardTest {

    @Autowired WebApplicationContext context;
    @Autowired OrganizationService organizationService;
    @Autowired AppUserService appUserService;
    @Autowired OrganizationUserService organizationUserService;
    @Autowired ScreenService screenService;
    @Autowired WallService wallService;
    @Autowired AdService adService;
    @Autowired DashboardService dashboardService;
    @Autowired JdbcTemplate jdbc;

    MockMvc mvc;
    Organization loja;
    RequestPostProcessor dono;

    @BeforeEach
    void lojaVazia() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        loja = novaLoja();
        dono = usuario(OrganizationUserRole.OWNER);
    }

    private Organization novaLoja() {
        String slug = "loja-" + UUID.randomUUID();
        Organization org = Organization.create(slug, slug);
        org.changeScreenLimit(5);
        return organizationService.create(org);
    }

    private RequestPostProcessor usuario(OrganizationUserRole papel) {
        AppUser u = appUserService.create(AppUser.create("Teste", UUID.randomUUID() + "@teste.example", "!"));
        organizationUserService.linkUserToOrganization(loja.getId(), u.getId(), papel);
        return user(u.getEmail()).roles("USER");
    }

    private Screen novaTv(String nome) {
        return screenService.assignOrganization(screenService.createPending(nome, null).getId(), loja.getId());
    }

    private Ad anuncio(String titulo, Screen... tvs) {
        return adService.create(loja, AdDraft.text(titulo, AdColor.RED), IntStream.range(0, tvs.length)
                .mapToObj(i -> tvs[i].getId()).toList(), 10);
    }

    private void avisa(Screen tv, Ad ad, int esperado) throws Exception {
        mvc.perform(post("/tv/signal" + (ad == null ? "" : "?ad=" + ad.getId()))
                .cookie(new Cookie("screenId", tv.getId().toString()))).andExpect(status().is(esperado));
    }

    private void calada(Screen tv, String tempo) {
        jdbc.update("update screen_signal set seen_at = now() - cast(? as interval) where screen_id = ?", tempo, tv.getId());
    }

    private Dashboard dashboard() {
        return dashboardService.of(organizationService.findById(loja.getId()));
    }

    private Place lugar(String nome) {
        return dashboard().places().stream().filter(p -> p.name().equals(nome)).findFirst().orElseThrow();
    }

    @Test
    void contaNovaMostraAsMesmasSecoes() throws Exception {
        mvc.perform(get("/admin").with(dono)).andExpect(content().string(allOf(containsString("5 TVs estão inativas"),
                containsString("Ativar a TV 5"), not(containsString("Você ainda não tem TV")))));
        jdbc.update("update organization set screen_limit = 0 where id = ?", loja.getId());
        mvc.perform(get("/admin").with(dono)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Precisa de você")))
                .andExpect(content().string(containsString("Você ainda não tem TV")))
                .andExpect(content().string(containsString("Você ainda não tem anúncio")))
                .andExpect(content().string(containsString("Nenhuma TV ativa")))
                .andExpect(content().string(containsString("Você só paga quando ativar")))
                .andExpect(content().string(containsString("Nenhum anúncio acaba nos próximos 7 dias.")));
        mvc.perform(get("/admin").with(usuario(OrganizationUserRole.VIEWER))).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("/admin/screens/new"))))
                .andExpect(content().string(not(containsString("/admin/ads/new"))));
    }

    @Test
    void mostraOQueCadaTvDisseQueEstaNaTela() throws Exception {
        Screen balcao = novaTv("Balcão");
        Screen caixa = novaTv("Caixa");
        novaTv("Entrada");
        Ad pao = anuncio("Pão", balcao, caixa);
        Ad cafe = anuncio("Café", balcao);
        assertEquals("Ainda sem sinal", lugar("Balcão").problem());

        avisa(balcao, pao, 204);
        assertEquals(State.ON, lugar("Balcão").state());
        assertEquals("Pão", lugar("Balcão").ad().getTitle());
        assertEquals("A seguir: Café", lugar("Balcão").next());
        avisa(balcao, cafe, 204);
        assertEquals("A seguir: Pão", lugar("Balcão").next());

        // anúncio que não é desta TV não aparece no painel
        avisa(caixa, cafe, 204);
        assertNull(lugar("Caixa").ad());
        calada(caixa, "3 days");
        assertEquals(State.OFF, lugar("Caixa").state());
        assertTrue(lugar("Caixa").problem().matches("Sem sinal desde \\d\\d/\\d\\d, às? \\d+h\\d*"), lugar("Caixa").problem());
        assertEquals("1 no ar, 2 com problema, 2 inativas", dashboard().counts().getFirst().detail());
        mvc.perform(get("/admin").with(dono)).andExpect(status().isOk())
                .andExpect(content().string(containsString("A TV Caixa está fora do ar")));

        // ao mudar de dono, a TV recomeça sem histórico
        screenService.release(caixa.getId());
        avisa(caixa, null, 410);
        screenService.assignOrganization(caixa.getId(), loja.getId());
        assertEquals("Ainda sem sinal", lugar("Caixa").problem());
        screenService.delete(caixa.getId());
    }

    @Test
    void tvLigadaSemAnuncio() throws Exception {
        Screen tv = novaTv("Balcão");
        avisa(tv, null, 204);
        assertEquals(State.EMPTY, lugar("Balcão").state());
        // sem nenhum anúncio criado, um aviso só basta
        mvc.perform(get("/admin").with(dono)).andExpect(content().string(not(containsString("A TV Balcão está sem anúncio"))));
        anuncio("Guardado");
        mvc.perform(get("/admin").with(dono)).andExpect(content().string(containsString("A TV Balcão está sem anúncio")));
        mvc.perform(post("/tv/signal")).andExpect(status().isGone());
    }

    @Test
    void painelContaComoUmLugar() throws Exception {
        List<Screen> tvs = List.of(novaTv("A"), novaTv("B"), novaTv("C"));
        Ad pao = anuncio("Pão", tvs.getFirst());
        Wall wall = wallService.create(loja, "Parede", WallShape.ROW, tvs.stream().map(Screen::getId).toList(), null, null);
        for (Screen tv : tvs) avisa(tv, null, 204);
        assertEquals(State.ASSEMBLING, lugar("Parede").state());
        wallService.assemble(wall.getId(), List.of(1, 2, 3));
        for (Screen tv : tvs) avisa(tv, pao, 204);
        assertEquals(1, dashboard().places().size());
        assertEquals("3 no ar, 2 inativas", dashboard().counts().getFirst().detail());

        calada(tvs.get(1), "10 minutes");
        assertEquals("1 das 3 TVs está sem sinal", lugar("Parede").problem());
        assertEquals("Pão", lugar("Parede").ad().getTitle());
        assertEquals("2 no ar, 1 com problema, 2 inativas", dashboard().counts().getFirst().detail());
        mvc.perform(get("/admin").with(dono)).andExpect(content().string(containsString("O painel Parede está incompleto")));
    }

    @Test
    void ofertasQueAcabamLogo() throws Exception {
        LocalDateTime agora = LocalDateTime.now(ZoneId.of("America/Sao_Paulo"));
        oferta("Depois", agora.toLocalDate().plusDays(1).atTime(18, 0));
        oferta("Longe", agora.plusDays(20));
        assertEquals(1, dashboard().ending().size());
        assertEquals("Acaba amanhã, às 18h", dashboard().ending().getFirst().when());
        mvc.perform(get("/admin").with(dono)).andExpect(content().string(containsString("Oferta relâmpago. Acaba amanhã, às 18h.")));
    }

    private void oferta(String titulo, LocalDateTime fim) {
        adService.create(loja, new AdDraft(AdFormat.FLASH, titulo, null, null, AdColor.RED, "9,90", List.of(), null, false, null,
                new AdDraft.Details("12,90", fim, null, null, List.of(), null)));
    }
}
