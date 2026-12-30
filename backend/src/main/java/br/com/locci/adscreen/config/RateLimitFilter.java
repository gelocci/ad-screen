package br.com.locci.adscreen.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Segura robôs nas portas abertas: login, cadastro, criação de senha, convites, fale conosco e telas novas de ativação.
 * Conta por endereço de rede, na memória, porque o AdScreen roda em um processo só.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class RateLimitFilter extends OncePerRequestFilter {

    private static final int MAX_TRACKED = 10_000;

    /** Convites, que viram e-mail. O /admin não aparece no endereço da organização. */
    private static final Pattern TEAM = Pattern.compile("(/admin)?/users(/invites/[^/]+/resend)?");

    private enum Door {
        LOGIN(20, Duration.ofMinutes(5)),
        TEAM(60, Duration.ofHours(1)),
        INVITE(20, Duration.ofMinutes(5)),
        ADDRESS(300, Duration.ofMinutes(10)),
        REGISTER(10, Duration.ofHours(1)),
        CONTACT(10, Duration.ofHours(1)),
        VOTE(300, Duration.ofMinutes(10)), // muita gente no mesmo Wi-Fi vota pelo mesmo endereço
        SEND(60, Duration.ofMinutes(10)),
        NEW_SCREEN(60, Duration.ofHours(1));

        final int limit;
        final long windowMillis;

        Door(int limit, Duration window) {
            this.limit = limit;
            this.windowMillis = window.toMillis();
        }
    }

    private record Key(Door door, String address) {}

    private record Count(long endsAt, int hits) {}

    private final Map<Key, Count> counts = new ConcurrentHashMap<>();
    private final boolean enabled;

    public RateLimitFilter(@Value("${app.rate-limit.enabled:true}") boolean enabled) {
        this.enabled = enabled;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Door door = enabled ? doorOf(request) : null;
        if (door == null || allow(new Key(door, request.getRemoteAddr()), System.currentTimeMillis())) {
            chain.doFilter(request, response);
            return;
        }
        response.setStatus(429);
        response.setHeader("Retry-After", String.valueOf(door.windowMillis / 1000));
        response.setContentType("text/plain");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write("Muitas tentativas seguidas. Espere um pouco e tente de novo.");
    }

    private boolean allow(Key key, long now) {
        if (counts.size() > MAX_TRACKED) {
            counts.values().removeIf(c -> c.endsAt() <= now);
        }
        Count count = counts.compute(key, (k, c) -> c == null || c.endsAt() <= now
                ? new Count(now + k.door().windowMillis, 1)
                : new Count(c.endsAt(), c.hits() + 1));
        return count.hits() <= key.door().limit;
    }

    private static Door doorOf(HttpServletRequest request) {
        String path = request.getRequestURI();
        if ("POST".equals(request.getMethod())) {
            if (path.startsWith("/invite/")) return Door.INVITE;
            if (path.startsWith("/vote/")) return Door.VOTE;
            if (path.startsWith("/send/")) return Door.SEND;
            if (TEAM.matcher(path).matches()) return Door.TEAM;
            return switch (path) {
                case "/auth/login" -> Door.LOGIN;
                case "/invite" -> Door.INVITE;
                case "/register", "/register/company" -> Door.REGISTER;
                case "/contact" -> Door.CONTACT;
                default -> null;
            };
        }
        if ("/register/address".equals(path)) return Door.ADDRESS;
        // cada visita sem o cookie da TV grava uma tela nova no banco
        return "/activate".equals(path) && !hasScreenCookie(request) ? Door.NEW_SCREEN : null;
    }

    private static boolean hasScreenCookie(HttpServletRequest request) {
        if (request.getCookies() != null) {
            for (Cookie cookie : request.getCookies()) {
                if ("screenId".equals(cookie.getName())) return true;
            }
        }
        return false;
    }
}
