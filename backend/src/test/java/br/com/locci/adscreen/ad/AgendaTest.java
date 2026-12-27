package br.com.locci.adscreen.ad;

import br.com.locci.adscreen.ad.entity.Ad;
import br.com.locci.adscreen.ad.entity.AdColor;
import br.com.locci.adscreen.ad.entity.AdFormat;
import br.com.locci.adscreen.ad.service.AdDraft;
import br.com.locci.adscreen.ad.service.AdService;
import br.com.locci.adscreen.agenda.Agenda;
import br.com.locci.adscreen.agenda.AgendaService;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.service.OrganizationService;
import br.com.locci.adscreen.screen.entity.Screen;
import br.com.locci.adscreen.screen.entity.Transition;
import br.com.locci.adscreen.screen.service.ScreenService;
import br.com.locci.adscreen.user.entity.AppUser;
import br.com.locci.adscreen.user.entity.OrganizationUserRole;
import br.com.locci.adscreen.user.service.AppUserService;
import br.com.locci.adscreen.user.service.OrganizationUserService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Aniversariantes da empresa. */
@SpringBootTest
class AgendaTest {

    @Autowired WebApplicationContext context;
    @Autowired OrganizationService organizationService;
    @Autowired AppUserService appUserService;
    @Autowired OrganizationUserService organizationUserService;
    @Autowired ScreenService screenService;
    @Autowired AdService adService;
    @Autowired AgendaService agenda;

    MockMvc mvc;
    Organization empresa;
    RequestPostProcessor dono;

