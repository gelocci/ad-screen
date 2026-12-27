package br.com.locci.adscreen.organization.address;

import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.service.OrganizationService;
import br.com.locci.adscreen.user.entity.AppUser;
import br.com.locci.adscreen.user.entity.OrganizationUserRole;
import br.com.locci.adscreen.user.service.AppUserService;
import br.com.locci.adscreen.user.service.OrganizationUserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "app.organization-domain=adscreen.test")
class EnderecoDaOrganizacaoTest {

    static final String SENHA = "senha-de-teste";

    @Autowired WebApplicationContext context;
    @Autowired OrganizationAddressFilter filtro;
    @Autowired OrganizationAddress address;
    @Autowired OrganizationService organizationService;
    @Autowired AppUserService appUserService;
    @Autowired br.com.locci.adscreen.user.repository.AppUserRepository users;
    @Autowired OrganizationUserService organizationUserService;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired br.com.locci.adscreen.auth.service.JwtService jwtService;
    @Autowired br.com.locci.adscreen.auth.service.RefreshTokenService refreshTokenService;

    MockMvc mvc;
    Organization padaria;
    Organization farmacia;
    AppUser bia;
    AppUser vizinho;

    @BeforeEach
    void preparo() {
        mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(filtro).apply(springSecurity()).build();
        padaria = organizationService.createNamed("Padaria " + UUID.randomUUID());
        farmacia = organizationService.createNamed("Farmácia " + UUID.randomUUID());
        bia = pessoa(padaria);
        vizinho = pessoa(farmacia);
    }

    private AppUser pessoa(Organization... orgs) {
        AppUser u = appUserService.create(AppUser.create("Teste", UUID.randomUUID() + "@teste.example",
                passwordEncoder.encode(SENHA)));
        for (Organization o : orgs) organizationUserService.linkUserToOrganization(o.getId(), u.getId(), OrganizationUserRole.OWNER);
        return u;
    }

    private static RequestPostProcessor em(String host) {
        return r -> { r.setScheme("https"); r.setServerPort(443); r.setSecure(true); r.setServerName(host); return r; };
    }

    private static RequestPostProcessor em(Organization o) { return em(o.getSlug() + ".adscreen.test"); }
    private static RequestPostProcessor principal() { return em("adscreen.test"); }
    private static RequestPostProcessor como(AppUser u) { return user(u.getEmail()).roles("USER"); }
    private static String url(Organization o, String path) { return "https://" + o.getSlug() + ".adscreen.test" + path; }

