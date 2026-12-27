package br.com.locci.adscreen.admin;

import br.com.locci.adscreen.activation.service.ActivationSessionService;
import br.com.locci.adscreen.ad.entity.AdColor;
import br.com.locci.adscreen.ad.service.AdDraft;
import br.com.locci.adscreen.ad.service.AdService;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.service.EstablishmentService;
import br.com.locci.adscreen.organization.service.OrganizationService;
import br.com.locci.adscreen.screen.entity.Screen;
import br.com.locci.adscreen.screen.service.ScreenService;
import br.com.locci.adscreen.user.entity.AppUser;
import br.com.locci.adscreen.user.entity.OrganizationUserRole;
import br.com.locci.adscreen.user.service.AppUserService;
import br.com.locci.adscreen.user.service.InviteService;
import br.com.locci.adscreen.user.service.OrganizationUserService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
class DoisPapeisTest {

    @Autowired WebApplicationContext context;
    @Autowired EstablishmentService establishmentService;
    @Autowired OrganizationService organizationService;
    @Autowired OrganizationUserService organizationUserService;
    @Autowired AppUserService appUserService;
    @Autowired InviteService inviteService;
    @Autowired ScreenService screenService;
    @Autowired ActivationSessionService activationSessionService;
    @Autowired AdService adService;
    @Autowired JdbcTemplate jdbc;

    MockMvc mvc;
    String email;
    EstablishmentService.Registration mercado;

