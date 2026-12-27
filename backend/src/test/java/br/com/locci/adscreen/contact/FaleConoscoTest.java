package br.com.locci.adscreen.contact;

import br.com.locci.adscreen.config.RateLimitFilter;
import br.com.locci.adscreen.contact.entity.ContactMessage;
import br.com.locci.adscreen.contact.repository.ContactMessageRepository;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
class FaleConoscoTest {

    @Autowired WebApplicationContext context;
    @Autowired ContactMessageRepository messages;
    @Autowired RateLimitFilter rateLimitFilter;

    MockMvc mvc;
    String nome;

    @BeforeEach
    void preparo() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        nome = "Rosa " + UUID.randomUUID();
    }

    private static RequestPostProcessor adscreen() {
        return user("admin@locci.com.br").roles("SUPERADMIN");
    }

    private MockHttpServletRequestBuilder envia(String contato, String texto) {
        return post("/contact").param("name", nome).param("replyTo", contato).param("message", texto);
    }

    private ContactMessage salva() {
        return messages.findAll().stream().filter(m -> nome.equals(m.getName())).findFirst().orElse(null);
    }

    @Test
    void qualquerPessoaEscreveEOAdScreenResponde() throws Exception {
        mvc.perform(get("/contact")).andExpect(status().isOk()).andExpect(content().string(containsString("Fale conosco")));
        mvc.perform(envia("rosa@teste.example", "Quero <b>anunciar</b>")).andExpect(redirectedUrl("/contact?sent"));
        mvc.perform(get("/contact?sent")).andExpect(content().string(containsString("Recebemos sua mensagem")));

        mvc.perform(get("/platform").with(adscreen()))
                .andExpect(content().string(containsString("Mensagens para responder")));
        mvc.perform(get("/platform/messages").with(adscreen()))
                .andExpect(content().string(containsString(nome)))
                .andExpect(content().string(containsString("mailto:rosa@teste.example")))
                .andExpect(content().string(containsString("Quero &lt;b&gt;anunciar")));

        mvc.perform(post("/platform/messages/" + salva().getId()).with(adscreen()).param("answered", "true"))
                .andExpect(redirectedUrl("/platform/messages"));
        assertTrue(salva().isAnswered());
    }

    @Test
    void soOAdScreenLeAsMensagens() throws Exception {
        mvc.perform(envia("rosa@teste.example", "Oi")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/platform/messages")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/platform/messages").with(user("dono@teste.example").roles("USER"))).andExpect(status().isForbidden());
        mvc.perform(post("/platform/messages/" + salva().getId()).with(user("dono@teste.example").roles("USER"))
                .param("answered", "true")).andExpect(status().isForbidden());
        assertFalse(salva().isAnswered());
    }

    @Test
    void contatoErradoVoltaComOQueAPessoaEscreveu() throws Exception {
        for (String contato : new String[]{"", "rosa", "1234", "javascript:alert(1)"}) {
            mvc.perform(envia(contato, "Meu texto comprido")).andExpect(status().isOk())
                    .andExpect(content().string(containsString("role=\"alert\"")))
                    .andExpect(content().string(containsString("Meu texto comprido")));
        }
        mvc.perform(envia("rosa@teste.example", "a".repeat(2001))).andExpect(content().string(containsString("Use até 2000")));
        assertNull(salva());
    }

    @Test
    void telefoneAbreOWhatsApp() {
        assertEquals("https://wa.me/5521987654321", ContactMessage.create("Rosa", "(21) 98765-4321", "Oi").getReplyLink());
        assertEquals("https://wa.me/5521987654321", ContactMessage.create("Rosa", "+55 21 98765-4321", "Oi").getReplyLink());
    }

    @Test
    void roboQuePreencheOCampoEscondidoNaoEntra() throws Exception {
        mvc.perform(envia("rosa@teste.example", "spam").param("website", "http://spam.example"))
                .andExpect(redirectedUrl("/contact?sent"));
        assertNull(salva());
    }

    @Test
    void muitasMensagensSeguidasSaoSeguradas() throws Exception {
        MockMvc comLimite = MockMvcBuilders.webAppContextSetup(context)
                .addFilters((Filter) rateLimitFilter).apply(springSecurity()).build();
        for (int i = 0; i < 10; i++) {
            comLimite.perform(envia("rosa@teste.example", "Oi").with(r -> { r.setRemoteAddr("198.51.100.20"); return r; }))
                    .andExpect(status().is3xxRedirection());
        }
        comLimite.perform(envia("rosa@teste.example", "Oi").with(r -> { r.setRemoteAddr("198.51.100.20"); return r; }))
                .andExpect(status().is(429));
    }
}
