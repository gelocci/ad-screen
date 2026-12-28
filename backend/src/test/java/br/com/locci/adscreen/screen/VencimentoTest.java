package br.com.locci.adscreen.screen;

import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.service.OrganizationService;
import br.com.locci.adscreen.points.entity.PeriodDiscounts;
import br.com.locci.adscreen.points.entity.PointPricing;
import br.com.locci.adscreen.points.service.CheckoutService;
import br.com.locci.adscreen.points.service.PointService;
import br.com.locci.adscreen.points.service.RenewalJob;
import br.com.locci.adscreen.points.service.RenewalService;
import br.com.locci.adscreen.screen.entity.Screen;
import br.com.locci.adscreen.screen.entity.ScreenTerm;
import br.com.locci.adscreen.screen.repository.ScreenTermRepository;
import br.com.locci.adscreen.screen.service.ScreenRegistration;
import br.com.locci.adscreen.screen.service.ScreenService;
import br.com.locci.adscreen.user.entity.AppUser;
import br.com.locci.adscreen.user.entity.OrganizationUserRole;
import br.com.locci.adscreen.user.service.AppUserService;
import br.com.locci.adscreen.user.service.OrganizationUserService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** A TV paga vence, é renovada ou renova sozinha. */
@SpringBootTest(properties = {"spring.mail.host=smtp.teste.example", "app.mail.from=nao-responda@teste.example"})
class VencimentoTest {

    @Autowired WebApplicationContext context;
    @Autowired OrganizationService organizationService;
    @Autowired AppUserService appUserService;
    @Autowired OrganizationUserService organizationUserService;
    @Autowired ScreenService screenService;
    @Autowired PointService pointService;
    @Autowired CheckoutService checkoutService;
    @Autowired RenewalService renewalService;
    @Autowired RenewalJob job;
    @Autowired ScreenTermRepository terms;
    @Autowired br.com.locci.adscreen.organization.service.EstablishmentService establishmentService;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean JavaMailSender correio;

    MockMvc mvc;
    Organization loja;
    String email;
    RequestPostProcessor dono;
    PointPricing precoAntes;