    @BeforeEach
    void mercadoComDuasTvs() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        email = UUID.randomUUID() + "@teste.example";
        mercado = establishmentService.register("Mercadinho São José", 2, "José", email);
    }

    private RequestPostProcessor dono() {
        return user(email).roles("USER");
    }

    private RequestPostProcessor adscreen() {
        return user("admin@locci.com.br").roles("SUPERADMIN");
    }

    private Screen ativa(RequestPostProcessor quem, String esperado) throws Exception {
        Screen tv = screenService.createPending("Tela", null);
        String token = activationSessionService.createPending(tv.getId()).getToken();
        mvc.perform(post("/pair/confirm").with(quem).param("token", token).param("screenName", "TV do caixa"))
                .andExpect(content().string(containsString(esperado)));
        return screenService.findById(tv.getId());
    }

    private int login(String senha) throws Exception {
        return mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + senha + "\"}"))
                .andReturn().getResponse().getStatus();
    }

    @Test
    void donoAtivaAteOLimiteHabilitado() throws Exception {
        Screen primeira = ativa(dono(), "Pronto!");
        assertEquals("TV do caixa", primeira.getName());
        ativa(dono(), "Pronto!");
        assertNull(ativa(dono(), "já estão em uso").getOrganization());

        mvc.perform(post("/platform/organizations/{id}", mercado.organization().getId()).with(adscreen())
                .param("name", "Mercadinho São José").param("screenLimit", "3")).andExpect(status().isFound());
        assertNotNull(ativa(dono(), "Pronto!").getOrganization());
    }

    @Test
    void desativarLiberaAVagaEVoltaParaOQrCode() throws Exception {
        Screen tv = ativa(dono(), "Pronto!");
        ativa(dono(), "Pronto!");
        adService.place(adService.create(mercado.organization(), AdDraft.text("Oferta", AdColor.RED)).getId(),
                tv.getId(), 10);
        mvc.perform(post("/admin/screens/{id}/release", tv.getId()).with(dono())).andExpect(status().isFound());
        mvc.perform(get("/tv/playlist").cookie(new Cookie("screenId", tv.getId().toString())))
                .andExpect(status().isGone());
        mvc.perform(get("/activate").cookie(new Cookie("screenId", tv.getId().toString())))
                .andExpect(status().isOk());
        assertTrue(adService.playlistForManagement(tv.getId()).isEmpty());
        ativa(dono(), "Pronto!");
    }

    @Test
    void naoDiminuiAbaixoDoQueEstaAtivo() throws Exception {
        ativa(dono(), "Pronto!");
        UUID id = mercado.organization().getId();
        assertThrows(IllegalArgumentException.class, () -> establishmentService.update(id, "Mercadinho", 0));
        assertEquals(2, organizationService.findById(id).getScreenLimit());
    }

    @Test
    void ativacoesAoMesmoTempoNaoPassamDoLimite() throws Exception {
        List<Callable<Boolean>> tentativas = java.util.stream.IntStream.range(0, 8).mapToObj(i -> {
            UUID tv = screenService.createPending("Tela", null).getId();
            return (Callable<Boolean>) () -> {
                try {
                    screenService.assignOrganization(tv, mercado.organization().getId());
                    return true;
                } catch (IllegalArgumentException e) {
                    return false;
                }
            };
        }).toList();
        try (var pool = Executors.newFixedThreadPool(8)) {
            for (var f : pool.invokeAll(tentativas)) f.get();
        }
        assertEquals(2, screenService.findByOrganizationId(mercado.organization().getId()).size());
    }

    @Test
    void soODonoOuAdminDoLocalAtiva() throws Exception {
        AppUser leitor = appUserService.create(AppUser.create("Leitor", UUID.randomUUID() + "@teste.example", "!"));
        organizationUserService.linkUserToOrganization(
                mercado.organization().getId(), leitor.getId(), OrganizationUserRole.VIEWER);
        Screen tv = ativa(user(leitor.getEmail()).roles("USER"), "conta de quem cuida das TVs");
        assertNull(tv.getOrganization());
    }

    @Test
    void estabelecimentosSaoSoDoAdscreen() throws Exception {
        UUID id = mercado.organization().getId();
        UUID donoId = appUserService.findByEmail(email).getId();
        mvc.perform(get("/platform/organizations").with(dono())).andExpect(status().isForbidden());
        mvc.perform(get("/platform/organizations/{id}", id).with(dono())).andExpect(status().isForbidden());
        mvc.perform(post("/platform/organizations/{id}", id).with(dono()).param("name", "x").param("screenLimit", "99"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/platform/organizations/{id}/owners/{u}/invite", id, donoId).with(dono()))
                .andExpect(status().isForbidden());
        for (String url : new String[]{"/platform/organizations", "/platform/organizations/new", "/platform/organizations/" + id}) {
            mvc.perform(get(url).with(adscreen())).andExpect(status().isOk());
        }
        mvc.perform(get("/admin").with(dono())).andExpect(status().isOk())
                .andExpect(content().string(containsString("/admin/screens/new")));
        // TV de outro local
        Screen tv = ativa(dono(), "Pronto!");
        String outro = UUID.randomUUID() + "@teste.example";
        establishmentService.register("Outro", 1, "Ana", outro);
        mvc.perform(post("/admin/screens/{id}/release", tv.getId()).with(user(outro).roles("USER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void donoCriaASenhaPeloLinkUmaVezSo() throws Exception {
        String token = mercado.inviteToken().orElseThrow();
        assertEquals(401, login("!"));
        mvc.perform(get("/invite").param("token", token)).andExpect(content().string(containsString("José")));
        mvc.perform(post("/invite").param("token", token).param("password", "curta"))
                .andExpect(content().string(containsString("pelo menos 8")));
        mvc.perform(post("/invite").param("token", token).param("password", "senha-do-jose"))
                .andExpect(redirectedUrl("/login?password=created"));
        assertEquals(200, login("senha-do-jose"));
        assertThrows(IllegalArgumentException.class, () -> inviteService.accept(token, "outra-senha-1"));
        assertEquals(200, login("senha-do-jose"));
    }

    @Test
    void linkVencidoOuTrocadoNaoVale() {
        String antigo = mercado.inviteToken().orElseThrow();
        String novo = inviteService.createFor(appUserService.findByEmail(email).getId());
        assertTrue(inviteService.find(antigo).isEmpty());
        assertTrue(inviteService.find(novo).isPresent());
        jdbc.update("update app_user set invite_expires_at = now() - interval '1 minute' where email = ?", email);
        assertTrue(inviteService.find(novo).isEmpty());
        assertThrows(IllegalArgumentException.class,
                () -> inviteService.createFor(appUserService.findByEmail("admin@locci.com.br").getId()));
    }

    @Test
    void mesmoDonoEmDoisLocaisEErroNaoDeixaCadastroPelaMetade() {
        inviteService.accept(mercado.inviteToken().orElseThrow(), "senha-do-jose");
        var segundo = establishmentService.register("Mercadinho São José", 1, "José", email.toUpperCase());
        assertTrue(segundo.inviteToken().isEmpty());
        assertNotEquals(mercado.organization().getSlug(), segundo.organization().getSlug());

        String nome = "Farmácia " + UUID.randomUUID();
        assertThrows(IllegalArgumentException.class, () -> establishmentService.register(nome, 1, "Eu", "admin@locci.com.br"));
        assertThrows(IllegalArgumentException.class, () -> establishmentService.register(nome, -1, "Ana", "ana@teste.example"));
        assertTrue(organizationService.findAll().stream().noneMatch(o -> o.getName().equals(nome)));
    }

    @Test
    void plataformaEClientesTemEnderecosSeparados() throws Exception {
        mvc.perform(get("/platform")).andExpect(redirectedUrl("/platform/login?redirect=%2Fplatform"));
        mvc.perform(get("/platform/login")).andExpect(status().isOk());
        mvc.perform(get("/favicon.ico")).andExpect(status().isOk());
        for (String url : new String[]{"/platform", "/platform/ads", "/platform/users", "/platform/screens", "/platform/points"}) {
            mvc.perform(get(url).with(dono())).andExpect(status().isForbidden());
            mvc.perform(get(url).with(adscreen())).andExpect(status().isOk())
                    .andExpect(content().string(containsString("href=\"/platform/organizations\"")))
                    .andExpect(content().string(not(containsString("=\"/admin"))));
        }
        mvc.perform(post("/platform/users").with(dono())).andExpect(status().isForbidden());
        mvc.perform(get("/admin/screens?x=1").with(adscreen())).andExpect(redirectedUrl("/platform/screens?x=1"));
        mvc.perform(get("/admin").with(dono())).andExpect(content().string(not(containsString("/platform"))));
        // um redirecionamento do painel em comum continua na plataforma
        mvc.perform(post("/platform/screens/{id}/release", ativa(dono(), "").getId()).with(adscreen()))
                .andExpect(redirectedUrl("/platform/organizations/" + mercado.organization().getId()));
        mvc.perform(post("/platform/users").with(adscreen()).param("name", "x").param("email", "x")
                .param("organizationId", "x").param("role", "OWNER")).andExpect(redirectedUrl("/platform/users/new"));
    }

    @Test
    void cadastroAbertoSemPontosNaoAtivaTv() throws Exception {
        String novo = UUID.randomUUID() + "@teste.example";
        mvc.perform(post("/register").param("organizationName", "Loja Nova").param("name", "Bia")
                .param("email", novo).param("password", "senha-da-bia").param("points", "0")).andExpect(status().isFound());
        ativa(user(novo).roles("USER"), "ainda não tem pontos");
    }
}
