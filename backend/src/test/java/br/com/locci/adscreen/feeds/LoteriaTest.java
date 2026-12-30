package br.com.locci.adscreen.feeds;

import br.com.locci.adscreen.feeds.LotteryService.Draw;
import br.com.locci.adscreen.feeds.LotteryService.Game;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LoteriaTest {

    @Test
    void soValeOResultadoCompleto() throws Exception {
        Map<String, String> respostas = Map.of(
                "/megasena", """
                        {"numero":9001,"dataApuracao":"29/12/2026","listaDezenas":["58","04","11","23","37","45"],"acumulado":true,
                         "valorEstimadoProximoConcurso":32000000.0,"dataProximoConcurso":"31/12/2026"}""",
                "/quina", """
                        {"numero":9002,"dataApuracao":"29/12/2026","listaDezenas":["08","19","42","63","77"],"acumulado":false,
                         "valorEstimadoProximoConcurso":0.0,"dataProximoConcurso":null}""",
                "/lotofacil", """
                        {"numero":9003,"dataApuracao":"29/12/2026","listaDezenas":["01","02"]}""");
        HttpServer caixa = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        caixa.createContext("/", troca -> {
            byte[] corpo = respostas.get(troca.getRequestURI().getPath()).getBytes(StandardCharsets.UTF_8);
            troca.sendResponseHeaders(200, corpo.length);
            troca.getResponseBody().write(corpo);
            troca.close();
        });
        caixa.start();
        LocalDate hoje = LocalDate.of(2026, 12, 30);
        try {
            LotteryService loterias = new LotteryService(new JsonMapper(), "http://127.0.0.1:" + caixa.getAddress().getPort() + "/*");
            loterias.refresh();
            assertEquals(List.of(
                    new Draw(Game.MEGA, 9001, LocalDate.of(2026, 12, 29), List.of(4, 11, 23, 37, 45, 58), true, 32_000_000L, LocalDate.of(2026, 12, 31)),
                    new Draw(Game.QUINA, 9002, LocalDate.of(2026, 12, 29), List.of(8, 19, 42, 63, 77), false, null, null)), loterias.latest(hoje));
            assertTrue(loterias.latest(hoje.plusDays(20)).isEmpty()); // resultado velho não vai para a TV
        } finally {
            caixa.stop(0);
        }
        assertTrue(new LotteryService(new JsonMapper(), "").latest(hoje).isEmpty());
    }

    @Test
    void quandoACaixaRecusaValeACopia() throws Exception {
        Map<String, String> copia = Map.of(
                "/copia/megasena/latest", """
                        {"loteria":"megasena","concurso":3099,"data":"15/12/2026","dezenas":["28","30","33","43","51","57"],"acumulou":false,
                         "dataProximoConcurso":"01/01/2027","valorEstimadoProximoConcurso":1000000000.0}""",
                "/copia/quina/latest", """
                        {"loteria":"quina","concurso":7197,"data":"28/12/2026","dezenas":["10","17","54","59","77"],"acumulou":true,
                         "dataProximoConcurso":"29/12/2026","valorEstimadoProximoConcurso":8600000.0}""");
        HttpServer servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/", troca -> {
            String corpo = copia.get(troca.getRequestURI().getPath());
            byte[] bytes = (corpo == null ? "recusado" : corpo).getBytes(StandardCharsets.UTF_8);
            troca.sendResponseHeaders(corpo == null ? 403 : 200, bytes.length);
            troca.getResponseBody().write(bytes);
            troca.close();
        });
        servidor.start();
        try {
            String base = "http://127.0.0.1:" + servidor.getAddress().getPort();
            LotteryService loterias = new LotteryService(new JsonMapper(), base + "/caixa/*," + base + "/copia/*/latest");
            loterias.refresh();
            // antes da Mega da Virada, a Mega-Sena fica mais de duas semanas sem sorteio
            assertEquals(List.of(
                    new Draw(Game.MEGA, 3099, LocalDate.of(2026, 12, 15), List.of(28, 30, 33, 43, 51, 57), false, 1_000_000_000L, LocalDate.of(2027, 1, 1)),
                    new Draw(Game.QUINA, 7197, LocalDate.of(2026, 12, 28), List.of(10, 17, 54, 59, 77), true, 8_600_000L, LocalDate.of(2026, 12, 29))),
                    loterias.latest(LocalDate.of(2026, 12, 31)));
        } finally {
            servidor.stop(0);
        }
    }
}
