package br.com.locci.adscreen.team;

import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.service.OrganizationService;
import br.com.locci.adscreen.points.service.PointService;
import br.com.locci.adscreen.user.entity.Access;
import br.com.locci.adscreen.user.entity.AppUser;
import br.com.locci.adscreen.user.entity.OrganizationUser;
import br.com.locci.adscreen.user.entity.OrganizationUserRole;
import br.com.locci.adscreen.user.entity.Permission;
import br.com.locci.adscreen.user.repository.OrganizationUserRepository;
import br.com.locci.adscreen.user.service.AppUserService;
import br.com.locci.adscreen.user.service.OrganizationUserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.Set;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"spring.mail.host=smtp.teste.example", "app.mail.from=convites@teste.example"})
class UsuariosTest {

    @Autowired WebApplicationContext context;
    @Autowired OrganizationService organizationService;
    @Autowired AppUserService appUserService;
    @Autowired OrganizationUserService organizationUserService;
    @Autowired OrganizationUserRepository members;
    @Autowired OrganizationInviteRepository invites;
    @Autowired PointService pointService;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean JavaMailSender correio;

    MockMvc mvc;
    Organization padaria;
    AppUser bia;

    @BeforeEach
    void preparo() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        padaria = organizationService.createNamed("Padaria " + UUID.randomUUID());
        bia = conta("Bia");
        organizationUserService.linkUserToOrganization(padaria.getId(), bia.getId(), OrganizationUserRole.OWNER);
    }

    private AppUser conta(String nome) {
        return appUserService.create(AppUser.create(nome, novoEmail(), passwordEncoder.encode("senha-de-teste")));
    }

    private static String novoEmail() { return UUID.randomUUID() + "@teste.example"; }

    private AppUser pessoa(String nome, Integer limite, Permission... pode) {
        AppUser u = conta(nome);
        members.save(OrganizationUser.join(padaria, u, new Access(false, Set.of(pode), limite)));
        return u;
    }

    private static RequestPostProcessor como(AppUser u) { return user(u.getEmail()).roles("USER"); }

    private Access acesso(AppUser u) {
        return members.findByUserEmailFetchOrganization(u.getEmail()).stream()
                .filter(m -> m.getOrganization().getId().equals(padaria.getId())).findFirst().orElseThrow().access();
    }

    private ResultActions convida(AppUser quem, String email, String... mais) throws Exception {
        var r = post("/admin/users").with(como(quem)).param("name", "Davi").param("email", email);
        for (int i = 0; i < mais.length; i += 2) r.param(mais[i], mais[i + 1]);
        return mvc.perform(r);
    }

    private static String link(ResultActions r) {
        return ((TeamController.NewLink) r.andReturn().getFlashMap().get("newLink")).url();
    }

    private ResultActions muda(AppUser quem, AppUser alvo, String... campos) throws Exception {
        var r = post("/admin/users/{id}", alvo.getId()).with(como(quem)).param("withAccess", "true");
        for (int i = 0; i < campos.length; i += 2) r.param(campos[i], campos[i + 1]);
        return mvc.perform(r);
    }

    private ResultActions exclui(AppUser quem, AppUser alvo) throws Exception {
        return mvc.perform(post("/admin/users/{id}/delete", alvo.getId()).with(como(quem)));
    }

    @Test
    void conviteVaiPorEmailEAPessoaCriaAConta() throws Exception {
        String email = novoEmail();
        String link = link(convida(bia, " " + email.toUpperCase() + " ", "permissions", "ADS", "permissions", "SCREENS")
                .andExpect(redirectedUrl("/admin/users")));
        var carta = org.mockito.ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(correio).send(carta.capture());
        assertArrayEquals(new String[]{email}, carta.getValue().getTo());
        assertTrue(carta.getValue().getText().contains(link));

        mvc.perform(get("/admin/users").with(como(bia))).andExpect(content().string(containsString("Convite esperando")));
        String caminho = link.substring(link.indexOf("/invite/"));
        mvc.perform(get(caminho)).andExpect(status().isOk()).andExpect(content().string(containsString("Criar minha conta")));
        mvc.perform(post(caminho).param("name", "Davi").param("password", "curta"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("pelo menos 8")));
        var cookie = mvc.perform(post(caminho).param("name", "Davi Silva").param("password", "senha-do-davi"))
                .andExpect(redirectedUrl("/admin")).andReturn().getResponse().getCookie("access_token");

        mvc.perform(get("/admin/users").cookie(cookie)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Davi Silva"))).andExpect(content().string(not(containsString("Convidar pessoa"))));
        assertEquals(new Access(false, Set.of(Permission.ADS, Permission.SCREENS), null), acesso(appUserService.findByEmail(email)));
        mvc.perform(get(caminho)).andExpect(content().string(containsString("não vale mais")));
    }

    @Test
    void semCorreioOLinkApareceParaMandar() throws Exception {
        doThrow(new MailSendException("fora do ar")).when(correio).send(any(SimpleMailMessage.class));
        var r = convida(bia, novoEmail(), "permissions", "ADS");
        assertTrue(((TeamController.NewLink) r.andReturn().getFlashMap().get("newLink")).title().contains("pronto"));
        assertTrue(link(r).contains("/invite/"));
    }

    @Test
    void quemJaTemContaAceitaEntrandoComEla() throws Exception {
        AppUser caio = conta("Caio");
        String link = link(convida(bia, caio.getEmail(), "permissions", "ADS"));
        String caminho = link.substring(link.indexOf("/invite/"));
        mvc.perform(get(caminho)).andExpect(content().string(containsString("/login?redirect=")));
        // o link sozinho não troca a senha nem entra na conta de ninguém
        mvc.perform(post(caminho).param("name", "Outro").param("password", "senha-invasora")).andExpect(status().isOk());
        mvc.perform(post(caminho)).andExpect(status().isOk());
        assertTrue(passwordEncoder.matches("senha-de-teste", appUserService.findByEmail(caio.getEmail()).getPasswordHash()));
        AppUser outro = conta("Outro");
        mvc.perform(get(caminho).with(como(outro))).andExpect(content().string(containsString("Sair desta conta")));
        mvc.perform(post(caminho).with(como(outro))).andExpect(status().isForbidden());
        assertTrue(members.findByUserEmailFetchOrganization(caio.getEmail()).isEmpty());

        mvc.perform(post(caminho).with(como(caio))).andExpect(redirectedUrl("/admin"));
        assertTrue(acesso(caio).can(Permission.ADS));
    }

    @Test
    void enviarDeNovoECancelarMatamOLinkAntigo() throws Exception {
        String email = novoEmail();
        String velho = link(convida(bia, email, "permissions", "ADS"));
        convida(bia, email, "permissions", "ADS").andExpect(status().isOk()).andExpect(content().string(containsString("Já existe um convite")));
        UUID id = invites.findByOrganization_IdOrderByName(padaria.getId()).getFirst().getId();
        String novo = link(mvc.perform(post("/admin/users/invites/{id}/resend", id).with(como(bia))));
        assertTrue(abre(velho).contains("não vale mais"));
        assertTrue(abre(novo).contains("Criar minha conta"));

        AppUser vizinho = conta("Vizinho");
        Organization farmacia = organizationService.createNamed("Farmácia " + UUID.randomUUID());
        organizationUserService.linkUserToOrganization(farmacia.getId(), vizinho.getId(), OrganizationUserRole.OWNER);
        mvc.perform(post("/admin/users/invites/{id}/delete", id).with(como(vizinho))).andExpect(status().isNotFound());
        mvc.perform(get("/admin/users/{id}", bia.getId()).with(como(vizinho))).andExpect(status().isNotFound());
        exclui(vizinho, bia).andExpect(status().isNotFound());

        jdbc.update("update organization_invite set expires_at = now() - interval '1 day' where id = ?", id);
        assertTrue(abre(novo).contains("não vale mais"));
        mvc.perform(get("/admin/users").with(como(bia))).andExpect(content().string(containsString("Convite vencido")));
        mvc.perform(post("/admin/users/invites/{id}/delete", id).with(como(bia))).andExpect(redirectedUrl("/admin/users"));
        assertTrue(invites.findById(id).isEmpty());
    }

    private String abre(String link) throws Exception {
        return mvc.perform(get(link.substring(link.indexOf("/invite/")))).andReturn().getResponse().getContentAsString();
    }

    @Test
    void ninguemDaOQueNaoTem() throws Exception {
        AppUser lucia = pessoa("Lúcia", 10000, Permission.ADS, Permission.POINTS, Permission.USERS);
        AppUser caio = pessoa("Caio", null, Permission.ADS);
        AppUser tevista = pessoa("Téo", null, Permission.SCREENS);

        convida(lucia, novoEmail(), "administrator", "true").andExpect(status().isForbidden());
        convida(lucia, novoEmail(), "permissions", "SCREENS").andExpect(status().isForbidden());
        convida(lucia, novoEmail(), "permissions", "POINTS").andExpect(status().isForbidden());
        convida(lucia, novoEmail(), "permissions", "POINTS", "monthlyLimit", "100,01").andExpect(status().isForbidden());
        convida(lucia, novoEmail(), "permissions", "POINTS", "monthlyLimit", "100").andExpect(status().is3xxRedirection());
        convida(caio, novoEmail(), "permissions", "ADS").andExpect(status().isForbidden());
        mvc.perform(get("/admin/users/new").with(como(caio))).andExpect(status().isForbidden());

        muda(lucia, lucia, "permissions", "ADS").andExpect(status().isForbidden());
        muda(lucia, bia, "permissions", "ADS").andExpect(status().isForbidden());
        muda(lucia, tevista, "permissions", "ADS").andExpect(status().isForbidden());
        exclui(lucia, bia).andExpect(status().isForbidden());
        mvc.perform(post("/admin/users/{id}/password-link", bia.getId()).with(como(lucia))).andExpect(status().isForbidden());
        muda(lucia, caio, "permissions", "ADS", "permissions", "USERS").andExpect(redirectedUrl("/admin/users"));
        assertTrue(acesso(caio).can(Permission.USERS));
        exclui(lucia, caio).andExpect(redirectedUrl("/admin/users"));
        mvc.perform(get("/admin/users").with(como(caio))).andExpect(status().is3xxRedirection());
    }

    @Test
    void sempreSobraUmAdministrador() throws Exception {
        muda(bia, bia, "permissions", "ADS").andExpect(redirectedUrl("/admin/users/" + bia.getId()));
        exclui(bia, bia);
        assertTrue(acesso(bia).administrator());
        AppUser caio = pessoa("Caio", null, Permission.ADS);
        muda(bia, caio, "administrator", "true");
        assertTrue(acesso(caio).administrator());
        muda(bia, bia, "permissions", "ADS").andExpect(redirectedUrl("/admin/users"));
        assertEquals(new Access(false, Set.of(Permission.ADS), null), acesso(bia));
    }

    @Test
    void cadaPermissaoAbreSoOQueDiz() throws Exception {
        AppUser anuncios = pessoa("A", null, Permission.ADS), tvs = pessoa("T", null, Permission.SCREENS),
                pontos = pessoa("P", null, Permission.POINTS), olha = pessoa("O", null);
        for (AppUser u : new AppUser[]{anuncios, tvs, pontos, olha}) {
            for (String url : new String[]{"/admin", "/admin/screens", "/admin/ads", "/admin/points", "/admin/users"}) {
                mvc.perform(get(url).with(como(u))).andExpect(status().isOk());
            }
            mvc.perform(get("/admin/screens/new").with(como(u))).andExpect(status().is(u == tvs ? 200 : 403));
            mvc.perform(post("/admin/screens/identify").with(como(u))).andExpect(status().is(u == tvs || u == anuncios ? 302 : 403));
            mvc.perform(post("/admin/birthdays").with(como(u)).param("organizationId", padaria.getId().toString())
                    .param("people", "Ana 01/01")).andExpect(status().is(u == anuncios ? 302 : 403));
            int agora = organizationService.findById(padaria.getId()).getScreenLimit();
            mvc.perform(post("/admin/points").with(como(u)).param("organizationId", padaria.getId().toString())
                    .param("current", "" + agora).param("quantity", "1")).andExpect(status().is(u == pontos ? 302 : 403));
        }
    }

    @Test
    void oLimiteSomaTudoQueAPessoaContratou() {
        AppUser lucia = pessoa("Lúcia", 10000, Permission.POINTS);
        pointService.changeOwnPricing(padaria.getId(), 4000, 100, 0);
        int tem = organizationService.findById(padaria.getId()).getScreenLimit();
        pointService.contract(padaria.getId(), lucia.getEmail(), tem, 2);
        assertTrue(assertThrows(IllegalArgumentException.class,
                () -> pointService.contract(padaria.getId(), lucia.getEmail(), tem + 2, 1)).getMessage().contains("R$ 100,00"));
        pointService.contract(padaria.getId(), bia.getEmail(), tem + 2, 5);
        assertEquals(tem + 7, organizationService.findById(padaria.getId()).getScreenLimit());
    }

    @Test
    void linkDeSenhaSoParaQuemEhSoDaqui() throws Exception {
        AppUser caio = pessoa("Caio", null, Permission.ADS);
        var r = mvc.perform(post("/admin/users/{id}/password-link", caio.getId()).with(como(bia)));
        assertTrue(link(r).contains("/invite?token="));
        Organization farmacia = organizationService.createNamed("Farmácia " + UUID.randomUUID());
        organizationUserService.linkUserToOrganization(farmacia.getId(), caio.getId(), OrganizationUserRole.OWNER);
        r = mvc.perform(post("/admin/users/{id}/password-link", caio.getId()).with(como(bia)));
        assertNull(r.andReturn().getFlashMap().get("newLink"));
        mvc.perform(post("/admin/users/{id}", caio.getId()).with(como(bia)).param("name", "Trocado"));
        assertEquals("Caio", appUserService.findByEmail(caio.getEmail()).getName());
        mvc.perform(get("/admin/users/{id}", caio.getId()).with(como(bia))).andExpect(status().isOk());
    }
}