    @BeforeEach
    void loja() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        precoAntes = pointService.pricing();
        pointService.changePricing(1000, 3, 10, new PeriodDiscounts(0, 5, 10, 15));
        String slug = "loja-" + UUID.randomUUID();
        loja = organizationService.create(Organization.create(slug, slug));
        email = UUID.randomUUID() + "@teste.example";
        AppUser bia = appUserService.create(AppUser.create("Bia", email, "x"));
        organizationUserService.linkUserToOrganization(loja.getId(), bia.getId(), OrganizationUserRole.OWNER);
        dono = user(email).roles("USER");
    }

    @AfterEach
    void devolvePreco() {
        pointService.changePricing(precoAntes.getMonthlyCents(), precoAntes.getDiscountEvery(), precoAntes.getDiscountPercent(), precoAntes.getPeriods());
    }

    private static LocalDate hoje() { return ScreenTerm.today(); }
    private static String dia(LocalDate d) { return d.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")); }
    private LocalDate vence(Screen tv) { return screenService.paidUntil(tv.getId()); }
    private int pontos() { return organizationService.findById(loja.getId()).getScreenLimit(); }
    private int pagamentos() { return checkoutService.payments(loja.getId()).size(); }

    private Screen cadastra(String nome) {
        return screenService.enroll(loja.getId(), new ScreenRegistration(nome, null, null, null, null));
    }

    private ResultActions paga(String meses, String como, boolean automatica, Screen... tvs) throws Exception {
        return paga(checkoutService.version(loja.getId()), meses, como, automatica, tvs);
    }

    private ResultActions paga(String visto, String meses, String como, boolean automatica, Screen... tvs) throws Exception {
        var pedido = post("/admin/screens/activate").with(dono).param("organizationId", loja.getId().toString())
                .param("points", "" + pontos()).param("seen", visto).param("months", meses).param("payment", como)
                .param("automatic", "" + automatica);
        for (Screen tv : tvs) pedido.param("screens", tv.getId().toString());
        return Pagamento.conclui(mvc, dono, loja.getId(), mvc.perform(pedido));
    }

    /** Cadastrada, paga por um mês e com o aparelho ligado. */
    private Screen noAr(String nome, String como, boolean automatica) throws Exception {
        Screen tv = cadastra(nome);
        paga("1", como, automatica, tv).andExpect(redirectedUrlPattern("/admin/screens/connect?screens=*"));
        Screen aparelho = screenService.createPending("Tela", null);
        return screenService.replaceDevice(tv.getId(), aparelho.getId());
    }

    private void venceEm(Screen tv, LocalDate dia) {
        jdbc.update("update screen_term set paid_until = ?, due_day = ? where screen_id = ?", dia, dia.getDayOfMonth(), tv.getId());
    }

    private ResultActions abre(String pagina) throws Exception {
        return mvc.perform(get(pagina).with(dono)).andExpect(status().isOk());
    }

    @Test
    void vencidaFicaPretaEVoltaPagando() throws Exception {
        Screen tv = noAr("Fachada", "PIX", false);
        Cookie aparelho = new Cookie("screenId", tv.getId().toString());
        long antes = Long.parseLong(mvc.perform(get("/tv/info").cookie(aparelho)).andReturn().getResponse().getContentAsString()
                .replaceAll(".*\"ends\":(\\d+).*", "$1"));
        assertEquals(hoje().plusMonths(1).plusDays(1).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli(), antes);

        venceEm(tv, hoje()); // o dia do vencimento ainda vale
        abre("/admin/screens").andExpect(content().string(allOf(containsString("Vence em " + dia(hoje())), containsString("Renovar"), not(containsString("Inativa")))));

        venceEm(tv, hoje().minusDays(1));
        screenService.identify(java.util.List.of(tv));
        mvc.perform(get("/tv/identity").cookie(aparelho)).andExpect(status().isNoContent());
        mvc.perform(get("/tv/info").cookie(aparelho)).andExpect(jsonPath("$.ends", lessThanOrEqualTo(java.time.LocalDateTime.now(ScreenTerm.BRASILIA).toInstant(java.time.ZoneOffset.UTC).toEpochMilli())));
        for (String pagina : new String[]{"/admin/screens", "/admin/account"}) {
            abre(pagina).andExpect(content().string(allOf(containsString("Venceu em " + dia(hoje().minusDays(1))), containsString("Inativa"),
                    containsString(">Pagar</a>"), not(containsString(">Renovar</a>")))));
        }
        abre("/admin").andExpect(content().string(allOf(containsString("Inativa: falta pagar"), containsString("1 TV está inativa"), containsString(">Pagar</a>"))));
        abre("/admin/screens/" + tv.getId()).andExpect(content().string(allOf(containsString("Falta pagar"), containsString("Trocar o aparelho"))));

        // o aparelho continua o mesmo: não passa pelo QR code
        abre("/admin/screens/activate").andExpect(content().string(allOf(containsString("Fachada"), not(containsString("Ativar com o QR code")))));
        String visto = checkoutService.version(loja.getId());
        paga(visto, "3", "PIX", false, tv).andExpect(redirectedUrl("/admin/screens"));
        paga(visto, "3", "PIX", false, tv).andExpect(flash().attribute("error", containsString("mudaram"))); // clique repetido
        assertEquals(hoje().plusMonths(3), vence(tv));
        assertEquals(1, pontos());
        assertEquals(2, pagamentos());
        assertEquals(2850, checkoutService.payments(loja.getId()).getFirst().getAddedCents());
    }

    @Test
    void renovarSomaAoQueFaltaEJuntaComATvNova() throws Exception {
        Screen a = noAr("A", "PIX", false), b = noAr("B", "PIX", false), nova = cadastra("Nova");
        venceEm(a, hoje().plusDays(5));
        abre("/admin").andExpect(content().string(containsString("Vence em " + dia(hoje().plusDays(5)))));
        abre("/admin/screens/activate").andExpect(content().string(not(containsString(a.getId().toString())))); // sem pedir para renovar, só a nova
        abre("/admin/screens/activate?screens=" + a.getId()).andExpect(content().string(allOf(containsString(b.getId().toString()), containsString(nova.getId().toString()))));
        LocalDate daB = vence(b);
        paga("1", "PIX", false, a, b, nova).andExpect(redirectedUrlPattern("/admin/screens/connect?screens=*"));
        assertEquals(hoje().plusDays(5).plusMonths(1), vence(a));
        assertEquals(daB.plusMonths(1), vence(b));
        assertEquals(hoje().plusMonths(1), vence(nova));
        assertEquals(3, pontos());
        assertEquals(2700, checkoutService.payments(loja.getId()).getFirst().getAddedCents()); // as 3 no mesmo pagamento
    }

    @Test
    void automaticaCobraSoNoDiaDoVencimento() throws Exception {
        Screen a = noAr("A", "NEW_CARD", true), pix = noAr("Pix", "PIX", true);
        abre("/admin/screens").andExpect(content().string(allOf(containsString("Renova em " + dia(vence(a))), containsString("Vence em " + dia(vence(pix))))));
        assertEquals(2, pagamentos());
        venceEm(a, hoje().plusDays(1));
        venceEm(pix, hoje());
        renewalService.renew(loja.getId());
        assertEquals(2, pagamentos()); // nunca antes

        venceEm(a, hoje());
        renewalService.renew(loja.getId());
        renewalService.renew(loja.getId());
        assertEquals(3, pagamentos());
        assertEquals("Visa final 4242", checkoutService.payments(loja.getId()).getFirst().getPaidWith());
        assertEquals(hoje().plusMonths(1), vence(a));
        assertEquals(hoje(), vence(pix));
        assertEquals(2, pontos());

        // desligar e ligar pela conta
        String conta = "/admin/account/renewal";
        mvc.perform(post(conta).with(dono).param("organizationId", loja.getId().toString()).param("screenId", a.getId().toString()));
        assertFalse(terms.findByScreenId(a.getId()).orElseThrow().isAutomatic());
        mvc.perform(post(conta).with(dono).param("organizationId", loja.getId().toString()).param("screenId", a.getId().toString()).param("automatic", "true"));
        assertTrue(terms.findByScreenId(a.getId()).orElseThrow().isAutomatic());

        // o cartão não passou: não tenta de novo e a TV só volta pagando
        jdbc.update("update payment_card set expires = '01/20' where organization_id = ?", loja.getId());
        venceEm(a, hoje().minusDays(1));
        renewalService.renew(loja.getId());
        assertEquals(3, checkoutService.payments(loja.getId()).stream().filter(p -> p.isApproved()).count());
        abre("/admin/account").andExpect(content().string(allOf(containsString("Recusado"), containsString("Venceu em"))));
        assertTrue(screenService.isExpired(a.getId()));
        assertFalse(terms.findByScreenId(a.getId()).orElseThrow().isAutomatic());
    }

    @Test
    void aHabilitadaNaPlataformaTambemValePorUmMes() throws Exception {
        establishmentService.update(loja.getId(), loja.getName(), 2);
        establishmentService.update(loja.getId(), loja.getName(), 2);
        assertEquals(2, terms.findFree(loja.getId()).size());
        abre("/admin/screens").andExpect(content().string(containsString("Vence em " + dia(hoje().plusMonths(1)))));
        var nova = establishmentService.register("Loja " + UUID.randomUUID(), 3, "Ana", UUID.randomUUID() + "@teste.example").organization();
        assertEquals(3, terms.findFree(nova.getId()).size());
    }

    /** O que a V33 fez uma vez: refaz o começo dela e roda o arquivo. */
    @Test
    void asContratadasAntesDasTarifasGanhamUmMes() throws Exception {
        Screen semData = noAr("Antiga", "PIX", false), comData = noAr("Nova", "PIX", false), porPagar = cadastra("Por pagar");
        venceEm(comData, hoje().plusDays(3));
        jdbc.update("delete from screen_term where screen_id = ?", semData.getId());
        jdbc.update("update organization set screen_limit = 4 where id = ?", loja.getId()); // e duas vagas sem TV
        jdbc.execute(new String(getClass().getResourceAsStream("/db/migration/V33__every_paid_screen_expires.sql").readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
        assertEquals(hoje().plusMonths(1), vence(semData));
        assertEquals(hoje().plusDays(3), vence(comData));
        assertNull(vence(porPagar));
        assertEquals(2, terms.findFree(loja.getId()).size());
        assertEquals(4, terms.countByOrganizationId(loja.getId()));
    }

    @Test
    void contratadaNoDia31VoltaParaODia31() {
        ScreenTerm prazo = new ScreenTerm(loja.getId(), 1);
        org.springframework.test.util.ReflectionTestUtils.setField(prazo, "paidUntil", LocalDate.of(2090, 1, 31));
        org.springframework.test.util.ReflectionTestUtils.setField(prazo, "dueDay", 31);
        prazo.renewAutomatically();
        assertEquals(LocalDate.of(2090, 2, 28), prazo.getPaidUntil());
        prazo.renewAutomatically();
        assertEquals(LocalDate.of(2090, 3, 31), prazo.getPaidUntil());
    }

    @Test
    void excluirParaDeCobrarEAVagaVencidaSai() throws Exception {
        Screen a = noAr("A", "NEW_CARD", true), b = noAr("B", "PIX", false);
        mvc.perform(post("/admin/screens/{id}/delete", a.getId()).with(dono)).andExpect(flash().attribute("success", containsString("já está paga")));
        assertFalse(terms.findFree(loja.getId()).getFirst().isAutomatic());
        assertEquals(2, pontos());
        jdbc.update("update screen_term set paid_until = ? where organization_id = ? and screen_id is null", hoje().minusDays(1), loja.getId());
        renewalService.dropEmpty(loja.getId());
        assertEquals(1, pontos());

        venceEm(b, hoje().minusDays(1));
        mvc.perform(post("/admin/screens/{id}/delete", b.getId()).with(dono)).andExpect(flash().attribute("success", not(containsString("já está paga"))));
        assertEquals(0, pontos());
        assertEquals(0, terms.countByOrganizationId(loja.getId()));
    }

    @Test
    void avisaPorEmailUmaVezSeteDiasAntes() throws Exception {
        Screen a = noAr("Fachada", "PIX", false), auto = noAr("Balcão", "NEW_CARD", true);
        venceEm(a, hoje().plusDays(8));
        venceEm(auto, hoje().plusDays(3));
        renewalService.warn(loja.getId());
        verify(correio, never()).send(org.mockito.ArgumentMatchers.any(SimpleMailMessage.class));
        venceEm(a, hoje().plusDays(7));
        renewalService.warn(loja.getId());
        renewalService.warn(loja.getId());
        ArgumentCaptor<SimpleMailMessage> carta = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(correio, times(1)).send(carta.capture());
        assertEquals(email, carta.getValue().getTo()[0]);
        assertEquals("Fachada vence em " + dia(hoje().plusDays(7)), carta.getValue().getSubject());
        assertTrue(carta.getValue().getText().contains("Fachada: vence em"));
        assertFalse(carta.getValue().getText().contains("Balcão"));
        job.run();
        assertEquals(hoje().plusDays(3), vence(auto));
    }
}
