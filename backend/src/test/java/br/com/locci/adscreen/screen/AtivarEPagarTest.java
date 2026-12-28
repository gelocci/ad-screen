package br.com.locci.adscreen.screen;

import br.com.locci.adscreen.activation.service.ActivationSessionService;
import br.com.locci.adscreen.ad.entity.AdColor;
import br.com.locci.adscreen.ad.service.AdDraft;
import br.com.locci.adscreen.ad.service.AdService;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.service.OrganizationService;
import br.com.locci.adscreen.points.entity.PaymentCard;
import br.com.locci.adscreen.points.entity.PeriodDiscounts;
import br.com.locci.adscreen.points.entity.PointPricing;
import br.com.locci.adscreen.points.service.CheckoutService;
import br.com.locci.adscreen.points.service.PointService;
import br.com.locci.adscreen.screen.entity.Screen;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Cadastrar de graça, ativar pagando (demonstração), ligar o aparelho, e a página Minha conta. */
@SpringBootTest
class AtivarEPagarTest {

    @Autowired WebApplicationContext context;
    @Autowired OrganizationService organizationService;
    @Autowired AppUserService appUserService;
    @Autowired OrganizationUserService organizationUserService;
    @Autowired ActivationSessionService sessions;
    @Autowired ScreenService screenService;
    @Autowired AdService adService;
    @Autowired PointService pointService;
    @Autowired CheckoutService checkoutService;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired JdbcTemplate jdbc;
    @Autowired br.com.locci.adscreen.screen.repository.ScreenTermRepository termRepository;
    @Autowired br.com.locci.adscreen.organization.service.EstablishmentService establishmentService;

    MockMvc mvc;
    Organization loja;
    String email;
    RequestPostProcessor dono;
    PointPricing precoAntes;

