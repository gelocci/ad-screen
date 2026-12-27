package br.com.locci.adscreen.support;

import br.com.locci.adscreen.support.entity.SupportConversation;
import br.com.locci.adscreen.support.entity.SupportConversation.Status;
import br.com.locci.adscreen.support.service.SupportAgent;
import br.com.locci.adscreen.support.service.SupportService;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
class FaleConoscoTest {

    @Autowired WebApplicationContext context;
    @Autowired SupportService service;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean SupportAgent agent;

    MockMvc mvc;
    String endereco;
    Cookie cookie;

    @BeforeEach
    void preparo() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        endereco = UUID.randomUUID().toString();
        when(agent.isOn()).thenReturn(true);
    }

    private RequestPostProcessor adscreen() { return user("admin@locci.com.br").roles("SUPERADMIN"); }

    private ResultActions manda(String caminho, String json) throws Exception {
        var pedido = post("/contato/" + caminho).contentType(MediaType.APPLICATION_JSON).content(json).with(r -> {
            r.setRemoteAddr(endereco);
            return r;
        });
        if (cookie != null) pedido.cookie(cookie);
        var resposta = mvc.perform(pedido);
        Cookie novo = resposta.andReturn().getResponse().getCookie("support_token");
        if (novo != null) cookie = novo;
        return resposta;
    }

    private void diz(String texto) throws Exception {
        manda("mensagens", "{\"text\":\"" + texto + "\"}").andExpect(status().isNoContent());
    }

    private String conversa() throws Exception {
        return mvc.perform(get("/contato/mensagens").cookie(cookie)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private String esperaResposta() throws Exception {
        for (int i = 0; i < 100; i++) {
            String json = conversa();
            if (!(boolean) JsonPath.read(json, "$.answering")) return json;
            Thread.sleep(50);
        }
        return fail("O agente não terminou.");
    }

    private List<String> autores(String json) { return JsonPath.read(json, "$.messages[*].author"); }

    private UUID naFila(String contato) {
        return service.waiting().stream().filter(c -> contato.equals(c.getContact()))
                .map(SupportConversation::getId).findFirst().orElseThrow();
    }

    @Test
    void agenteRespondeEContinuaAMesmaConversa() throws Exception {
        when(agent.ask(anyString(), any())).thenReturn(new SupportAgent.Reply("Cada ponto é uma TV.", "api-1", false));
        diz("O que é ponto?");
        String json = esperaResposta();
        assertEquals(List.of("VISITOR", "AGENT"), autores(json));
        assertEquals("AGENT", JsonPath.read(json, "$.status"));
        diz("E quanto custa?");
        esperaResposta();
        verify(agent).ask("O que é ponto?", null);
        verify(agent).ask("E quanto custa?", "api-1");
    }

    @Test
    void agentePassaParaPessoaQueRespondeNaMesmaConversa() throws Exception {
        when(agent.ask(anyString(), any())).thenReturn(new SupportAgent.Reply("Vou chamar alguém.", "api-1", true));
        diz("Quero cancelar");
        String json = esperaResposta();
        assertEquals("WAITING", JsonPath.read(json, "$.status"));
        assertEquals(List.of("VISITOR", "AGENT", "SYSTEM"), autores(json));

        String contato = UUID.randomUUID() + "@teste.example";
        manda("dados", "{\"name\":\"Bia <b>\",\"contact\":\"" + contato + "\"}").andExpect(status().isNoContent());
        UUID id = naFila(contato);
        mvc.perform(get("/admin/support").with(adscreen())).andExpect(status().isOk())
                .andExpect(content().string(containsString("Bia &lt;b&gt;")))
                .andExpect(content().string(containsString("class=\"count\"")));
        mvc.perform(get("/admin/support/{id}", id).with(adscreen())).andExpect(status().isOk())
                .andExpect(content().string(containsString("Quero cancelar")))
                .andExpect(content().string(containsString("O agente pediu ajuda")));
        mvc.perform(post("/admin/support/{id}", id).with(adscreen()).param("text", "Oi, Bia! Já vi aqui."))
                .andExpect(redirectedUrl("/admin/support/" + id));
        json = conversa();
        assertEquals("ANSWERED", JsonPath.read(json, "$.status"));
        assertThat(json, containsString("Já vi aqui."));

        // daqui em diante a conversa é com a pessoa
        diz("Obrigada");
        json = conversa();
        assertEquals("WAITING", JsonPath.read(json, "$.status"));
        verify(agent, times(1)).ask(anyString(), any());

        mvc.perform(post("/admin/support/{id}/delete", id).with(adscreen())).andExpect(redirectedUrl("/admin/support"));
        assertFalse(service.exists(cookie.getValue()));
        mvc.perform(get("/admin/support/{id}", id).with(adscreen())).andExpect(status().isNotFound());
    }

    @Test
    void agenteForaDoArNaoDeixaOVisitanteSemResposta() throws Exception {
        when(agent.ask(anyString(), any())).thenThrow(new IllegalStateException("fora do ar"));
        diz("Oi");
        String json = esperaResposta();
        assertEquals("WAITING", JsonPath.read(json, "$.status"));
        assertEquals(List.of("VISITOR", "SYSTEM"), autores(json));
        assertThat(json, not(containsString("fora do ar")));
    }

    @Test
    void quemPedePessoaNaoRecebeMaisOAgente() throws Exception {
        CountDownLatch solta = new CountDownLatch(1);
        when(agent.ask(anyString(), any())).thenAnswer(i -> {
            solta.await(5, TimeUnit.SECONDS);
            return new SupportAgent.Reply("Cheguei tarde", "api-1", false);
        });
        diz("Oi");
        manda("mensagens", "{\"text\":\"de novo\"}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("Espere a resposta")));
        manda("pessoa", "{}").andExpect(status().isNoContent());
        solta.countDown();
        Thread.sleep(300);
        String json = conversa();
        assertEquals("WAITING", JsonPath.read(json, "$.status"));
        assertThat(json, not(containsString("Cheguei tarde")));
    }

    @Test
    void respostaPerdidaVaiParaUmaPessoa() throws Exception {
        CountDownLatch solta = new CountDownLatch(1);
        when(agent.ask(anyString(), any())).thenAnswer(i -> {
            solta.await(5, TimeUnit.SECONDS);
            throw new IllegalStateException();
        });
        diz("Oi");
        jdbc.update("update support_conversation set answering_since = answering_since - interval '10 minutes'"
                + " where answering_since is not null");
        assertEquals("WAITING", JsonPath.read(conversa(), "$.status"));
        solta.countDown();
    }

    @Test
    void conversaSoAbreComOCookieEOPainelSoParaOAdscreen() throws Exception {
        when(agent.ask(anyString(), any())).thenReturn(new SupportAgent.Reply("Oi!", "api-1", false));
        diz("segredo da Bia");
        esperaResposta();
        assertTrue(cookie.isHttpOnly());
        for (Cookie outro : new Cookie[]{new Cookie("support_token", "outro"), new Cookie("x", "y")}) {
            mvc.perform(get("/contato/mensagens").cookie(outro)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.messages").isEmpty());
        }
        mvc.perform(get("/contato")).andExpect(status().isOk())
                .andExpect(content().string(containsString("inteligência artificial")));
        mvc.perform(get("/admin/support").with(user("dono@teste.example").roles("USER"))).andExpect(status().isForbidden());
        mvc.perform(post("/admin/support/{id}", UUID.randomUUID()).with(user("dono@teste.example").roles("USER"))
                .param("text", "oi")).andExpect(status().isForbidden());
        // formulário de outro site não manda JSON
        mvc.perform(post("/contato/mensagens").cookie(cookie).contentType(MediaType.TEXT_PLAIN).content("{}"))
                .andExpect(status().isUnsupportedMediaType());
    }

    @Test
    void limitaTamanhoEQuantidade() throws Exception {
        when(agent.ask(anyString(), any())).thenReturn(new SupportAgent.Reply("Oi!", "api-1", false));
        manda("mensagens", "{\"text\":\" \"}").andExpect(status().isBadRequest());
        manda("mensagens", "{\"text\":\"" + "a".repeat(1501) + "\"}").andExpect(status().isBadRequest());
        for (int i = 0; i < 6; i++) {
            diz("oi");
            esperaResposta();
        }
        manda("mensagens", "{\"text\":\"oi\"}").andExpect(status().isTooManyRequests());
        assertEquals(Status.AGENT.name(), JsonPath.read(conversa(), "$.status"));
    }
}
