package br.com.locci.adscreen.reviews;

import br.com.locci.adscreen.reviews.ReviewService.Place;
import br.com.locci.adscreen.reviews.ReviewService.Unavailable;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

class AvaliacoesTest {

    private static final String LOJA = """
            {"rating": 4.6, "userRatingCount": 1312, "googleMapsLinks": {"writeAReviewUri": "https://search.google.com/local/writereview?placeid=loja-1"},
             "reviews": [
              {"name": "places/loja-1/reviews/a", "rating": 5, "text": {"text": "Nota  dez.\\nVolto sempre.", "languageCode": "pt"}, "originalText": {"text": "Nota dez", "languageCode": "pt"},
               "authorAttribution": {"displayName": "Marina S.", "photoUri": "https://lh3.googleusercontent.com/a"}, "relativePublishTimeDescription": "há 2 semanas"},
              {"name": "places/loja-1/reviews/b", "rating": 2, "text": {"text": "Demorou.", "languageCode": "pt"}, "originalText": {"text": "Slow.", "languageCode": "en"},
               "authorAttribution": {"displayName": "John"}, "relativePublishTimeDescription": "há um mês"},
              {"name": "places/loja-1/reviews/c", "rating": 5, "authorAttribution": {"displayName": "Sem texto"}}]}""";

    private interface Uso {
        void com(ReviewService avaliacoes, List<String> pedidos) throws Exception;
    }

    private static void google(int codigo, String resposta, Uso uso) throws Exception {
        List<String> pedidos = new CopyOnWriteArrayList<>();
        HttpServer fonte = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        fonte.createContext("/", troca -> {
            pedidos.add(troca.getRequestURI().getPath() + " " + troca.getRequestHeaders().getFirst("X-Goog-Api-Key") + " "
                    + troca.getRequestHeaders().getFirst("X-Goog-FieldMask") + " " + new String(troca.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] corpo = resposta.getBytes(StandardCharsets.UTF_8);
            troca.sendResponseHeaders(codigo, corpo.length);
            troca.getResponseBody().write(corpo);
            troca.close();
        });
        fonte.start();
        try {
            uso.com(new ReviewService(new JsonMapper(), "http://127.0.0.1:" + fonte.getAddress().getPort(), "chave"), pedidos);
        } finally {
            fonte.stop(0);
        }
    }

    @Test
    void traAsAvaliacoesComTextoEConsultaUmaVez() throws Exception {
        google(200, LOJA, (avaliacoes, pedidos) -> {
            assertEquals(Optional.empty(), avaliacoes.forTv("loja-1")); // a TV não espera
            Optional<Place> loja = Optional.empty();
            for (int i = 0; i < 100 && loja.isEmpty(); i++) {
                Thread.sleep(30);
                loja = avaliacoes.forTv("loja-1");
            }
            assertEquals(4.6, loja.orElseThrow().score());
            assertEquals(1312, loja.get().total());
            assertNotNull(loja.get().qr());
            assertEquals(List.of("Marina S.", "John"), loja.get().reviews().stream().map(ReviewService.Review::name).toList());
            assertEquals("Nota dez. Volto sempre.", loja.get().reviews().getFirst().text());
            assertEquals("há um mês · traduzida", loja.get().reviews().getLast().when());
            String id = loja.get().reviews().getFirst().id();
            assertTrue(id.matches("[\\w-]{16}"));
            assertEquals(List.of("Marina S."), loja.get().only(List.of(id)).reviews().stream().map(ReviewService.Review::name).toList());
            assertEquals(loja.get(), avaliacoes.read("loja-1"));
            assertEquals(1, pedidos.size()); // cada consulta é paga
            assertTrue(pedidos.getFirst().startsWith("/v1/places/loja-1 chave rating,userRatingCount,reviews,googleMapsLinks.writeAReviewUri"));
        });
    }

    @Test
    void procuraPeloNome() throws Exception {
        google(200, "{\"places\": [{\"id\": \"loja-1\", \"displayName\": {\"text\": \"Padaria\"}, \"formattedAddress\": \"Rua A, 1\"}]}", (avaliacoes, pedidos) -> {
            assertEquals(List.of(new ReviewService.Found("loja-1", "Padaria", "Rua A, 1")), avaliacoes.search("padaria \"boa\""));
            assertTrue(pedidos.getFirst().contains("padaria \\\"boa\\\"") && pedidos.getFirst().contains("pt-BR"));
        });
        google(200, "{}", (avaliacoes, pedidos) -> assertTrue(avaliacoes.search("nada").isEmpty()));
    }

    @Test
    void dizPorQueNaoVeio() throws Exception {
        assertEquals("O Google recusou a chave do AdScreen.", motivo(403, "{}"));
        assertEquals("O Google recusou a chave do AdScreen.", motivo(400, "{\"error\": {\"message\": \"API key not valid\"}}"));
        assertEquals("O Google não achou mais esta loja. Procure de novo.", motivo(404, "{}"));
        assertEquals("Acabaram as consultas do AdScreen ao Google por agora.", motivo(429, "{}"));
        assertEquals("O Google não respondeu. Tente de novo em alguns minutos.", motivo(500, "{}"));
        assertEquals("Esta loja ainda não tem avaliações no Google.", motivo(200, "{}"));
        ReviewService desligado = new ReviewService(new JsonMapper(), "http://127.0.0.1:1", "");
        assertFalse(desligado.isOn());
        assertThrows(Unavailable.class, () -> desligado.search("a"));
        assertTrue(desligado.forTv("loja-1").isEmpty());
    }

    private static String motivo(int codigo, String resposta) throws Exception {
        String[] motivo = new String[1];
        google(codigo, resposta, (avaliacoes, pedidos) -> {
            assertThrows(Unavailable.class, () -> avaliacoes.read("loja-1"));
            motivo[0] = avaliacoes.problem("loja-1").orElseThrow();
        });
        return motivo[0];
    }
}
