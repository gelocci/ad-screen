package br.com.locci.adscreen.support.service;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Leva a mensagem ao agente fora da requisição: a resposta pode demorar, e a página pergunta por ela. */
@Component
public class SupportChat {

    private static final Logger log = LoggerFactory.getLogger(SupportChat.class);

    private final SupportService service;
    private final SupportAgent agent;
    private final ThreadPoolExecutor executor =
            new ThreadPoolExecutor(8, 8, 1, TimeUnit.MINUTES, new ArrayBlockingQueue<>(20));

    public SupportChat(SupportService service, SupportAgent agent) {
        this.service = service;
        this.agent = agent;
    }

    public void say(String token, String text) {
        SupportService.Said said = service.say(token, text);
        if (!said.agentTurn()) return;
        try {
            executor.execute(() -> answer(said.conversationId(), text.strip(), said.agentConversationId()));
        } catch (RejectedExecutionException e) {
            log.warn("Atendimento cheio: a conversa {} vai para uma pessoa", said.conversationId());
            service.agentFailed(said.conversationId());
        }
    }

    private void answer(UUID id, String text, String agentConversationId) {
        try {
            service.agentAnswered(id, agent.ask(text, agentConversationId));
        } catch (RuntimeException e) {
            log.warn("O agente de atendimento falhou na conversa {}: {}", id, e.toString());
            service.agentFailed(id);
        }
    }

    @PreDestroy
    void stop() {
        executor.shutdownNow();
    }
}
