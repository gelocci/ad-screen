package br.com.locci.adscreen.feeds;

import br.com.locci.adscreen.feeds.Holidays.Holiday;
import br.com.locci.adscreen.feeds.MarketService.Quote;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Os feriados calculados aqui, e a bolsa e as moedas que vêm de fora. */
class FeriadosEBolsaTest {

    @Test
    void pascoaEAsDatasQueContamDela() {
        assertEquals(LocalDate.of(2024, 3, 31), Holidays.easter(2024));
        assertEquals(LocalDate.of(2025, 4, 20), Holidays.easter(2025));
        assertEquals(LocalDate.of(2027, 3, 28), Holidays.easter(2027));
        assertEquals(LocalDate.of(2038, 4, 25), Holidays.easter(2038));
        List<Holiday> dias = Holidays.from(LocalDate.of(2027, 1, 2));
        assertEquals(new Holiday("2027-02-09", "Carnaval", true), dias.getFirst());
        assertTrue(dias.contains(new Holiday("2027-05-09", "Dia das Mães", false)));
        assertTrue(dias.contains(new Holiday("2027-05-27", "Corpus Christi", true)));
    }

    @Test
    void osProximosComODeHojeEAVirada() {
        List<Holiday> dias = Holidays.from(LocalDate.of(2026, 12, 25));
        assertEquals(List.of("Natal", "Ano-Novo"), dias.stream().limit(2).map(Holiday::name).toList());
        assertEquals("2027-01-01", dias.get(1).date());
        assertTrue(Holidays.from(LocalDate.of(2026, 11, 26)).contains(new Holiday("2026-11-27", "Black Friday", false)));
    }

    @Test
    void valoresDaBolsaEQuandoUmaFonteFalha() throws Exception {
        Map<String, String> respostas = Map.of(
                "/api/indicadores", "{\"dolar\":{\"valor\":\"R$ 5,68\",\"variacao\":\"+0,19%\"},\"ibovespa\":{\"valor\":\"—\"},\"selic\":{\"valor\":\"13,75%\",\"variacao\":\"meta\"}}",
                "/dados/serie/bcdata.sgs.21619/dados/ultimos/2", "[{\"valor\":\"6.0000\"},{\"valor\":\"6.0600\"}]");
        HttpServer fonte = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        fonte.createContext("/", troca -> {
            String resposta = respostas.get(troca.getRequestURI().getPath());
            byte[] corpo = (resposta == null ? "fora do ar" : resposta).getBytes(StandardCharsets.UTF_8);
            troca.sendResponseHeaders(resposta == null ? 500 : 200, corpo.length);
            troca.getResponseBody().write(corpo);
            troca.close();
        });
        fonte.start();
        try {
            String endereco = "http://127.0.0.1:" + fonte.getAddress().getPort();
            MarketService bolsa = new MarketService(new JsonMapper(), endereco, endereco);
            bolsa.refresh();
            // o Ibovespa sem valor e a inflação fora do ar ficam de fora
            assertEquals(List.of(new Quote("DOLLAR", "Dólar", "R$ 5,68", "+0,19%"), new Quote("EURO", "Euro", "R$ 6,06", "+1,00%"),
                    new Quote("SELIC", "Selic", "13,75%", null)), bolsa.now());
        } finally {
            fonte.stop(0);
        }
    }
}
