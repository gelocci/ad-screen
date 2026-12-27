package br.com.locci.adscreen.support.service;

import br.com.locci.adscreen.support.entity.SupportConversation;
import br.com.locci.adscreen.support.entity.SupportConversation.Status;
import br.com.locci.adscreen.support.entity.SupportMessage;
import br.com.locci.adscreen.support.entity.SupportMessage.Author;
import br.com.locci.adscreen.support.repository.SupportConversationRepository;
import br.com.locci.adscreen.support.repository.SupportMessageRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;

/** Guarda a conversa e decide de quem é a vez. Toda mudança segura a linha da conversa. */
@Service
@Transactional
public class SupportService {

    public static final int MAX_MESSAGE = 1500;
    static final int MAX_AGENT_TURNS = 30;
    static final int MAX_VISITOR_MESSAGES = 200;
    static final Duration ANSWER_LIMIT = Duration.ofMinutes(3);

    static final String CALLING_PERSON =
            "Chamei uma pessoa do AdScreen para continuar daqui. A resposta aparece nesta mesma conversa.";

    /** agentTurn: a vez é do agente, com a conversa que ele já conhece. */
    public record Said(UUID conversationId, boolean agentTurn, String agentConversationId) {
    }

    public record View(SupportConversation conversation, List<SupportMessage> messages) {
    }

    private final SupportConversationRepository conversations;
    private final SupportMessageRepository messages;

    public SupportService(SupportConversationRepository conversations, SupportMessageRepository messages) {
        this.conversations = conversations;
        this.messages = messages;
    }

    /** contact: o e-mail de quem já está logado no painel, ou nulo. */
    public void open(String token, String contact) {
        conversations.save(SupportConversation.create(hash(token), contact));
    }

    @Transactional(readOnly = true)
    public boolean exists(String token) {
        return token != null && conversations.findByTokenHash(hash(token)).isPresent();
    }

    public Said say(String token, String text) {
        String body = clean(text, MAX_MESSAGE, "a mensagem");
        SupportConversation conversation = ofVisitor(token);
        recoverLostAnswer(conversation);
        if (conversation.isAnswering()) {
            throw new IllegalStateException("Espere a resposta chegar para mandar a próxima mensagem.");
        }
        long said = messages.countByConversationIdAndAuthor(conversation.getId(), Author.VISITOR);
        if (said >= MAX_VISITOR_MESSAGES) {
            throw new IllegalStateException("Esta conversa ficou longa demais. Comece uma nova.");
        }
        add(conversation, Author.VISITOR, body);
        if (conversation.getStatus() != Status.AGENT) {
            conversation.waitForPerson(null);
            return new Said(conversation.getId(), false, null);
        }
        if (said >= MAX_AGENT_TURNS) {
            escalate(conversation, "A conversa com o agente ficou longa");
            return new Said(conversation.getId(), false, null);
        }
        conversation.startAnswering();
        return new Said(conversation.getId(), true, conversation.getAgentConversationId());
    }

    public void agentAnswered(UUID id, SupportAgent.Reply reply) {
        SupportConversation conversation = conversations.findForUpdate(id).orElse(null);
        // enquanto o agente escrevia, o visitante pode ter chamado uma pessoa ou a conversa pode ter sido apagada
        if (conversation == null || conversation.getStatus() != Status.AGENT || !conversation.isAnswering()) return;
        conversation.stopAnswering();
        conversation.continueAs(reply.conversationId());
        if (!reply.text().isBlank()) add(conversation, Author.AGENT, reply.text());
        if (reply.needsPerson()) escalate(conversation, "O agente pediu ajuda");
    }

    public void agentFailed(UUID id) {
        conversations.findForUpdate(id)
                .filter(c -> c.getStatus() == Status.AGENT && c.isAnswering())
                .ifPresent(c -> escalate(c, "O agente não conseguiu responder"));
    }

    public void callPerson(String token) {
        SupportConversation conversation = ofVisitor(token);
        if (conversation.getStatus() == Status.AGENT) escalate(conversation, "O visitante pediu uma pessoa");
    }

    public void identify(String token, String name, String contact) {
        String who = name == null || name.isBlank() ? null : clean(name, 100, "o nome");
        ofVisitor(token).identify(who, clean(contact, 150, "o contato"));
    }

    public Optional<View> forVisitor(String token, long after) {
        if (token == null) return Optional.empty();
        return conversations.findByTokenHash(hash(token)).map(found -> {
            SupportConversation conversation = found;
            if (found.answerIsLost(ANSWER_LIMIT)) {
                conversation = ofVisitor(token);
                recoverLostAnswer(conversation);
            }
            return view(conversation, after);
        });
    }

    // ---- lado do AdScreen

    @Transactional(readOnly = true)
    public long countWaiting() {
        return conversations.countByStatus(Status.WAITING);
    }

    @Transactional(readOnly = true)
    public List<SupportConversation> waiting() {
        return conversations.findByStatusOrderByUpdatedAt(Status.WAITING);
    }

    @Transactional(readOnly = true)
    public List<SupportConversation> others() {
        return conversations.findTop50ByStatusNotOrderByUpdatedAtDesc(Status.WAITING);
    }

    @Transactional(readOnly = true)
    public View forTeam(UUID id) {
        return view(conversations.findById(id).orElseThrow(SupportService::notFound), 0);
    }

    public void reply(UUID id, String text) {
        SupportConversation conversation = conversations.findForUpdate(id).orElseThrow(SupportService::notFound);
        add(conversation, Author.HUMAN, clean(text, 4000, "a resposta"));
        conversation.answeredByPerson();
    }

    public void close(UUID id) {
        conversations.findForUpdate(id).orElseThrow(SupportService::notFound).close();
    }

    public void delete(UUID id) {
        conversations.deleteById(id);
    }

    // ----

    private View view(SupportConversation conversation, long after) {
        return new View(conversation,
                messages.findByConversationIdAndIdGreaterThanOrderById(conversation.getId(), after));
    }

    private void recoverLostAnswer(SupportConversation conversation) {
        if (conversation.answerIsLost(ANSWER_LIMIT)) escalate(conversation, "O agente não conseguiu responder");
    }

    private void escalate(SupportConversation conversation, String reason) {
        conversation.waitForPerson(reason);
        add(conversation, Author.SYSTEM, CALLING_PERSON);
    }

    private void add(SupportConversation conversation, Author author, String body) {
        messages.save(new SupportMessage(conversation.getId(), author, body));
    }

    private SupportConversation ofVisitor(String token) {
        return Optional.ofNullable(token).flatMap(t -> conversations.findByTokenHashForUpdate(hash(t)))
                .orElseThrow(SupportService::notFound);
    }

    private static NoSuchElementException notFound() {
        return new NoSuchElementException("Conversa não encontrada.");
    }

    private static String clean(String text, int max, String what) {
        // o PostgreSQL não guarda o caractere nulo
        String value = text == null ? "" : text.replace("\0", "").strip();
        if (value.isEmpty()) throw new IllegalArgumentException("Escreva " + what + ".");
        if (value.length() > max) {
            throw new IllegalArgumentException("Encurte " + what + ": o limite é de " + max + " caracteres.");
        }
        return value;
    }

    private static String hash(String token) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
