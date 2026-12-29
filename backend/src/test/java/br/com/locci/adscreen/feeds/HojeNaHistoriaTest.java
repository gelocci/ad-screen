package br.com.locci.adscreen.feeds;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HojeNaHistoriaTest {

    private static final String ARTIGO = """
            5 de dezembro é o 339.º dia do ano no calendário gregoriano.


            == Eventos históricos ==
            63 a.C. — Cícero lê a última de suas orações no Senado.
            1492 — Cristóvão Colombo chega à ilha de Hispaniola.
            1757 — Guerra dos Sete Anos: Batalha de Leuthen.

            === Século XX ===
            1908 — É fundada a Cruz Vermelha no Brasil.
            1941
            Reino Unido declara guerra à Finlândia, à Hungria e à Romênia.
            Estreia em Nova Iorque um filme que marcou o cinema.
            1991 – Leonid Kravchuk é eleito o primeiro presidente da Ucrânia.
            2005 — Um terremoto atinge a região do lago Tanganica.
            2014 — Voo teste de exploração 1, é lançado o primeiro voo teste da Orion.


            == Nascimentos ==
            1901 — Walt Disney, produtor cinematográfico estadunidense (m. 1966).
            """;

    @Test
    void ficamSoOsFatosQueServemParaATv() {
        assertEquals(List.of(
                new Saying(null, "Voo teste de exploração 1, é lançado o primeiro voo teste da Orion.", null, 2014),
                new Saying(null, "Estreia em Nova Iorque um filme que marcou o cinema.", null, 1941),
                new Saying(null, "É fundada a Cruz Vermelha no Brasil.", null, 1908),
                new Saying(null, "Cristóvão Colombo chega à ilha de Hispaniola.", null, 1492)), HistoryService.facts(ARTIGO));
        assertEquals(List.of(), HistoryService.facts("Um artigo sem a lista de eventos."));
    }

    @Test
    void buscaODiaEAVespera() throws Exception {
        List<String> pedidos = new CopyOnWriteArrayList<>();
        HttpServer fonte = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        fonte.createContext("/", troca -> {
            pedidos.add(troca.getRequestURI().getQuery().replaceAll(".*titles=", "") + " " + troca.getRequestHeaders().getFirst("User-Agent"));
            byte[] corpo = new JsonMapper().writeValueAsString(Map.of("query", Map.of("pages", List.of(Map.of("extract", ARTIGO)))))
                    .getBytes(StandardCharsets.UTF_8);
            troca.sendResponseHeaders(200, corpo.length);
            troca.getResponseBody().write(corpo);
            troca.close();
        });
        fonte.start();
        try {
            HistoryService historia = new HistoryService(new JsonMapper(), "http://127.0.0.1:" + fonte.getAddress().getPort() + "/w/api.php", "tv/1.0");
            LocalDate hoje = LocalDate.of(2026, 12, 31);
            historia.refresh(hoje);
            assertEquals(4, historia.on(hoje).size());
            assertEquals(List.of("31+de+dezembro tv/1.0", "1+de+janeiro tv/1.0"), pedidos);
            historia.refresh(hoje);
            assertEquals(2, pedidos.size()); // já sabe os dois
        } finally {
            fonte.stop(0);
        }
        assertTrue(new HistoryService(new JsonMapper(), "", "tv/1.0").on(LocalDate.now()).isEmpty());
    }
}
