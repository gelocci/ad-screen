package br.com.locci.adscreen.monitor;

import br.com.locci.adscreen.ad.entity.Ad;
import br.com.locci.adscreen.ad.entity.AdColor;
import br.com.locci.adscreen.ad.service.AdDraft;
import br.com.locci.adscreen.ad.service.AdService;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.service.EstablishmentService;
import br.com.locci.adscreen.screen.entity.Screen;
import br.com.locci.adscreen.screen.service.ScreenService;
import br.com.locci.adscreen.user.entity.AppUser;
import br.com.locci.adscreen.user.repository.AppUserRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Quando a TV saiu do ar, por quê, o que passou nela, o botão Testar e o aviso por e-mail. */
@SpringBootTest(properties = {"spring.mail.host=smtp.teste.example", "app.mail.from=nao-responda@teste.example"})
class MonitoramentoTest {

    @Autowired WebApplicationContext context;
    @Autowired EstablishmentService establishments;
    @Autowired ScreenService screens;
    @Autowired AdService ads;
    @Autowired AlertService alerts;
    @Autowired ServerPulse pulse;
    @Autowired AppUserRepository users;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean JavaMailSender correio;

    MockMvc mvc;
    String sufixo;
    String dono;
    Organization padaria;
    Screen caixa;

