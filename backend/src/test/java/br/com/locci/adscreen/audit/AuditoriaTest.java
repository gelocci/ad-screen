package br.com.locci.adscreen.audit;

import br.com.locci.adscreen.ad.entity.Ad;
import br.com.locci.adscreen.ad.entity.AdColor;
import br.com.locci.adscreen.ad.service.AdDraft;
import br.com.locci.adscreen.ad.service.AdService;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.service.EstablishmentService;
import br.com.locci.adscreen.points.entity.PeriodDiscounts;
import br.com.locci.adscreen.points.service.PointService;
import br.com.locci.adscreen.screen.entity.Screen;
import br.com.locci.adscreen.screen.entity.ScreenMount;
import br.com.locci.adscreen.screen.service.ScreenRegistration;
import br.com.locci.adscreen.screen.service.ScreenService;
import br.com.locci.adscreen.team.TeamService;
import br.com.locci.adscreen.user.entity.Access;
import br.com.locci.adscreen.user.entity.AppUser;
import br.com.locci.adscreen.user.entity.Permission;
import br.com.locci.adscreen.user.repository.AppUserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Quem fez o quê: cada ação vira uma frase, uma vez só, com o antes e o depois. */
@SpringBootTest
class AuditoriaTest {

    @Autowired WebApplicationContext context;
    @Autowired EstablishmentService establishments;
    @Autowired ScreenService screens;
    @Autowired AdService ads;
    @Autowired PointService points;
    @Autowired TeamService team;
    @Autowired AppUserRepository users;
    @Autowired PasswordEncoder senhas;
    @Autowired AuditJob tarefa;
    @Autowired TransactionTemplate transacao;
    @Autowired JdbcTemplate jdbc;

    String sufixo;
    String dono;
    Organization padaria;
    long inicio;

