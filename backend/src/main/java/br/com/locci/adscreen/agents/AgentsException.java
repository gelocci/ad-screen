package br.com.locci.adscreen.agents;

/** O agente não pôde responder. A mensagem é para quem está usando a tela. */
public class AgentsException extends RuntimeException {
    public AgentsException(String message) {
        super(message);
    }
}
