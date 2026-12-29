package br.com.locci.adscreen.admin;

import br.com.locci.adscreen.activation.service.ActivationSessionService;
import br.com.locci.adscreen.ad.entity.AdColor;
import br.com.locci.adscreen.ad.service.AdDraft;
import br.com.locci.adscreen.ad.service.AdService;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.service.EstablishmentService;
import br.com.locci.adscreen.organization.service.OrganizationService;
import br.com.locci.adscreen.screen.entity.Screen;
import br.com.locci.adscreen.screen.entity.Transition;
import br.com.locci.adscreen.screen.service.ScreenService;
import br.com.locci.adscreen.user.entity.AppUser;
import br.com.locci.adscreen.user.repository.AppUserRepository;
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

import java.util.UUID;

import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
class ExclusaoTest {

    @Autowired WebApplicationContext context;
    @Autowired EstablishmentService establishmentService;
    @Autowired OrganizationService organizationService;
    @Autowired ScreenService screenService;
    @Autowired ActivationSessionService sessions;
    @Autowired AdService adService;
    @Autowired AppUserRepository users;
    @Autowired JdbcTemplate jdbc;

    MockMvc mvc;
    String donoDosDois;
    String donoDeUm;
    Organization padaria;
    Organization mercado;

    @BeforeEach
    void doisLocais() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        donoDosDois = UUID.randomUUID() + "@teste.example";
        donoDeUm = UUID.randomUUID() + "@teste.example";
        padaria = establishmentService.register("Padaria do Zé", 3, "Zé", donoDosDois).organization();
        mercado = establishmentService.register("Mercado", 3, "Zé", donoDosDois).organization();
    }

    private RequestPostProcessor adscreen() {
        return user("admin@locci.com.br").roles("SUPERADMIN");
    }

    private Screen tvEm(Organization org) {
        return screenService.assignOrganization(screenService.createPending("TV", null).getId(), org.getId());
    }

    private boolean existe(String tabela, UUID id) {
        return jdbc.queryForObject("select count(*) from " + tabela + " where id = ?", Integer.class, id) == 1;
    }

    @Test
    void excluirEstabelecimentoLevaSoOQueEDele() throws Exception {
        Organization soDele = establishmentService.register("Banca", 1, "Lia", donoDeUm).organization();
        Screen tvDele = tvEm(soDele);
        Screen tvDoMercado = tvEm(mercado);
        screenService.configure(tvDoMercado.getId(), "TV", true, Transition.FADE);
        var anuncioDele = adService.create(soDele, AdDraft.text("Jornal", AdColor.YELLOW));
        var foraDeCasa = adService.place(anuncioDele.getId(), tvDoMercado.getId(), 10);
        var anuncioDoMercado = adService.create(mercado, AdDraft.text("Pastel", AdColor.YELLOW));
        String excluir = "/platform/organizations/" + soDele.getId() + "/delete";

        String servicos = "/platform/organizations/" + soDele.getId() + "/services";
        mvc.perform(post(servicos).with(adscreen()).param("roadTraffic", "true")).andExpect(flash().attributeExists("success"));
        mvc.perform(get("/platform/organizations/{id}", soDele.getId()).with(adscreen()))
                .andExpect(content().string(containsString("name=\"roadTraffic\" value=\"true\" checked")));
        mvc.perform(get("/platform/organizations/{id}", soDele.getId()).with(adscreen()))
                .andExpect(content().string(containsString("1 conta de usuário que só existe aqui")));
        mvc.perform(post(excluir).with(user(donoDeUm).roles("USER")).param("typedName", "Banca")).andExpect(status().isForbidden());
        mvc.perform(post(excluir).with(adscreen()).param("typedName", "Outro nome")).andExpect(flash().attributeExists("error"));
        assertTrue(existe("organization", soDele.getId()));

        mvc.perform(post(excluir).with(adscreen()).param("typedName", " banca ")).andExpect(redirectedUrl("/platform/organizations"));
        assertFalse(existe("organization", soDele.getId()));
        assertFalse(existe("screen", tvDele.getId()));
        assertFalse(existe("ad", anuncioDele.getId()));
        assertFalse(existe("ad_placement", foraDeCasa.getId()));
        assertTrue(users.findByEmail(donoDeUm).isEmpty());
        assertTrue(existe("screen", tvDoMercado.getId()));
        assertTrue(existe("ad", anuncioDoMercado.getId()));
        assertTrue(users.existsByEmail("admin@locci.com.br"));
    }

    @Test
    void listaDeUsuariosMostraOsEstabelecimentos() throws Exception {
        users.save(AppUser.create("Sem local", UUID.randomUUID() + "@teste.example", "!"));
        mvc.perform(get("/platform/users").with(adscreen())).andExpect(status().isOk())
                .andExpect(content().string(allOf(
                        containsString("href=\"/platform/organizations/" + padaria.getId() + "\""),
                        containsString("href=\"/platform/organizations/" + mercado.getId() + "\""),
                        containsString("Administra o AdScreen"), containsString("Sem organização"))));
        mvc.perform(get("/admin/users").with(user(donoDosDois).roles("USER"))).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("/platform/"))));
    }

    @Test
    void contaDeOutroEstabelecimentoFica() {
        establishmentService.delete(padaria.getId(), "Padaria do Zé");
        assertTrue(users.existsByEmail(donoDosDois));
        assertTrue(existe("organization", mercado.getId()));
    }

    @Test
    void tvExcluidaRecomecaComQrCode() throws Exception {
        Screen tv = tvEm(padaria);
        String url = "/screens/" + tv.getId() + "/delete";
        AppUser editor = users.save(AppUser.create("Editor", UUID.randomUUID() + "@teste.example", "!"));
        mvc.perform(post("/admin" + url).with(user(editor.getEmail()).roles("USER"))).andExpect(status().isForbidden());
        assertTrue(existe("screen", tv.getId()));
        mvc.perform(post("/platform" + url).with(adscreen())).andExpect(redirectedUrl("/platform/screens"));
        assertFalse(existe("screen", tv.getId()));
        mvc.perform(post("/platform" + url).with(adscreen())).andExpect(flash().attributeExists("error"));

        Cookie antigo = new Cookie("screenId", tv.getId().toString());
        mvc.perform(get("/tv/playlist").cookie(antigo)).andExpect(status().isGone());
        mvc.perform(get("/activate").cookie(antigo)).andExpect(status().isOk()).andExpect(cookie().exists("screenId"));
        mvc.perform(get("/activate/status").param("token", "nao-existe")).andExpect(content().string(containsString("EXPIRED")));
    }

    @Test
    void limpezaSoLevaTvAbandonada() throws Exception {
        Screen abandonada = comSessao("3 hours", "2 hours");
        Screen semSessao = screenService.createPending("TV", null);
        jdbc.update("update screen set created_at = now() - interval '3 hours' where id = ?", semSessao.getId());
        Screen comQrNaTela = comSessao("3 days", "-5 minutes");
        Screen acabouDeAbrir = screenService.createPending("TV", null);
        Screen ativa = tvEm(padaria);
        jdbc.update("update screen set created_at = now() - interval '9 days' where id = ?", ativa.getId());

        mvc.perform(post("/platform/screens/delete-abandoned").with(user(donoDosDois).roles("USER"))).andExpect(status().isForbidden());
        mvc.perform(post("/platform/screens/delete-abandoned").with(adscreen())).andExpect(redirectedUrl("/platform/screens"));
        assertFalse(existe("screen", abandonada.getId()));
        assertFalse(existe("screen", semSessao.getId()));
        assertTrue(existe("screen", comQrNaTela.getId()));
        assertTrue(existe("screen", acabouDeAbrir.getId()));
        assertTrue(existe("screen", ativa.getId()));
    }

    private Screen comSessao(String criadaHa, String venceuHa) {
        Screen tv = screenService.createPending("TV", null);
        sessions.createPending(tv.getId());
        jdbc.update("update screen set created_at = now() - interval '" + criadaHa + "' where id = ?", tv.getId());
        jdbc.update("update activation_session set expires_at = now() - interval '" + venceuHa + "' where screen_id = ?", tv.getId());
        return tv;
    }
}
