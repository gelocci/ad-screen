package br.com.locci.adscreen.agents;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.Map;

/**
 * Resposta de um agente.
 *
 * @param status   completed, needs_input, waiting_team, running ou stopped
 * @param answer   o texto, quando completed
 * @param question o que o agente pergunta, quando needs_input
 */
public record AgentReply(
        String status,
        @JsonProperty("conversation_id") String conversationId,
        @JsonProperty("run_id") String runId,
        String answer,
        Question question,
        Map<String, Object> error
) {
    public record Question(String kind, String text) {
    }

    public boolean completed() {
        return "completed".equals(status) && answer != null;
    }

    public boolean needsInput() {
        return "needs_input".equals(status) && question != null;
    }
}