    @BeforeEach
    void empresaComDono() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        empresa = novaEmpresa();
        dono = pessoa(empresa, OrganizationUserRole.OWNER);
    }

    private Organization novaEmpresa() {
        String slug = "empresa-" + UUID.randomUUID();
        Organization org = Organization.create(slug, slug);
        org.changeScreenLimit(5);
        return organizationService.create(org);
    }

    private RequestPostProcessor pessoa(Organization org, OrganizationUserRole role) {
        AppUser u = appUserService.create(AppUser.create("Teste", UUID.randomUUID() + "@teste.example", "!"));
        organizationUserService.linkUserToOrganization(org.getId(), u.getId(), role);
        return user(u.getEmail()).roles("USER");
    }

    private Screen novaTv(Organization org) {
        return screenService.assignOrganization(screenService.createPending("TV", null).getId(), org.getId());
    }

    private Ad anuncio(AdFormat formato) {
        return adService.create(empresa, rascunho(formato));
    }

    private static AdDraft rascunho(AdFormat formato) {
        return new AdDraft(formato, "Anúncio", null, null, AdColor.PURPLE, null, List.of(), null, false, null, AdDraft.Details.NONE);
    }

    private List<String> nomes(LocalDate hoje) {
        return agenda.week(empresa.getId(), hoje).week().stream().map(Agenda.Person::name).toList();
    }

    @Test
    void semanaVaiDeSegundaADomingo() {
        assertEquals(5, agenda.addBirthdays(empresa.getId(),
                "Domingo Antes 10/01\nMarina Alves\t11/1/1990\tFinanceiro\n\nCaio, 12/01\nRafael 17/01 - Logística\nDepois 18/01"));
        LocalDate terca = LocalDate.of(2027, 1, 12);
        assertEquals(List.of("Marina Alves", "Caio", "Rafael"), nomes(terca));
        Agenda.Person caio = agenda.week(empresa.getId(), terca).week().get(1);
        assertEquals("Hoje", caio.weekday());
        assertTrue(caio.today());
        assertEquals("Financeiro", agenda.birthdaysOf(empresa.getId()).get(1).getNote());
        assertEquals(0, agenda.addBirthdays(empresa.getId(), "caio 12/01"), "quem já está na lista não se repete");
    }

    @Test
    void viradaDoAnoEVinteENoveDeFevereiro() {
        agenda.addBirthdays(empresa.getId(), "Ana 31/12\nBia 01/01\nLia 29/02");
        assertEquals(List.of("Ana", "Bia"), nomes(LocalDate.of(2026, 12, 30)));
        assertEquals(28, agenda.week(empresa.getId(), LocalDate.of(2027, 2, 28)).week().getFirst().day());
        assertEquals(29, agenda.week(empresa.getId(), LocalDate.of(2028, 2, 29)).week().getFirst().day());
    }

    @Test
    void linhaErradaNaoGuardaNinguem() throws Exception {
        for (String errada : new String[]{"Sem data", "Ana 31/02", "Ana 1/13", "x".repeat(41) + " 01/01"}) {
            mvc.perform(post("/admin/birthdays").with(dono).param("organizationId", empresa.getId().toString())
                    .param("people", "Boa 01/01\n" + errada)).andExpect(flash().attributeExists("error", "typedPeople"));
        }
        assertTrue(agenda.birthdaysOf(empresa.getId()).isEmpty());
    }

    @Test
    void vaiParaATvESoParaAsDaEmpresa() throws Exception {
        LocalDate hoje = LocalDate.now(ZoneId.of("America/Sao_Paulo"));
        agenda.addBirthdays(empresa.getId(), "Caio Lima " + hoje.getDayOfMonth() + "/" + hoje.getMonthValue());
        Screen tv = novaTv(empresa);
        Ad aniversariantes = anuncio(AdFormat.BIRTHDAYS);
        adService.place(aniversariantes.getId(), tv.getId(), 10);
        mvc.perform(get("/tv/playlist").cookie(new Cookie("screenId", tv.getId().toString())))
                .andExpect(jsonPath("$.slides[0].agenda.week[0].firstName").value("Caio"))
                .andExpect(jsonPath("$.slides[0].agenda.week[0].initials").value("CL"));

        Screen deFora = novaTv(novaEmpresa());
        screenService.configure(deFora.getId(), "TV", true, Transition.FADE);
        assertThrows(IllegalArgumentException.class, () -> adService.place(aniversariantes.getId(), deFora.getId(), 10));
        assertTrue(adService.screensAvailableFor(aniversariantes).stream().noneMatch(s -> s.getId().equals(deFora.getId())));
        Ad texto = anuncio(AdFormat.TEXT);
        adService.place(texto.getId(), deFora.getId(), 10);
        assertThrows(IllegalArgumentException.class, () -> adService.update(texto.getId(), rascunho(AdFormat.BIRTHDAYS)));
    }

    @Test
    void ficaDentroDeAnunciosEForaDoMenu() throws Exception {
        String noMenu = "Aniversariantes</a>";
        mvc.perform(get("/admin/ads").with(dono)).andExpect(content().string(not(containsString(noMenu))));
        mvc.perform(get("/admin/birthdays").with(dono))
                .andExpect(content().string(not(containsString(noMenu))))
                .andExpect(content().string(containsString("/admin/ads/new#any-birthdays")));

        Ad aniversariantes = anuncio(AdFormat.BIRTHDAYS);
        mvc.perform(get("/admin/ads/{id}", aniversariantes.getId()).with(dono))
                .andExpect(content().string(containsString("/admin/birthdays?organizationId=" + empresa.getId())));
        mvc.perform(get("/admin/birthdays").with(dono))
                .andExpect(content().string(not(containsString("#any-birthdays"))));
    }

    @Test
    void avisoApareceNoPainelDaPlataforma() throws Exception {
        RequestPostProcessor admin = user("admin@locci.com.br").roles("SUPERADMIN");
        String pagina = "/platform/birthdays?organizationId=" + empresa.getId();
        MockHttpSession sessao = (MockHttpSession) mvc.perform(post("/platform/birthdays").with(admin)
                        .param("organizationId", empresa.getId().toString()).param("people", "Ana 31/02"))
                .andExpect(flash().attributeExists("error")).andReturn().getRequest().getSession();
        mvc.perform(get(pagina).with(admin).session(sessao))
                .andExpect(content().string(containsString("Esse dia não existe")))
                .andExpect(content().string(containsString("Ana 31/02</textarea>")));
    }

    @Test
    void soQuemEditaMexeESoNaPropriaEmpresa() throws Exception {
        agenda.addBirthdays(empresa.getId(), "Caio 12/01");
        UUID caio = agenda.birthdaysOf(empresa.getId()).getFirst().getId();
        for (RequestPostProcessor outro : List.of(pessoa(novaEmpresa(), OrganizationUserRole.OWNER),
                pessoa(empresa, OrganizationUserRole.VIEWER))) {
            mvc.perform(post("/admin/birthdays/{id}/delete", caio).with(outro)).andExpect(status().isForbidden());
            mvc.perform(post("/admin/birthdays").with(outro).param("organizationId", empresa.getId().toString())
                    .param("people", "Ana 01/01")).andExpect(status().isForbidden());
        }
        mvc.perform(get("/admin/birthdays").with(pessoa(novaEmpresa(), OrganizationUserRole.OWNER))
                .param("organizationId", empresa.getId().toString())).andExpect(content().string(not(containsString("Caio"))));

        mvc.perform(get("/admin/birthdays").with(dono)).andExpect(content().string(containsString("12/01")));
        mvc.perform(get("/platform/birthdays").with(user("admin@locci.com.br").roles("SUPERADMIN"))
                .param("organizationId", empresa.getId().toString())).andExpect(content().string(containsString("Caio")));
        mvc.perform(get("/admin/ads/new").with(dono)).andExpect(status().isOk());
        mvc.perform(post("/admin/birthdays/{id}/delete", caio).with(dono)).andExpect(flash().attributeExists("success"));
        assertTrue(agenda.birthdaysOf(empresa.getId()).isEmpty());
    }
}
