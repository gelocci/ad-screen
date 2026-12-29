package br.com.locci.adscreen.screen;

import br.com.locci.adscreen.activation.service.ActivationSessionService;
import br.com.locci.adscreen.ad.entity.*;
import br.com.locci.adscreen.ad.service.AdDraft;
import br.com.locci.adscreen.ad.service.AdService;
import br.com.locci.adscreen.admin.service.DashboardService;
import br.com.locci.adscreen.admin.service.DashboardService.State;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.service.OrganizationService;
import br.com.locci.adscreen.screen.entity.*;
import br.com.locci.adscreen.screen.service.*;
import br.com.locci.adscreen.user.entity.*;
import br.com.locci.adscreen.user.service.*;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.*;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** O menu TVs: cadastro, horário, identificação, troca do aparelho e exclusão. */
@SpringBootTest
class CadastroTest {

    @Autowired WebApplicationContext context;
    @Autowired OrganizationService organizationService;
    @Autowired AppUserService appUserService;
    @Autowired OrganizationUserService organizationUserService;
    @Autowired ActivationSessionService sessions;
    @Autowired ScreenService screenService;
    @Autowired WallService wallService;
    @Autowired AdService adService;
    @Autowired DashboardService dashboardService;
    @Autowired JdbcTemplate jdbc;

    MockMvc mvc;
    Organization loja;
    RequestPostProcessor dono;

