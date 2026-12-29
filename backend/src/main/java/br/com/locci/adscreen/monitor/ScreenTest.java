package br.com.locci.adscreen.monitor;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * O botão Testar. A TV pergunta o que mostrar a cada 4 segundos: o pedido vai nessa resposta, e ela dá um sinal na hora.
 * Na memória, porque o AdScreen roda em um processo só.
 */
@Component
public class ScreenTest {

    private static final Duration PATIENCE = Duration.ofMinutes(1);

    private record Try(Instant asked, Instant answered) {
    }

    private final Map<UUID, Try> tries = new ConcurrentHashMap<>();

    /** ms é quanto a TV demorou, ou nulo enquanto ela não responde. */
    public record Result(Long ms) {
    }

    public void ask(UUID screenId) {
        Instant now = Instant.now();
        tries.values().removeIf(t -> t.asked().isBefore(now.minus(PATIENCE)));
        tries.put(screenId, new Try(now, null));
    }

    /** A TV deve dar um sinal agora. */
    public boolean isWaiting(UUID screenId) {
        Try last = tries.get(screenId);
        return last != null && last.answered() == null && last.asked().isAfter(Instant.now().minus(PATIENCE));
    }

    void heard(UUID screenId, Instant now) {
        tries.computeIfPresent(screenId, (id, t) -> t.answered() == null ? new Try(t.asked(), now) : t);
    }

    public Result result(UUID screenId) {
        Try last = tries.get(screenId);
        return new Result(last == null || last.answered() == null ? null
                : Math.max(1, Duration.between(last.asked(), last.answered()).toMillis()));
    }
}
