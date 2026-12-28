package br.com.locci.adscreen.contact;

import br.com.locci.adscreen.contact.entity.ContactMessage;
import br.com.locci.adscreen.contact.repository.ContactMessageRepository;
import br.com.locci.adscreen.contact.repository.ContactPhotoRepository;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
class PedidoDeAnuncioTest {

    @Autowired WebApplicationContext context;
    @Autowired OrganizationService organizationService;
    @Autowired AppUserService appUserService;
    @Autowired OrganizationUserService organizationUserService;
    @Autowired ContactMessageRepository messages;
    @Autowired ContactPhotoRepository photos;

    MockMvc mvc;
    Organization loja;
    String dono;

    @BeforeEach
    void loja() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        loja = novaLoja();
        dono = novoUsuario(OrganizationUserRole.OWNER);
    }

    private Organization novaLoja() {
        String slug = "org-" + UUID.randomUUID();
        return organizationService.create(Organization.create(slug, slug));
    }

    private String novoUsuario(OrganizationUserRole papel) {
        AppUser pessoa = appUserService.create(AppUser.create("Teste", UUID.randomUUID() + "@teste.example", "x"));
        organizationUserService.linkUserToOrganization(loja.getId(), pessoa.getId(), papel);
        return pessoa.getEmail();
    }

    private static RequestPostProcessor adscreen() {
        return user("admin").roles("SUPERADMIN");
    }

    private static MockMultipartFile foto() throws Exception {
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(20, 10, BufferedImage.TYPE_INT_RGB), "png", png);
        return new MockMultipartFile("photos", "foto.png", "image/png", png.toByteArray());
    }

    private MockMultipartHttpServletRequestBuilder pede(String email, Organization org, String ideia) {
        MockMultipartHttpServletRequestBuilder envio = multipart("/admin/ads/request");
        envio.with(user(email).roles("USER")).param("organizationId", org.getId().toString())
                .param("standing", "true").param("idea", ideia);
        return envio;
    }

    private ContactMessage pedido() {
        return messages.findAll().stream().filter(m -> loja.getName().equals(m.getName())).findFirst().orElse(null);
    }

    @Test
    void oPedidoChegaEmMensagensComAsFotos() throws Exception {
        mvc.perform(pede(dono, loja, "Pizza grande por 49,90").file(foto()).file(foto()))
                .andExpect(redirectedUrl("/admin/ads")).andExpect(flash().attributeExists("success"));
        var fotos = photos.findByMessageIdInOrderByPosition(List.of(pedido().getId()));
        assertEquals(2, fotos.size());
        String endereco = "/platform/messages/photos/" + fotos.getFirst().getId();

        mvc.perform(get("/platform/messages").with(adscreen()))
                .andExpect(content().string(containsString("Pizza grande por 49,90")))
                .andExpect(content().string(containsString("TV em pé")))
                .andExpect(content().string(containsString("mailto:" + dono)))
                .andExpect(content().string(containsString(endereco)));
        mvc.perform(get(endereco).with(adscreen())).andExpect(status().isOk()).andExpect(content().contentType("image/png"));
        mvc.perform(get(endereco).with(user(dono).roles("USER"))).andExpect(status().isForbidden());
    }

    @Test
    void semFotoTambemVale() throws Exception {
        mvc.perform(pede(dono, loja, "Só texto").file(new MockMultipartFile("photos", "", "application/octet-stream", new byte[0])))
                .andExpect(flash().attributeExists("success"));
        assertTrue(photos.findByMessageIdInOrderByPosition(List.of(pedido().getId())).isEmpty());
    }

    @Test
    void pedidoErradoNaoSalvaNadaEGuardaOTexto() throws Exception {
        mvc.perform(pede(dono, loja, " ")).andExpect(flash().attributeExists("error"));
        mvc.perform(pede(dono, loja, "Pizza").file(foto()).file(new MockMultipartFile("photos", "a.png", "image/png", "oi".getBytes())))
                .andExpect(redirectedUrl("/admin/ads/new#pedir")).andExpect(flash().attribute("idea", "Pizza"));
        MockMultipartHttpServletRequestBuilder demais = pede(dono, loja, "Pizza");
        for (int i = 0; i < 6; i++) demais.file(foto());
        mvc.perform(demais).andExpect(flash().attribute("error", "Envie até 5 fotos."));
        assertNull(pedido());
    }

    @Test
    void soPedeQuemCuidaDosAnunciosDaLoja() throws Exception {
        mvc.perform(pede(dono, novaLoja(), "Pizza")).andExpect(status().isForbidden());
        mvc.perform(pede(novoUsuario(OrganizationUserRole.VIEWER), loja, "Pizza")).andExpect(status().isForbidden());
        assertNull(pedido());
    }

    @Test
    void oBotaoEhSoDoCliente() throws Exception {
        mvc.perform(get("/admin/ads/new").with(user(dono).roles("USER"))).andExpect(content().string(containsString("nossa equipe cria")));
        mvc.perform(get("/platform/ads/new").with(adscreen())).andExpect(content().string(not(containsString("nossa equipe cria"))));
    }
}