    @BeforeEach
    void loja() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        precoAntes = pointService.pricing();
        pointService.changePricing(3990, 3, 10, new PeriodDiscounts(0, 5, 10, 15));
        loja = novaLoja(0);
        email = pessoa(loja, OrganizationUserRole.OWNER, "");
        dono = user(email).roles("USER");
    }

    @AfterEach
    void devolvePreco() {
        pointService.changePricing(precoAntes.getMonthlyCents(), precoAntes.getDiscountEvery(), precoAntes.getDiscountPercent(), precoAntes.getPeriods());
    }

    private Organization novaLoja(int pontos) {
        String slug = "loja-" + UUID.randomUUID();
        Organization org = Organization.create(slug, slug);
        org.changeScreenLimit(pontos);
        return organizationService.create(org);
    }

    private String pessoa(Organization org, OrganizationUserRole papel, String permissoes) {
        AppUser u = appUserService.create(AppUser.create("Bia", UUID.randomUUID() + "@teste.example", passwordEncoder.encode("senha-antiga")));
        organizationUserService.linkUserToOrganization(org.getId(), u.getId(), papel);
        jdbc.update("update organization_user set permissions = ? where user_id = ?", permissoes, u.getId());
        return u.getEmail();
    }

    private Screen cadastra(String nome) {
        return screenService.enroll(loja.getId(), new ScreenRegistration(nome, null, "Campinas, SP", null, null));
    }

    private ResultActions salva(RequestPostProcessor quem, String nome) throws Exception {
        return mvc.perform(post("/admin/screens/new").with(quem).param("organizationId", loja.getId().toString())
                .param("name", nome).param("place", "Porta").param("city", "Campinas, SP"));
    }

    private ResultActions ativa(RequestPostProcessor quem, int pontos, String pagamento, Screen... tvs) throws Exception {
        return ativa(quem, pontos, "1", pagamento, tvs);
    }

    /** Paga até o fim. */
    private ResultActions ativa(RequestPostProcessor quem, int pontos, String meses, String pagamento, Screen... tvs) throws Exception {
        return Pagamento.conclui(mvc, quem, loja.getId(), pede(quem, pontos, meses, pagamento, tvs));
    }

    /** Só o "Pagar e continuar". */
    private ResultActions pede(RequestPostProcessor quem, int pontos, String meses, String pagamento, Screen... tvs) throws Exception {
        var pedido = post("/admin/screens/activate").with(quem).param("organizationId", loja.getId().toString())
                .param("points", "" + pontos).param("seen", checkoutService.version(loja.getId())).param("payment", pagamento).param("months", meses);
        for (Screen tv : tvs) pedido.param("screens", tv.getId().toString());
        return mvc.perform(pedido);
    }

    private Screen atual(Screen tv) { return screenService.findById(tv.getId()); }
    private int pontos() { return organizationService.findById(loja.getId()).getScreenLimit(); }

    @Test
    void cadastraVariasSemPagarEElasAparecemNaLista() throws Exception {
        salva(dono, "Fachada").andExpect(redirectedUrlPattern("/admin/screens/activate?screens=*"));
        mvc.perform(get("/admin/screens/activate").with(dono)).andExpect(content().string(allOf(containsString("Cadastrar outra TV"),
                containsString("/admin/screens/new?screens=" + screenService.drafts(loja.getId()).getFirst().getId()))));
        salva(dono, "Corredor");
        salva(dono, "Caixa").andExpect(redirectedUrlPattern("/admin/screens/activate?screens=*"));
        assertEquals(0, pontos());
        mvc.perform(get("/admin/screens").with(dono)).andExpect(content().string(allOf(containsString("Fachada"),
                containsString("Corredor"), containsString("Inativa"), containsString("Ativar as 3"))));
        mvc.perform(get("/admin").with(dono)).andExpect(content().string(allOf(containsString("inativas"),
                containsString("Fachada, Corredor, Caixa"), not(containsString("Pontos")))));
        mvc.perform(get("/admin/screens/" + screenService.drafts(loja.getId()).getFirst().getId()).with(dono))
                .andExpect(content().string(containsString("Ativar esta TV")));

        // com erro, nada é gravado e o que foi digitado volta
        mvc.perform(post("/admin/screens/new").with(dono).param("organizationId", loja.getId().toString())
                        .param("name", "Errada").param("city", "Atlântida"))
                .andExpect(flash().attribute("typed", new ScreenRegistration("Errada", null, "Atlântida", null, null))).andExpect(flash().attributeExists("error"));
        assertEquals(3, screenService.drafts(loja.getId()).size());
    }

    @Test
    void pagaVariasDeUmaVezEOCartaoFicaSalvo() throws Exception {
        Screen a = cadastra("A"), b = cadastra("B"), c = cadastra("C"), d = cadastra("D");
        ativa(dono, 0, "NEW_CARD", a, b, c).andExpect(redirectedUrlPattern("/admin/screens/connect?screens=*"));
        assertEquals(3, pontos());
        assertFalse(atual(a).isDraft());
        assertTrue(atual(d).isDraft());
        mvc.perform(get("/admin/screens/connect").with(dono)).andExpect(content().string(containsString("Esperando o aparelho")));

        List<PaymentCard> cartoes = checkoutService.cards(loja.getId());
        assertEquals(List.of("Visa final 4242"), cartoes.stream().map(PaymentCard::getLabel).toList());
        assertTrue(cartoes.getFirst().isInUse());
        mvc.perform(get("/admin/screens/activate").with(dono)).andExpect(content().string(allOf(
                containsString("Visa final 4242"), containsString("Outro cartão"), containsString("Por quanto tempo?"))));
        // 3 x 39,90 menos 10%
        mvc.perform(get("/admin/account").with(dono)).andExpect(content().string(allOf(containsString("R$ 107,73"),
                containsString("3 TVs, 1 mês, Visa final 4242"), containsString("Inativa"))));

        ativa(dono, 3, "PIX", d).andExpect(redirectedUrlPattern("/admin/screens/connect?screens=*"));
        assertFalse(checkoutService.cards(loja.getId()).getFirst().isInUse());
        cadastra("E");
        mvc.perform(get("/admin/screens/activate").with(dono)) // vem marcado o que está em uso
                .andExpect(content().string(containsString("value=\"PIX\" required checked=\"checked\"")));
        assertEquals(3990, checkoutService.payments(loja.getId()).getFirst().getAddedCents());
    }

    @Test
    void pagaAVistaPeloTempoEscolhidoEATvMostraQuandoVence() throws Exception {
        Screen a = cadastra("A"), b = cadastra("B"), c = cadastra("C");
        ativa(dono, 0, "", "PIX", a).andExpect(flash().attribute("error", containsString("quanto tempo")));
        ativa(dono, 0, "2", "PIX", a).andExpect(flash().attribute("error", containsString("quanto tempo")));
        assertEquals(0, pontos());
        ativa(dono, 0, "12", "PIX", a, b, c).andExpect(redirectedUrlPattern("/admin/screens/connect?screens=*"));
        // 3 x 12 x 39,90, menos 10% por número de TVs e 15% por tempo
        assertEquals(107730, checkoutService.payments(loja.getId()).getFirst().getAddedCents());
        String umAno = "Vence em " + dia(12);
        assertEquals(3, vezes("/admin/screens", umAno));
        assertEquals(3, vezes("/admin/account", umAno));

        // excluir a TV não perde o tempo pago: a vaga continua na lista, e a TV nova não fica com ele
        mvc.perform(post("/admin/screens/{id}/delete", a.getId()).with(dono));
        assertEquals(3, vezes("/admin/screens", umAno));
        Screen d = cadastra("D");
        assertEquals(3, vezes("/admin/screens", "Vence em")); // a D ainda não foi paga
        ativa(dono, 3, "1", "PIX", d);
        assertEquals(1, vezes("/admin/screens", "Vence em " + dia(1)));
        assertEquals(java.time.LocalDate.now(java.time.ZoneId.of("America/Sao_Paulo")).plusMonths(1), termRepository.findByScreenId(d.getId()).orElseThrow().getPaidUntil());
        ocupa(dono, 1, "E").andExpect(redirectedUrlPattern("/admin/screens/connect?screens=*"));
        Screen e = screenService.findByOrganizationId(loja.getId()).stream().filter(tv -> tv.getNumber() == 1).findFirst().orElseThrow();
        assertEquals(3, vezes("/admin/screens", umAno));

        // com duas vagas de prazos diferentes, cada TV fica com o que a lista mostrava
        mvc.perform(post("/admin/screens/{id}/delete", d.getId()).with(dono));
        mvc.perform(post("/admin/screens/{id}/delete", c.getId()).with(dono));
        ocupa(dono, 4, "Quatro");
        Screen quatro = screenService.findByOrganizationId(loja.getId()).stream().filter(tv -> tv.getNumber() == 4).findFirst().orElseThrow();
        assertEquals(PointService.paidUntil(1), termRepository.findByScreenId(quatro.getId()).orElseThrow().getPaidUntil());

        // o aparelho que assume a TV, e o que a substitui, ficam com o prazo dela
        Screen aparelho = screenService.createPending("Tela", null), outro = screenService.createPending("Tela", null);
        screenService.replaceDevice(e.getId(), aparelho.getId());
        screenService.replaceDevice(aparelho.getId(), outro.getId());
        assertEquals(outro.getId(), termRepository.findByScreenId(outro.getId()).orElseThrow().getScreenId());
        assertEquals(3, vezes("/admin/screens", umAno));

        // desativar libera o tempo, e diminuir as TVs habilitadas tira o que sobrou
        screenService.release(outro.getId());
        assertEquals(2, termRepository.findFree(loja.getId()).size());
        establishmentService.update(loja.getId(), loja.getName(), 3);
        assertEquals(3, termRepository.countByOrganizationId(loja.getId()));
        assertEquals(1, termRepository.findFree(loja.getId()).size());

        jdbc.update("update screen_term set paid_until = date '2020-02-01' where screen_id = ?", b.getId());
        assertEquals(1, vezes("/admin/screens", "Venceu em 01/02/2020"));
    }

    private static String dia(int meses) {
        return PointService.paidUntil(meses).format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"));
    }

    private int vezes(String pagina, String texto) throws Exception {
        return mvc.perform(get(pagina).with(dono)).andReturn().getResponse().getContentAsString().split(texto, -1).length - 1;
    }

    @Test
    void semEscolherDireitoNadaMuda() throws Exception {
        Screen a = cadastra("A");
        Screen deOutra = screenService.enroll(novaLoja(1).getId(), new ScreenRegistration("X", null, null, null, null));
        ativa(dono, 0, "PIX").andExpect(flash().attribute("error", containsString("pelo menos uma")));
        ativa(dono, 0, "", a).andExpect(flash().attribute("error", containsString("como pagar")));
        ativa(dono, 0, UUID.randomUUID().toString(), a).andExpect(flash().attribute("error", containsString("como pagar")));
        ativa(dono, 5, "PIX", a).andExpect(flash().attribute("error", containsString("mudaram")));
        ativa(dono, 0, "PIX", a, deOutra).andExpect(flash().attribute("error", containsString("já foi ativada")));
        assertEquals(0, pontos());
        assertTrue(atual(a).isDraft());
        assertTrue(atual(deOutra).isDraft());
        assertTrue(checkoutService.payments(loja.getId()).isEmpty());
    }

    @Test
    void cliqueDuploPagaUmaVez() throws Exception {
        Screen a = cadastra("A");
        var codigos = juntos(() -> pede(dono, 0, "1", "PIX", a).andReturn().getResponse().getRedirectedUrl());
        assertEquals(1, codigos.size(), codigos.toString()); // o mesmo Pix
        UUID pix = checkoutService.payments(loja.getId()).getFirst().getId();
        juntos(() -> { checkoutService.pay(pix); return ""; }); // o banco avisa mais de uma vez
        assertEquals(1, pontos());
        assertEquals(PointService.paidUntil(1), termRepository.findByScreenId(a.getId()).orElseThrow().getPaidUntil());
        assertEquals(1, checkoutService.payments(loja.getId()).size());
    }

    private static java.util.Set<String> juntos(Callable<String> clique) throws Exception {
        var respostas = new java.util.HashSet<String>();
        try (var pool = Executors.newFixedThreadPool(5)) {
            for (var f : pool.invokeAll(IntStream.range(0, 5).mapToObj(i -> clique).toList())) respostas.add(f.get());
        }
        return respostas;
    }

    private void vence(String pix) {
        jdbc.update("update point_request set expires_at = expires_at - interval '1 hour' where id = ?", UUID.fromString(id(pix)));
    }

    private static String id(String pix) { return pix.replaceAll(".*/pay/([^/]+).*", "$1"); }

    private String pixDe(int pontos, Screen... tvs) throws Exception {
        String pix = pede(dono, pontos, "1", "PIX", tvs).andReturn().getResponse().getRedirectedUrl();
        assertTrue(pix.matches("/admin/screens/pay/[0-9a-f-]{36}"), pix);
        return pix;
    }

    @Test
    void oPixEsperaENadaMudaAteCair() throws Exception {
        Screen a = cadastra("A"), b = cadastra("B");
        String pix = pixDe(0, a);
        assertEquals(0, pontos());
        assertTrue(atual(a).isDraft());
        mvc.perform(get(pix).with(dono)).andExpect(content().string(allOf(containsString("Esperando o pagamento"), containsString("Pix copia e cola"),
                containsString("R$ 39,90"), containsString("1 TV por 1 mês"), containsString("Vence em"), containsString("Pagar com cartão"))));
        String espera = pix + "/waiting?organizationId=" + loja.getId();
        mvc.perform(get(espera).with(dono)).andExpect(content().string("true"));
        mvc.perform(get("/admin/account").with(dono)).andExpect(content().string(allOf(containsString("Esperando"), containsString("Ver Pix"))));

        // Ativar volta para o mesmo Pix; dá para pagar de outro jeito, e com outra TV é outro pagamento
        String ativar = "/admin/screens/activate?screens=" + a.getId();
        mvc.perform(get(ativar).with(dono)).andExpect(redirectedUrl(pix));
        mvc.perform(get(ativar + "&change=true").with(dono)).andExpect(content().string(containsString("Como você quer pagar?")));
        mvc.perform(get(ativar + "&change=true&card=true").with(dono)).andExpect(content().string(matchesPattern("(?s).*value=\"NEW_CARD\"[^>]*checked=.*")));
        mvc.perform(get(ativar + "&screens=" + b.getId()).with(dono)).andExpect(content().string(containsString("Como você quer pagar?")));

        long vendido = vendido();
        checkoutService.pay(UUID.fromString(id(pix)));
        checkoutService.pay(UUID.fromString(id(pix)));
        assertEquals(1, pontos());
        assertEquals(vendido + 3990, vendido()); // só o que foi pago
        mvc.perform(get(espera).with(dono)).andExpect(content().string("false"));
        mvc.perform(get(pix).with(dono)).andExpect(redirectedUrl("/admin/screens/connect?screens=" + a.getId()));
        mvc.perform(get("/admin/account").with(dono)).andExpect(content().string(allOf(containsString("Pago"), not(containsString("Ver Pix")))));
    }

    private long vendido() {
        return jdbc.queryForObject("select coalesce(sum(added_cents), 0) from point_request where status = 'APPROVED' and organization_id = ?", Long.class, loja.getId());
    }

    @Test
    void oPixVencidoGeraOutroEQuemPagaAtrasadoRecebe() throws Exception {
        Screen a = cadastra("A");
        String velho = pixDe(0, a);
        vence(velho);
        mvc.perform(get(velho).with(dono)).andExpect(content().string(allOf(containsString("Este código venceu"), not(containsString("Copiar código")))));
        assertTrue(checkoutService.payments(loja.getId()).isEmpty());
        mvc.perform(post(velho + "/simulate").with(dono).param("organizationId", loja.getId().toString()));
        assertEquals(0, pontos());
        String novo = mvc.perform(post(velho + "/again").with(dono).param("organizationId", loja.getId().toString())).andReturn().getResponse().getRedirectedUrl();
        assertNotEquals(velho, novo);
        assertEquals(novo, pixDe(0, a));

        // pagou o velho: vale, e o novo não pede de novo
        checkoutService.pay(UUID.fromString(id(velho)));
        assertEquals(1, pontos());
        assertFalse(atual(a).isDraft());
        mvc.perform(get(novo).with(dono)).andExpect(redirectedUrl("/admin/screens/connect?screens=" + a.getId()));
        mvc.perform(post(novo + "/again").with(dono).param("organizationId", loja.getId().toString())).andExpect(flash().attributeExists("error"));
        // pagou os dois: nada se perde, o tempo soma
        checkoutService.pay(UUID.fromString(id(novo)));
        assertEquals(1, pontos());
        assertEquals(PointService.paidUntil(2), termRepository.findByScreenId(a.getId()).orElseThrow().getPaidUntil());
    }

    @Test
    void aTvExcluidaAntesDeOPixCairViraVagaPaga() throws Exception {
        Screen a = cadastra("A"), b = cadastra("B");
        String pix = pixDe(0, a, b);
        mvc.perform(post("/admin/screens/{id}/delete", a.getId()).with(dono));
        checkoutService.pay(UUID.fromString(id(pix)));
        assertEquals(2, pontos());
        assertEquals(1, screenService.freePoints(loja.getId()));
        assertFalse(atual(b).isDraft());
        mvc.perform(get(pix).with(dono)).andExpect(redirectedUrlPattern("/admin/screens/connect?screens=*"));
    }

    @Test
    void cartaoRecusadoNaoAtivaNemFicaSalvo() throws Exception {
        Screen a = cadastra("A");
        String cartao = pede(dono, 0, "1", "NEW_CARD", a).andExpect(redirectedUrlPattern("/admin/screens/pay/*/card")).andReturn().getResponse().getRedirectedUrl();
        mvc.perform(get(cartao).with(dono)).andExpect(content().string(allOf(containsString("será recusado"), containsString("Pagar R$ 39,90"))));
        String volta = mvc.perform(post(cartao).with(dono).param("organizationId", loja.getId().toString()).param("sample", "REFUSED")).andReturn().getResponse().getRedirectedUrl();
        mvc.perform(get(volta).with(dono)).andExpect(redirectedUrl("/admin/screens/activate?screens=" + a.getId() + "&change=true"))
                .andExpect(flash().attribute("error", containsString("recusado")));
        assertEquals(0, pontos());
        assertTrue(checkoutService.cards(loja.getId()).isEmpty());
        mvc.perform(get("/admin/account").with(dono)).andExpect(content().string(allOf(containsString("Recusado"), containsString("Mastercard final 0002"))));

        // o cartão salvo que deixou de passar
        checkoutService.addCard(loja.getId(), PaymentCard.Sample.VISA);
        jdbc.update("update payment_card set expires = '01/20' where organization_id = ?", loja.getId());
        String salvo = checkoutService.cards(loja.getId()).getFirst().getId().toString();
        pixDe(0, a);
        assertTrue(checkoutService.cards(loja.getId()).getFirst().isInUse()); // só o pagamento feito troca a forma de pagamento
        pede(dono, 0, "1", salvo, a).andExpect(flash().attribute("error", containsString("recusado")));
        assertEquals(0, pontos());
        assertEquals(2, checkoutService.payments(loja.getId()).size());
    }

    @Test
    void cadastrarCartaoEmMinhaContaAbreATelaDoCartao() throws Exception {
        mvc.perform(get("/admin/account").with(dono)).andExpect(content().string(containsString("href=\"/admin/account/card\"")));
        mvc.perform(get("/admin/account/card").with(dono)).andExpect(content().string(allOf(
                containsString("Número do cartão"), containsString("Código de segurança"), not(containsString("Pagar R$")))));
        mvc.perform(cartaoNovo(dono, "REFUSED")).andExpect(redirectedUrl("/admin/account")).andExpect(flash().attribute("error", containsString("recusado")));
        assertTrue(checkoutService.cards(loja.getId()).isEmpty());
        mvc.perform(cartaoNovo(dono, "VISA")).andExpect(flash().attributeExists("success"));
        assertTrue(checkoutService.cards(loja.getId()).getFirst().isInUse());
        RequestPostProcessor contrata = user(pessoa(loja, OrganizationUserRole.EDITOR, "POINTS")).roles("USER");
        mvc.perform(get("/admin/account/card").with(contrata)).andExpect(redirectedUrl("/admin/account"));
        mvc.perform(cartaoNovo(contrata, "ELO")).andExpect(status().isForbidden());
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder cartaoNovo(RequestPostProcessor quem, String cartao) {
        return post("/admin/account/card").with(quem).param("organizationId", loja.getId().toString()).param("sample", cartao);
    }

    @Test
    void excluirOCartaoDesligaARenovacaoNele() throws Exception {
        Screen a = cadastra("A");
        ativa(dono, 0, "NEW_CARD", a);
        PaymentCard cartao = checkoutService.cards(loja.getId()).getFirst();
        checkoutService.renewAutomatically(loja.getId(), a.getId(), true);
        RequestPostProcessor contrata = user(pessoa(loja, OrganizationUserRole.EDITOR, "POINTS")).roles("USER");
        String excluir = "/admin/account/cards/" + cartao.getId() + "/delete";
        mvc.perform(post(excluir).with(contrata).param("organizationId", loja.getId().toString())).andExpect(status().isForbidden());
        Organization outra = novaLoja(0);
        RequestPostProcessor deFora = user(pessoa(outra, OrganizationUserRole.OWNER, "")).roles("USER");
        mvc.perform(post(excluir).with(deFora).param("organizationId", outra.getId().toString()));
        assertEquals(1, checkoutService.cards(loja.getId()).size());
        mvc.perform(post(excluir).with(dono).param("organizationId", loja.getId().toString())).andExpect(flash().attributeExists("success"));
        assertTrue(checkoutService.cards(loja.getId()).isEmpty());
        assertFalse(termRepository.findByScreenId(a.getId()).orElseThrow().isAutomatic());
        mvc.perform(get("/admin/account").with(dono)).andExpect(content().string(containsString("1 TV, 1 mês, Visa final 4242"))); // o pagamento continua na lista
    }

    @Test
    void oPagamentoSoAbreParaQuemContrataNaquelaOrganizacao() throws Exception {
        Screen a = cadastra("A");
        String pix = pixDe(0, a);
        Organization outra = novaLoja(0);
        RequestPostProcessor deFora = user(pessoa(outra, OrganizationUserRole.OWNER, "")).roles("USER");
        RequestPostProcessor tvs = user(pessoa(loja, OrganizationUserRole.EDITOR, "SCREENS")).roles("USER");
        mvc.perform(get(pix).with(deFora)).andExpect(redirectedUrl("/admin/screens"));
        mvc.perform(get(pix).with(tvs)).andExpect(status().isForbidden());
        for (RequestPostProcessor quem : List.of(deFora, tvs)) {
            mvc.perform(post(pix + "/simulate").with(quem).param("organizationId", loja.getId().toString())).andExpect(status().isForbidden());
            mvc.perform(get(pix + "/waiting").with(quem).param("organizationId", loja.getId().toString())).andExpect(status().isForbidden());
        }
        mvc.perform(post(pix + "/simulate").with(deFora).param("organizationId", outra.getId().toString()));
        assertEquals(0, pontos());
    }

    @Test
    void oPixEsperandoContaNoLimiteAteVencer() throws Exception {
        Screen a = cadastra("A"), b = cadastra("B");
        RequestPostProcessor contrata = user(pessoa(loja, OrganizationUserRole.EDITOR, "POINTS")).roles("USER");
        jdbc.update("update organization_user set monthly_limit_cents = 5000 where organization_id = ? and permissions = 'POINTS'", loja.getId());
        String pix = pede(contrata, 0, "1", "PIX", a).andReturn().getResponse().getRedirectedUrl();
        pede(contrata, 0, "1", "PIX", b).andExpect(flash().attribute("error", containsString("Seu limite")));
        vence(pix);
        pede(contrata, 0, "1", "PIX", b).andExpect(redirectedUrlPattern("/admin/screens/pay/*"));
    }

    @Test
    void vagaLivreNaoServeParaATvNovaEPrecoACombinarNaoPedePagamento() throws Exception {
        Screen a = cadastra("A"), b = cadastra("B");
        ativa(dono, 0, "PIX", a);
        mvc.perform(post("/admin/screens/{id}/delete", a.getId()).with(dono)).andExpect(flash().attribute("success", containsString("já está paga")));
        ativa(dono, 1, "", b).andExpect(flash().attribute("error", containsString("como pagar"))); // a vaga paga não é desta
        ativa(dono, 1, "PIX", b).andExpect(redirectedUrlPattern("/admin/screens/connect?screens=*"));
        assertEquals(2, pontos());

        pointService.changePricing(null, 3, 10, new PeriodDiscounts(0, 5, 10, 15));
        Screen c = cadastra("C");
        mvc.perform(get("/admin/screens/activate").with(dono)).andExpect(content().string(allOf(
                containsString("a combinar"), not(containsString("Como você quer pagar?")))));
        ativa(dono, 2, "", c).andExpect(redirectedUrlPattern("/admin/screens/connect?screens=*"));
        assertEquals(3, pontos());
        assertEquals(3, vezes("/admin/screens", "Vence em " + dia(1))); // sem preço, também vale por um mês
    }

    /** Os cinco estados: por pagar, paga sem aparelho, no ar, paga e excluída, e a vaga nova quando já há pagas. */
    @Test
    void tvPagaNuncaAbreOPagamentoEATvNovaSempreAbre() throws Exception {
        jdbc.update("update organization set screen_limit = 2 where id = ?", loja.getId()); // duas vagas pagas, sem cadastro
        for (String pagina : List.of("/admin/screens", "/admin", "/admin/account")) {
            mvc.perform(get(pagina).with(dono)).andExpect(content().string(allOf(containsString("Ativar a TV 1"),
                    containsString("/admin/screens/new?slot=2"), not(containsString("Ativar a TV 3")))));
        }
        mvc.perform(get("/admin/screens/new?slot=2").with(dono)).andExpect(content().string(allOf(
                containsString("name=\"slot\" value=\"2\""), not(containsString("Você só paga no próximo passo")))));
        ocupa(dono, 2, "Balcão").andExpect(redirectedUrlPattern("/admin/screens/connect?screens=*"));
        Screen balcao = screenService.findByOrganizationId(loja.getId()).getFirst();
        assertEquals(2, balcao.getNumber());
        assertFalse(balcao.isDraft());

        // paga sem aparelho: inativa nas três páginas, e Ativar abre o QR code dela
        for (String pagina : List.of("/admin/screens", "/admin", "/admin/account")) {
            mvc.perform(get(pagina).with(dono)).andExpect(content().string(allOf(containsString("Ativar a Balcão"), containsString("Inativa"),
                    containsString("/admin/screens/connect?screens=" + balcao.getId()), not(containsString("/admin/screens/activate")))));
        }
        mvc.perform(get("/admin/screens").with(dono)).andExpect(content().string(matchesPattern("(?s).*Inativas\\s*\\(<span>2</span>\\).*")));
        mvc.perform(get("/admin/screens/connect").param("screens", balcao.getId().toString()).with(dono)).andExpect(content().string(containsString("Balcão")));

        // a TV nova não toma a vaga paga nem o número dela, e passa pelo pagamento
        salva(dono, "Nova").andExpect(redirectedUrlPattern("/admin/screens/activate?screens=*"));
        Screen nova = screenService.drafts(loja.getId()).getFirst();
        assertEquals(3, nova.getNumber());
        mvc.perform(get("/admin/screens").with(dono)).andExpect(content().string(allOf(containsString("Ativar a TV 1"),
                containsString("/admin/screens/activate?screens=" + nova.getId()))));
        ativa(dono, 2, "PIX", nova).andExpect(redirectedUrlPattern("/admin/screens/connect?screens=*"));
        assertEquals(3, pontos());
        assertEquals(1, screenService.freePoints(loja.getId()));

        // excluir devolve a vaga paga, e outra TV entra nela sem pagar
        mvc.perform(post("/admin/screens/{id}/delete", nova.getId()).with(dono));
        mvc.perform(get("/admin/screens").with(dono)).andExpect(content().string(containsString("/admin/screens/new?slot=3")));
        ocupa(dono, 3, "Outra").andExpect(redirectedUrlPattern("/admin/screens/connect?screens=*"));
        ocupa(dono, 1, "Última").andExpect(redirectedUrlPattern("/admin/screens/connect?screens=*"));
        assertEquals(1, checkoutService.payments(loja.getId()).size());
        assertEquals(3, pontos());

        // sem vaga paga, o endereço da vaga não cadastra nada de graça
        ocupa(dono, 4, "De graça").andExpect(flash().attributeExists("error"));
        mvc.perform(get("/admin/screens/new?slot=4").with(dono)).andExpect(redirectedUrl("/admin/screens"));
        assertEquals(3, screenService.findByOrganizationId(loja.getId()).size());
    }

    private ResultActions ocupa(RequestPostProcessor quem, int vaga, String nome) throws Exception {
        return mvc.perform(post("/admin/screens/new").with(quem).param("organizationId", loja.getId().toString())
                .param("name", nome).param("slot", "" + vaga));
    }

    @Test
    void asTvsDoMesmoCadastroVaoJuntasParaOPagamento() throws Exception {
        Screen antiga = cadastra("Antiga"), a = cadastra("A");
        mvc.perform(get("/admin/screens/new").param("screens", a.getId().toString()).with(dono)).andExpect(content().string(allOf(
                containsString("Vão juntas para o pagamento"), containsString("value=\"" + a.getId()), not(containsString("Antiga")))));
        String destino = mvc.perform(post("/admin/screens/new").with(dono).param("organizationId", loja.getId().toString())
                .param("name", "B").param("screens", a.getId().toString())).andReturn().getResponse().getRedirectedUrl();
        assertTrue(destino.contains(a.getId().toString()));
        String pagina = mvc.perform(get(java.net.URI.create(destino)).with(dono)).andReturn().getResponse().getContentAsString();
        assertEquals(2, pagina.split("name=\"screens\"[^>]*checked", -1).length - 1);
        assertTrue(pagina.contains("Antiga")); // dá para marcar, mas não vem marcada
        assertTrue(atual(antiga).isDraft());
    }

    @Test
    void oAparelhoAssumeATvQueEsperava() throws Exception {
        Screen a = cadastra("Fachada");
        cadastra("Corredor");
        ativa(dono, 0, "PIX", a);
        adService.place(adService.create(loja, AdDraft.text("Pão", AdColor.RED)).getId(), a.getId(), 10);
        Screen aparelho = screenService.createPending("Tela", null);
        String token = sessions.createPending(aparelho.getId()).getToken();
        mvc.perform(get("/pair").param("token", token).with(dono)).andExpect(content().string(allOf(
                containsString("Esperando o aparelho"), containsString("Corredor ainda não foi ativada"))));
        mvc.perform(post("/pair/confirm").with(dono).param("token", token).param("replaces", a.getId().toString()))
                .andExpect(content().string(containsString("Pronto! A TV começa sozinha")));
        assertEquals("Fachada", atual(aparelho).getName());
        assertFalse(atual(aparelho).isAwaitingDevice());
        assertThrows(IllegalArgumentException.class, () -> atual(a));
        mvc.perform(get("/tv/playlist").cookie(new Cookie("screenId", aparelho.getId().toString())))
                .andExpect(jsonPath("$.slides[0].title").value("Pão"));
        mvc.perform(get("/admin/screens/connect").with(dono)).andExpect(redirectedUrl("/admin/screens"));
    }

    @Test
    void cadaPessoaSoFazOQuePode() throws Exception {
        Screen a = cadastra("A"), b = cadastra("B");
        checkoutService.addCard(loja.getId(), PaymentCard.Sample.ELO);
        RequestPostProcessor tvs = user(pessoa(loja, OrganizationUserRole.EDITOR, "SCREENS")).roles("USER");
        RequestPostProcessor contrata = user(pessoa(loja, OrganizationUserRole.EDITOR, "POINTS")).roles("USER");
        RequestPostProcessor anuncios = user(pessoa(loja, OrganizationUserRole.EDITOR, "ADS")).roles("USER");
        RequestPostProcessor deFora = user(pessoa(novaLoja(1), OrganizationUserRole.OWNER, "")).roles("USER");

        for (RequestPostProcessor quem : List.of(anuncios, contrata, deFora)) salva(quem, "X").andExpect(status().isForbidden());
        salva(tvs, "C").andExpect(redirectedUrlPattern("/admin/screens/activate?screens=*"));
        for (RequestPostProcessor quem : List.of(tvs, anuncios, deFora)) ativa(quem, 0, "PIX", a).andExpect(status().isForbidden());
        assertEquals(0, pontos());

        // quem contrata usa o cartão da empresa sem ver qual é, e não troca o cartão
        mvc.perform(get("/admin/screens/activate").with(contrata)).andExpect(content().string(allOf(
                containsString("Cartão da empresa"), not(containsString("7117")))));
        ativa(contrata, 0, "NEW_CARD", a).andExpect(flash().attribute("error", containsString("como pagar")));
        ativa(contrata, 0, "COMPANY_CARD", a).andExpect(redirectedUrlPattern("/admin/screens/connect?screens=*"));
        mvc.perform(get("/admin/account").with(contrata)).andExpect(content().string(allOf(
                containsString("Suas TVs"), containsString("Vence em"), not(containsString("7117")), not(containsString("Formas de pagamento")))));
        mvc.perform(get("/admin/account").with(anuncios)).andExpect(content().string(allOf(
                containsString("Seus dados"), not(containsString("Suas TVs")), not(containsString("R$")))));
        for (RequestPostProcessor quem : List.of(tvs, contrata, anuncios, deFora)) {
            mvc.perform(post("/admin/account/payment").with(quem).param("organizationId", loja.getId().toString())
                    .param("payment", "PIX")).andExpect(status().isForbidden());
        }
        assertTrue(checkoutService.cards(loja.getId()).getFirst().isInUse());

        // o limite por mês vale aqui também
        jdbc.update("update organization_user set monthly_limit_cents = 5000 where organization_id = ? and permissions = 'POINTS'", loja.getId());
        ativa(contrata, 1, "PIX", b).andExpect(flash().attribute("error", containsString("Seu limite")));
        assertEquals(1, pontos());
    }

    @Test
    void nomeESenha() throws Exception {
        mvc.perform(post("/admin/account/name").with(dono).param("name", " Bia Souza ")).andExpect(flash().attributeExists("success"));
        assertEquals("Bia Souza", appUserService.findByEmail(email).getName());
        mvc.perform(post("/admin/account/password").with(dono).param("current", "errada").param("next", "senha-nova-1"))
                .andExpect(flash().attribute("error", containsString("não confere")));
        mvc.perform(post("/admin/account/password").with(dono).param("current", "senha-antiga").param("next", "curta"))
                .andExpect(flash().attributeExists("error"));
        assertTrue(passwordEncoder.matches("senha-antiga", appUserService.findByEmail(email).getPasswordHash()));
        mvc.perform(post("/admin/account/password").with(dono).param("current", "senha-antiga").param("next", "senha-nova-1"))
                .andExpect(flash().attributeExists("success"));
        assertTrue(passwordEncoder.matches("senha-nova-1", appUserService.findByEmail(email).getPasswordHash()));
        assertEquals(1, jdbc.queryForObject("select count(*) from refresh_token r join app_user u on u.id = r.user_id where u.email = ? and not r.revoked", Integer.class, email));
    }
}
