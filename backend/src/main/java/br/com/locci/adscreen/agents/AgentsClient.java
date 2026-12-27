package br.com.locci.adscreen.agents;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

/**
 * Fala com os agentes de IA da plataforma Agents (gelocci/agents, API v1).
 * O provedor, o modelo e a chave da LLM ficam lá; aqui só o endereço e a chave de assinatura (ga_...).
 */
@Component
public class AgentsClient {

    private static final Logger log = LoggerFactory.getLogger(AgentsClient.class);

    private final boolean configured;
    private final RestClient http;

    public AgentsClient(
            @Value("${app.agents.url}") String url,
            @Value("${app.agents.api-key}") String apiKey,
            @Value("${app.agents.timeout}") Duration timeout
    ) {
        this.configured = !url.isBlank() && !apiKey.isBlank();
        SimpleClientHttpRequestFactory requests = new SimpleClientHttpRequestFactory();
        requests.setConnectTimeout(Duration.ofSeconds(5));
        requests.setReadTimeout(timeout);
        this.http = RestClient.builder()
                .requestFactory(requests)
                .baseUrl(url.strip().replaceAll("/+$", ""))
                .defaultHeaders(headers -> headers.setBearerAuth(apiKey.strip()))
                .build();
    }

    /** Sem endereço ou chave, quem usa agentes esconde o recurso. */
    public boolean isConfigured() {
        return configured;
    }

    /**
     * Manda uma mensagem e espera a resposta. Chamar fora de transação, porque pode demorar.
     *
     * @param conversationId null para começar uma conversa
     * @throws AgentsException se o agente não puder ser chamado; a mensagem serve para mostrar a quem usa
     */
    public AgentReply chat(String agent, String message, String conversationId) {
        if (!configured) {
            throw new AgentsException("O assistente de IA ainda não está ligado.");
        }
        Map<String, Object> body = new HashMap<>();
        body.put("message", message);
        if (conversationId != null) {
            body.put("conversation_id", conversationId);
        }
        try {
            AgentReply reply = http.post().uri("/api/v1/agents/{agent}/chat", agent)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(AgentReply.class);
            if (reply == null || reply.status() == null) {
                throw new AgentsException("O assistente de IA não respondeu. Tente de novo.");
            }
            if (reply.error() != null) {
                log.warn("Agente {} parou: {}", agent, reply.error());
            }
            return reply;
        } catch (RestClientResponseException e) {
            log.warn("Agente {} recusou a chamada: {} {}", agent, e.getStatusCode(), e.getResponseBodyAsString());
            throw new AgentsException(e.getStatusCode().value() == 429
                    ? "O assistente de IA atingiu o limite de uso. Tente mais tarde."
                    : "O assistente de IA está fora do ar. Tente mais tarde.");
        } catch (RestClientException e) {
            log.warn("Não consegui falar com o agente {}", agent, e);
            throw new AgentsException("O assistente de IA não respondeu. Tente de novo.");
        }
    }
}
