package br.com.locci.adscreen.feeds;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/** A leitura das APIs que os clientes escrevem: o que vira campo, e o que o servidor se recusa a abrir. */
class ApisDosClientesTest {

    private final AtomicInteger consultas = new AtomicInteger();
    private HttpServer api;
    private String endereco;
    private volatile String resposta;
    private volatile String destino;
    private volatile boolean planilha;
    private ApiService apis;

    @BeforeEach
    void ligaAApi() throws Exception {
        api = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        api.createContext("/", troca -> {
            consultas.incrementAndGet();
            if (planilha) troca.getResponseHeaders().add("Content-Type", "text/csv; charset=utf-8");
            boolean manda = troca.getRequestURI().getPath().equals("/manda");
            byte[] corpo = (resposta == null ? "erro" : resposta).getBytes(StandardCharsets.UTF_8);
            if (manda) troca.getResponseHeaders().add("Location", destino);
            troca.sendResponseHeaders(manda ? 302 : resposta == null ? 500 : 200, corpo.length);
            troca.getResponseBody().write(corpo);
            troca.close();
        });
        api.start();
        endereco = "http://127.0.0.1:" + api.getAddress().getPort();
        apis = new ApiService(new JsonMapper(), true);
    }

    @AfterEach
    void desligaAApi() throws Exception {
        apis.close();
        api.stop(0);
    }

    @Test
    void cadaTextoOuNumeroViraUmCampo() {
        resposta = """
                {"fila": {"senha": " A047 ", "guiche": 3, "aberta": true, "aviso": null, "vazio": ""},
                 "bolo": [{"preco": 12.5}, {"preco": 5.6812}], "dolar": "5.6812", "taxa": 0.004, "{x}": "não", "total": 1200}""";
        assertEquals(Map.of("fila.senha", "A047", "fila.guiche", "3", "bolo.0.preco", "12,5", "bolo.1.preco", "5,68",
                "dolar", "5,68", "taxa", "0,004", "total", "1200"), apis.read(endereco));
        resposta = "\"A048\"";
        assertEquals(Map.of("valor", "A048"), apis.read(endereco));
        destino = "/outra";
        assertEquals(Map.of("valor", "A048"), apis.read(endereco + "/manda"));
    }

    @Test
    void aPlanilhaViraCampos() {
        planilha = true;
        resposta = "Categoria,Nome do produto,Código,Preço (R$),Descrição\r\nBebidas,\"Café, coado\",7,\"R$ 7,00\",\"O \"\"da casa\"\"\"\r\n,,,,\r\nDoces,Bolo,8,12.5,\r\n";
        assertEquals(Map.of("0.nome", "Café, coado", "0.preco", "R$ 7,00", "0.secao", "Bebidas", "0.descricao", "O \"da casa\"",
                "1.nome", "Bolo", "1.preco", "12,5", "1.secao", "Doces"), apis.read(endereco));
        resposta = "Produto;Preço\nPão;1,50";
        assertEquals(Map.of("0.nome", "Pão", "0.preco", "1,50"), apis.read(endereco));
        resposta = "a,b\n1,2";
        assertThrows(IllegalArgumentException.class, () -> apis.read(endereco));

        String base = "https://docs.google.com/spreadsheets/d/";
        assertEquals(base + "1a_B-c/export?format=csv&gid=12", Sheet.download(base + "1a_B-c/edit?usp=sharing#gid=12"));
        assertEquals(base + "1a_B-c/export?format=csv", Sheet.download(base + "1a_B-c"));
        assertEquals(base + "e/2PX/pub?output=csv&gid=3", Sheet.download(base + "e/2PX/pubhtml?gid=3&single=true"));
        assertEquals(endereco, Sheet.download(endereco));
    }

    @Test
    void aPlanilhaDaAgenda() {
        planilha = true;
        resposta = "Dia da semana,Hora de início,Término,Aula,Local\nseg a sex,07:00,08:00,Spinning,Sala 3\n30/12,9:00,,Yoga,";
        assertEquals(Map.of("0.dias", "seg a sex", "0.inicio", "07:00", "0.fim", "08:00", "0.nome", "Spinning", "0.lugar", "Sala 3",
                "1.dias", "30/12", "1.inicio", "9:00", "1.nome", "Yoga"), apis.read(endereco));
    }

    @Test
    void dizOQueDeuErrado() {
        for (String ruim : new String[]{"<html>", "{\"a\": \"" + "x".repeat(600_000) + "\"}", null}) {
            resposta = ruim;
            assertTrue(assertThrows(IllegalArgumentException.class, () -> apis.read(endereco)).getMessage().contains("Não consegui ler"));
        }
        resposta = "{}";
        assertTrue(assertThrows(IllegalArgumentException.class, () -> apis.read(endereco)).getMessage().contains("sem nenhum texto"));
        for (String ruim : new String[]{"", "ftp://a.example/x", "https://eu:senha@a.example", "não é endereço"}) {
            assertThrows(IllegalArgumentException.class, () -> apis.read(ruim));
        }
        destino = "/manda";
        assertThrows(IllegalArgumentException.class, () -> apis.read(endereco + "/manda"));
    }

    @Test
    void naoAbreNadaDaRedeDoServidor() throws Exception {
        resposta = "{\"segredo\": \"1\"}";
        ApiService deVerdade = new ApiService(new JsonMapper(), false);
        int porta = api.getAddress().getPort();
        for (String host : new String[]{"127.0.0.1:" + porta, "localhost:" + porta, "127.0.0.1", "localhost", "[::1]", "2130706433", "0x7f.1", "169.254.169.254", "[::ffff:127.0.0.1]"}) {
            assertThrows(IllegalArgumentException.class, () -> deVerdade.read("http://" + host + "/"), host);
        }
        deVerdade.close();
        assertEquals(0, consultas.get());
        for (String ip : new String[]{"127.0.0.1", "10.0.0.5", "172.18.0.2", "192.168.0.1", "169.254.169.254", "100.64.0.1", "0.0.0.0", "198.18.0.1",
                "224.0.0.1", "255.255.255.255", "::1", "fc00::1", "fe80::1", "64:ff9b::7f00:1", "2002:7f00:1::", "2001::1"}) {
            assertFalse(ApiAddress.isPublic(InetAddress.getByName(ip)), ip);
        }
        for (String ip : new String[]{"8.8.8.8", "100.128.0.1", "2606:4700::1111", "2001:4860:4860::8888"}) {
            assertTrue(ApiAddress.isPublic(InetAddress.getByName(ip)), ip);
        }
    }

    @Test
    void aTvNaoEsperaEUmaConsultaServeParaTodas() throws Exception {
        resposta = "{\"senha\": \"A047\"}";
        assertTrue(apis.now(endereco, 60).isEmpty());
        for (int i = 0; i < 100 && apis.now(endereco, 60).isEmpty(); i++) {
            Thread.sleep(20);
        }
        assertEquals(Map.of("senha", "A047"), apis.now(endereco, 60));
        assertEquals(1, consultas.get());
    }
}
