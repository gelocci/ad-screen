package br.com.locci.adscreen.support.service;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

/** Mensagens por endereço no último minuto e na última hora. Cada mensagem ao agente custa dinheiro. */
@Component
public class VisitorLimit {

    static final int PER_MINUTE = 8;
    static final int PER_HOUR = 60;

    private final Map<String, Deque<Instant>> seen = new HashMap<>();

    public synchronized boolean allow(String address) {
        Instant now = Instant.now();
        Instant hourAgo = now.minus(Duration.ofHours(1));
        seen.values().removeIf(times -> times.peekLast().isBefore(hourAgo));
        Deque<Instant> times = seen.computeIfAbsent(address, a -> new ArrayDeque<>());
        while (!times.isEmpty() && times.peekFirst().isBefore(hourAgo)) times.pollFirst();
        Instant minuteAgo = now.minus(Duration.ofMinutes(1));
        long lastMinute = times.stream().filter(t -> t.isAfter(minuteAgo)).count();
        if (lastMinute >= PER_MINUTE || times.size() >= PER_HOUR) return false;
        times.addLast(now);
        return true;
    }
}