    @Test
    void quemAdministraOAdScreenTambemPodeTerOrganizacao() throws Exception {
        AppUser chefe = pessoa(padaria);
        chefe.makeSuperAdmin();
        users.save(chefe);
        var sessao = new jakarta.servlet.http.Cookie("access_token", jwtService.generateAccessToken(chefe.getEmail()));
        mvc.perform(get("/admin").with(principal()).cookie(sessao)).andExpect(redirectedUrl("/choose"));
        mvc.perform(get("/choose").with(principal()).cookie(sessao)).andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/platform\"")))
                .andExpect(content().string(containsString(url(padaria, "/"))));
        mvc.perform(get("/platform").with(principal()).cookie(sessao)).andExpect(status().isOk());
        // no endereço da organização vale o que a pessoa é nela, e só nas dela
        mvc.perform(get("/users").with(em(padaria)).cookie(sessao)).andExpect(status().isOk());
        mvc.perform(get("/users").with(em(farmacia)).cookie(sessao)).andExpect(status().isForbidden());

        AppUser soAdministra = pessoa();
        soAdministra.makeSuperAdmin();
        users.save(soAdministra);
        mvc.perform(get("/choose").with(principal()).with(user(soAdministra.getEmail()).roles("SUPERADMIN")))
                .andExpect(redirectedUrl("/platform"));
    }

    @Test
    void oPainelFicaNaRaizComLinksCurtos() throws Exception {
        for (String pagina : List.of("/", "/users", "/screens", "/ads", "/birthdays", "/account")) {
            mvc.perform(get(pagina).with(em(padaria)).with(como(bia))).andExpect(status().isOk())
                    .andExpect(content().string(containsString("href=\"/users\"")))
                    .andExpect(content().string(not(containsString("=\"/admin"))));
        }
    }

    @Test
    void enderecoDeOutraOrganizacaoNaoAbre() throws Exception {
        for (String pagina : List.of("/", "/users", "/screens", "/ads", "/birthdays", "/account", "/admin/users")) {
            mvc.perform(get(pagina).with(em(padaria)).with(como(vizinho))).andExpect(status().isForbidden());
        }
        mvc.perform(post("/birthdays").with(em(padaria)).with(como(vizinho))
                .param("organizationId", padaria.getId().toString()).param("people", "Ana 01/01")).andExpect(status().isForbidden());
    }

    @Test
    void quemEstaNasDuasSoMexeNaDoEndereco() throws Exception {
        AppUser dasDuas = pessoa(padaria, farmacia);
        mvc.perform(get("/users").with(em(padaria)).with(como(dasDuas))).andExpect(status().isOk())
                .andExpect(content().string(containsString(bia.getEmail())))
                .andExpect(content().string(not(containsString(vizinho.getEmail()))));
        mvc.perform(post("/birthdays").with(em(padaria)).with(como(dasDuas))
                .param("organizationId", farmacia.getId().toString()).param("people", "Ana 01/01")).andExpect(status().isForbidden());
        mvc.perform(get("/org/switch").param("orgId", farmacia.getId().toString()).with(em(padaria)).with(como(dasDuas)))
                .andExpect(redirectedUrl(url(farmacia, "/")));
        mvc.perform(get("/org/switch").param("orgId", farmacia.getId().toString()).with(em(padaria)).with(como(bia)))
                .andExpect(redirectedUrl("/"));
    }

    @Test
    void salvarVoltaParaOEnderecoCurto() throws Exception {
        mvc.perform(post("/birthdays").with(em(padaria)).with(como(bia))
                        .param("organizationId", padaria.getId().toString()).param("people", "Ana 01/01"))
                .andExpect(redirectedUrl("/birthdays?organizationId=" + padaria.getId()));
    }

    @Test
    void oEnderecoPrincipalLevaParaAOrganizacao() throws Exception {
        mvc.perform(get("/admin").with(principal()).with(como(bia))).andExpect(redirectedUrl(url(padaria, "/")));
        mvc.perform(get("/admin/users").with(principal()).with(como(bia))).andExpect(redirectedUrl(url(padaria, "/users")));
        mvc.perform(get("/admin").with(principal()).with(como(pessoa()))).andExpect(redirectedUrl("/register"));
        mvc.perform(get("/admin/users").with(principal()).with(user("admin@locci.com.br").roles("SUPERADMIN")))
                .andExpect(redirectedUrl("/platform/users"));
    }

    @Test
    void paginasDoPrincipalNaoSaoDaOrganizacao() throws Exception {
        mvc.perform(get("/activate").with(em(padaria))).andExpect(redirectedUrl("https://adscreen.test/activate"));
        mvc.perform(get("/platform/users").with(em(padaria)).with(como(bia)))
                .andExpect(redirectedUrl("https://adscreen.test/platform/users"));
        mvc.perform(post("/auth/login").with(em(padaria)).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/").with(em("nao-existe.adscreen.test")).with(como(bia))).andExpect(status().isNotFound());
        mvc.perform(get("/screens/new").with(em(padaria)).with(como(bia)))
                .andExpect(content().string(not(containsString(padaria.getSlug() + ".adscreen.test"))));
    }

    @Test
    void semLoginVaiAoPrincipalEVolta() throws Exception {
        String volta = url(padaria, "/ads");
        mvc.perform(get("/ads").with(em(padaria)))
                .andExpect(redirectedUrl("https://adscreen.test/login?redirect=" + URLEncoder.encode(volta, StandardCharsets.UTF_8)));
        mvc.perform(get("/login").param("redirect", volta).with(principal()))
                .andExpect(content().string(containsString("data-target=\"" + volta + "\"")));
        mvc.perform(get("/login").param("redirect", volta).with(principal()).with(como(bia))).andExpect(redirectedUrl(volta));
    }

    @Test
    void soVoltaParaEnderecosNossos() throws Exception {
        for (String fora : List.of("https://mau.example/x", "//mau.example", "/\\mau.example", "javascript:alert(1)",
                "https://mauadscreen.test/", "https://a.adscreen.test@mau.example/", "https://mau.example/.adscreen.test")) {
            mvc.perform(get("/login").param("redirect", fora).with(principal()).with(como(bia))).andExpect(redirectedUrl("/admin"));
        }
    }

    @Test
    void oLoginValeEmTodosOsEnderecos() throws Exception {
        var cookies = mvc.perform(post("/auth/login").with(principal()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + bia.getEmail() + "\",\"password\":\"" + SENHA + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getHeaders("Set-Cookie");
        assertTrue(cookies.stream().anyMatch(c -> c.startsWith("access_token=ey") && c.contains("Domain=adscreen.test")
                && c.contains("HttpOnly") && c.contains("Secure")), cookies.toString());
        mvc.perform(post("/logout").with(em(padaria)).with(como(bia))).andExpect(redirectedUrl("https://adscreen.test/"));
    }

    /** Quem já estava dentro quando os endereços foram ligados tem o cookie só do principal. */
    @Test
    void sessaoAntigaPassaAValerNosEnderecosSemLaco() throws Exception {
        var antigos = new jakarta.servlet.http.Cookie[]{
                new jakarta.servlet.http.Cookie("access_token", jwtService.generateAccessToken(bia.getEmail())),
                new jakarta.servlet.http.Cookie("refresh_token", refreshTokenService.create(bia).getToken())};
        String volta = "https://" + padaria.getSlug() + ".adscreen.test/";
        var cookies = mvc.perform(get("/login").param("redirect", volta).with(principal()).cookie(antigos))
                .andExpect(redirectedUrl(volta)).andReturn().getResponse().getHeaders("Set-Cookie");
        for (String nome : List.of("access_token=ey", "refresh_token=" + antigos[1].getValue())) {
            assertTrue(cookies.stream().anyMatch(c -> c.startsWith(nome) && c.contains("Domain=adscreen.test")), cookies.toString());
        }
    }

    @Test
    void oNomeDaOrganizacaoSempreServeDeEndereco() {
        assertNotEquals("admin", organizationService.createNamed("Admin").getSlug());
        String longo = organizationService.createNamed("Restaurante ".repeat(8)).getSlug();
        String repetido = organizationService.createNamed("Restaurante ".repeat(8)).getSlug();
        for (String slug : List.of(longo, repetido)) {
            assertTrue(slug.matches("[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?"), slug);
        }
    }

    @Test
    void oConviteAbreNoEnderecoDaOrganizacao() throws Exception {
        String email = UUID.randomUUID() + "@teste.example";
        var convite = mvc.perform(post("/users").with(em(padaria)).with(como(bia)).param("name", "Davi")
                .param("email", email).param("permissions", "ADS")).andExpect(redirectedUrl("/users")).andReturn();
        String link = ((br.com.locci.adscreen.team.TeamController.NewLink) convite.getFlashMap().get("newLink")).url();
        assertTrue(link.startsWith(url(padaria, "/invite/")), link);
        String caminho = link.substring(link.indexOf("/invite/"));
        mvc.perform(get(caminho).with(em(farmacia))).andExpect(content().string(containsString("não vale mais")));
        mvc.perform(post(caminho).with(em(farmacia)).param("name", "Davi").param("password", "senha-do-davi")).andExpect(status().isOk());
        mvc.perform(post(caminho).with(em(padaria)).param("name", "Davi").param("password", "senha-do-davi"))
                .andExpect(redirectedUrl(url(padaria, "/")));
        mvc.perform(get("/users").with(em(padaria)).with(user(email).roles("USER"))).andExpect(status().isOk());
    }

    @Test
    void aPessoaEscolheOEnderecoNoCadastro() throws Exception {
        String livre = "loja-" + UUID.randomUUID().toString().substring(0, 8), email = UUID.randomUUID() + "@teste.example";
        mvc.perform(get("/register").with(principal())).andExpect(content().string(containsString(".adscreen.test")));
        confere(padaria.getSlug().toUpperCase()).andExpect(jsonPath("$.state").value("TAKEN"))
                .andExpect(jsonPath("$.ideas[0]").value(padaria.getSlug() + "-2"));
        confere("Admin").andExpect(jsonPath("$.state").value("REFUSED")).andExpect(jsonPath("$.ideas.length()").value(2));
        confere(" !! ").andExpect(jsonPath("$.state").value("EMPTY"));
        confere("São João & Cia").andExpect(jsonPath("$.slug").value("sao-joao-cia"));
        for (String ruim : List.of("", " ", padaria.getSlug(), "admin", "a.b", "a b")) {
            cadastra(email, ruim).andExpect(status().isOk()).andExpect(content().string(containsString("role=\"alert\"")));
        }
        var pronto = cadastra(email, livre).andExpect(redirectedUrl("/register/done")).andReturn();
        assertTrue(pronto.getResponse().getHeaders("Set-Cookie").stream().anyMatch(c -> c.startsWith("access_token=ey")));
        mvc.perform(get("/register/done").with(principal()).with(user(email).roles("USER")).flashAttrs(pronto.getFlashMap()))
                .andExpect(content().string(containsString("href=\"https://" + livre + ".adscreen.test/\"")));
        mvc.perform(get("/register/done").with(principal()).with(user(email).roles("USER"))).andExpect(redirectedUrl("/admin"));
        mvc.perform(get("/").with(em(livre + ".adscreen.test")).with(user(email).roles("USER"))).andExpect(status().isOk());
    }

    private org.springframework.test.web.servlet.ResultActions confere(String texto) throws Exception {
        return mvc.perform(get("/register/address").param("text", texto).with(principal())).andExpect(status().isOk());
    }

    private org.springframework.test.web.servlet.ResultActions cadastra(String email, String endereco) throws Exception {
        return mvc.perform(post("/register").with(principal()).param("organizationName", "Loja").param("name", "Bia")
                .param("email", email).param("password", SENHA).param("address", endereco));
    }

    @Test
    void quemEstaEmMaisDeUmaEscolheOndeEntrar() throws Exception {
        AppUser dasDuas = pessoa(padaria, farmacia);
        mvc.perform(get("/admin").with(principal()).with(como(dasDuas))).andExpect(redirectedUrl("https://adscreen.test/choose"));
        mvc.perform(get("/choose").with(principal()).with(como(dasDuas))).andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"" + url(padaria, "/") + "\"")))
                .andExpect(content().string(containsString("href=\"" + url(farmacia, "/") + "\"")));
        // a página pedida continua depois da escolha, e nunca leva para fora
        mvc.perform(get("/admin/screens").with(principal()).with(como(dasDuas)))
                .andExpect(redirectedUrl("https://adscreen.test/choose?page=%2Fscreens"));
        mvc.perform(get("/choose").param("page", "/screens").with(principal()).with(como(dasDuas)))
                .andExpect(content().string(containsString("href=\"" + url(padaria, "/screens") + "\"")));
        mvc.perform(get("/choose").param("page", ".mau.example/").with(principal()).with(como(dasDuas)))
                .andExpect(content().string(not(containsString("mau.example"))));
        // pelo endereço de uma delas entra direto, e o menu oferece a outra
        mvc.perform(get("/").with(em(padaria)).with(como(dasDuas))).andExpect(status().isOk())
                .andExpect(content().string(containsString("/org/switch?orgId=" + farmacia.getId())));
        // com uma só não há o que escolher nem trocar
        mvc.perform(get("/admin").with(principal()).with(como(bia))).andExpect(redirectedUrl(url(padaria, "/")));
        mvc.perform(get("/choose").with(principal()).with(como(bia))).andExpect(redirectedUrl("/admin"));
        mvc.perform(get("/").with(em(padaria)).with(como(bia))).andExpect(content().string(not(containsString("org/switch"))));
    }

    @Test
    void quemNaoEDaOrganizacaoVeAsSuas() throws Exception {
        mvc.perform(get("/").with(em(padaria)).with(como(vizinho))).andExpect(status().isForbidden())
                .andExpect(content().string(containsString("Sua conta não entra aqui")))
                .andExpect(content().string(containsString("href=\"" + url(farmacia, "/") + "\"")))
                .andExpect(content().string(not(containsString(padaria.getName()))));
        mvc.perform(get("/").with(em(padaria)).with(como(pessoa()))).andExpect(status().isForbidden())
                .andExpect(content().string(containsString("Peça um convite")));
        mvc.perform(post("/logout").param("login", "true").with(em(padaria)).with(como(vizinho)))
                .andExpect(redirectedUrl("https://adscreen.test/login"));
    }

    @Test
    void oMesmoEmailPodeTerVariasOrganizacoes() throws Exception {
        String nova = "outra-" + UUID.randomUUID().toString().substring(0, 8);
        // sem a senha da conta não cria nada, e o que foi digitado continua na tela
        mvc.perform(post("/register").with(principal()).param("organizationName", "Outra").param("name", "Intrusa")
                        .param("email", bia.getEmail()).param("password", "senha-errada").param("address", nova))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Este e-mail já tem conta. Digite a senha dela")))
                .andExpect(content().string(containsString("value=\"" + nova + "\"")))
                .andExpect(cookie().doesNotExist("access_token"));
        confere(nova).andExpect(jsonPath("$.state").value("FREE"));
        // com a senha, só o endereço repetido impede
        cadastra(bia.getEmail(), padaria.getSlug()).andExpect(status().isOk())
                .andExpect(content().string(containsString("já é de outra organização")));
        cadastra(bia.getEmail().toUpperCase(), nova).andExpect(redirectedUrl("/register/done"));
        AppUser depois = appUserService.findByEmail(bia.getEmail());
        assertEquals("Teste", depois.getName());
        assertTrue(passwordEncoder.matches(SENHA, depois.getPasswordHash()));
        mvc.perform(get("/").with(em(nova + ".adscreen.test")).with(como(bia))).andExpect(status().isOk());
        mvc.perform(get("/").with(em(padaria)).with(como(bia))).andExpect(status().isOk());
    }
}
