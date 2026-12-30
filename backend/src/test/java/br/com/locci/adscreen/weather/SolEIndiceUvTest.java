package br.com.locci.adscreen.weather;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SolEIndiceUvTest {

    private static final City RIO = new City("Rio de Janeiro", "RJ", -22.9, -43.2);

    @Test
    void oSolNasceESePoeNaHoraDoLugar() {
        Sun verao = Sun.of(RIO, LocalDate.of(2026, 12, 21));
        assertEquals(5 * 60 + 4, verao.rise(), 3);
        assertEquals(18 * 60 + 38, verao.set(), 3);
        Sun inverno = Sun.of(RIO, LocalDate.of(2026, 6, 21));
        assertEquals(6 * 60 + 33, inverno.rise(), 3);
        assertEquals(17 * 60 + 16, inverno.set(), 3);
        Sun manaus = Sun.of(new City("Manaus", "AM", -3.1, -60.02), LocalDate.of(2026, 3, 20)); // quase na linha do equador, uma hora a menos
        assertEquals(12 * 60 + 7, manaus.set() - manaus.rise(), 3);
        assertEquals(6 * 60 + 4, manaus.rise(), 3);
    }

    @Test
    void oIndiceDeCadaHoraDoDia() throws Exception {
        ZonedDateTime agora = ZonedDateTime.now(RIO.zone());
        ZonedDateTime meiaNoite = agora.truncatedTo(ChronoUnit.DAYS);
        String horas = IntStream.range(agora.getHour(), 48) // sem as horas que já passaram
                .mapToObj(h -> "{\"time\":\"" + meiaNoite.plusHours(h).toInstant() + "\",\"uvi\":" + h % 24 / 2.0 + "}")
                .collect(Collectors.joining(","));
        AtomicReference<String> pedido = new AtomicReference<>();
        HttpServer fonte = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        fonte.createContext("/", troca -> {
            pedido.set(troca.getRequestURI().getQuery());
            byte[] corpo = ("{\"ok\":true,\"now\":{\"time\":\"" + agora.toInstant().truncatedTo(ChronoUnit.SECONDS) + "\",\"uvi\":7.4},\"history\":[],\"forecast\":[" + horas + "]}")
                    .getBytes(StandardCharsets.UTF_8);
            troca.sendResponseHeaders(200, corpo.length);
            troca.getResponseBody().write(corpo);
            troca.close();
        });
        fonte.start();
        try {
            UvService uv = new UvService(new JsonMapper(), "http://127.0.0.1:" + fonte.getAddress().getPort());
            uv.refresh(RIO);
            List<Integer> dia = uv.today(RIO, agora).orElseThrow();
            assertEquals("latitude=-22.90&longitude=-43.20", pedido.get());
            assertEquals(24, dia.size());
            assertEquals(7, dia.get(agora.getHour())); // a hora de agora vem do que foi medido
            int outra = agora.getHour() == 10 ? 12 : 10;
            assertEquals(outra / 2, dia.get(outra));
        } finally {
            fonte.stop(0);
        }
        assertTrue(new UvService(new JsonMapper(), "").today(RIO, agora).isEmpty());
    }
}
