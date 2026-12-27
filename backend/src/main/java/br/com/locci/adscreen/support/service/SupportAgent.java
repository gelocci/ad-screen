package br.com.locci.adscreen.support.service;

/** O agente de atendimento, visto daqui. Se não der para responder, lança exceção e uma pessoa assume. */
public interface SupportAgent {

    /** Desligado, toda conversa vai direto para uma pessoa. */
    boolean isOn();

    /** conversationId é a conversa do lado do agente; nulo na primeira mensagem. */
    Reply ask(String message, String conversationId);

    record Reply(String text, String conversationId, boolean needsPerson) {
    }
}
