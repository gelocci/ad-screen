package br.com.locci.adscreen.support.controller;

import br.com.locci.adscreen.support.entity.SupportConversation;
import br.com.locci.adscreen.support.entity.SupportConversation.Status;
import br.com.locci.adscreen.support.service.SupportAgent;
import br.com.locci.adscreen.support.service.SupportChat;
import br.com.locci.adscreen.support.service.SupportService;
import br.com.locci.adscreen.support.service.VisitorLimit;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

/**
 * Fale conosco, aberto a qualquer visitante. A conversa é de quem tem o segredo do cookie.
 * As escritas só aceitam JSON, o que impede outro site de mandar mensagem em nome do visitante.
 */
@Controller
@RequestMapping("/contato")
public class ContactController {

    private static final String COOKIE = "support_token";
    private static final SecureRandom RANDOM = new SecureRandom();

    public record Message(String text) { }

    public record Identity(String name, String contact) { }

    public record Line(long id, String author, String text, Instant at) { }

    public record Conversation(Status status, boolean answering, boolean hasContact, List<Line> messages) { }

    private final SupportService service;
    private final SupportChat chat;
    private final SupportAgent agent;
    private final VisitorLimit limit;

    public ContactController(SupportService service, SupportChat chat, SupportAgent agent, VisitorLimit limit) {
        this.service = service;
        this.chat = chat;
        this.agent = agent;
        this.limit = limit;
    }

    @GetMapping
    public String page(Model model) {
        model.addAttribute("maxMessage", SupportService.MAX_MESSAGE);
        model.addAttribute("agentOn", agent.isOn());
        return "support/contact";
    }

    @GetMapping("/mensagens")
    public ResponseEntity<Conversation> messages(@CookieValue(name = COOKIE, required = false) String token,
                                                 @RequestParam(defaultValue = "0") long after) {
        Conversation body = service.forVisitor(token, after).map(ContactController::describe)
                .orElse(new Conversation(null, false, false, List.of()));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }

    @PostMapping(path = "/mensagens", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void say(@CookieValue(name = COOKIE, required = false) String token, @RequestBody Message message,
                    Authentication authentication, HttpServletRequest request, HttpServletResponse response) {
        checkLimit(request);
        String text = message.text();
        if (text == null || text.isBlank()) throw new IllegalArgumentException("Escreva a mensagem.");
        if (!service.exists(token)) {
            token = newToken();
            service.open(token, authentication == null ? null : authentication.getName());
            response.addHeader(HttpHeaders.SET_COOKIE, cookie(token, Duration.ofDays(30), request));
        }
        chat.say(token, text);
    }

    @PostMapping(path = "/pessoa", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void callPerson(@CookieValue(name = COOKIE, required = false) String token) {
        service.callPerson(token);
    }

    @PostMapping(path = "/dados", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void identify(@CookieValue(name = COOKIE, required = false) String token, @RequestBody Identity identity) {
        service.identify(token, identity.name(), identity.contact());
    }

    /** Começar outra conversa: a atual continua guardada para o AdScreen, mas este aparelho a esquece. */
    @PostMapping(path = "/nova", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void startOver(HttpServletRequest request, HttpServletResponse response) {
        response.addHeader(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO, request));
    }

    @ExceptionHandler
    public ResponseEntity<Map<String, String>> invalid(IllegalArgumentException e) {
        return error(HttpStatus.BAD_REQUEST, e);
    }

    @ExceptionHandler
    public ResponseEntity<Map<String, String>> notNow(IllegalStateException e) {
        return error(HttpStatus.CONFLICT, e);
    }

    @ExceptionHandler
    public ResponseEntity<Map<String, String>> notFound(NoSuchElementException e) {
        return error(HttpStatus.NOT_FOUND, e);
    }

    @ExceptionHandler
    public ResponseEntity<Map<String, String>> tooMany(TooManyMessages e) {
        return error(HttpStatus.TOO_MANY_REQUESTS, e);
    }

    static class TooManyMessages extends RuntimeException {
        TooManyMessages() {
            super("Foram muitas mensagens seguidas. Espere um pouco e tente de novo.");
        }
    }

    private void checkLimit(HttpServletRequest request) {
        if (!limit.allow(request.getRemoteAddr())) throw new TooManyMessages();
    }

    private static ResponseEntity<Map<String, String>> error(HttpStatus status, RuntimeException e) {
        return ResponseEntity.status(status).body(Map.of("message", e.getMessage()));
    }

    private static Conversation describe(SupportService.View view) {
        SupportConversation c = view.conversation();
        return new Conversation(c.getStatus(), c.isAnswering(), c.getContact() != null, view.messages().stream()
                .map(m -> new Line(m.getId(), m.getAuthor().name(), m.getBody(), m.getCreatedAt())).toList());
    }

    private static String newToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String cookie(String value, Duration age, HttpServletRequest request) {
        return ResponseCookie.from(COOKIE, value).httpOnly(true).secure(request.isSecure()).sameSite("Lax")
                .path("/contato").maxAge(age).build().toString();
    }
}
