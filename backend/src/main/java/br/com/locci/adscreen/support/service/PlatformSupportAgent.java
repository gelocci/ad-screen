package br.com.locci.adscreen.support.service;

import br.com.locci.adscreen.agents.AgentReply;
import br.com.locci.adscreen.agents.AgentsClient;
import br.com.locci.adscreen.agents.AgentsException;
import br.com.locci.adscreen.points.service.Money;
import br.com.locci.adscreen.points.service.PointService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** O agente de atendimento da plataforma Agents. O que ele sabe e como fala está em agentes/atendimento.md. */
@Component
public class PlatformSupportAgent implements SupportAgent {

    /** O agente escreve isto quando a conversa precisa de uma pessoa. */
    static final String CALL_PERSON = "[[PESSOA]]";

    private final AgentsClient client;
    private final PointService pointService;
    private final String agent;

    public PlatformSupportAgent(AgentsClient client, PointService pointService,
                                @Value("${app.agents.support-agent}") String agent) {
        this.client = client;
        this.pointService = pointService;
        this.agent = agent.strip();
    }

    @Override
    public boolean isOn() {
        return client.isConfigured() && !agent.isEmpty();
    }

    @Override
    public Reply ask(String message, String conversationId) {
        if (!isOn()) throw new AgentsException("O agente de atendimento não está ligado.");
        String text = conversationId == null ? currentFacts() + "\n\nMensagem do visitante:\n" + message : message;
        AgentReply reply = client.chat(agent, text, conversationId);
        if (reply.completed()) return read(reply.answer(), reply.conversationId());
        // uma pergunta do agente também é resposta: o visitante responde na próxima mensagem
        if (reply.needsInput() && "input".equals(reply.question().kind()) && reply.question().text() != null) {
            return read(reply.question().text(), reply.conversationId());
        }
        throw new AgentsException("O agente de atendimento parou com o estado " + reply.status());
    }

    static Reply read(String answer, String conversationId) {
        boolean needsPerson = answer.contains(CALL_PERSON);
        String text = answer.replace(CALL_PERSON, "").strip();
        if (text.isEmpty() && !needsPerson) throw new AgentsException("O agente de atendimento respondeu em branco.");
        return new Reply(text, conversationId, needsPerson);
    }

    /** O preço muda no painel, então não pode morar no texto do agente. */
    private String currentFacts() {
        var pricing = pointService.pricing();
        String price = pricing.getMonthlyCents() == null ? "a combinar com uma pessoa do AdScreen"
                : Money.format(pricing.getMonthlyCents()) + " por ponto, por mês"
                + (pricing.getDiscountPercent() == 0 ? "" : "; a cada " + pricing.getDiscountEvery() + " pontos, "
                + pricing.getDiscountPercent() + "% de desconto neles");
        return "Dados do sistema hoje. Preço: " + price + ".";
    }
}
