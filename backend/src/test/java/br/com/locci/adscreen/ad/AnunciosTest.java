package br.com.locci.adscreen.ad;

import br.com.locci.adscreen.ad.entity.*;
import br.com.locci.adscreen.ad.service.AdDraft;
import br.com.locci.adscreen.ad.service.AdService;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.service.OrganizationService;
import br.com.locci.adscreen.screen.entity.Screen;
import br.com.locci.adscreen.screen.entity.Transition;
import br.com.locci.adscreen.screen.service.ScreenService;
import br.com.locci.adscreen.user.entity.AppUser;
import br.com.locci.adscreen.user.entity.OrganizationUserRole;
import br.com.locci.adscreen.user.service.AppUserService;
import br.com.locci.adscreen.user.service.OrganizationUserService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
class AnunciosTest {

    @Autowired WebApplicationContext context;
    @Autowired OrganizationService organizationService;
    @Autowired AppUserService appUserService;
    @Autowired OrganizationUserService organizationUserService;
    @Autowired ScreenService screenService;
    @Autowired AdService adService;

    MockMvc mvc;
    Organization local;
    Organization anunciante;
    AppUser donoDoLocal;
    AppUser donoAnunciante;
    Screen tv;

    @BeforeEach
    void localEAnunciante() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        local = novaOrganizacao();
        anunciante = novaOrganizacao();
        donoDoLocal = novoUsuario(local, OrganizationUserRole.OWNER);
        donoAnunciante = novoUsuario(anunciante, OrganizationUserRole.OWNER);
        tv = novaTv(local);
    }

    private Organization novaOrganizacao() {
        String slug = "org-" + UUID.randomUUID();
        Organization org = Organization.create(slug, slug);
        org.changeScreenLimit(5);
        return organizationService.create(org);
    }

    private AppUser novoUsuario(Organization org, OrganizationUserRole role) {
        AppUser u = appUserService.create(AppUser.create("Teste", UUID.randomUUID() + "@teste.example", "!"));
        organizationUserService.linkUserToOrganization(org.getId(), u.getId(), role);
        return u;
    }

    private Screen novaTv(Organization org) {
        return screenService.assignOrganization(screenService.createPending("Balcão", null).getId(), org.getId());
    }

    private RequestPostProcessor como(AppUser u) {
        return user(u.getEmail()).roles("USER");
    }

    private Ad novoAnuncio(Organization org) {
        return adService.create(org, AdDraft.text("Pastel de feira", AdColor.YELLOW));
    }

    private void aceitaDeFora() {
        screenService.configure(tv.getId(), "Balcão", true, Transition.FADE);
    }

    private AdPlacement pedido() {
        aceitaDeFora();
        return adService.place(novoAnuncio(anunciante).getId(), tv.getId(), 10);
    }

    private void decide(AppUser quem, AdPlacement pedido, String visto, int esperado) throws Exception {
        mvc.perform(post("/admin/approvals/{id}", pedido.getId()).with(como(quem))
                .param("approve", "true").param("seen", visto)).andExpect(status().is(esperado));
    }

    private String versao(AdPlacement p) {
        return adService.findAd(p.getAd().getId()).getUpdatedAt().toString();
    }

    private void esperaNaTv(int quantos) throws Exception {
        mvc.perform(get("/tv/playlist").cookie(new Cookie("screenId", tv.getId().toString())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.slides.length()").value(quantos));
    }

    @Test
    void anuncioDoProprioLocalEntraDireto() throws Exception {
        esperaNaTv(0);
        assertEquals(PlacementStatus.APPROVED,
                adService.place(novoAnuncio(local).getId(), tv.getId(), 10).getStatus());
        esperaNaTv(1);
    }

    @Test
    void criarOAnuncioJaColocaNasTvsMarcadas() throws Exception {
        Screen deOutro = novaTv(anunciante);
        mvc.perform(get("/admin/ads/new").with(como(donoDoLocal))).andExpect(status().isOk())
                .andExpect(content().string(containsString("value=\"" + tv.getId() + "\"")))
                .andExpect(content().string(not(containsString(deOutro.getId().toString()))));
        var novo = post("/admin/ads").with(como(donoDoLocal)).param("organizationId", local.getId().toString())
                .param("format", "TEXT").param("title", "Pão quente").param("color", "RED");
        mvc.perform(novo.param("screens", tv.getId().toString()).param("seconds", "8"))
                .andExpect(status().is3xxRedirection());
        esperaNaTv(1);
        // a TV de outro dono não recebe, e o anúncio também não fica pela metade
        mvc.perform(post("/admin/ads").with(como(donoDoLocal)).param("organizationId", local.getId().toString())
                .param("format", "TEXT").param("title", "Intruso").param("color", "RED")
                .param("screens", deOutro.getId().toString())).andExpect(status().is3xxRedirection());
        assertEquals(1, adService.findByOrganization(local.getId()).size());
    }

    @Test
    void anuncioDeForaSoPassaDepoisQueOLocalAprova() throws Exception {
        AdPlacement pedido = pedido();
        esperaNaTv(0);
        decide(donoAnunciante, pedido, versao(pedido), 403);
        decide(novoUsuario(local, OrganizationUserRole.EDITOR), pedido, versao(pedido), 403);
        esperaNaTv(0);
        decide(donoDoLocal, pedido, versao(pedido), 302);
        esperaNaTv(1);
    }

    @Test
    void superadminNaoAprovaPeloLocal() throws Exception {
        AdPlacement pedido = pedido();
        mvc.perform(post("/admin/approvals/{id}", pedido.getId()).with(user("admin").roles("SUPERADMIN"))
                .param("approve", "true").param("seen", versao(pedido))).andExpect(status().isForbidden());
    }

    @Test
    void mudarOAnuncioPedeAprovacaoDeNovo() throws Exception {
        AdPlacement pedido = pedido();
        String visto = versao(pedido);
        decide(donoDoLocal, pedido, visto, 302);
        esperaNaTv(1);
        adService.update(pedido.getAd().getId(), AdDraft.text("Outra coisa", AdColor.RED));
        esperaNaTv(0);
        // a página aberta antes da mudança não aprova o conteúdo novo
        decide(donoDoLocal, pedido, visto, 302);
        esperaNaTv(0);
    }

    @Test
    void tvFechadaNaoRecebePedidoDeFora() {
        UUID ad = novoAnuncio(anunciante).getId();
        assertThrows(IllegalArgumentException.class, () -> adService.place(ad, tv.getId(), 10));
        assertTrue(adService.screensAvailableFor(adService.findAd(ad)).stream()
                .noneMatch(s -> s.getId().equals(tv.getId())));
    }

    @Test
    void ninguemMexeNoQueEhDosOutros() throws Exception {
        Ad ad = novoAnuncio(anunciante);
        AdPlacement daCasa = adService.place(novoAnuncio(local).getId(), tv.getId(), 10);
        RequestPostProcessor estranho = como(donoDoLocal);
        mvc.perform(get("/admin/ads/{id}", ad.getId()).with(estranho)).andExpect(status().isForbidden());
        mvc.perform(get("/admin/ads/{id}/image", ad.getId()).with(estranho)).andExpect(status().isForbidden());
        mvc.perform(post("/admin/ads/{id}/delete", ad.getId()).with(estranho)).andExpect(status().isForbidden());
        mvc.perform(post("/admin/ads").with(estranho).param("organizationId", anunciante.getId().toString())
                .param("title", "x").param("color", "RED")).andExpect(status().isForbidden());
        mvc.perform(get("/admin/screens/{id}", tv.getId()).with(como(donoAnunciante))).andExpect(status().isForbidden());
        mvc.perform(post("/admin/screens/{id}", tv.getId()).with(como(donoAnunciante))
                .param("name", "x").param("transition", "FADE").param("acceptsThirdParty", "true")).andExpect(status().isForbidden());
        // exibição de uma TV alheia pelo endereço da própria TV
        mvc.perform(post("/admin/screens/{s}/placements/{p}", novaTv(anunciante).getId(), daCasa.getId())
                .with(como(donoAnunciante)).param("action", "remove")).andExpect(status().isForbidden());
        AppUser leitor = novoUsuario(local, OrganizationUserRole.VIEWER);
        mvc.perform(get("/admin/screens/{id}", tv.getId()).with(como(leitor)))
                .andExpect(status().isOk()).andExpect(content().string(not(containsString("Pausar"))));
        mvc.perform(post("/admin/screens/{s}/placements/{p}", tv.getId(), daCasa.getId())
                .with(como(leitor)).param("action", "toggle")).andExpect(status().isForbidden());
    }

    @Test
    void ordemPausaERetirada() throws Exception {
        AdPlacement a = adService.place(novoAnuncio(local).getId(), tv.getId(), 10);
        AdPlacement b = adService.place(novoAnuncio(local).getId(), tv.getId(), 10);
        adService.moveUp(b.getId());
        assertEquals(b.getId(), adService.playlist(tv.getId()).get(0).getId());
        adService.toggle(b.getId());
        esperaNaTv(1);
        mvc.perform(post("/admin/screens/{s}/placements/{p}", tv.getId(), a.getId())
                .with(como(donoDoLocal)).param("action", "remove")).andExpect(status().isFound());
        esperaNaTv(0);
    }

    @Test
    void fotoEhConferidaESoSaiParaATvCerta() throws Exception {
        MockMultipartFile falsa = new MockMultipartFile("image", "foto.png", "image/png", "<script>".getBytes());
        mvc.perform(multipart("/admin/ads").file(falsa).with(como(donoDoLocal))
                        .param("organizationId", local.getId().toString()).param("title", "x").param("color", "RED"))
                .andExpect(redirectedUrl("/admin/ads/new#zero")).andExpect(flash().attributeExists("error"));
        assertTrue(adService.findByOrganization(local.getId()).isEmpty());

        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(20, 10, BufferedImage.TYPE_INT_RGB), "png", png);
        Ad ad = adService.create(local,
                new AdDraft(AdFormat.TEXT, "Com foto", null, null, AdColor.BLUE, null, List.of(), png.toByteArray(), false,
                        null, AdDraft.Details.NONE));
        adService.place(ad.getId(), tv.getId(), 10);
        mvc.perform(get("/tv/ads/{id}/image", ad.getId()).cookie(new Cookie("screenId", tv.getId().toString())))
                .andExpect(status().isOk()).andExpect(content().contentType("image/png"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
        mvc.perform(get("/tv/ads/{id}/image", ad.getId())
                        .cookie(new Cookie("screenId", novaTv(anunciante).getId().toString())))
                .andExpect(status().isNotFound());
        adService.delete(ad.getId());
        esperaNaTv(0);
    }

    @Test
    void enderecosQueNaoExistem() throws Exception {
        mvc.perform(get("/tv")).andExpect(redirectedUrl("/activate"));
        mvc.perform(get("/tv/playlist")).andExpect(status().isGone());
        mvc.perform(get("/admin/ads/{id}", UUID.randomUUID()).with(como(donoDoLocal))).andExpect(status().isNotFound());
        mvc.perform(get("/admin/screens/{id}", UUID.randomUUID()).with(como(donoDoLocal))).andExpect(status().isNotFound());
    }

    @Test
    void transicaoVariaSeNinguemEscolher() throws Exception {
        Ad ad = novoAnuncio(local);
        adService.place(ad.getId(), tv.getId(), 10);
        esperaTransicao(null);

        configuraTv("CURTAIN");
        esperaTransicao("ad-enter-curtain");
        mvc.perform(get("/admin/screens/{id}", tv.getId()).with(como(donoDoLocal)))
                .andExpect(content().string(containsString("data-css=\"ad-enter-curtain\" selected")));

        // a do anúncio vale mais que a da TV
        mvc.perform(multipart("/admin/ads/{id}", ad.getId()).with(como(donoDoLocal)).param("format", "TEXT")
                .param("title", "Pastel").param("color", "RED").param("transition", "ZOOM")).andExpect(status().isFound());
        esperaTransicao("ad-enter-zoom");
        mvc.perform(get("/admin/ads/{id}", ad.getId()).with(como(donoDoLocal)))
                .andExpect(content().string(containsString("data-css=\"ad-enter-zoom\" selected")));

        mvc.perform(multipart("/admin/ads/{id}", ad.getId()).with(como(donoDoLocal)).param("format", "TEXT")
                .param("title", "Pastel").param("color", "RED").param("transition", "")).andExpect(status().isFound());
        configuraTv("");
        esperaTransicao(null);
    }

    private void configuraTv(String transicao) throws Exception {
        mvc.perform(post("/admin/screens/{id}", tv.getId()).with(como(donoDoLocal))
                .param("name", "Balcão").param("transition", transicao)).andExpect(flash().attributeExists("success"));
    }

    private void esperaTransicao(String css) throws Exception {
        mvc.perform(get("/tv/playlist").cookie(new Cookie("screenId", tv.getId().toString())))
                .andExpect(jsonPath("$.slides[0].transition").value(css));
    }

    @Test
    void aprovacoesSoNoMenuDeQuemUsa() throws Exception {
        String link = "href=\"/admin/approvals\"";
        mvc.perform(get("/admin").with(como(donoDoLocal))).andExpect(content().string(not(containsString(link))));
        pedido();
        mvc.perform(get("/admin").with(como(donoDoLocal))).andExpect(content().string(containsString(link)));
        mvc.perform(get("/admin").with(como(donoAnunciante))).andExpect(content().string(not(containsString(link))));

        // fechou a TV para os de fora, mas ainda tem pedido esperando
        screenService.configure(tv.getId(), "Balcão", false, Transition.FADE);
        mvc.perform(get("/admin").with(como(donoDoLocal))).andExpect(content().string(containsString(link)));
        mvc.perform(get("/platform").with(user("admin@locci.com.br").roles("SUPERADMIN")))
                .andExpect(content().string(not(containsString("/platform/approvals"))));
    }

    @Test
    void todasAsPaginasAbrem() throws Exception {
        AdPlacement pedido = pedido();
        for (String url : new String[]{"/admin", "/admin/ads", "/admin/ads/new", "/admin/approvals", "/admin/screens",
                "/admin/screens/" + tv.getId(), "/admin/users", "/admin/users/new"}) {
            mvc.perform(get(url).with(como(donoDoLocal))).andExpect(status().isOk());
        }
        mvc.perform(get("/admin/ads/{id}", pedido.getAd().getId()).with(como(donoAnunciante))).andExpect(status().isOk());
    }
}
