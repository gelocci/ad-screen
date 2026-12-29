package br.com.locci.adscreen.feeds;

import br.com.locci.adscreen.feeds.RoadService.Level;
import br.com.locci.adscreen.feeds.RoadService.Trip;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TransitoTest {

    @Test
    void consultaUmaVezEDeixaDeForaOQueNaoAchou() throws Exception {
        List<String> pedidos = new CopyOnWriteArrayList<>();
        HttpServer fonte = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        fonte.createContext("/", troca -> {
            String caminho = troca.getRequestURI().getPath();
            pedidos.add(caminho + "?" + troca.getRequestURI().getQuery());
            String resposta = caminho.contains("Nenhures") ? "{\"results\":[]}"
                    : caminho.contains("Copacabana") ? "{\"results\":[{\"position\":{\"lat\":-22.97,\"lon\":-43.18}}]}"
                    : caminho.contains("geocode") ? "{\"results\":[{\"position\":{\"lat\":-22.9,\"lon\":-43.2}}]}"
                    : "{\"routes\":[{\"summary\":{\"travelTimeInSeconds\":2460,\"noTrafficTravelTimeInSeconds\":1500}}]}";
            byte[] corpo = resposta.getBytes(StandardCharsets.UTF_8);
            troca.sendResponseHeaders(200, corpo.length);
            troca.getResponseBody().write(corpo);
            troca.close();
        });
        fonte.start();
        try {
            RoadService transito = new RoadService(new JsonMapper(), "http://127.0.0.1:" + fonte.getAddress().getPort(), "chave");
            List<String> lugares = List.of("Copacabana", "Nenhures");
            assertTrue(transito.from("Rua A, 1", lugares).isEmpty()); // a TV não espera
            Map<String, Trip> tempos = Map.of();
            for (int i = 0; i < 100 && (tempos.isEmpty() || pedidos.size() < 4); i++) {
                Thread.sleep(50);
                tempos = transito.from("Rua A, 1", lugares);
            }
            assertEquals(List.of("Copacabana"), List.copyOf(tempos.keySet()));
            assertEquals(41, tempos.get("Copacabana").minutes());
            assertEquals(Level.SLOW, tempos.get("Copacabana").level());
            transito.from("Rua A, 1", lugares);
            Thread.sleep(100);
            assertEquals(4, pedidos.size()); // a partida, os dois lugares e um caminho
            assertTrue(pedidos.stream().anyMatch(p -> p.startsWith("/routing/1/calculateRoute/-22.90000,-43.20000:-22.97000,-43.18000/json")));
            assertTrue(pedidos.stream().anyMatch(p -> p.contains("Copacabana") && p.contains("lat=-22.90000"))); // perto da TV
        } finally {
            fonte.stop(0);
        }
        assertTrue(new RoadService(new JsonMapper(), "http://127.0.0.1:1", "").from("Rua A, 1", List.of("B")).isEmpty());
    }

    @Test
    void livreLentoOuParado() {
        assertEquals(Level.FREE, RoadService.level(1200, 1000));
        assertEquals(Level.SLOW, RoadService.level(1500, 1000));
        assertEquals(Level.STUCK, RoadService.level(1900, 1000));
    }
}
