package br.com.locci.adscreen.support.service;

import br.com.locci.adscreen.agents.AgentReply;
import br.com.locci.adscreen.agents.AgentsClient;
import br.com.locci.adscreen.agents.AgentsException;
import br.com.locci.adscreen.points.entity.PointPricing;
import br.com.locci.adscreen.points.service.PointService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PlatformSupportAgentTest {

    AgentsClient client = mock(AgentsClient.class);
    PointService points = mock(PointService.class);
    PointPricing pricing = mock(PointPricing.class);
    PlatformSupportAgent agent = new PlatformSupportAgent(client, points, "atendimento");

    @BeforeEach
    void preparo() {
        when(client.isConfigured()).thenReturn(true);
        when(points.pricing()).thenReturn(pricing);
    }

    private void responde(String status, String answer, AgentReply.Question question) {
        when(client.chat(anyString(), anyString(), any()))
                .thenReturn(new AgentReply(status, "api-1", "r1", answer, question, null));
    }

    @Test
    void tiraOCodigoDoTextoEChamaAPessoa() {
        responde("completed", "Vou passar para alguém. [[PESSOA]]", null);
        SupportAgent.Reply reply = agent.ask("quero cancelar", "api-1");
        assertTrue(reply.needsPerson());
        assertEquals("Vou passar para alguém.", reply.text());
        verify(client).chat("atendimento", "quero cancelar", "api-1");
    }

    @Test
    void perguntaDoAgenteTambemEResposta() {
        responde("needs_input", null, new AgentReply.Question("input", "Qual TV?"));
        assertEquals("Qual TV?", agent.ask("não liga", "api-1").text());
    }

    @Test
    void primeiraMensagemLevaOPrecoDoPainel() {
        when(pricing.getMonthlyCents()).thenReturn(4990);
        responde("completed", "Oi", null);
        agent.ask("quanto custa?", null);
        verify(client).chat(eq("atendimento"), matches("(?s).*R\\$.49,90 por ponto.*quanto custa\\?"), isNull());
    }

    @Test
    void qualquerOutroEstadoEFalha() {
        for (String status : new String[]{"running", "stopped", "waiting_team", "completed"}) {
            responde(status, null, null);
            assertThrows(AgentsException.class, () -> agent.ask("oi", "api-1"), status);
        }
        assertThrows(AgentsException.class, () -> new PlatformSupportAgent(client, points, " ").ask("oi", null));
    }
}