    @BeforeEach
    void umaOrganizacao() {
        sufixo = UUID.randomUUID().toString().substring(0, 8);
        dono = sufixo + "@padaria.example";
        padaria = establishments.register("Padaria " + sufixo, 5, "Ana " + sufixo, dono).organization();
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(dono, null, List.of()));
        daquiEmDiante();
    }

    @AfterEach
    void sai() {
        SecurityContextHolder.clearContext();
    }

    private void daquiEmDiante() {
        inicio = jdbc.queryForObject("select coalesce(max(id), 0) from audit_entry", Long.class);
    }

    /** O que foi anotado desde a última conferida. */
    private List<String> anotado() {
        List<String> frases = jdbc.query("select text, detail from audit_entry where id > ? and organization_id = ? order by id",
                (row, i) -> row.getString(1) + (row.getString(2) == null ? "" : " | " + row.getString(2).replace("\n", " | ")), inicio, padaria.getId());
        daquiEmDiante();
        return frases;
    }

    private Screen tv(String nome) {
        return screens.assignOrganization(screens.createPending(nome, null).getId(), padaria.getId());
    }

    @Test
    void anunciosComOAntesEODepois() {
        Screen caixa = tv("Caixa");
        Screen balcao = tv("Balcão");
        assertEquals(List.of("Ativou a TV Caixa", "Ativou a TV Balcão"), anotado());

        Ad pao = ads.create(padaria, AdDraft.text("Pão", AdColor.YELLOW));
        assertEquals(List.of("Criou o anúncio Pão"), anotado());
        UUID naCaixa = ads.place(pao.getId(), caixa.getId(), 10).getId();
        ads.place(pao.getId(), balcao.getId(), 10);
        assertEquals(List.of("Colocou Pão na TV Caixa", "Colocou Pão na TV Balcão"), anotado());

        ads.update(pao.getId(), AdDraft.text("Pão quente", AdColor.YELLOW));
        assertEquals(List.of("Mudou o anúncio Pão quente | Título: de Pão para Pão quente"), anotado());
        ads.update(pao.getId(), AdDraft.text("Pão quente", AdColor.YELLOW));
        assertEquals(List.of(), anotado(), "salvar sem mudar nada não é uma mudança");

        assertNotNull(naCaixa);
        ads.delete(pao.getId());
        assertEquals(List.of("Excluiu o anúncio Pão quente | Estava em 2 TVs"), anotado());
        assertEquals("Ana " + sufixo, jdbc.queryForObject("select who_name from audit_entry where id = ?", String.class, inicio));
    }

    @Test
    void tvs() {
        Screen caixa = tv("Caixa");
        daquiEmDiante();
        screens.register(caixa.getId(), new ScreenRegistration("Caixa 1", null, null, LocalTime.of(8, 0), LocalTime.of(20, 0), ScreenMount.LYING));
        assertEquals(List.of("Mudou a TV Caixa 1 | Nome: de Caixa para Caixa 1 | Começa às: 8h | Para às: 20h"), anotado());

        Screen nova = screens.createPending("Nova", null);
        screens.replaceDevice(caixa.getId(), nova.getId());
        assertEquals(List.of("Trocou o aparelho da TV Caixa 1"), anotado());
        screens.identify(List.of(nova));
        assertEquals(List.of(), anotado());
        screens.release(nova.getId());
        assertEquals(List.of("Desativou a TV Caixa 1"), anotado());

        Screen outra = tv("Fila");
        daquiEmDiante();
        screens.delete(outra.getId());
        assertEquals(List.of("Excluiu a TV Fila"), anotado());
    }

    @Test
    void precosEPagamentos() {
        points.changeOwnPricing(padaria.getId(), 2990, null, null, new PeriodDiscounts(null, null, 10, null));
        assertEquals(List.of("Mudou o preço da organização | Por TV, por mês: R$ 29,90 | Desconto por 6 meses: 10%"),
                anotado().stream().map(t -> t.replace('\u00a0', ' ')).toList());
        points.changeOwnPricing(padaria.getId(), 1990, null, null, PeriodDiscounts.UNSET);
        assertEquals(List.of("Mudou o preço da organização | Por TV, por mês: de R$ 29,90 para R$ 19,90 | Desconto por 6 meses: ficou sem, era 10%"),
                anotado().stream().map(t -> t.replace('\u00a0', ' ')).toList());

        points.contract(padaria.getId(), 5, 2, 1);
        List<String> compra = anotado();
        assertEquals(1, compra.size(), compra.toString());
        assertTrue(compra.getFirst().startsWith("Contratou 2 TVs por 1 mês"), compra.toString());

        points.changeOwnPricing(padaria.getId(), null, null, null, PeriodDiscounts.UNSET);
        assertEquals(List.of("Voltou a organização ao preço padrão"), anotado());
    }

    @Test
    void usuarios() {
        TeamService.Sent convite = team.invite(padaria.getId(), dono, "Téo", sufixo + "@teo.example", new Access(false, Set.of(Permission.ADS), null));
        assertEquals(List.of("Convidou Téo | Anúncios"), anotado());

        SecurityContextHolder.clearContext(); // quem aceita ainda não entrou
        team.acceptAsNew(convite.token(), "Téo Dias", "uma-senha-bem-grande-9");
        assertEquals(List.of("Aceitou o convite | Anúncios"), anotado());
        assertEquals("Téo Dias", jdbc.queryForObject("select who_name from audit_entry where id = ?", String.class, inicio));

        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(dono, null, List.of()));
        UUID teo = users.findByEmail(sufixo + "@teo.example").map(AppUser::getId).orElseThrow();
        team.update(padaria.getId(), dono, teo, null, new Access(false, Set.of(Permission.ADS, Permission.SCREENS), null));
        assertEquals(List.of("Mudou o acesso de Téo Dias | Acesso: de Anúncios para Anúncios, TVs"), anotado());
        team.remove(padaria.getId(), dono, teo);
        assertEquals(List.of("Tirou Téo Dias da organização"), anotado());
    }

    @Test
    void oQueFoiDesfeitoNaoEAnotado() {
        transacao.executeWithoutResult(t -> {
            ads.create(padaria, AdDraft.text("Some", AdColor.YELLOW));
            t.setRollbackOnly();
        });
        assertEquals(List.of(), anotado());
        ads.create(padaria, AdDraft.text("Fica", AdColor.YELLOW));
        assertEquals(List.of("Criou o anúncio Fica"), anotado());
    }

    @Test
    void organizacaoExcluidaContinuaNaAuditoria() {
        tv("Caixa");
        daquiEmDiante();
        establishments.delete(padaria.getId(), "Padaria " + sufixo);
        assertEquals(List.of("Excluiu a organização Padaria " + sufixo + " | TVs: 1 | Anúncios: 0 | Contas: 1"), anotado());
    }

    @Test
    void entradasEVencimento() throws Exception {
        jdbc.update("update app_user set password_hash = ? where email = ?", senhas.encode("segredo-da-ana"), dono);
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14; Pixel) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36")
                .content("{\"email\":\"" + dono + "\",\"password\":\"segredo-da-ana\"}")).andExpect(status().isOk());
        assertEquals(List.of("Entrou | Celular, Chrome"), anotado());

        Screen caixa = tv("Caixa");
        daquiEmDiante();
        jdbc.update("update screen_term set paid_until = (now() at time zone 'America/Sao_Paulo')::date - 1 where screen_id = ?", caixa.getId());
        tarefa.run();
        tarefa.run();
        assertEquals(List.of("A TV Caixa venceu | Ficou inativa"), anotado());
    }

    @Test
    void menuAuditoriaFiltraESoOAdscreenVe() throws Exception {
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        tv("Caixa");
        ads.create(padaria, AdDraft.text("Sonho " + sufixo, AdColor.YELLOW));
        String tudo = abre(mvc, "?organizationId=" + padaria.getId());
        tem(tudo, "Criou o anúncio Sonho " + sufixo);
        tem(tudo, "Ativou a TV Caixa");
        tem(tudo, "Hoje");
        String tvs = abre(mvc, "?organizationId=" + padaria.getId() + "&show=SCREEN");
        assertFalse(tvs.contains("Sonho " + sufixo + "<"));
        tem(tvs, "Ativou a TV Caixa");
        tem(abre(mvc, "?who=" + dono + "&days=30"), "Sonho " + sufixo);
        assertFalse(abre(mvc, "?who=adscreen&organizationId=" + padaria.getId()).contains("Criou o anúncio"));
        tem(abre(mvc, "?page=99"), "Nada aqui.");
        mvc.perform(get("/platform/audit").with(user(dono).roles("USER"))).andExpect(status().isForbidden());
    }

    private static String abre(MockMvc mvc, String filtro) throws Exception {
        return mvc.perform(get("/platform/audit" + filtro).with(user("admin@locci.com.br").roles("SUPERADMIN")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private static void tem(String pagina, String texto) {
        assertTrue(pagina.contains(texto), "faltou: " + texto);
    }
}