    @BeforeEach
    void loja() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        loja = novaLoja(3);
        dono = usuario(loja, OrganizationUserRole.OWNER);
    }

    private Organization novaLoja(int pontos) {
        String slug = "loja-" + UUID.randomUUID();
        Organization org = Organization.create(slug, slug);
        org.changeScreenLimit(pontos);
        return organizationService.create(org);
    }

    private RequestPostProcessor usuario(Organization org, OrganizationUserRole papel) {
        AppUser u = appUserService.create(AppUser.create("Teste", UUID.randomUUID() + "@teste.example", "!"));
        organizationUserService.linkUserToOrganization(org.getId(), u.getId(), papel);
        return user(u.getEmail()).roles("USER");
    }

    private Screen novaTv(String nome) {
        return screenService.assignOrganization(screenService.createPending(nome, null).getId(), loja.getId());
    }

    private Screen atual(Screen tv) { return screenService.findById(tv.getId()); }

    private ResultActions naTv(Screen tv, String url) throws Exception {
        return mvc.perform(get(url).cookie(new Cookie("screenId", tv.getId().toString())));
    }

    private ResultActions salva(Screen tv, RequestPostProcessor quem, String... campos) throws Exception {
        var pedido = post("/admin/screens/{id}", tv.getId()).with(quem);
        for (int i = 0; i < campos.length; i += 2) pedido.param(campos[i], campos[i + 1]);
        return mvc.perform(pedido);
    }

    private ResultActions confirma(Screen aparelho, RequestPostProcessor quem, String... campos) throws Exception {
        var pedido = post("/pair/confirm").with(quem).param("token", sessions.createPending(aparelho.getId()).getToken());
        for (int i = 0; i < campos.length; i += 2) pedido.param(campos[i], campos[i + 1]);
        return mvc.perform(pedido);
    }

    @Test
    void nomeLugarECidade() throws Exception {
        Screen tv = novaTv("Tela");
        salva(tv, dono, "name", "Balcão", "place", " Atrás do balcão ", "city", "campinas, sp", "address", " Rua A, 1 ", "opensAt", "", "closesAt", "")
                .andExpect(flash().attributeExists("success"));
        assertEquals("Rua A, 1, Campinas, SP", screenService.findById(tv.getId()).getDeparture());
        assertEquals("Atrás do balcão", atual(tv).getPlace());
        assertEquals("Campinas, SP", atual(tv).getCity());
        assertNull(atual(tv).getOpensAt());
        mvc.perform(get("/admin/screens").with(dono)).andExpect(content().string(allOf(
                containsString("Atrás do balcão, Campinas, SP"), containsString("Excluir Balcão"), containsString("Editar Balcão"))));
        mvc.perform(get("/admin/screens/{id}", tv.getId()).with(dono)).andExpect(content().string(containsString("Excluir esta TV")));

        // com um campo errado, nada muda
        salva(tv, dono, "name", "Outro", "city", "Atlântida").andExpect(flash().attribute("error", containsString("cidade")));
        salva(tv, dono, "name", "Outro", "opensAt", "08:00").andExpect(flash().attribute("error", containsString("dois horários")));
        assertEquals("Balcão", atual(tv).getName());

        salva(tv, usuario(loja, OrganizationUserRole.EDITOR), "name", "x").andExpect(status().isForbidden());
        salva(tv, usuario(novaLoja(1), OrganizationUserRole.OWNER), "name", "x").andExpect(status().isForbidden());
        mvc.perform(get("/admin/screens").with(usuario(loja, OrganizationUserRole.VIEWER))).andExpect(status().isOk())
                .andExpect(content().string(allOf(not(containsString("Excluir Balcão")), not(containsString("Identificar")))));
    }

    @Test
    void tvEmPeGuardaOLadoEAvisaOAparelho() throws Exception {
        Screen tv = novaTv("Vitrine");
        naTv(tv, "/tv/playlist").andExpect(jsonPath("$.mount").value("LYING"));
        salva(tv, dono, "name", "Vitrine", "mount", "STANDING_RIGHT").andExpect(flash().attributeExists("success"));
        naTv(tv, "/tv/playlist").andExpect(jsonPath("$.mount").value("STANDING_RIGHT"));
        // a página de editar traz o lado escolhido, e salvar outra coisa não o perde
        mvc.perform(get("/admin/screens/{id}", tv.getId()).with(dono)).andExpect(content().string(containsString("id=\"standing\" value=\"STANDING_RIGHT\"")));
        salva(tv, dono, "name", "Vitrine", "mount", "DE_LADO").andExpect(status().isNotFound());
        assertTrue(atual(tv).isStanding());
    }

    @Test
    void cadaTvTemUmNumeroEOQueSobraEReusado() {
        Screen a = novaTv("A"), b = novaTv("B"), c = novaTv("C");
        assertEquals(List.of(1, 2, 3), List.of(a.getNumber(), b.getNumber(), c.getNumber()));
        screenService.release(b.getId());
        assertNull(atual(b).getNumber());
        assertEquals(2, novaTv("D").getNumber());
        assertEquals(3, atual(c).getNumber());
    }

    @Test
    void identificarMostraNumeroNomeELugar() throws Exception {
        Screen tv = novaTv("Vitrine");
        Screen outra = novaTv("Balcão");
        salva(tv, dono, "name", "Vitrine", "place", "Virada para a rua", "city", "Campinas, SP");
        naTv(tv, "/tv/identity").andExpect(status().isNoContent());

        mvc.perform(post("/admin/screens/{id}/identify", tv.getId()).with(dono)).andExpect(status().isFound());
        naTv(tv, "/tv/identity").andExpect(jsonPath("$.number").value(1)).andExpect(jsonPath("$.name").value("Vitrine"))
                .andExpect(jsonPath("$.place").value("Virada para a rua")).andExpect(jsonPath("$.city").value("Campinas, SP"))
                .andExpect(jsonPath("$.left").value(greaterThan(15_000)));
        naTv(outra, "/tv/identity").andExpect(status().isNoContent());

        mvc.perform(post("/admin/screens/identify").with(usuario(loja, OrganizationUserRole.VIEWER))).andExpect(status().isForbidden());
        mvc.perform(post("/admin/screens/{id}/identify", tv.getId()).with(usuario(novaLoja(1), OrganizationUserRole.OWNER)))
                .andExpect(status().isForbidden());
        mvc.perform(post("/admin/screens/identify").with(dono)).andExpect(flash().attribute("identifying", true));
        naTv(outra, "/tv/identity").andExpect(jsonPath("$.number").value(2));

        jdbc.update("update screen set identify_until = now() - interval '1 second' where id = ?", outra.getId());
        naTv(outra, "/tv/identity").andExpect(status().isNoContent());
    }

    @Test
    void foraDoHorarioNaoEProblema() throws Exception {
        Screen tv = novaTv("Balcão");
        tv.changeHours(LocalTime.of(6, 0), LocalTime.of(20, 0));
        assertTrue(tv.isClosedAt(LocalTime.of(5, 59)));
        assertFalse(tv.isClosedAt(LocalTime.of(6, 0)));
        assertTrue(tv.isClosedAt(LocalTime.of(20, 0)));
        tv.changeHours(LocalTime.of(18, 0), LocalTime.of(2, 0)); // bar que fecha de madrugada
        assertFalse(tv.isClosedAt(LocalTime.of(1, 59)));
        assertTrue(tv.isClosedAt(LocalTime.of(2, 0)));
        assertFalse(tv.isClosedAt(LocalTime.of(23, 0)));

        // um horário que nunca inclui agora
        LocalTime agora = LocalTime.now(ZoneId.of("America/Sao_Paulo"));
        LocalTime abre = agora.plusHours(2).withSecond(0).withNano(0);
        salva(tv, dono, "name", "Balcão", "opensAt", abre.toString().substring(0, 5),
                "closesAt", abre.plusHours(2).toString().substring(0, 5)).andExpect(flash().attributeExists("success"));
        naTv(tv, "/tv/info").andExpect(jsonPath("$.hours.opens").value(abre.toSecondOfDay() / 60));
        var painel = dashboardService.of(organizationService.findById(loja.getId()));
        assertEquals(State.CLOSED, painel.places().getFirst().state());
        assertNull(painel.places().getFirst().problem());
        assertEquals("0 no ar, 1 fora do horário, 2 inativas", painel.counts().getFirst().detail());
        for (String url : new String[]{"/admin", "/admin/screens", "/admin/screens/" + tv.getId()}) {
            mvc.perform(get(url).with(dono)).andExpect(content().string(allOf(containsString("Fora do horário"),
                    not(containsString("está fora do ar")))));
        }
    }

    @Test
    void trocarOAparelhoMantemTudo() throws Exception {
        Screen antiga = novaTv("Vitrine");
        novaTv("B");
        novaTv("C"); // todos os pontos em uso: trocar não precisa de ponto livre
        salva(antiga, dono, "name", "Vitrine", "place", "Rua", "city", "Campinas, SP", "opensAt", "06:00", "closesAt", "20:00");
        Ad pao = adService.create(loja, AdDraft.text("Pão", AdColor.RED));
        adService.place(pao.getId(), antiga.getId(), 12);
        Screen aparelho = screenService.createPending("Tela", null);

        mvc.perform(get("/pair").param("token", sessions.createPending(aparelho.getId()).getToken()).with(dono))
                .andExpect(content().string(containsString("No lugar de Vitrine")));
        confirma(aparelho, usuario(novaLoja(1), OrganizationUserRole.OWNER), "replaces", antiga.getId().toString())
                .andExpect(content().string(containsString("não está mais ativa")));
        assertNull(atual(aparelho).getOrganization());

        confirma(aparelho, dono, "replaces", antiga.getId().toString()).andExpect(content().string(containsString("Pronto!")));
        Screen nova = atual(aparelho);
        assertEquals("Vitrine", nova.getName());
        assertEquals("Rua", nova.getPlace());
        assertEquals(1, nova.getNumber());
        assertEquals(LocalTime.of(6, 0), nova.getOpensAt());
        naTv(nova, "/tv/playlist").andExpect(jsonPath("$.slides[0].title").value("Pão")).andExpect(jsonPath("$.slides[0].seconds").value(12));
        naTv(antiga, "/tv/playlist").andExpect(status().isGone());
        naTv(antiga, "/activate").andExpect(status().isOk());
        assertNull(atual(antiga).getNumber());
    }

    @Test
    void trocarOAparelhoDeUmPainel() throws Exception {
        List<Screen> tvs = List.of(novaTv("A"), novaTv("B"), novaTv("C"));
        adService.place(adService.create(loja, AdDraft.text("Pão", AdColor.RED)).getId(), tvs.getFirst().getId(), 10);
        Wall wall = wallService.create(loja, "Parede", WallShape.ROW, tvs.stream().map(Screen::getId).toList(), null, null);
        wallService.assemble(wall.getId(), List.of(1, 2, 3));
        Screen aparelho = screenService.createPending("Tela", null);
        confirma(aparelho, dono, "replaces", tvs.getFirst().getId().toString()).andExpect(content().string(containsString("Pronto!")));
        assertEquals(aparelho.getId(), wallService.find(wall.getId()).getLeadScreenId());
        naTv(aparelho, "/tv/playlist").andExpect(jsonPath("$.wall.position").value(0));
        naTv(tvs.get(1), "/tv/playlist").andExpect(jsonPath("$.slides[0].title").value("Pão"));
    }

    @Test
    void ativarJaCadastraEOErroNaoPerdeOQueFoiDigitado() throws Exception {
        Screen tv = screenService.createPending("Tela", null);
        confirma(tv, dono, "screenName", "Entrada", "place", "Porta", "city", "Atlântida")
                .andExpect(content().string(allOf(containsString("Não achei essa cidade"), containsString("value=\"Entrada\""),
                        containsString("Ativar esta TV"))));
        assertNull(atual(tv).getOrganization());
        confirma(tv, dono, "screenName", "Entrada", "place", "Porta", "city", "Campinas, SP")
                .andExpect(content().string(containsString("Pronto!")));
        assertEquals("Porta", atual(tv).getPlace());
        // a próxima já vem com a cidade
        Screen outra = screenService.createPending("Tela", null);
        mvc.perform(get("/pair").param("token", sessions.createPending(outra.getId()).getToken()).with(dono))
                .andExpect(content().string(containsString("value=\"Campinas, SP\"")));
    }

    @Test
    void oDonoExcluiATvEOPontoFicaLivre() throws Exception {
        Screen tv = novaTv("Balcão");
        novaTv("B");
        novaTv("C");
        for (RequestPostProcessor quem : List.of(usuario(loja, OrganizationUserRole.EDITOR), usuario(novaLoja(1), OrganizationUserRole.OWNER))) {
            mvc.perform(post("/admin/screens/{id}/delete", tv.getId()).with(quem)).andExpect(status().isForbidden());
        }
        mvc.perform(post("/admin/screens/{id}/delete", tv.getId()).with(dono)).andExpect(redirectedUrl("/admin/screens"))
                .andExpect(flash().attribute("success", containsString("Balcão foi excluída")));
        assertThrows(IllegalArgumentException.class, () -> atual(tv));
        naTv(tv, "/tv/playlist").andExpect(status().isGone());
        assertEquals(1, novaTv("Nova").getNumber());
        mvc.perform(post("/admin/screens/{id}/delete", tv.getId()).with(dono)).andExpect(status().isNotFound());
    }

    @Test
    void osPaineisFicamNoMenuAnuncios() throws Exception {
        // com menos de três TVs livres o botão fica desabilitado
        novaTv("A");
        novaTv("B");
        mvc.perform(get("/admin/ads").with(dono)).andExpect(content().string(allOf(
                containsString("Montar painel"), containsString("pelo menos 3 TVs"), not(containsString("/admin/walls/new")))));
        novaTv("C");
        mvc.perform(get("/admin/ads").with(dono)).andExpect(content().string(allOf(
                containsString("Montar painel"), containsString("/admin/walls/new"), not(containsString("pelo menos 3 TVs")))));
        mvc.perform(get("/admin/screens").with(dono)).andExpect(content().string(not(containsString("Montar painel"))));
    }
}