    @BeforeEach
    void umaTvNoAr() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        Instant antes = Instant.now().minus(Duration.ofDays(90));
        pulse.restarted(antes, antes); // o servidor está no ar há meses
        sufixo = UUID.randomUUID().toString().substring(0, 8);
        dono = sufixo + "@padaria.example";
        padaria = establishments.register("Padaria " + sufixo, 5, "Ana " + sufixo, dono).organization();
        caixa = tv("Caixa");
    }

    private Screen tv(String nome) {
        return screens.assignOrganization(screens.createPending(nome, null).getId(), padaria.getId());
    }

    private static RequestPostProcessor adscreen() {
        return user("admin@locci.com.br").roles("SUPERADMIN");
    }

    private RequestPostProcessor ana() {
        return user(dono).roles("USER");
    }

    private MockHttpServletRequestBuilder sinal(Screen tv, String pagina) {
        return post("/tv/signal").cookie(new Cookie("screenId", tv.getId().toString())).param("page", pagina).param("up", "3600000");
    }

    private void avisa(MockHttpServletRequestBuilder sinal) throws Exception {
        mvc.perform(sinal).andExpect(status().isNoContent());
    }

    /** O último sinal passa a ter acontecido há tantos minutos. */
    private void emSilencio(Screen tv, int minutos) {
        jdbc.update("update screen_signal set seen_at = now() - make_interval(mins => ?) where screen_id = ?", minutos, tv.getId());
        jdbc.update("update screen set monitored_since = now() - interval '10 days' where id = ?", tv.getId());
    }

    private List<String> motivos(Screen tv) {
        return jdbc.queryForList("select reason from screen_outage where screen_id = ? order by ended_at", String.class, tv.getId());
    }

    private String abre(String endereco) throws Exception {
        return mvc.perform(get(endereco).with(adscreen())).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private static void tem(String pagina, String texto) {
        assertTrue(pagina.contains(texto), "faltou: " + texto);
    }

    private static void naoTem(String pagina, String texto) {
        assertFalse(pagina.contains(texto), "sobrou: " + texto);
    }

    @Test
    void oMotivoSaiDoQueATvContaQuandoVolta() throws Exception {
        avisa(sinal(caixa, "a"));
        emSilencio(caixa, 20);
        avisa(sinal(caixa, "a").param("failed", "75")); // a página ficou tentando
        emSilencio(caixa, 20);
        avisa(sinal(caixa, "a").param("failed", "1")); // a página dormiu junto com a TV
        emSilencio(caixa, 20);
        avisa(sinal(caixa, "a").param("refused", "75"));
        emSilencio(caixa, 20);
        avisa(sinal(caixa, "b")); // a página nasceu de novo, sem ter sido fechada
        emSilencio(caixa, 20);
        avisa(sinal(caixa, "c").param("closed", "true"));
        emSilencio(caixa, 20);
        avisa(post("/tv/signal").cookie(new Cookie("screenId", caixa.getId().toString())));

        assertEquals(List.of("INTERNET", "STANDBY", "SERVER", "POWER", "CLOSED", "UNKNOWN"), motivos(caixa));
    }

    @Test
    void umaFalhaCurtaNaoEQueda() throws Exception {
        avisa(sinal(caixa, "a"));
        emSilencio(caixa, 1);
        avisa(sinal(caixa, "a"));
        assertEquals(List.of(), motivos(caixa));
    }

    @Test
    void servidorParadoNaoContaComoQueda() throws Exception {
        avisa(sinal(caixa, "a"));
        emSilencio(caixa, 30);
        Instant agora = Instant.now();
        pulse.restarted(agora.minus(Duration.ofMinutes(30)), agora.minus(Duration.ofSeconds(20)));
        avisa(sinal(caixa, "a").param("failed", "100"));
        assertEquals(List.of(), motivos(caixa));

        // esta já estava em silêncio antes de o servidor parar
        emSilencio(caixa, 50);
        avisa(sinal(caixa, "a").param("failed", "200"));
        assertEquals(List.of("INTERNET"), motivos(caixa));
    }

    @Test
    void foraDoHorarioNaoContaENaTvVencidaTambemNao() throws Exception {
        avisa(sinal(caixa, "a"));
        LocalTime agora = LocalTime.now(ZoneId.of("America/Sao_Paulo"));
        // a loja abriu agora: o silêncio de antes foi com ela fechada
        jdbc.update("update screen set opens_at = ?, closes_at = ? where id = ?", agora.minusMinutes(1), agora.plusHours(2), caixa.getId());
        emSilencio(caixa, 300);
        avisa(sinal(caixa, "b"));
        String pagina = abre("/platform/screens/" + caixa.getId());
        tem(pagina, "<dd>100%</dd>");
        naoTem(pagina, "Provável");

        Screen vencida = tv("Vencida");
        avisa(sinal(vencida, "a"));
        emSilencio(vencida, 60);
        jdbc.update("update screen_term set paid_until = current_date - 3 where screen_id = ?", vencida.getId());
        avisa(sinal(vencida, "b"));
        assertEquals(List.of(), motivos(vencida));
    }

    @Test
    void paginaDaTvMostraQuedasOQuePassouEOAparelho() throws Exception {
        Screen balcao = tv("Balcão");
        Ad pao = ads.create(padaria, AdDraft.text("Pão " + sufixo, AdColor.YELLOW));
        ads.place(pao.getId(), caixa.getId(), 10);
        avisa(sinal(caixa, "a"));
        avisa(sinal(balcao, "a"));
        emSilencio(caixa, 30);
        emSilencio(balcao, 30);
        avisa(sinal(caixa, "a").param("failed", "110").param("ad", pao.getId().toString()).param("trip", "84").param("size", "1920 x 1080")
                .param("plays", pao.getId() + ":40,lixo," + UUID.randomUUID() + ":3")
                .header("User-Agent", "Mozilla/5.0 (SMART-TV; Linux; Tizen 5.0) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/63.0 TV Safari/537.36"));
        avisa(sinal(caixa, "a").param("ad", pao.getId().toString()).param("trip", "84").param("size", "1920 x 1080").param("plays", pao.getId() + ":2")
                .header("User-Agent", "Mozilla/5.0 (SMART-TV; Linux; Tizen 5.0) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/63.0 TV Safari/537.36"));
        avisa(sinal(balcao, "a").param("failed", "110"));

        String pagina = abre("/platform/screens/" + caixa.getId());
        tem(pagina, "Últimos 7 dias");
        tem(pagina, "A internet da loja caiu");
        tem(pagina, "Balcão também caiu.");
        tem(pagina, "30 min");
        tem(pagina, "42 vezes");
        tem(pagina, "Samsung Tizen 5");
        tem(pagina, "boa, 84 ms");
        tem(pagina, "1920 x 1080");
        tem(pagina, "data-test=\"/platform/screens/" + caixa.getId() + "/test\"");
        tem(pagina, "Cadastro");

        String lista = abre("/platform/screens?organizationId=" + padaria.getId());
        tem(lista, "Passando Pão " + sufixo);
        tem(lista, "Excluir");

        String doCliente = mvc.perform(get("/admin/screens/" + caixa.getId()).with(ana())).andReturn().getResponse().getContentAsString();
        naoTem(doCliente, "Últimos 7 dias");
        naoTem(doCliente, "data-test");
    }

    @Test
    void tvForaDoArAparecePrimeiroNaListaENoDashboard() throws Exception {
        Screen balcao = tv("Balcão");
        avisa(sinal(caixa, "a"));
        avisa(sinal(balcao, "a"));
        emSilencio(caixa, 40);

        String pagina = abre("/platform/screens/" + caixa.getId());
        tem(pagina, "Ainda não voltou");
        tem(pagina, "A outra TV da loja continua no ar, então a internet está funcionando.");
        tem(abre("/platform/screens?organizationId=" + padaria.getId()), "Sem sinal desde ");
        String dashboard = abre("/platform");
        tem(dashboard, "Caixa está fora do ar");
        tem(dashboard, "href=\"/platform/screens/" + caixa.getId() + "\"");

        emSilencio(balcao, 40);
        dashboard = abre("/platform");
        tem(dashboard, "2 TVs estão fora do ar");
        tem(dashboard, "/platform/screens?organizationId=" + padaria.getId() + "&amp;show=OFF");
    }

    @Test
    void testarPedeUmSinalEContaQuantoDemorou() throws Exception {
        String endereco = "/platform/screens/" + caixa.getId() + "/test";
        Cookie cookie = new Cookie("screenId", caixa.getId().toString());
        avisa(sinal(caixa, "a"));
        mvc.perform(get("/tv/identity").cookie(cookie)).andExpect(header().doesNotExist("X-AdScreen-Test"));

        mvc.perform(post(endereco).with(adscreen())).andExpect(status().isNoContent());
        mvc.perform(get(endereco).with(adscreen())).andExpect(jsonPath("$.ms").isEmpty());
        mvc.perform(get("/tv/identity").cookie(cookie)).andExpect(header().string("X-AdScreen-Test", "1"));
        avisa(sinal(caixa, "a"));
        mvc.perform(get(endereco).with(adscreen())).andExpect(jsonPath("$.ms").isNumber());
        mvc.perform(get("/tv/identity").cookie(cookie)).andExpect(header().doesNotExist("X-AdScreen-Test"));

        mvc.perform(post(endereco).with(ana())).andExpect(status().isForbidden());
        mvc.perform(post("/admin/screens/" + caixa.getId() + "/test").with(ana())).andExpect(status().isForbidden());
    }

    @Test
    void oHistoricoVaiParaOAparelhoNovoESomeComODono() throws Exception {
        avisa(sinal(caixa, "a"));
        emSilencio(caixa, 20);
        avisa(sinal(caixa, "b"));
        emSilencio(caixa, 15);
        Screen nova = screens.createPending("Nova", null);
        screens.replaceDevice(caixa.getId(), nova.getId());
        assertEquals(List.of("POWER", "REPLACED"), motivos(nova));
        assertEquals(List.of(), motivos(caixa));
        tem(abre("/platform/screens/" + nova.getId()), "O aparelho foi trocado");

        screens.release(nova.getId());
        assertEquals(List.of(), motivos(nova));
        assertNull(jdbc.queryForObject("select monitored_since from screen where id = ?", java.sql.Timestamp.class, nova.getId()));
    }

    @Test
    void oClienteLigaOAvisoERecebeUmPorQueda() throws Exception {
        Screen balcao = tv("Balcão");
        avisa(sinal(caixa, "a"));
        avisa(sinal(balcao, "a"));
        String lista = mvc.perform(get("/admin/screens").with(ana())).andReturn().getResponse().getContentAsString();
        tem(lista, "Avisar por e-mail se uma TV sair do ar");
        naoTem(lista, "Quem recebe");

        emSilencio(caixa, 40);
        alerts.warn(padaria.getId());
        verify(correio, never()).send(any(SimpleMailMessage.class)); // desligado

        mvc.perform(post("/admin/screens/alerts").param("on", "true").with(ana())).andExpect(status().is3xxRedirection());
        tem(mvc.perform(get("/admin/screens").with(ana())).andReturn().getResponse().getContentAsString(), "Quem recebe");
        assertTrue(alerts.watched().contains(padaria.getId()));

        emSilencio(caixa, 5);
        alerts.warn(padaria.getId());
        verify(correio, never()).send(any(SimpleMailMessage.class)); // ainda é cedo

        emSilencio(caixa, 12);
        alerts.warn(padaria.getId());
        alerts.warn(padaria.getId());
        ArgumentCaptor<SimpleMailMessage> carta = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(correio, times(1)).send(carta.capture());
        assertArrayEquals(new String[]{dono}, carta.getValue().getTo());
        assertEquals("A TV Caixa está fora do ar", carta.getValue().getSubject());
        tem(carta.getValue().getText(), "Caixa: sem sinal desde ");
        tem(carta.getValue().getText(), "1 TV continua no ar.");

        avisa(sinal(caixa, "b")); // voltou, e caiu de novo
        emSilencio(caixa, 12);
        alerts.warn(padaria.getId());
        verify(correio, times(2)).send(any(SimpleMailMessage.class));
    }

    @Test
    void avisoPrecisaDeAlguemERespeitaOHorario() throws Exception {
        UUID ana = users.findByEmail(dono).map(AppUser::getId).orElseThrow();
        mvc.perform(post("/admin/screens/alerts").param("on", "true").with(ana()));
        mvc.perform(post("/admin/screens/alerts").param("on", "true").param("minutes", "30").with(ana()))
                .andExpect(flash().attribute("error", "Escolha quem recebe o aviso."));
        mvc.perform(post("/admin/screens/alerts").param("on", "true").param("minutes", "7").param("people", ana.toString()).with(ana()))
                .andExpect(flash().attributeExists("error"));
        mvc.perform(post("/admin/screens/alerts").param("on", "true").param("minutes", "30").param("people", ana.toString()).with(ana()))
                .andExpect(flash().attributeExists("success"));
        mvc.perform(post("/platform/screens/alerts").param("on", "true").with(adscreen())).andExpect(status().isForbidden());

        LocalTime agora = LocalTime.now(ZoneId.of("America/Sao_Paulo"));
        avisa(sinal(caixa, "a"));
        emSilencio(caixa, 500);
        jdbc.update("update screen set opens_at = ?, closes_at = ? where id = ?", agora.minusMinutes(5), agora.plusHours(1), caixa.getId());
        alerts.warn(padaria.getId());
        verify(correio, never()).send(any(SimpleMailMessage.class)); // abriu há 5 minutos

        mvc.perform(post("/admin/screens/alerts").with(ana()));
        assertFalse(alerts.watched().contains(padaria.getId()));
    }
}
