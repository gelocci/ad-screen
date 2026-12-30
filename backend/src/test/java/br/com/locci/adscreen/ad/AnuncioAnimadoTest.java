package br.com.locci.adscreen.ad;

import br.com.locci.adscreen.ad.entity.Ad;
import br.com.locci.adscreen.ad.entity.AdMotion;
import br.com.locci.adscreen.ad.service.AdService;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.service.OrganizationService;
import br.com.locci.adscreen.screen.entity.Screen;
import br.com.locci.adscreen.screen.service.ScreenService;
import jakarta.servlet.http.Cookie;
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
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
class AnuncioAnimadoTest {

    @Autowired WebApplicationContext context;
    @Autowired OrganizationService organizationService;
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
    }

    private static MockMultipartFile foto() throws Exception {
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(20, 10, BufferedImage.TYPE_INT_ARGB), "png", png);
        return new MockMultipartFile("image", "foto.png", "image/png", png.toByteArray());
    }

    private MockMultipartHttpServletRequestBuilder animado(String endereco, String efeito) {
        MockMultipartHttpServletRequestBuilder envio = multipart(endereco);
        envio.with(user("admin").roles("SUPERADMIN")).param("organizationId", loja.getId().toString()).param("format", "MOTION")
                .param("title", "Pão quente").param("color", "RED").param("effect", efeito);
        return envio;
    }

    private Ad unico() {
        List<Ad> ads = adService.findByOrganization(loja.getId());
        assertEquals(1, ads.size());
        return ads.getFirst();
    }

    @Test
    void oEfeitoChegaNaTv() throws Exception {
        mvc.perform(animado("/admin/ads", "RAIN").file(foto()).param("price", "9,90").param("titleEntrance", "RISE")
                .param("badgeEntrance", "SPIN").param("cutout", "true")).andExpect(flash().attributeExists("success"));
        Screen tv = screenService.assignOrganization(screenService.createPending("Balcão", null).getId(), loja.getId());
        adService.place(unico().getId(), tv.getId(), 10);
        mvc.perform(get("/tv/playlist").cookie(new Cookie("screenId", tv.getId().toString())))
                .andExpect(content().string(containsString(
                        "\"motion\":{\"effect\":\"RAIN\",\"title\":\"RISE\",\"badge\":\"SPIN\",\"cutout\":true}")))
                .andExpect(content().string(containsString("\"price\":\"9,90\"")));
    }

    @Test
    void precoSoEhObrigatorioNoPrecoGigante() throws Exception {
        mvc.perform(animado("/admin/ads", "PRICE").file(foto())).andExpect(flash().attribute("error", "Escreva o preço."));
        mvc.perform(animado("/admin/ads", "JUMP").file(foto())).andExpect(flash().attributeExists("success"));
        assertNull(unico().getPriceCents());
        assertEquals(new AdMotion(AdMotion.Effect.JUMP, AdMotion.TitleEntrance.DROP, AdMotion.BadgeEntrance.FAST, false), unico().getMotion());
    }

    @Test
    void aFotoNaoEObrigatoriaEOCreditoSaiComEla() throws Exception {
        mvc.perform(animado("/admin/ads", "JUMP").param("imageCredit", "Foto: jules")).andExpect(flash().attributeExists("success"));
        assertNull(unico().getImageCredit());
        String endereco = "/admin/ads/" + unico().getId();
        mvc.perform(animado(endereco, "JUMP").file(foto()).param("imageCredit", "Foto: jules")).andExpect(flash().attributeExists("success"));
        assertEquals("Foto: jules", unico().getImageCredit());
        mvc.perform(animado(endereco, "JUMP").file(foto())).andExpect(flash().attributeExists("success"));
        assertNull(unico().getImageCredit());
    }

    @Test
    void trocarOFormatoTiraOEfeito() throws Exception {
        mvc.perform(animado("/admin/ads", "COVER").file(foto()));
        mvc.perform(multipart("/admin/ads/{id}", unico().getId()).with(user("admin").roles("SUPERADMIN"))
                .param("format", "TEXT").param("title", "Pão quente").param("color", "RED")).andExpect(flash().attributeExists("success"));
        assertNull(unico().getMotion());
    }

    @Test
    void qualquerPessoaVeOsExemplos() throws Exception {
        mvc.perform(get("/examples")).andExpect(status().isOk()).andExpect(content().string(containsString("Qual é o seu negócio?")));
    }
}
