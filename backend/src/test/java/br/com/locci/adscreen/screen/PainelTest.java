package br.com.locci.adscreen.screen;

import br.com.locci.adscreen.ad.entity.Ad;
import br.com.locci.adscreen.ad.entity.AdColor;
import br.com.locci.adscreen.ad.service.AdDraft;
import br.com.locci.adscreen.ad.service.AdService;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.service.EstablishmentService;
import br.com.locci.adscreen.organization.service.OrganizationService;
import br.com.locci.adscreen.screen.entity.Screen;
import br.com.locci.adscreen.screen.entity.Wall;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Várias TVs passando juntas a programação de uma delas. */
@SpringBootTest
class PainelTest {

    @Autowired WebApplicationContext context;
    @Autowired OrganizationService organizationService;
    @Autowired EstablishmentService establishmentService;
    @Autowired AppUserService appUserService;
    @Autowired OrganizationUserService organizationUserService;
    @Autowired ScreenService screenService;
    @Autowired WallService wallService;
    @Autowired AdService adService;

    MockMvc mvc;
    Organization loja;
    RequestPostProcessor dono;
    List<Screen> tvs;

    @BeforeEach
    void lojaComSeisTvs() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        loja = novaLoja();
        dono = usuario(loja, OrganizationUserRole.OWNER);
        tvs = new ArrayList<>();
        for (int i = 1; i <= 6; i++) {
            tvs.add(novaTv(loja, "TV " + i));
        }
    }

    private Organization novaLoja() {
        String slug = "loja-" + UUID.randomUUID();
        Organization org = Organization.create(slug, slug);
        org.changeScreenLimit(7);
        return organizationService.create(org);
    }

    private Screen novaTv(Organization org, String nome) {
        return screenService.assignOrganization(screenService.createPending(nome, null).getId(), org.getId());
    }

    private RequestPostProcessor usuario(Organization org, OrganizationUserRole papel) {
        AppUser u = appUserService.create(AppUser.create("Teste", UUID.randomUUID() + "@teste.example", "!"));
        organizationUserService.linkUserToOrganization(org.getId(), u.getId(), papel);
        return user(u.getEmail()).roles("USER");
    }

    private ResultActions cria(String formato, List<Screen> escolhidas, RequestPostProcessor quem) throws Exception {
        var pedido = post("/admin/walls").with(quem).param("organizationId", loja.getId().toString())
                .param("name", "Entrada").param("shape", formato);
        escolhidas.forEach(tv -> pedido.param("screens", tv.getId().toString()));
        return mvc.perform(pedido);
    }

    private Wall painel(String formato, int quantas) throws Exception {
        cria(formato, tvs.subList(0, quantas), dono).andExpect(status().is3xxRedirection());
        return wallService.findByOrganization(loja.getId()).getFirst();
    }

    private void monta(Wall wall, String... numeros) throws Exception {
        mvc.perform(post("/admin/walls/{id}/assemble", wall.getId()).with(dono).param("numbers", numeros))
                .andExpect(flash().attributeExists("success"));
    }

    private ResultActions naTv(Screen tv, String endereco) throws Exception {
        return mvc.perform(get(endereco).cookie(new Cookie("screenId", tv.getId().toString())));
    }

    @Test
    void asTvsMostramONumeroEDepoisPassamJuntas() throws Exception {
        Ad pao = adService.create(loja, AdDraft.text("Pão de queijo", AdColor.RED));
        Ad cafe = adService.create(loja, AdDraft.text("Café", AdColor.BLUE));
        adService.place(pao.getId(), tvs.get(0).getId(), 10);
        adService.place(cafe.getId(), tvs.get(2).getId(), 10);
        Wall wall = painel("SIX", 6);

        naTv(tvs.get(2), "/tv/playlist").andExpect(jsonPath("$.wall.number").value(3));
        mvc.perform(get("/admin/walls/{id}", wall.getId()).with(dono)).andExpect(content().string(containsString("Diga onde está")));
        mvc.perform(post("/admin/walls/{id}/assemble", wall.getId()).with(dono).param("numbers", "1", "2", "3", "4", "5", "5"))
                .andExpect(flash().attribute("error", containsString("todos os números")));
        monta(wall, "3", "1", "2", "6", "5", "4");

        naTv(tvs.get(2), "/tv/playlist").andExpect(jsonPath("$.wall.number").isEmpty())
                .andExpect(jsonPath("$.wall.position").value(0)).andExpect(jsonPath("$.wall.columns").value(3))
                .andExpect(jsonPath("$.slides.length()").value(1))
                .andExpect(jsonPath("$.slides[0].title").value("Pão de queijo"));
        naTv(tvs.get(3), "/tv/playlist").andExpect(jsonPath("$.wall.position").value(5));
        naTv(tvs.get(3), "/tv/time").andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.matchesPattern("\\d{13}")));
        mvc.perform(get("/admin/walls/{id}", wall.getId()).with(dono)).andExpect(content().string(containsString("Como fica na parede")));
        mvc.perform(get("/admin/screens").with(dono)).andExpect(content().string(containsString("no painel Entrada")));
        mvc.perform(get("/admin/screens/{id}/ads", tvs.get(2).getId()).with(dono))
                .andExpect(content().string(containsString("programação do painel")));

        // anúncio novo entra pelo painel, e não por uma TV dele
        assertThrows(IllegalArgumentException.class, () -> adService.place(pao.getId(), tvs.get(3).getId(), 10));
        assertEquals(List.of("Entrada"), adService.screensAvailableFor(cafe).stream()
                .filter(s -> s.getOrganization().getId().equals(loja.getId())).map(Screen::getPlaceName).toList());

        mvc.perform(post("/admin/walls/{id}/delete", wall.getId()).with(dono)).andExpect(flash().attributeExists("success"));
        naTv(tvs.get(2), "/tv/playlist").andExpect(jsonPath("$.wall").isEmpty())
                .andExpect(jsonPath("$.slides[0].title").value("Café"));
    }

    @Test
    void soQuemRespondePeloLocalMontaECadaTvFicaEmUmPainelSo() throws Exception {
        cria("ROW", tvs.subList(0, 3), usuario(loja, OrganizationUserRole.EDITOR)).andExpect(status().isForbidden());
        cria("ROW", tvs.subList(0, 3), usuario(novaLoja(), OrganizationUserRole.OWNER)).andExpect(status().isForbidden());
        cria("ROW", tvs.subList(0, 2), dono).andExpect(flash().attribute("error", containsString("Marque 3 TVs")));
        cria("ROW", List.of(tvs.get(0), tvs.get(1), novaTv(novaLoja(), "Alheia")), dono)
                .andExpect(flash().attribute("error", containsString("não está livre")));
        cria("MIXED", tvs, dono).andExpect(flash().attribute("error", containsString("recado")));

        Wall wall = painel("ROW", 3);
        cria("ROW", tvs.subList(2, 5), dono).andExpect(flash().attribute("error", containsString("não está livre")));
        mvc.perform(post("/admin/walls/{id}/delete", wall.getId()).with(usuario(novaLoja(), OrganizationUserRole.OWNER)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/admin/walls/new").with(dono)).andExpect(status().isOk());
    }

    @Test
    void tirarUmaTvDesfazOPainel() throws Exception {
        painel("ROW", 3);
        screenService.release(tvs.get(1).getId());
        assertTrue(wallService.findByOrganization(loja.getId()).isEmpty());
        assertNull(screenService.findById(tvs.get(0).getId()).getWall());

        tvs.set(1, novaTv(loja, "TV nova"));
        painel("ROW", 3);
        screenService.delete(tvs.get(0).getId()); // a que manda na programação
        assertTrue(wallService.findByOrganization(loja.getId()).isEmpty());
        assertNull(screenService.findById(tvs.get(1).getId()).getWall());

        tvs.set(0, novaTv(loja, "Outra"));
        painel("ROW", 3);
        establishmentService.delete(loja.getId(), loja.getName());
        assertThrows(IllegalArgumentException.class, () -> screenService.findById(tvs.get(0).getId()));
    }

    @Test
    void configurarEMudarAOrdem() throws Exception {
        Wall wall = painel("ROW", 3);
        monta(wall, "1", "2", "3");
        mvc.perform(post("/admin/walls/{id}", wall.getId()).with(dono).param("name", "Balcão").param("gap", "5"))
                .andExpect(flash().attributeExists("success"));
        naTv(tvs.get(0), "/tv/playlist").andExpect(jsonPath("$.wall.gap").value(5));
        naTv(tvs.get(0), "/tv/info").andExpect(jsonPath("$.footer").isEmpty()).andExpect(jsonPath("$.column").isEmpty());
        mvc.perform(post("/admin/walls/{id}/reassemble", wall.getId()).with(dono));
        naTv(tvs.get(0), "/tv/playlist").andExpect(jsonPath("$.wall.number").value(1));
    }
}
