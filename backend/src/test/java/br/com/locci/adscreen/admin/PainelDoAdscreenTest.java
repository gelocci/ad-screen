package br.com.locci.adscreen.admin;

import br.com.locci.adscreen.ad.entity.AdColor;
import br.com.locci.adscreen.ad.service.AdDraft;
import br.com.locci.adscreen.ad.service.AdService;
import br.com.locci.adscreen.contact.entity.ContactMessage;
import br.com.locci.adscreen.contact.repository.ContactMessageRepository;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.service.EstablishmentService;
import br.com.locci.adscreen.screen.entity.Screen;
import br.com.locci.adscreen.screen.service.ScreenService;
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

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** O painel de quem administra o AdScreen: tudo separado por organização. */
@SpringBootTest
class PainelDoAdscreenTest {

    @Autowired WebApplicationContext context;
    @Autowired EstablishmentService establishments;
    @Autowired ScreenService screens;
    @Autowired AdService ads;
    @Autowired ContactMessageRepository messages;
    @Autowired JdbcTemplate jdbc;

    MockMvc mvc;
    String dono;
    String sufixo;
    Organization padaria;
    Organization mercado;

    @BeforeEach
    void duasOrganizacoes() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        sufixo = UUID.randomUUID().toString().substring(0, 8);
        dono = sufixo + "@padaria.example";
        padaria = establishments.register("Padaria " + sufixo, 2, "Ana", dono).organization();
        mercado = establishments.register("Mercado " + sufixo, 1, "Rui", sufixo + "@mercado.example").organization();
    }

    private static RequestPostProcessor adscreen() {
        return user("admin@locci.com.br").roles("SUPERADMIN");
    }

    private String abre(String endereco) throws Exception {
        return mvc.perform(get(endereco).with(adscreen())).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private Screen tv(Organization organizacao, String nome) {
        Screen tv = screens.createPending(nome, null);
        return screens.assignOrganization(tv.getId(), organizacao.getId());
    }

    private static void tem(String pagina, String texto) {
        assertTrue(pagina.contains(texto), "faltou: " + texto);
    }

    private static void naoTem(String pagina, String texto) {
        assertFalse(pagina.contains(texto), "sobrou: " + texto);
    }

    @Test
    void cadaCardDoDashboardLevaATelaDele() throws Exception {
        String pagina = abre("/platform");
        for (String menu : new String[]{"organizations", "screens", "ads", "users", "messages"}) {
            tem(pagina, "<a href=\"/platform/" + menu + "\" class=\"dash-count\">");
        }
        naoTem(pagina, "birthdays");
    }

    @Test
    void dashboardMostraQuemNaoEntrouAMensagemEOVencimento() throws Exception {
        Screen tv = tv(padaria, "Balcão " + sufixo);
        jdbc.update("update screen_term set paid_until = current_date + 2 where screen_id = ?", tv.getId());
        messages.save(ContactMessage.create("Bia", "bia@teste.example", "Oi"));

        String pagina = abre("/platform");
        tem(pagina, "Padaria " + sufixo + " ainda não entrou");
        tem(pagina, "Balcão " + sufixo);
        tem(pagina, "para responder");
        tem(pagina, "class=\"nav-count\"");
    }

    @Test
    void tvsPorOrganizacaoEPorSituacao() throws Exception {
        tv(padaria, "Balcão " + sufixo);
        tv(mercado, "Caixa " + sufixo);

        String todas = abre("/platform/screens");
        tem(todas, "Balcão " + sufixo);
        tem(todas, "Caixa " + sufixo);

        String daPadaria = abre("/platform/screens?organizationId=" + padaria.getId());
        tem(daPadaria, "Balcão " + sufixo);
        naoTem(daPadaria, "Caixa " + sufixo);
        tem(daPadaria, "/platform/screens?organizationId=" + padaria.getId() + "&amp;show=INACTIVE");

        String noAr = abre("/platform/screens?organizationId=" + padaria.getId() + "&show=LIVE");
        naoTem(noAr, "Balcão " + sufixo);
        tem(noAr, "Nenhuma TV aqui.");
    }

    @Test
    void anunciosEUsuariosPorOrganizacao() throws Exception {
        ads.create(padaria, AdDraft.text("Sonho " + sufixo, AdColor.YELLOW));
        ads.create(mercado, AdDraft.text("Arroz " + sufixo, AdColor.YELLOW));

        String anuncios = abre("/platform/ads?organizationId=" + padaria.getId());
        tem(anuncios, "Sonho " + sufixo);
        naoTem(anuncios, "Arroz " + sufixo);
        tem(abre("/platform/ads"), "Arroz " + sufixo);

        String usuarios = abre("/platform/users?organizationId=" + padaria.getId());
        tem(usuarios, dono);
        naoTem(usuarios, sufixo + "@mercado.example");
        tem(abre("/platform/users"), sufixo + "@mercado.example");
    }

    @Test
    void clienteNaoEntraNemVeOutraOrganizacaoPeloFiltro() throws Exception {
        tv(mercado, "Caixa " + sufixo);
        ads.create(mercado, AdDraft.text("Arroz " + sufixo, AdColor.YELLOW));
        for (String menu : new String[]{"", "/organizations", "/screens", "/ads", "/users", "/points", "/messages"}) {
            mvc.perform(get("/platform" + menu).with(user(dono).roles("USER"))).andExpect(status().isForbidden());
        }
        for (String menu : new String[]{"screens", "ads", "users"}) {
            String pagina = mvc.perform(get("/admin/" + menu).param("organizationId", mercado.getId().toString())
                    .with(user(dono).roles("USER"))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            naoTem(pagina, sufixo + "@mercado.example");
            naoTem(pagina, "Caixa " + sufixo);
            naoTem(pagina, "Arroz " + sufixo);
            naoTem(pagina, "/platform/");
        }
    }
}
