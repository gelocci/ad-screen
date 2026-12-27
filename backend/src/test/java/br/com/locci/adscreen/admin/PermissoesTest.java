package br.com.locci.adscreen.admin;

import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.service.OrganizationService;
import br.com.locci.adscreen.user.entity.AppUser;
import br.com.locci.adscreen.user.entity.OrganizationUserRole;
import br.com.locci.adscreen.user.repository.AppUserRepository;
import br.com.locci.adscreen.user.service.AppUserService;
import br.com.locci.adscreen.user.service.OrganizationUserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class PermissoesTest {

    @Autowired WebApplicationContext context;
    @Autowired OrganizationService organizationService;
    @Autowired AppUserService appUserService;
    @Autowired AppUserRepository appUserRepository;
    @Autowired OrganizationUserService organizationUserService;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired JdbcTemplate jdbc;

    MockMvc mvc;
    Organization minha;
    Organization alheia;
    AppUser dono;

    @BeforeEach
    void duasOrganizacoes() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        minha = novaOrganizacao();
        alheia = novaOrganizacao();
        dono = novoUsuario(minha, OrganizationUserRole.OWNER);
    }

    private Organization novaOrganizacao() {
        String slug = "org-" + UUID.randomUUID();
        return organizationService.create(Organization.create(slug, slug));
    }

    private AppUser novoUsuario(Organization org, OrganizationUserRole role) {
        AppUser u = appUserService.create(AppUser.create("Teste", UUID.randomUUID() + "@teste.example",
                passwordEncoder.encode("senha-de-teste")));
        organizationUserService.linkUserToOrganization(org.getId(), u.getId(), role);
        return u;
    }

    private RequestPostProcessor como(AppUser u) {
        return user(u.getEmail()).roles("USER");
    }

    private String criaPeloPainel(AppUser quem, Organization org, String role) throws Exception {
        String email = UUID.randomUUID() + "@teste.example";
        mvc.perform(post("/admin/users").with(como(quem))
                .param("name", "Novo").param("email", email).param("password", "senha-de-teste")
                .param("organizationId", org.getId().toString()).param("role", role));
        return email;
    }

    @Test
    void ninguemViraDonoDeOutraOrganizacaoPelaApi() throws Exception {
        mvc.perform(post("/organizations/{o}/users/{u}", alheia.getId(), dono.getId()).with(como(dono))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"OWNER\"}"))
                .andExpect(status().isForbidden());
        assertTrue(organizationUserService.findByOrganizationId(alheia.getId()).isEmpty());
    }

    @Test
    void apiAdministrativaEhSoDoSuperadmin() throws Exception {
        mvc.perform(get("/organizations/{o}/users", alheia.getId()).with(como(dono)))
                .andExpect(status().isForbidden());
        for (String url : new String[]{"/organizations", "/users", "/screens", "/activation-sessions",
                "/screens/" + UUID.randomUUID() + "/organization"}) {
            mvc.perform(post(url).with(como(dono)).contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(get("/organizations/{o}/users", alheia.getId()).with(user("admin").roles("SUPERADMIN")))
                .andExpect(status().isOk());
    }

    @Test
    void painelNaoCriaUsuarioEmOrganizacaoAlheia() throws Exception {
        assertFalse(appUserRepository.existsByEmail(criaPeloPainel(dono, alheia, "OWNER")));
        assertTrue(appUserRepository.existsByEmail(criaPeloPainel(dono, minha, "OWNER")));
    }

    @Test
    void papelLimitaQuemCriaUsuario() throws Exception {
        AppUser admin = novoUsuario(minha, OrganizationUserRole.ADMIN);
        AppUser leitor = novoUsuario(minha, OrganizationUserRole.VIEWER);
        assertTrue(appUserRepository.existsByEmail(criaPeloPainel(admin, minha, "EDITOR")));
        assertFalse(appUserRepository.existsByEmail(criaPeloPainel(admin, minha, "OWNER")));
        assertFalse(appUserRepository.existsByEmail(criaPeloPainel(leitor, minha, "VIEWER")));
    }

    @Test
    void soSuperadminCriaOrganizacaoPeloPainel() throws Exception {
        mvc.perform(post("/platform/organizations").with(como(dono)).param("name", "Invasora"))
                .andExpect(status().isForbidden());
    }

    @Test
    void usuarioDesativadoNaoEntra() throws Exception {
        String login = "{\"email\":\"" + dono.getEmail() + "\",\"password\":\"senha-de-teste\"}";
        var cookie = mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(login))
                .andExpect(status().isOk()).andReturn().getResponse().getCookie("access_token");
        mvc.perform(get("/admin").cookie(cookie)).andExpect(status().isOk());

        jdbc.update("update app_user set active = false where id = ?", dono.getId());

        mvc.perform(get("/admin").cookie(cookie)).andExpect(status().is3xxRedirection());
        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(login))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void adminDeFabricaNaoAceitaASenhaPublica() {
        String hash = jdbc.queryForObject(
                "select password_hash from app_user where email = 'admin@locci.com.br'", String.class);
        assertFalse(passwordEncoder.matches("admin" + "123", hash));
        assertEquals("!", hash);
    }

    @Test
    void trocarOEstabelecimentoNaoMostraDadosAlheios() throws Exception {
        AppUser vizinho = novoUsuario(alheia, OrganizationUserRole.OWNER);
        for (String url : new String[]{"/admin", "/admin/users", "/admin/screens", "/admin/ads", "/admin/birthdays", "/admin/points"}) {
            String html = mvc.perform(get(url).with(como(dono)).param("organizationId", alheia.getId().toString())
                            .cookie(new jakarta.servlet.http.Cookie("currentOrgId", alheia.getId().toString())))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            assertFalse(html.contains(vizinho.getEmail()), url);
            assertFalse(html.contains(alheia.getName()), url);
            assertTrue(html.contains(dono.getEmail()), url);
        }
    }
}
