package br.com.locci.adscreen.ad;

import br.com.locci.adscreen.ad.entity.Ad;
import br.com.locci.adscreen.ad.entity.AdNeon;
import br.com.locci.adscreen.ad.service.AdService;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.service.EstablishmentService;
import br.com.locci.adscreen.organization.service.OrganizationService;
import br.com.locci.adscreen.screen.entity.Screen;
import br.com.locci.adscreen.screen.service.ScreenService;
import jakarta.servlet.http.Cookie;
import org.hamcrest.Matcher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
class AnuncioPremiumTest {

    @Autowired WebApplicationContext context;
    @Autowired OrganizationService organizationService;
    @Autowired EstablishmentService establishmentService;
    @Autowired ScreenService screenService;
    @Autowired AdService adService;

    MockMvc mvc;
    Organization loja;

    @BeforeEach
    void loja() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        String slug = "org-" + UUID.randomUUID();
        Organization org = Organization.create(slug, slug);
        org.changeScreenLimit(5);
        loja = organizationService.create(org);
        establishmentService.changeServices(loja.getId(), false, true, false);
    }

    private static MockMultipartFile foto(String campo) throws Exception {
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(20, 10, BufferedImage.TYPE_INT_ARGB), "png", png);
        return new MockMultipartFile(campo, "foto.png", "image/png", png.toByteArray());
    }

    private MockMultipartHttpServletRequestBuilder premium(String formato, String titulo) {
        MockMultipartHttpServletRequestBuilder envio = multipart("/admin/ads");
        envio.with(user("admin").roles("SUPERADMIN")).param("organizationId", loja.getId().toString()).param("format", formato)
                .param("title", titulo).param("color", "RED");
        return envio;
    }

    private void recusa(MockMultipartHttpServletRequestBuilder envio, String motivo) throws Exception {
        mvc.perform(envio).andExpect(flash().attribute("error", motivo));
        assertTrue(adService.findByOrganization(loja.getId()).isEmpty());
    }

    private Ad unico() {
        List<Ad> ads = adService.findByOrganization(loja.getId());
        assertEquals(1, ads.size());
        return ads.getFirst();
    }

    private void naTv(Screen tv, Matcher<String> esperado) throws Exception {
        mvc.perform(get("/tv/playlist").cookie(new Cookie("screenId", tv.getId().toString()))).andExpect(content().string(esperado));
    }

    @Test
    void soPassaEnquantoAOrganizacaoTemOServico() throws Exception {
        mvc.perform(premium("NEON", "Aberto").param("neon", "COFFEE").param("badge", "2 por R$ 25")).andExpect(flash().attributeExists("success"));
        assertEquals(AdNeon.COFFEE, unico().getNeon());
        Screen tv = screenService.assignOrganization(screenService.createPending("Balcão", null).getId(), loja.getId());
        adService.place(unico().getId(), tv.getId(), 10);
        naTv(tv, containsString("\"neon\":\"COFFEE\""));
        establishmentService.changeServices(loja.getId(), false, false, false);
        naTv(tv, not(containsString("Aberto")));
        mvc.perform(get("/platform/ads/{id}", unico().getId()).with(user("admin").roles("SUPERADMIN")))
                .andExpect(status().isOk()).andExpect(content().string(not(containsString("data-premium-ads=\"true\""))));
        establishmentService.changeServices(loja.getId(), false, true, false);
        naTv(tv, containsString("Aberto"));
    }

    @Test
    void oEnderecoViraQrCodeEEOpcional() throws Exception {
        recusa(premium("NEON", "Aberto").param("link", "javascript:alert(1)"), "Esse endereço não parece um site. Escreva como www.sualoja.com.br.");
        mvc.perform(premium("NEON", "Aberto").param("link", "loja.example/cardapio")).andExpect(flash().attributeExists("success"));
        assertEquals("https://loja.example/cardapio", unico().getLink());
        Screen tv = screenService.assignOrganization(screenService.createPending("Balcão", null).getId(), loja.getId());
        adService.place(unico().getId(), tv.getId(), 10);
        naTv(tv, containsString("\"qr\":{\"size\""));
        adService.delete(unico().getId());

        mvc.perform(premium("IMAGE", "Minha arte").file(foto("image")).param("link", "loja.example")).andExpect(flash().attributeExists("success"));
        assertEquals("https://loja.example", unico().getLink());
        adService.delete(unico().getId());
        mvc.perform(premium("IMAGE", "Minha arte").file(foto("image")).param("link", " ")).andExpect(flash().attributeExists("success"));
        assertNull(unico().getLink());
    }

    @Test
    void semOServicoNaoCria() throws Exception {
        establishmentService.changeServices(loja.getId(), true, false, false);
        recusa(premium("SKY", "Tempo"), "Os anúncios premium são um serviço à parte. Fale conosco para contratar.");
    }

    @Test
    void oPalcoPedePrecoENaoFoto() throws Exception {
        recusa(premium("STAGE", "Smash").file(foto("image")), "Escreva o preço.");
        recusa(premium("STAGE", "Smash").file(foto("image")).param("price", "29,90").param("oldPrice", "19,90"),
                "O preço antigo precisa ser maior que o da oferta.");
        mvc.perform(premium("STAGE", "Smash").file(foto("image")).param("price", "29,90").param("oldPrice", "39,90"))
                .andExpect(flash().attributeExists("success"));
        assertEquals(3990, unico().getOldPriceCents());
        adService.delete(unico().getId());
        mvc.perform(premium("STAGE", "Smash").param("price", "29,90")).andExpect(flash().attributeExists("success"));
    }

    @Test
    void aContagemPedeUmaHoraQueAindaNaoPassou() throws Exception {
        recusa(premium("FIREWORKS", "Festa"), "Escolha até quando a contagem vai, de agora em diante.");
        recusa(premium("FIREWORKS", "Festa").param("endsAt", "2020-01-01T00:00"), "Escolha até quando a contagem vai, de agora em diante.");
        mvc.perform(premium("FIREWORKS", "Festa").param("endsAt", "2090-01-01T00:00")).andExpect(flash().attributeExists("success"));
    }

    @Test
    void aVitrineQueGiraNaoPedeFoto() throws Exception {
        mvc.perform(premium("CAROUSEL", "Vitrine").param("items[0].name", "Tênis").param("items[0].price", "99,90"))
                .andExpect(flash().attributeExists("success"));
        adService.delete(unico().getId());
        mvc.perform(premium("CAROUSEL", "Vitrine").file(foto("items[0].image")).param("items[0].name", "Tênis").param("items[0].price", "99,90"))
                .andExpect(flash().attributeExists("success"));
        assertNotNull(unico().getItems().getFirst().getImageVersion());
    }

    @Test
    void oPainelLevaAteQuatroItens() throws Exception {
        recusa(premium("FLAPS", "Forno"), "Coloque pelo menos um produto.");
        MockMultipartHttpServletRequestBuilder cinco = premium("FLAPS", "Forno");
        for (int i = 0; i < 5; i++) cinco.param("items[" + i + "].name", "Pão " + i).param("items[" + i + "].price", "1,00");
        recusa(cinco, "Este formato leva até 4 produtos.");
    }
}
