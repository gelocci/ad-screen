package br.com.locci.adscreen.ad;

import br.com.locci.adscreen.ad.entity.*;
import br.com.locci.adscreen.ad.service.AdService;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.service.OrganizationService;
import br.com.locci.adscreen.qr.QrCode;
import br.com.locci.adscreen.screen.entity.Screen;
import br.com.locci.adscreen.screen.entity.ScreenLayout;
import br.com.locci.adscreen.screen.entity.Transition;
import br.com.locci.adscreen.screen.service.ScreenService;
import br.com.locci.adscreen.user.entity.AppUser;
import br.com.locci.adscreen.user.entity.OrganizationUserRole;
import br.com.locci.adscreen.user.service.AppUserService;
import br.com.locci.adscreen.user.service.OrganizationUserService;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.sun.net.httpserver.HttpServer;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.StringJoiner;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Os formatos de anúncio, a divisão da tela e os rodapés. */
@SpringBootTest
class FormatosTest {

    static final AtomicInteger consultas = new AtomicInteger();
    static final ZoneId RIO = ZoneId.of("America/Sao_Paulo");
    static HttpServer openWeather;

    @DynamicPropertySource
    static void climaDeMentira(DynamicPropertyRegistry registry) throws IOException {
        openWeather = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        openWeather.createContext("/", exchange -> {
            if (!exchange.getRequestURI().getPath().matches("/(fila|equipe)")) { // essas são as APIs dos anúncios
                consultas.incrementAndGet();
            }
            boolean certa = exchange.getRequestURI().getQuery().endsWith("lat=-22.91&lon=-43.21&units=metric&appid=chave");
            String json = exchange.getRequestURI().getPath().endsWith("/forecast") ? previsaoDeMentira()
                    : "{\"weather\":[{\"icon\":\"10d\"}],\"main\":{\"temp\":26.6}}";
            byte[] body = json.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(certa ? 200 : 401, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        openWeather.start();
        registry.add("app.weather.url", () -> "http://127.0.0.1:" + openWeather.getAddress().getPort());
        registry.add("app.weather.api-key", () -> "chave");
    }

    /** Quatro horários por dia, de hoje até daqui a cinco dias, na hora do Rio. */
    private static String previsaoDeMentira() {
        StringJoiner lista = new StringJoiner(",", "{\"list\":[", "]}");
        LocalDate hoje = LocalDate.now(RIO);
        for (int dia = 0; dia <= 5; dia++) {
            for (int hora : new int[]{0, 6, 12, 18}) {
                lista.add("{\"dt\":%d,\"main\":{\"temp_max\":%d,\"temp_min\":%d},\"weather\":[{\"icon\":\"%s\"}]}"
                        .formatted(hoje.plusDays(dia).atTime(hora, 0).atZone(RIO).toEpochSecond(),
                                20 + dia + hora / 6, 15 + dia + hora / 6, hora == 12 ? "01d" : "10n"));
            }
        }
        return lista.toString();
    }

    @AfterAll
    static void desligaOClima() {
        openWeather.stop(0);
    }

    @Autowired WebApplicationContext context;
    @Autowired OrganizationService organizationService;
    @Autowired AppUserService appUserService;
    @Autowired OrganizationUserService organizationUserService;
    @Autowired ScreenService screenService;
    @Autowired AdService adService;
    @Autowired br.com.locci.adscreen.organization.service.EstablishmentService establishmentService;

    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;

    MockMvc mvc;
    Organization loja;
    RequestPostProcessor dono;
    Screen tv;

    @BeforeEach
    void lojaComTv() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        loja = novaLoja();
        dono = donoDe(loja);
        tv = screenService.assignOrganization(screenService.createPending("Balcão", null).getId(), loja.getId());
    }

    private Organization novaLoja() {
        String slug = "loja-" + UUID.randomUUID();
        Organization org = Organization.create(slug, slug);
        org.changeScreenLimit(5);
        return organizationService.create(org);
    }

    private RequestPostProcessor donoDe(Organization org) {
        AppUser u = appUserService.create(AppUser.create("Teste", UUID.randomUUID() + "@teste.example", "!"));
        organizationUserService.linkUserToOrganization(org.getId(), u.getId(), OrganizationUserRole.OWNER);
        return user(u.getEmail()).roles("USER");
    }

    private static MockMultipartFile foto(String campo) throws IOException {
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(20, 10, BufferedImage.TYPE_INT_RGB), "png", png);
        return new MockMultipartFile(campo, "foto.png", "image/png", png.toByteArray());
    }

    private ResultActions envia(AbstractMockHttpServletRequestBuilder<?> pedido, Map<String, String> campos) throws Exception {
        campos.forEach(pedido::param);
        return mvc.perform(pedido.param("organizationId", loja.getId().toString()).param("color", "BLUE").with(dono));
    }

    private Ad unico() {
        return adService.findByOrganization(loja.getId()).getFirst();
    }

    private void recusa(Map<String, String> campos, String motivo) throws Exception {
        envia(post("/admin/ads"), campos).andExpect(redirectedUrl("/admin/ads/new"))
                .andExpect(flash().attribute("error", containsString(motivo)));
        assertTrue(adService.findByOrganization(loja.getId()).isEmpty());
    }

    private ResultActions naTv(String endereco) throws Exception {
        return mvc.perform(get(endereco).cookie(new Cookie("screenId", tv.getId().toString())));
    }

    private static Map<String, String> livre(String fundo, String... pecas) {
        return Map.of("format", "FREE", "title", "Meu desenho",
                "art", "{\"background\":\"" + fundo + "\",\"pieces\":[" + String.join(",", pecas) + "]}");
    }

    private static String peca(String campos) {
        return "{\"x\":5,\"y\":5,\"w\":40,\"h\":20," + campos + "}";
    }

    @Test
    void corPersonalizadaEFundo() throws Exception {
        Map<String, String> campos = Map.of("format", "TEXT", "title", "Café", "figure", "RAYS", "customColor", "#FFE4F0");
        recusa(Map.of("format", "TEXT", "title", "Café", "customColor", "red;x"), "Escolha uma cor");
        envia(post("/admin/ads"), campos).andExpect(flash().attributeExists("success"));
        Ad ad = unico();
        adService.place(ad.getId(), tv.getId(), 10);
        // fundo claro pede letra escura
        naTv("/tv/playlist").andExpect(jsonPath("$.slides[0].background").value("#ffe4f0"))
                .andExpect(jsonPath("$.slides[0].ink").value("#12123a"))
                .andExpect(jsonPath("$.slides[0].figure").value("RAYS"));
        mvc.perform(get("/admin/ads/{id}", ad.getId()).with(dono)).andExpect(status().isOk())
                .andExpect(content().string(containsString("value=\"#ffe4f0\"")));
        // sem mandar a cor própria, volta a da lista
        envia(post("/admin/ads/{id}", ad.getId()), Map.of("format", "TEXT", "title", "Café"))
                .andExpect(flash().attributeExists("success"));
        naTv("/tv/playlist").andExpect(jsonPath("$.slides[0].background").value("#0a4fe0"));
        for (AdColor cor : AdColor.values()) assertEquals(cor.getInk(), AdColor.inkOn(cor.getBackground()));
    }

    @Test
    void formasDoFormatoLivre() throws Exception {
        String forma = "\"kind\":\"SHAPE\",\"color\":\"#ffd21a\"";
        recusa(livre("#0a4fe0", peca(forma)), "Não consegui ler");
        recusa(livre("#0a4fe0", peca(forma + ",\"shape\":\"PATO\"")), "Não consegui ler");
        envia(post("/admin/ads"), livre("#0a4fe0", peca(forma + ",\"shape\":\"STAR\""),
                peca("\"kind\":\"TEXT\",\"text\":\"Oi\",\"size\":6,\"color\":\"#ffffff\"")))
                .andExpect(flash().attributeExists("success"));
        assertEquals(AdArt.Shape.STAR, unico().getArt().pieces().getFirst().shape());
    }

    @Test
    void cadaAnuncioSoVaiParaATvDaPosicaoDele() throws Exception {
        envia(post("/admin/ads"), Map.of("format", "TEXT", "title", "Vitrine", "standing", "true"))
                .andExpect(flash().attributeExists("success"));
        Ad emPe = unico();
        assertTrue(emPe.isStanding());
        assertTrue(adService.screensAvailableFor(emPe).isEmpty());
        String motivo = assertThrows(IllegalArgumentException.class,
                () -> adService.place(emPe.getId(), tv.getId(), 10)).getMessage();
        assertTrue(motivo.contains("TV em pé"), motivo);
        mvc.perform(post("/admin/screens/{id}", tv.getId()).with(dono).param("name", "Balcão")
                .param("mount", "STANDING_LEFT")).andExpect(flash().attributeExists("success"));
        assertEquals(1, adService.screensAvailableFor(emPe).size());
        adService.place(emPe.getId(), tv.getId(), 10);
        naTv("/tv/playlist").andExpect(jsonPath("$.slides[0].standing").value(true));
    }

    @Test
    void formatoLivre() throws Exception {
        String texto = peca("\"kind\":\"TEXT\",\"text\":\"Bora <b>treinar</b>\",\"size\":6,\"color\":\"#FFD21A\"");
        recusa(livre("#0a4fe0"), "pelo menos um texto");
        recusa(livre("red;x", texto), "Escolha uma cor");
        recusa(livre("#0a4fe0", peca("\"kind\":\"TEXT\",\"text\":\" \",\"size\":6,\"color\":\"#ffffff\"")), "1 a 200");
        recusa(livre("#0a4fe0", peca("\"kind\":\"PHOTO\",\"photo\":\"new-1\"")), "não chegou");
        recusa(livre("#0a4fe0", texto, "null"), "Não consegui ler");
        recusa(Map.of("format", "FREE", "title", "x", "art", "{"), "Não consegui ler");
        recusa(Map.of("format", "FREE", "title", "x"), "Não consegui ler");

        String foto = peca("\"kind\":\"PHOTO\",\"photo\":\"new-1\",\"round\":3");
        envia(multipart("/admin/ads").file(foto("photos")).param("photoKeys", "new-1"), livre("#0A4FE0", foto, texto))
                .andExpect(flash().attributeExists("success"));
        Ad ad = unico();
        String id = ad.getArt().pieces().getFirst().photo();
        adService.place(ad.getId(), tv.getId(), 10);
        String endereco = "/tv/ads/" + ad.getId() + "/photos/" + id;
        naTv("/tv/playlist").andExpect(jsonPath("$.slides[0].background").value("#0a4fe0"))
                .andExpect(jsonPath("$.slides[0].art.pieces[0].photo").value(endereco))
                .andExpect(jsonPath("$.slides[0].art.pieces[1].text").value("Bora <b>treinar</b>"))
                .andExpect(jsonPath("$.slides[0].art.pieces[1].align").value("LEFT"));
        naTv(endereco).andExpect(status().isOk());
        mvc.perform(get("/admin/ads/{id}/photos/{p}", ad.getId(), id).with(donoDe(novaLoja()))).andExpect(status().isForbidden());

        // a foto de outro anúncio não entra neste
        String alheia = peca("\"kind\":\"PHOTO\",\"photo\":\"" + id + "\"");
        envia(post("/admin/ads"), livre("#0a4fe0", alheia)).andExpect(flash().attribute("error", containsString("não chegou")));
        // salvar com a mesma foto a mantém, e tirar a foto do desenho a apaga
        envia(post("/admin/ads/{id}", ad.getId()), livre("#0a4fe0", alheia)).andExpect(flash().attributeExists("success"));
        naTv(endereco).andExpect(status().isOk());
        envia(post("/admin/ads/{id}", ad.getId()), livre("#0a4fe0", texto)).andExpect(flash().attributeExists("success"));
        naTv(endereco).andExpect(status().isNotFound());
        adService.delete(ad.getId());
    }

    @Test
    void precoGigante() throws Exception {
        recusa(Map.of("format", "PRICE", "title", "Pão de queijo"), "Escreva o preço");
        recusa(Map.of("format", "PRICE", "title", "Pão de queijo", "price", "0"), "O preço vai de");
        recusa(Map.of("format", "PRICE", "title", "Pão de queijo", "price", "doze"), "49,90");
        envia(post("/admin/ads"), Map.of("format", "PRICE", "title", "Pão de queijo", "price", "1.234,5"))
                .andExpect(flash().attributeExists("success"));
        adService.place(unico().getId(), tv.getId(), 10);
        naTv("/tv/playlist").andExpect(jsonPath("$.slides[0].format").value("PRICE"))
                .andExpect(jsonPath("$.slides[0].price").value("1.234,50"))
                .andExpect(jsonPath("$.slides[0].seconds").value(10));
        mvc.perform(get("/admin/ads/" + unico().getId()).with(dono)).andExpect(content().string(containsString("1.234,50")));
    }

    @Test
    void tabelaDePrecos() throws Exception {
        recusa(Map.of("format", "TABLE", "title", "Feira"), "pelo menos um produto");
        recusa(Map.of("format", "TABLE", "title", "Feira", "items[0].name", "Tomate"), "Falta o preço de Tomate");
        envia(post("/admin/ads"), Map.of("format", "TABLE", "title", "Feira",
                "items[0].name", "Tomate", "items[0].price", "7,49", "items[0].detail", "kg",
                "items[1].name", "", "items[1].price", "",
                "items[4].name", "Alface", "items[4].price", "3,50")).andExpect(flash().attributeExists("success"));
        adService.place(unico().getId(), tv.getId(), 10);
        naTv("/tv/playlist").andExpect(jsonPath("$.slides[0].items.length()").value(2))
                .andExpect(jsonPath("$.slides[0].items[0].detail").value("kg"))
                .andExpect(jsonPath("$.slides[0].items[1].name").value("Alface"))
                .andExpect(jsonPath("$.slides[0].items[1].price").value("3,50"));

        // trocar de formato larga os produtos
        envia(post("/admin/ads/" + unico().getId()), Map.of("format", "TEXT", "title", "Feira"));
        assertTrue(unico().getItems().isEmpty());
    }

    @Test
    void vitrineGuardaAFotoDeCadaProduto() throws Exception {
        envia(multipart("/admin/ads").file(foto("items[1].image")), Map.of("format", "SHOWCASE", "title", "Lanches",
                "items[0].name", "Café", "items[0].price", "6,50", "items[0].code", "12",
                "items[1].name", "Bolo", "items[1].price", "9,90")).andExpect(flash().attributeExists("success"));
        Ad ad = unico();
        AdItem cafe = ad.getItems().get(0);
        AdItem bolo = ad.getItems().get(1);
        assertNull(cafe.getImageVersion());
        String endereco = "/ads/" + ad.getId() + "/items/" + bolo.getId() + "/image";
        naTv("/tv" + endereco).andExpect(status().isNotFound());
        adService.place(ad.getId(), tv.getId(), 10);
        naTv("/tv" + endereco).andExpect(status().isOk()).andExpect(content().contentType("image/png"));
        naTv("/tv/playlist").andExpect(jsonPath("$.slides[0].items[0].code").value("12"))
                .andExpect(jsonPath("$.slides[0].items[0].background").value(AdColor.BLUE.getBackground()))
                .andExpect(jsonPath("$.slides[0].items[1].background").value(AdColor.YELLOW.getBackground()))
                .andExpect(jsonPath("$.slides[0].items[1].image", containsString("/tv" + endereco + "?v=")));
        mvc.perform(get("/admin" + endereco).with(dono)).andExpect(status().isOk());
        mvc.perform(get("/admin" + endereco).with(donoDe(novaLoja()))).andExpect(status().isForbidden());

        // o bolo sobe para o primeiro lugar com a mesma foto, e o café sai
        envia(post("/admin/ads/" + ad.getId()), Map.of("format", "SHOWCASE", "title", "Lanches",
                "items[0].id", bolo.getId().toString(), "items[0].name", "Bolo de cenoura", "items[0].price", "8"));
        assertEquals(1, unico().getItems().size());
        assertEquals(bolo.getImageVersion(), unico().getItems().getFirst().getImageVersion());
        envia(post("/admin/ads/" + ad.getId()), Map.of("format", "SHOWCASE", "title", "Lanches",
                "items[0].id", bolo.getId().toString(), "items[0].name", "Bolo", "items[0].price", "8",
                "items[0].removeImage", "true"));
        naTv("/tv" + endereco).andExpect(status().isNotFound());

        recusa4Produtos();
    }

    @Test
    void cardapioFicaNaTvAteODestaquePassarPorTodos() throws Exception {
        envia(multipart("/admin/ads").file(foto("items[0].image")), Map.of("format", "MENU", "title", "Cardápio", "itemSeconds", "5",
                "items[0].name", "Pizza", "items[0].price", "39,90", "items[1].name", "Suco", "items[1].price", "9,90",
                "items[2].name", "Café", "items[2].price", "6,90")).andExpect(flash().attributeExists("success"));
        AdPlacement lugar = adService.place(unico().getId(), tv.getId(), 10);
        naTv("/tv/playlist").andExpect(jsonPath("$.slides[0].format").value("MENU"))
                .andExpect(jsonPath("$.slides[0].itemSeconds").value(5))
                .andExpect(jsonPath("$.slides[0].seconds").value(15))
                .andExpect(jsonPath("$.slides[0].items[0].image", containsString("/image?v=")))
                .andExpect(jsonPath("$.slides[0].items[1].background").value(AdColor.YELLOW.getBackground()));
        // só voltas inteiras
        adService.changeDuration(lugar.getId(), 40);
        naTv("/tv/playlist").andExpect(jsonPath("$.slides[0].seconds").value(45));
        adService.changeDuration(lugar.getId(), 60);
        naTv("/tv/playlist").andExpect(jsonPath("$.slides[0].seconds").value(60));

        envia(post("/admin/ads/" + unico().getId()), Map.of("format", "MENU", "title", "Cardápio", "itemSeconds", "4",
                "items[0].name", "Pizza", "items[0].price", "39,90")).andExpect(flash().attribute("error", containsString("tempo em cada item")));

        // trocar de formato larga o tempo de cada item
        adService.changeDuration(lugar.getId(), 10);
        envia(post("/admin/ads/" + unico().getId()), Map.of("format", "TEXT", "title", "Aberto", "itemSeconds", "8"));
        naTv("/tv/playlist").andExpect(jsonPath("$.slides[0].seconds").value(10));
    }

    @Test
    void pecaDoFormatoLivreGuardaOMovimento() throws Exception {
        envia(post("/admin/ads"), livre("#0a4fe0", peca("\"kind\":\"BOX\",\"color\":\"#ffffff\",\"motion\":\"PULSE\""),
                peca("\"kind\":\"SHAPE\",\"shape\":\"STAR\",\"color\":\"#ffffff\""))).andExpect(flash().attributeExists("success"));
        adService.place(unico().getId(), tv.getId(), 10);
        naTv("/tv/playlist").andExpect(jsonPath("$.slides[0].art.pieces[0].motion").value("PULSE"))
                .andExpect(jsonPath("$.slides[0].art.pieces[1].motion").isEmpty());
        adService.delete(unico().getId());
        recusa(livre("#0a4fe0", peca("\"kind\":\"BOX\",\"color\":\"#ffffff\",\"motion\":\"JUMP\"")), "Não consegui ler");
    }

    @Test
    void textoRiscadoEFaixaQueCorre() throws Exception {
        String riscado = peca("\"kind\":\"TEXT\",\"text\":\"De R$ 49,90\",\"size\":4,\"color\":\"#ffffff\",\"underline\":true,"
                + "\"strike\":\"SLANTED\",\"strikeColor\":\"#D8141C\",\"outline\":true,\"edgeColor\":\"#12123a\"");
        String faixa = "\"kind\":\"BAND\",\"text\":\"Só hoje!\\n10h às 14h\",\"color\":\"#d8141c\",\"speed\":\"FAST\"";
        envia(post("/admin/ads"), livre("#0a4fe0", riscado, peca(faixa + ",\"ink\":\"#ffffff\"")))
                .andExpect(flash().attributeExists("success"));
        adService.place(unico().getId(), tv.getId(), 10);
        naTv("/tv/playlist").andExpect(jsonPath("$.slides[0].art.pieces[0].strike").value("SLANTED"))
                .andExpect(jsonPath("$.slides[0].art.pieces[0].strikeColor").value("#d8141c"))
                .andExpect(jsonPath("$.slides[0].art.pieces[0].underline").value(true))
                .andExpect(jsonPath("$.slides[0].art.pieces[0].edgeColor").value("#12123a"))
                .andExpect(jsonPath("$.slides[0].art.pieces[1].text").value("Só hoje!\n10h às 14h"))
                .andExpect(jsonPath("$.slides[0].art.pieces[1].speed").value("FAST"));
        adService.delete(unico().getId());
        recusa(livre("#0a4fe0", peca(faixa)), "Escolha uma cor");
        recusa(livre("#0a4fe0", "{\"x\":0,\"y\":0,\"w\":100,\"h\":0.01," + faixa + ",\"ink\":\"#ffffff\"}"), "Não consegui ler");
        recusa(livre("#0a4fe0", riscado.replace("#D8141C", "red;x")), "Escolha uma cor");
    }

    @Test
    void quadroQueTrocaDeFotoEPecaInclinada() throws Exception {
        String quadro = "\"kind\":\"PHOTO\",\"photo\":\"new-1\",\"photos\":[\"new-1\",\"new-2\"],\"enter\":\"SLIDE\",\"photoSeconds\":8,\"tilt\":-12.5";
        envia(multipart("/admin/ads").file(foto("photos")).file(foto("photos")).param("photoKeys", "new-1", "new-2"),
                livre("#0a4fe0", peca(quadro))).andExpect(flash().attributeExists("success"));
        Ad ad = unico();
        AdArt.Piece peca = ad.getArt().pieces().getFirst();
        assertEquals(2, ad.getArt().photos().size());
        assertEquals(peca.photo(), peca.photos().getFirst());
        assertEquals(16, ad.getRoundSeconds());
        adService.place(ad.getId(), tv.getId(), 10);
        String segunda = "/tv/ads/" + ad.getId() + "/photos/" + peca.photos().get(1);
        naTv("/tv/playlist").andExpect(jsonPath("$.slides[0].art.pieces[0].photos[1]").value(segunda))
                .andExpect(jsonPath("$.slides[0].art.pieces[0].enter").value("SLIDE"))
                .andExpect(jsonPath("$.slides[0].art.pieces[0].tilt").value(-12.5))
                .andExpect(jsonPath("$.slides[0].seconds").value(16)); // uma volta inteira
        naTv(segunda).andExpect(status().isOk());

        // sem a segunda foto, volta a ser uma foto comum e a outra é apagada
        envia(post("/admin/ads/{id}", ad.getId()), livre("#0a4fe0", peca("\"kind\":\"PHOTO\",\"photo\":\"" + peca.photo() + "\",\"photos\":[\"" + peca.photo() + "\"]")))
                .andExpect(flash().attributeExists("success"));
        assertNull(unico().getArt().pieces().getFirst().photos());
        assertEquals(0, unico().getRoundSeconds());
        naTv(segunda).andExpect(status().isNotFound());
        adService.delete(ad.getId());

        recusa(livre("#0a4fe0", peca(quadro)), "não chegou");
        recusa(livre("#0a4fe0", peca(quadro.replace(":8,", ":4,"))), "Não consegui ler");
        recusa(livre("#0a4fe0", peca(quadro.replace("-12.5", "91"))), "Não consegui ler");
        recusa(livre("#0a4fe0", peca(quadro.replace("\"new-2\"", "\"2\",\"3\",\"4\",\"5\",\"6\",\"7\",\"8\""))), "até 60 segundos");
    }

    @Test
    void pecaApareceESome() throws Exception {
        String texto = "\"kind\":\"TEXT\",\"text\":\"R$ 9,90\",\"size\":8,\"color\":\"#ffffff\",\"arrive\":\"LETTERS\",\"arriveAt\":2.5,\"leave\":\"BURST\",\"leaveAt\":12.4";
        envia(post("/admin/ads"), livre("#0a4fe0", peca(texto))).andExpect(flash().attributeExists("success"));
        assertEquals(14, unico().getRoundSeconds());
        adService.place(unico().getId(), tv.getId(), 10);
        naTv("/tv/playlist").andExpect(jsonPath("$.slides[0].art.pieces[0].arrive").value("LETTERS"))
                .andExpect(jsonPath("$.slides[0].art.pieces[0].arriveAt").value(2.5))
                .andExpect(jsonPath("$.slides[0].art.pieces[0].leave").value("BURST"))
                .andExpect(jsonPath("$.slides[0].art.pieces[0].leaveAt").value(12.4))
                .andExpect(jsonPath("$.slides[0].seconds").value(14)); // dá tempo de sumir
        adService.delete(unico().getId());

        recusa(livre("#0a4fe0", peca(texto.replace("12.4", "3"))), "Não consegui ler"); // some antes de aparecer
        recusa(livre("#0a4fe0", peca(texto.replace("12.4", "60"))), "Não consegui ler");
        recusa(livre("#0a4fe0", peca("\"kind\":\"BOX\",\"color\":\"#ffffff\",\"arrive\":\"LETTERS\"")), "Não consegui ler");
    }

    @Test
    void pecaComecaTortaEEndireita() throws Exception {
        String caixa = "\"kind\":\"BOX\",\"color\":\"#ffffff\",\"crooked\":-14,\"straightAt\":11.5,\"straightSeconds\":2";
        envia(post("/admin/ads"), livre("#0a4fe0", peca(caixa))).andExpect(flash().attributeExists("success"));
        adService.place(unico().getId(), tv.getId(), 10);
        naTv("/tv/playlist").andExpect(jsonPath("$.slides[0].art.pieces[0].crooked").value(-14))
                .andExpect(jsonPath("$.slides[0].art.pieces[0].straightAt").value(11.5))
                .andExpect(jsonPath("$.slides[0].art.pieces[0].straightSeconds").value(2))
                .andExpect(jsonPath("$.slides[0].seconds").value(14)); // dá tempo de endireitar
        adService.delete(unico().getId());

        recusa(livre("#0a4fe0", peca(caixa.replace("-14", "-91"))), "Não consegui ler");
        recusa(livre("#0a4fe0", peca(caixa.replace("11.5", "58.5"))), "Não consegui ler");
        recusa(livre("#0a4fe0", peca(caixa.replace("Seconds\":2", "Seconds\":0"))), "Não consegui ler");
    }

    private static String conteudo(String campos) {
        return peca("\"kind\":\"FEED\",\"color\":\"#0a4fe0\"," + campos);
    }

    @Test
    void textoEFaixaComValoresDeUmaApi() throws Exception {
        // a previsão de mentira serve de API
        String endereco = "http://127.0.0.1:" + openWeather.getAddress().getPort() + "/fila?lat=-22.91&lon=-43.21&units=metric&appid=chave";
        String api = ",\"api\":{\"address\":\"" + endereco + "\",\"every\":5}";
        String texto = peca("\"kind\":\"TEXT\",\"text\":\"Agora {main.temp} graus\",\"size\":8,\"color\":\"#ffffff\"" + api);
        String faixa = "\"kind\":\"BAND\",\"color\":\"#ffffff\",\"ink\":\"#000000\",\"speed\":\"NORMAL\",\"show\":[\"CLOCK\",\"HOLIDAYS\"]";
        mvc.perform(post("/admin/api-fields").param("address", endereco).with(dono)).andExpect(status().isOk())
                .andExpect(jsonPath("$['main.temp']").value("26,6"));
        mvc.perform(post("/admin/api-fields").param("address", "http://127.0.0.1:1/").with(dono)).andExpect(status().is(422))
                .andExpect(jsonPath("$.error").value(containsString("Não consegui ler")));
        mvc.perform(post("/admin/api-fields").param("address", endereco)).andExpect(status().is3xxRedirection());

        envia(post("/admin/ads"), livre("#0a4fe0", texto, peca(faixa))).andExpect(flash().attributeExists("success"));
        Ad ad = unico();
        adService.place(ad.getId(), tv.getId(), 10);
        String apelido = br.com.locci.adscreen.feeds.ApiAddress.alias(endereco);
        // o endereço pode ter uma chave: só quem edita o anúncio vê
        naTv("/tv/playlist").andExpect(jsonPath("$.slides[0].art.pieces[0].api.address").value(apelido))
                .andExpect(jsonPath("$.slides[0].feeds.holidays[0].name").exists())
                .andExpect(content().string(not(containsString("appid"))));
        mvc.perform(get("/admin/ads").with(dono)).andExpect(content().string(not(containsString("appid"))));
        mvc.perform(get("/admin/ads/{id}", ad.getId()).with(dono)).andExpect(content().string(containsString("appid=chave")));
        for (int i = 0; i < 100 && !naTv("/tv/values").andReturn().getResponse().getContentAsString().contains("26,6"); i++) {
            Thread.sleep(20);
        }
        naTv("/tv/values").andExpect(jsonPath("$['" + apelido + "'].length()").value(1)) // só o campo que o texto usa
                .andExpect(jsonPath("$['" + apelido + "']['main.temp']").value("26,6"));
        adService.delete(ad.getId());

        recusa(livre("#0a4fe0", texto.replace(endereco, "")), "endereço da API");
        recusa(livre("#0a4fe0", texto.replace("\"every\":5", "\"every\":1")), "Não consegui ler");
        recusa(livre("#0a4fe0", peca(faixa.replace("CLOCK", "QR"))), "Não consegui ler");
        recusa(livre("#0a4fe0", peca(faixa.replace("CLOCK", "TEXT"))), "1 a 200 letras");
    }

    @Test
    void rodapeLivreMostraOQueAPessoaEscolhe() throws Exception {
        Map<String, String> faixa = Map.of("footer", "FREE", "stripShows", "HOLIDAYS,TEXT", "stripText", "Senha {senha}",
                "stripApi", "api.loja.example/fila?chave=1", "stripEvery", "60", "stripStill", "true");
        configura(com(faixa, "layout", "SINGLE"));
        naTv("/tv/info").andExpect(jsonPath("$.footer.kind").value("FREE"))
                .andExpect(jsonPath("$.footer.strip.show", org.hamcrest.Matchers.contains("TEXT", "HOLIDAYS")))
                .andExpect(jsonPath("$.footer.strip.text").value("Senha {senha}"))
                .andExpect(jsonPath("$.footer.strip.still").value(true))
                .andExpect(jsonPath("$.footer.strip.api.every").value(60))
                .andExpect(jsonPath("$.footer.strip.feeds.holidays[0].name").exists())
                .andExpect(content().string(not(containsString("chave=1"))));
        mvc.perform(get("/admin/screens/{id}/ads", tv.getId()).with(dono)).andExpect(status().isOk())
                .andExpect(content().string(containsString("https://api.loja.example/fila?chave=1")));
    }

    @Test
    void rodapeLivreMostraSoAFraseDoDia() throws Exception {
        configura(com(Map.of("footer", "FREE", "stripShows", "PHRASE,TRIVIA,HISTORY"), "layout", "SINGLE"));
        naTv("/tv/info").andExpect(jsonPath("$.footer.strip.feeds.phrases.length()").value(1))
                .andExpect(jsonPath("$.footer.strip.feeds.trivia.length()").value(1))
                .andExpect(jsonPath("$.footer.strip.feeds.history.length()").value(0));
    }

    @Test
    void conteudosDentroDoFormatoLivre() throws Exception {
        String noticias = conteudo("\"what\":\"NEWS\",\"enter\":\"FADE\",\"photoSeconds\":6,\"count\":3,\"show\":[\"brasil\"]");
        String feriados = conteudo("\"what\":\"HOLIDAYS\",\"enter\":\"FADE\",\"photoSeconds\":5,\"count\":2");
        String qr = conteudo("\"what\":\"QR\",\"text\":\"www.loja.example\"");
        String contagem = conteudo("\"what\":\"COUNTDOWN\",\"text\":\"Começa em\",\"until\":\"2030-01-01T09:00\"");
        String contador = conteudo("\"what\":\"COUNTER\",\"text\":\"sem acidentes\",\"until\":\"2026-01-01\"");
        envia(post("/admin/ads"), livre("#0a4fe0", noticias, feriados, qr, contagem, contador, conteudo("\"what\":\"MARKET\",\"show\":[\"DOLLAR\"]"),
                conteudo("\"what\":\"CLOCK\""))).andExpect(flash().attributeExists("success"));
        Ad ad = unico();
        assertEquals(18, ad.getRoundSeconds()); // três notícias de seis segundos
        assertFalse(ad.isInternal());
        String link = ad.getArt().links().iterator().next();
        adService.place(ad.getId(), tv.getId(), 10);
        naTv("/tv/playlist").andExpect(jsonPath("$.slides[0].seconds").value(18))
                .andExpect(jsonPath("$.slides[0].feeds.holidays[0].name").exists())
                .andExpect(jsonPath("$.slides[0].feeds.qrs['" + link + "']").exists())
                .andExpect(jsonPath("$.slides[0].feeds.topics").doesNotExist()) // a TV pega em /tv/news
                .andExpect(jsonPath("$.slides[0].art.pieces[0].show[0]").value("brasil"))
                .andExpect(jsonPath("$.slides[0].art.pieces[3].until").value("2030-01-01T09:00"));
        mvc.perform(get("/admin/ads/{id}", ad.getId()).with(dono)).andExpect(status().isOk());
        mvc.perform(get("/admin/ads").with(dono)).andExpect(status().isOk());
        adService.delete(ad.getId());

        recusa(livre("#0a4fe0", noticias.replace("\"count\":3", "\"count\":7")), "Não consegui ler");
        recusa(livre("#0a4fe0", noticias.replace("\"brasil\"", "\"<b>\"")), "Não consegui ler");
        recusa(livre("#0a4fe0", qr.replace("www.loja.example", "javascript:alert(1)")), "não parece um site");
        recusa(livre("#0a4fe0", contagem.replace("2030-01-01T09:00", "amanhã")), "data da contagem");
        recusa(livre("#0a4fe0", contador.replace(",\"until\":\"2026-01-01\"", "")), "data da contagem");
    }

    @Test
    void fraseCuriosidadeEHistoria() throws Exception {
        String frase = conteudo("\"what\":\"PHRASE\",\"enter\":\"FADE\",\"photoSeconds\":8,\"count\":2,\"show\":[\"SAYINGS\",\"OWN\"],\"text\":\" Bom dia! \\n\\nVolte sempre.\"");
        String curiosidade = conteudo("\"what\":\"TRIVIA\",\"enter\":\"FADE\",\"photoSeconds\":8,\"count\":1,\"show\":[\"FOOD\"]");
        String historia = conteudo("\"what\":\"HISTORY\",\"enter\":\"FADE\",\"photoSeconds\":8,\"count\":1");
        envia(post("/admin/ads"), livre("#0a4fe0", frase, curiosidade, historia)).andExpect(flash().attributeExists("success"));
        Ad ad = unico();
        assertEquals("Bom dia!\nVolte sempre.", ad.getArt().pieces().getFirst().text());
        assertEquals(16, ad.getRoundSeconds()); // duas frases de oito segundos
        adService.place(ad.getId(), tv.getId(), 10);
        naTv("/tv/playlist")
                .andExpect(jsonPath("$.slides[0].feeds.phrases[0].group").value("SAYINGS"))
                .andExpect(jsonPath("$.slides[0].feeds.phrases[1].group").value("MOTIVATION")) // um assunto por vez
                .andExpect(jsonPath("$.slides[0].feeds.trivia[0].text").exists())
                .andExpect(jsonPath("$.slides[0].feeds.history").isEmpty())
                .andExpect(jsonPath("$.slides[0].feeds.qrs.HISTORY.path").exists());
        mvc.perform(get("/admin/ads/{id}", ad.getId()).with(dono)).andExpect(status().isOk());
        adService.delete(ad.getId());

        // o QR code só se tira de quem tem onde ler mais
        envia(post("/admin/ads"), livre("#0a4fe0", frase.replace("\"count\":2", "\"count\":2,\"plain\":true"),
                historia.replace("\"count\":1", "\"count\":1,\"plain\":true"))).andExpect(flash().attributeExists("success"));
        assertEquals(List.of(false, true), unico().getArt().pieces().stream().map(AdArt.Piece::plain).toList());
        adService.delete(unico().getId());

        recusa(livre("#0a4fe0", frase.replace(" Bom dia! \\n\\nVolte sempre.", " \\n ")), "pelo menos uma frase");
        recusa(livre("#0a4fe0", frase.replace("Volte sempre.", "a".repeat(201))), "até 200 letras");
        recusa(livre("#0a4fe0", historia.replace("\"count\":1", "\"count\":0")), "Não consegui ler");
    }

    @Test
    void quiz() throws Exception {
        String pronto = conteudo("\"what\":\"QUIZ\",\"figure\":\"DOTS\",\"enter\":\"SLIDE\",\"photoSeconds\":12,\"count\":2,\"show\":[\"BRAZIL\"],\"text\":\"x\"");
        String meu = conteudo("\"what\":\"QUIZ\",\"enter\":\"SLIDE\",\"photoSeconds\":24,\"count\":1,\"show\":[\"OWN\"],\"text\":\" Quantos anos? |25| 10||\\n||||\"");
        envia(post("/admin/ads"), livre("#0a4fe0", pronto, meu)).andExpect(flash().attributeExists("success"));
        Ad ad = unico();
        assertNull(ad.getArt().pieces().getFirst().text());
        assertEquals(AdFigure.DOTS, ad.getArt().pieces().getFirst().figure());
        assertEquals("Quantos anos?|25|10", ad.getArt().pieces().get(1).text());
        assertEquals(24, ad.getRoundSeconds());
        adService.place(ad.getId(), tv.getId(), 24);
        naTv("/tv/playlist").andExpect(jsonPath("$.slides[0].feeds.quiz[0].answers.length()").value(4));
        adService.delete(ad.getId());

        recusa(livre("#0a4fe0", meu.replace("|25| 10||", "|25|||")), "pelo menos outra");
        recusa(livre("#0a4fe0", meu.replace("|25| 10||", "||10||")), "resposta certa");
        recusa(livre("#0a4fe0", meu.replace(" Quantos anos? |25| 10||\\n||||", "||||")), "1 a 20 perguntas");
        recusa(livre("#0a4fe0", meu.replace(" 10||", "a".repeat(31) + "||")), "cada resposta, 30");
        recusa(livre("#0a4fe0", pronto.replace("\"photoSeconds\":12", "\"photoSeconds\":5")), "Não consegui ler");
    }

    @Test
    void loteriaIndiceUvESol() throws Exception {
        String loteria = conteudo("\"what\":\"LOTTERY\",\"enter\":\"SLIDE\",\"photoSeconds\":8,\"count\":2,\"show\":[\"MEGA\",\"QUINA\"]");
        String uv = conteudo("\"what\":\"UV\"");
        String sol = conteudo("\"what\":\"SUN\"");
        envia(post("/admin/ads"), livre("#0a4fe0", loteria, uv, sol)).andExpect(flash().attributeExists("success"));
        Ad ad = unico();
        assertEquals(16, ad.getRoundSeconds()); // dois jogos de oito segundos
        naTv("/tv/info").andExpect(jsonPath("$.sky").isEmpty()); // o anúncio ainda não está na TV
        adService.place(ad.getId(), tv.getId(), 16);
        naTv("/tv/playlist").andExpect(jsonPath("$.slides[0].feeds.lottery").isEmpty());
        naTv("/tv/info").andExpect(jsonPath("$.sky").isEmpty()); // a TV está sem a cidade
        configura(Map.of("city", "Campinas, SP"));
        naTv("/tv/info").andExpect(jsonPath("$.sky.sun.rise").isNumber()).andExpect(jsonPath("$.sky.uv").isEmpty());
        mvc.perform(get("/admin/ads/{id}", ad.getId()).with(dono)).andExpect(status().isOk());
        mvc.perform(get("/admin/ads").with(dono)).andExpect(status().isOk());
        adService.delete(ad.getId());

        recusa(livre("#0a4fe0", loteria.replace("\"QUINA\"", "\"BICHO\"")), "Não consegui ler");
        recusa(livre("#0a4fe0", loteria.replace("\"count\":2", "\"count\":3")), "Não consegui ler");
    }

    @Test
    void metaERanking() throws Exception {
        String meta = conteudo("\"what\":\"GOAL\",\"text\":\"Vendas | 86.400|R$ 120.000\\n||\",\"show\":[\"MONEY\"]");
        String endereco = "http://127.0.0.1:" + openWeather.getAddress().getPort() + "/equipe?lat=-22.91&lon=-43.21&units=metric&appid=chave";
        String api = ",\"api\":{\"address\":\"" + endereco + "\",\"every\":60}";
        String ranking = conteudo("\"what\":\"RANKING\",\"text\":\"Da semana\\n{weather.*.icon}|{main.temp}\",\"show\":[\"NUMBER\"]" + api);
        envia(post("/admin/ads"), livre("#0a4fe0", meta, ranking)).andExpect(flash().attributeExists("success"));
        Ad ad = unico();
        assertEquals("Vendas|86.400|R$ 120.000", ad.getArt().pieces().getFirst().text());
        assertNull(ad.getArt().pieces().getFirst().api());
        adService.place(ad.getId(), tv.getId(), 10);
        // o endereço, que pode ter uma chave, não vai para a TV
        naTv("/tv/playlist").andExpect(jsonPath("$.slides[0].art.pieces[1].text").value("Da semana\n{weather.*.icon}|{main.temp}"))
                .andExpect(jsonPath("$.slides[0].art.pieces[1].api.address").value(br.com.locci.adscreen.feeds.ApiAddress.alias(endereco)));
        mvc.perform(get("/admin/ads/{id}", ad.getId()).with(dono)).andExpect(status().isOk());
        mvc.perform(get("/admin/ads").with(dono)).andExpect(status().isOk());
        for (int i = 0; i < 100 && !naTv("/tv/values").andReturn().getResponse().getContentAsString().contains("26,6"); i++) {
            Thread.sleep(20);
        }
        naTv("/tv/values").andExpect(content().string(containsString("\"weather.0.icon\":\"10d\""))); // a lista inteira
        adService.delete(ad.getId());

        recusa(livre("#0a4fe0", meta.replace("86.400", "")), "Cada meta precisa");
        recusa(livre("#0a4fe0", meta.replace("R$ 120.000", "0")), "Cada meta precisa");
        recusa(livre("#0a4fe0", meta.replace("MONEY", "EURO")), "Não consegui ler");
        recusa(livre("#0a4fe0", ranking.replace(api, "")), "No ranking, cada linha");
        recusa(livre("#0a4fe0", ranking.replace("Da semana", "")), "título do ranking");
    }

    @Test
    void cardapioDigitadoEPorPlanilha() throws Exception {
        String cardapio = conteudo("\"what\":\"PRICES\",\"enter\":\"SLIDE\",\"photoSeconds\":8,\"veil\":0.6,\"text\":\"Cardápio\\nCafé | 7,00|Bebidas\\n||\\nBolo|Esgotado\"");
        String api = ",\"api\":{\"address\":\"https://docs.google.com/spreadsheets/d/1a/edit#gid=0\",\"every\":60}";
        String planilha = conteudo("\"what\":\"PRICES\",\"enter\":\"SLIDE\",\"photoSeconds\":8,\"text\":\"Preços\\n{*.nome}|{*.preco}|{*.secao}|{*.descricao}\"" + api);
        envia(post("/admin/ads"), livre("#0a4fe0", cardapio, planilha)).andExpect(flash().attributeExists("success"));
        Ad ad = unico();
        assertEquals("Cardápio\nCafé|7,00|Bebidas\nBolo|Esgotado", ad.getArt().pieces().getFirst().text());
        assertEquals(0.6, ad.getArt().pieces().getFirst().veil());
        assertEquals("https://docs.google.com/spreadsheets/d/1a/edit#gid=0", ad.getArt().pieces().getLast().api().address());
        mvc.perform(get("/admin/ads/{id}", ad.getId()).with(dono)).andExpect(status().isOk());
        adService.delete(ad.getId());

        recusa(livre("#0a4fe0", cardapio.replace("0.6", "3")), "Não consegui ler");
        recusa(livre("#0a4fe0", cardapio.replace("Cardápio", "")), "título do cardápio");
        recusa(livre("#0a4fe0", cardapio.replace("Café ", "")), "nome do produto");
        recusa(livre("#0a4fe0", planilha.replace("https://docs.google.com/spreadsheets/d/1a/edit#gid=0", "")), "endereço da API");
    }

    @Test
    void agendaDigitadaEPorLink() throws Exception {
        String agenda = conteudo("\"what\":\"AGENDA\",\"text\":\"Hoje\\n09:00|10:00| Reunião |Sala 2|12345\\n||||1234567\\n14:00||Visita||7\"");
        String link = conteudo("\"what\":\"AGENDA\",\"text\":\"Hoje\\n{*.inicio}|{*.fim}|{*.nome}|{*.lugar}|{*.dias}\",\"api\":{\"address\":\"https://calendar.google.com/calendar/ical/segredo/basic.ics\",\"every\":60}");
        envia(post("/admin/ads"), livre("#0a4fe0", agenda, link)).andExpect(flash().attributeExists("success"));
        Ad ad = unico();
        assertEquals("Hoje\n09:00|10:00|Reunião|Sala 2|12345\n14:00||Visita||7", ad.getArt().pieces().getFirst().text());
        adService.place(ad.getId(), tv.getId(), 10);
        String tela = naTv("/tv/playlist").andReturn().getResponse().getContentAsString();
        assertFalse(tela.contains("segredo"), tela);
        assertTrue(tela.contains("AGENDA"), tela); // quem tem o link lê a agenda inteira
        adService.delete(ad.getId());

        recusa(livre("#0a4fe0", agenda.replace("Hoje", "")), "título da agenda");
        recusa(livre("#0a4fe0", agenda.replace(" Reunião ", "")), "precisa de um nome");
        recusa(livre("#0a4fe0", agenda.replace("09:00", "9 horas")), "Na agenda");
        recusa(livre("#0a4fe0", agenda.replace("12345", "89")), "Na agenda");
    }

    @Test
    void chamadaDeSenhaPeloCelular() throws Exception {
        String senha = conteudo("\"what\":\"TICKET\",\"show\":[\"OVER\"],\"text\":\"Atendimento\\nCaixa|2|P\"");
        envia(post("/admin/ads"), livre("#0b7a3c", senha)).andExpect(flash().attributeExists("success"));
        Ad ad = unico();
        adService.place(ad.getId(), tv.getId(), 10);
        naTv("/tv/calls").andExpect(status().isOk()).andExpect(content().json("[]"));

        String painel = "/admin/ads/" + ad.getId() + "/tickets";
        mvc.perform(get(painel).with(donoDe(novaLoja()))).andExpect(status().isForbidden());
        String chave = chave(painel);
        assertFalse(naTv("/tv/playlist").andReturn().getResponse().getContentAsString().contains(chave));
        String fila = "/tickets/" + chave; // sem login
        mvc.perform(get(fila)).andExpect(status().isOk()).andExpect(content().string(containsString("Atendimento")));
        mvc.perform(get(fila + "/counter")).andExpect(jsonPath("$.desks[1]").value("Caixa 2"))
                .andExpect(jsonPath("$.regular").value("A001")).andExpect(jsonPath("$.priority").value("P001"));
        mvc.perform(post(fila + "/next").param("desk", "2")).andExpect(jsonPath("$.regular").value("A002"));
        mvc.perform(post(fila + "/next").param("desk", "1").param("priority", "true")).andExpect(jsonPath("$.priority").value("P002"));
        naTv("/tv/calls").andExpect(jsonPath("$[0].ad").value(ad.getId().toString())).andExpect(jsonPath("$[0].calls[0].number").value("P001"))
                .andExpect(jsonPath("$[0].calls[0].serial").value(2)).andExpect(jsonPath("$[0].calls[1].desk").value("Caixa 2"));
        mvc.perform(post(fila + "/again").param("desk", "2")).andExpect(jsonPath("$.calls.length()").value(2))
                .andExpect(jsonPath("$.calls[0].number").value("A001")).andExpect(jsonPath("$.calls[0].serial").value(3));
        mvc.perform(post(fila + "/number").param("desk", "1").param("number", " b 7")).andExpect(jsonPath("$.calls[0].number").value("B 7"))
                .andExpect(jsonPath("$.regular").value("A002"));
        mvc.perform(post(fila + "/restart").param("regular", "999").param("priority", "5")).andExpect(jsonPath("$.priority").value("P005"));
        mvc.perform(post(fila + "/next").param("desk", "1")).andExpect(jsonPath("$.calls[0].number").value("A999")).andExpect(jsonPath("$.regular").value("A001"));

        mvc.perform(post(fila + "/next").param("desk", "3")).andExpect(status().isBadRequest());
        mvc.perform(post(fila + "/number").param("desk", "1").param("number", "a|b")).andExpect(status().isBadRequest());
        mvc.perform(post(fila + "/restart").param("regular", "0")).andExpect(status().isBadRequest());
        mvc.perform(post("/tickets/outra/next").param("desk", "1")).andExpect(status().isGone());

        // no dia seguinte começa de novo
        jdbc.update("UPDATE ticket_queue SET called_at = now() - interval '7 hours' WHERE ad_id = ?", ad.getId());
        naTv("/tv/calls").andExpect(jsonPath("$[0].calls").isEmpty());
        mvc.perform(post(fila + "/next").param("desk", "1")).andExpect(jsonPath("$.calls.length()").value(1)).andExpect(jsonPath("$.calls[0].number").value("A001"));

        mvc.perform(post(painel + "/renew").with(dono)).andExpect(redirectedUrl(painel));
        mvc.perform(get(fila + "/counter")).andExpect(status().isGone());
        mvc.perform(get(fila)).andExpect(content().string(containsString("não abre mais")));
        mvc.perform(get("/tickets/" + chave(painel) + "/counter")).andExpect(jsonPath("$.regular").value("A002"));
        adService.delete(ad.getId());

        recusa(livre("#0b7a3c", senha.replace("Atendimento", "")), "título da chamada");
        recusa(livre("#0b7a3c", senha.replace("|2|", "|31|")), "lugares de atendimento");
        recusa(livre("#0b7a3c", senha.replace("|2|", "|0|")), "lugares de atendimento");
        recusa(livre("#0b7a3c", senha.replace("OVER", "MONEY")), "Não consegui ler");
        recusa(livre("#0b7a3c", senha, senha), "uma chamada de senha");
    }

    @Test
    void chamadaDeSenhaPorApi() throws Exception {
        String senha = conteudo("\"what\":\"TICKET\",\"show\":[],\"text\":\"Atendimento\\n{senha}|{guiche}\",\"api\":{\"address\":\"https://api.example.com/fila?chave=segredo\",\"every\":5}");
        envia(post("/admin/ads"), livre("#0b7a3c", senha)).andExpect(flash().attributeExists("success"));
        Ad ad = unico();
        adService.place(ad.getId(), tv.getId(), 10);
        assertFalse(naTv("/tv/playlist").andReturn().getResponse().getContentAsString().contains("segredo"));
        naTv("/tv/calls").andExpect(content().json("[]"));
        mvc.perform(get("/admin/ads/" + ad.getId() + "/tickets").with(dono)).andExpect(status().isNotFound());
        adService.delete(ad.getId());
        recusa(livre("#0b7a3c", senha.replace("{senha}", "")), "campo da API");
    }

    @Test
    void enquetePorQrCode() throws Exception {
        String enquete = conteudo("\"what\":\"POLL\",\"show\":[\"RESULTS\"],\"text\":\"Qual sabor você quer?\\nPistache\\n\\n Limão \"");
        envia(post("/admin/ads"), livre("#d8141c", enquete)).andExpect(flash().attributeExists("success"));
        Ad ad = unico();
        assertEquals("Qual sabor você quer?\nPistache\nLimão", ad.getArt().pieces().getFirst().text());
        adService.place(ad.getId(), tv.getId(), 10);
        java.nio.ByteBuffer id = ByteBuffer.allocate(16).putLong(ad.getId().getMostSignificantBits()).putLong(ad.getId().getLeastSignificantBits());
        String pagina = "/vote/" + java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(id.array());
        String antes = naTv("/tv/playlist").andExpect(jsonPath("$.slides[0].feeds.poll.qr.path").value(QrCode.of("http://localhost" + pagina).path()))
                .andExpect(jsonPath("$.slides[0].feeds.poll.votes").doesNotExist()).andReturn().getResponse().getContentAsString();

        mvc.perform(get(pagina)).andExpect(status().isOk()).andExpect(content().string(containsString("Qual sabor")));
        mvc.perform(get(pagina + "/ballot")).andExpect(jsonPath("$.mine").doesNotExist()).andExpect(jsonPath("$.votes.Pistache").value(0));
        Cookie ana = mvc.perform(post(pagina).param("answer", "Limão")).andExpect(jsonPath("$.mine").value("Limão")).andReturn().getResponse().getCookie("voter");
        mvc.perform(post(pagina).param("answer", "Pistache").cookie(ana)).andExpect(jsonPath("$.mine").value("Limão"))
                .andExpect(jsonPath("$.votes.Pistache").value(0)).andExpect(jsonPath("$.votes.Limão").value(1));
        mvc.perform(post(pagina).param("answer", "Limão")).andExpect(jsonPath("$.votes.Limão").value(2));
        mvc.perform(post(pagina).param("answer", "Uva")).andExpect(status().isBadRequest());
        naTv("/tv/votes").andExpect(jsonPath("$['" + ad.getId() + "'].Limão").value(2));
        assertEquals(antes, naTv("/tv/playlist").andReturn().getResponse().getContentAsString()); // a programação não recomeça a cada voto

        // corrigir a pontuação guarda os votos; a resposta que saiu deixa a pessoa votar de novo; outra pergunta começa do zero
        String endereco = "/admin/ads/" + ad.getId();
        envia(post(endereco), livre("#d8141c", enquete.replace("quer?", "quer").replace("Pistache", "Café")));
        naTv("/tv/votes").andExpect(jsonPath("$['" + ad.getId() + "'].Limão").value(2));
        envia(post(endereco), livre("#d8141c", enquete.replace("Limão", "Uva")));
        mvc.perform(post(pagina).param("answer", "Uva").cookie(ana)).andExpect(jsonPath("$.mine").value("Uva")).andExpect(jsonPath("$.votes.Uva").value(1));
        envia(post(endereco), livre("#d8141c", enquete.replace("sabor", "doce")));
        mvc.perform(get(pagina + "/ballot").cookie(ana)).andExpect(jsonPath("$.mine").doesNotExist()).andExpect(jsonPath("$.votes.Limão").value(0));

        mvc.perform(post(pagina).param("answer", "Limão").cookie(ana)).andExpect(status().isOk());
        mvc.perform(post(endereco + "/votes/clear").with(donoDe(novaLoja()))).andExpect(status().isForbidden());
        mvc.perform(post(endereco + "/votes/clear").with(dono)).andExpect(status().isNoContent());
        mvc.perform(get(pagina + "/ballot").cookie(ana)).andExpect(jsonPath("$.mine").doesNotExist());
        jdbc.update("UPDATE ad SET ends_at = now() - interval '2 days' WHERE id = ?", ad.getId());
        mvc.perform(get(pagina + "/ballot")).andExpect(jsonPath("$.closed").value(true));
        mvc.perform(post(pagina).param("answer", "Limão")).andExpect(status().isBadRequest());
        adService.delete(ad.getId());
        mvc.perform(get(pagina + "/ballot")).andExpect(status().isGone());
        mvc.perform(get("/vote/qualquer")).andExpect(status().isOk()).andExpect(content().string(containsString("não existe mais")));

        recusa(livre("#d8141c", enquete.replace("Qual sabor você quer?", "")), "pergunta da enquete");
        recusa(livre("#d8141c", enquete.replace("Pistache", "")), "2 a 5 respostas");
        recusa(livre("#d8141c", enquete.replace("Pistache", "limão")), "duas respostas iguais");
        recusa(livre("#d8141c", enquete.replace("RESULTS", "OVER")), "Não consegui ler");
        recusa(livre("#d8141c", enquete, enquete), "uma enquete");
    }

    @Test
    void fotosERecadosComAprovacao() throws Exception {
        String mural = conteudo("\"what\":\"MURAL\",\"show\":[\"PHOTO\",\"TEXT\"],\"count\":3,\"enter\":\"SLIDE\",\"photoSeconds\":5,\"text\":\" Sua foto na TV \"");
        envia(post("/admin/ads"), livre("#ff8a00", mural)).andExpect(flash().attributeExists("success"));
        Ad ad = unico();
        adService.place(ad.getId(), tv.getId(), 10);
        String pagina = "/send/" + br.com.locci.adscreen.common.ShortId.of(ad.getId());
        String endereco = "/admin/ads/" + ad.getId();
        String envios = endereco + "/posts";
        String daTv = "$['" + ad.getId() + "']";
        String antes = naTv("/tv/playlist").andExpect(jsonPath("$.slides[0].feeds.mural.qr.path").value(QrCode.of("http://localhost" + pagina).path()))
                .andExpect(jsonPath("$.slides[0].feeds.mural.posts").doesNotExist()).andReturn().getResponse().getContentAsString();

        mvc.perform(get(pagina)).andExpect(status().isOk()).andExpect(content().string(containsString("Sua foto na TV")));
        mvc.perform(multipart(pagina).file(foto("photo")).param("text", " Parabéns,\n vó! ").param("name", "Ana")).andExpect(status().isNoContent());
        mvc.perform(post(pagina).param("text", "<b>Oi</b>").param("name", " ")).andExpect(status().isNoContent());
        mvc.perform(post(pagina).param("text", "  ").param("name", "Ana")).andExpect(status().isBadRequest());
        mvc.perform(post(pagina).param("text", "a".repeat(121))).andExpect(status().isBadRequest());
        mvc.perform(multipart(pagina).file(new MockMultipartFile("photo", "x.jpg", "image/jpeg", "<svg/>".getBytes()))).andExpect(status().isBadRequest());

        // nada aparece antes da aprovação
        naTv("/tv/posts").andExpect(jsonPath(daTv + ".length()").value(0));
        mvc.perform(get("/admin/ads").with(dono)).andExpect(content().string(containsString("2 envios para aprovar")));
        mvc.perform(get(endereco).with(dono)).andExpect(content().string(containsString("Aprovar fotos e recados (2)")));
        mvc.perform(get(envios).with(dono)).andExpect(content().string(containsString("Esperando você (2)")))
                .andExpect(content().string(containsString("Parabéns, vó!"))).andExpect(content().string(containsString("&lt;b&gt;Oi")));
        List<UUID> ids = jdbc.queryForList("SELECT id FROM mural_post WHERE ad_id = ? ORDER BY sent_at", UUID.class, ad.getId());
        String foto = envios + "/" + ids.getFirst();
        String fotoNaTv = "/tv/ads/" + ad.getId() + "/posts/" + ids.getFirst();
        naTv(fotoNaTv).andExpect(status().isNotFound());
        mvc.perform(get(foto).with(dono)).andExpect(status().isOk()).andExpect(content().contentType("image/png"));

        // só quem edita os anúncios da organização vê e aprova
        var outro = donoDe(novaLoja());
        mvc.perform(get(envios).with(outro)).andExpect(status().isForbidden());
        mvc.perform(get(foto).with(outro)).andExpect(status().isForbidden());
        mvc.perform(post(foto + "/approve").with(outro)).andExpect(status().isForbidden());
        mvc.perform(post(foto + "/remove").with(outro)).andExpect(status().isForbidden());
        mvc.perform(get(foto)).andExpect(status().is3xxRedirection());

        mvc.perform(post(foto + "/approve").with(dono)).andExpect(redirectedUrl(envios));
        naTv("/tv/posts").andExpect(jsonPath(daTv + ".length()").value(1)).andExpect(jsonPath(daTv + "[0].photo").value(fotoNaTv))
                .andExpect(jsonPath(daTv + "[0].text").value("Parabéns, vó!")).andExpect(jsonPath(daTv + "[0].name").value("Ana"));
        naTv(fotoNaTv).andExpect(status().isOk());
        mvc.perform(get(fotoNaTv)).andExpect(status().isNotFound()); // sem ser a TV
        assertEquals(antes, naTv("/tv/playlist").andReturn().getResponse().getContentAsString()); // a programação não recomeça

        // o anúncio passa a aceitar só recados: a foto some da TV e da página
        envia(post(endereco), livre("#ff8a00", mural.replace("\"PHOTO\",", "")));
        naTv("/tv/posts").andExpect(jsonPath(daTv + "[0].photo").isEmpty()).andExpect(jsonPath(daTv + "[0].text").value("Parabéns, vó!"));
        mvc.perform(multipart(pagina).file(foto("photo"))).andExpect(status().isBadRequest());

        mvc.perform(post(envios + "/" + ids.getLast() + "/remove").with(dono)).andExpect(redirectedUrl(envios));
        mvc.perform(post(foto + "/remove").with(dono)).andExpect(redirectedUrl(envios));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM mural_post WHERE ad_id = ?", Integer.class, ad.getId())); // recusar e tirar apagam
        jdbc.update("INSERT INTO mural_post (id, ad_id, message) SELECT gen_random_uuid(), ?, 'Oi' FROM generate_series(1, 100)", ad.getId());
        mvc.perform(post(pagina).param("text", "Oi")).andExpect(status().isBadRequest()).andExpect(content().string(containsString("Tente mais tarde")));

        jdbc.update("UPDATE ad SET ends_at = now() - interval '2 days' WHERE id = ?", ad.getId());
        mvc.perform(get(pagina)).andExpect(content().string(containsString("O envio já acabou")));
        mvc.perform(post(pagina).param("text", "Oi")).andExpect(status().isBadRequest());
        adService.delete(ad.getId());
        mvc.perform(post(pagina).param("text", "Oi")).andExpect(status().isGone());
        mvc.perform(get("/send/qualquer")).andExpect(status().isOk()).andExpect(content().string(containsString("não recebe mais")));

        recusa(livre("#ff8a00", mural.replace("Sua foto na TV", "")), "convite");
        recusa(livre("#ff8a00", mural.replace("\"PHOTO\",\"TEXT\"", "")), "Não consegui ler");
        recusa(livre("#ff8a00", mural, mural), "um mural");
    }

    @Test
    void qrCodeDeAnuncioAindaNaoSalvo() throws Exception {
        String novo = br.com.locci.adscreen.common.ShortId.of(new UUID(0, 0));
        for (String pagina : List.of("/send/", "/vote/")) {
            mvc.perform(get(pagina + novo)).andExpect(status().isOk()).andExpect(content().string(containsString("Falta salvar o anúncio")));
        }
        mvc.perform(post("/send/" + novo).param("text", "Oi")).andExpect(status().isGone());
    }

    @Test
    void avaliacoesDoGoogleSoParaQuemContratou() throws Exception {
        String avaliacoes = conteudo("\"what\":\"REVIEWS\",\"text\":\"loja-1|Padaria Boa\",\"show\":[\"abcdefgh12345678\"],\"count\":3,\"enter\":\"SLIDE\",\"photoSeconds\":8");
        recusa(livre("#ffd21a", avaliacoes), "serviço à parte");
        UUID loja = tv.getOrganization().getId();
        mvc.perform(get("/admin/places").param("q", "padaria").with(dono)).andExpect(status().isForbidden());
        establishmentService.changeServices(loja, false, false, true);
        try {
            envia(post("/admin/ads"), livre("#ffd21a", avaliacoes)).andExpect(flash().attributeExists("success"));
            Ad ad = unico();
            assertEquals(Map.of("loja-1", List.of("abcdefgh12345678")), ad.getArt().reviewed());
            adService.place(ad.getId(), tv.getId(), 10);
            naTv("/tv/reviews").andExpect(status().isOk()).andExpect(content().json("{}"));
            // sem a chave, ninguém consulta, e o motivo aparece
            mvc.perform(get("/admin/places").param("q", "padaria").with(dono)).andExpect(status().isServiceUnavailable())
                    .andExpect(content().string(containsString("ainda não estão ligadas")));
            mvc.perform(get("/admin/places/loja-1").with(dono)).andExpect(status().isServiceUnavailable());
            mvc.perform(get("/admin/ads/{id}", ad.getId()).with(dono)).andExpect(status().isOk())
                    .andExpect(content().string(containsString("data-google-reviews=\"" + loja + "\"")))
                    .andExpect(content().string(containsString("ainda não estão ligadas no AdScreen")));
            mvc.perform(get("/admin/ads").with(dono)).andExpect(content().string(containsString("Não passa na TV. As avaliações do Google ainda não estão ligadas")));
            adService.delete(ad.getId());
            recusa(livre("#ffd21a", avaliacoes.replace("loja-1|Padaria Boa", "|")), "Procure a loja");
        } finally {
            establishmentService.changeServices(loja, false, false, false);
        }
    }

    private String chave(String painel) throws Exception {
        String tela = mvc.perform(get(painel).with(dono)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return tela.replaceAll("(?s).*/tickets/([\\w-]{24})\".*", "$1");
    }

    @Test
    void transitoSoParaQuemContratou() throws Exception {
        String transito = conteudo("\"what\":\"TRAFFIC\",\"text\":\"Zona Sul| Copacabana\\n|\\nCentro|Praça Mauá\"");
        recusa(livre("#0a4fe0", transito), "serviço à parte");
        UUID loja = tv.getOrganization().getId();
        establishmentService.changeServices(loja, true, false, false);
        try {
            envia(post("/admin/ads"), livre("#0a4fe0", transito)).andExpect(flash().attributeExists("success"));
            Ad ad = unico();
            assertEquals("Zona Sul|Copacabana\nCentro|Praça Mauá", ad.getArt().pieces().getFirst().text());
            assertEquals(Set.of("Copacabana", "Praça Mauá"), ad.getArt().places());
            adService.place(ad.getId(), tv.getId(), 10);
            naTv("/tv/info").andExpect(jsonPath("$.roads").isEmpty()); // sem o endereço da TV
            mvc.perform(get("/admin/ads/{id}", ad.getId()).with(dono)).andExpect(status().isOk())
                    .andExpect(content().string(containsString("data-road-traffic=\"" + loja + "\"")))
                    .andExpect(content().string(containsString("O trânsito ainda não está ligado"))); // sem a chave
            mvc.perform(get("/admin/ads").with(dono)).andExpect(content().string(containsString("Não passa na TV. O trânsito ainda não está ligado")));
            adService.delete(ad.getId());
            recusa(livre("#0a4fe0", transito.replace("Praça Mauá", "")), "nome na TV");
            recusa(livre("#0a4fe0", transito.replace("Zona Sul| Copacabana\\n|\\nCentro|Praça Mauá", "")), "1 a 5 destinos");
        } finally {
            establishmentService.changeServices(loja, false, false, false);
        }
    }

    @Test
    void quadroComTelas() throws Exception {
        String aviso = "{\"background\":\"#D8141C\",\"seconds\":5,\"pieces\":[" + peca("\"kind\":\"PHOTO\",\"photo\":\"new-1\"") + ","
                + peca("\"kind\":\"BAND\",\"text\":\"Aviso\",\"color\":\"#ffffff\",\"ink\":\"#000000\",\"speed\":\"NORMAL\"") + "]}";
        String parabens = "{\"background\":\"#0a4fe0\",\"seconds\":12,\"pieces\":["
                + conteudo("\"what\":\"BIRTHDAYS\",\"enter\":\"FADE\",\"photoSeconds\":5") + "]}";
        String quadro = "\"kind\":\"BOARD\",\"enter\":\"SLIDE\",\"screens\":[" + aviso + "," + parabens + "]";
        envia(multipart("/admin/ads").file(foto("photos")).param("photoKeys", "new-1"), livre("#0a4fe0", peca(quadro)))
                .andExpect(flash().attributeExists("success"));
        Ad ad = unico();
        assertEquals(17, ad.getRoundSeconds());
        assertTrue(ad.isInternal()); // tem o nome de pessoas da empresa
        String id = ad.getArt().photos().iterator().next();
        adService.place(ad.getId(), tv.getId(), 10);
        String endereco = "/tv/ads/" + ad.getId() + "/photos/" + id;
        naTv("/tv/playlist").andExpect(jsonPath("$.slides[0].art.pieces[0].screens[0].pieces[0].photo").value(endereco))
                .andExpect(jsonPath("$.slides[0].art.pieces[0].screens[1].seconds").value(12))
                .andExpect(jsonPath("$.slides[0].feeds.agenda").exists());
        naTv(endereco).andExpect(status().isOk());

        // salvar de novo mantém a foto que já estava lá
        envia(post("/admin/ads/{id}", ad.getId()), livre("#0a4fe0", peca(quadro.replace("new-1", id)))).andExpect(flash().attributeExists("success"));
        naTv(endereco).andExpect(status().isOk());

        Screen deFora = screenService.assignOrganization(screenService.createPending("De fora", null).getId(), novaLoja().getId());
        assertThrows(IllegalArgumentException.class, () -> adService.place(ad.getId(), deFora.getId(), 10));
        adService.delete(ad.getId());

        recusa(livre("#0a4fe0", peca(quadro)), "não chegou");
        recusa(livre("#0a4fe0", peca(quadro.replace("\"seconds\":12", "\"seconds\":56"))), "até 60 segundos");
        recusa(livre("#0a4fe0", peca(quadro.replace("\"seconds\":12", "\"seconds\":2"))), "Não consegui ler");
        String dentro = "{\"background\":\"#0a4fe0\",\"seconds\":5,\"pieces\":[" + peca(quadro) + "]}";
        recusa(livre("#0a4fe0", peca("\"kind\":\"BOARD\",\"enter\":\"FADE\",\"screens\":[" + dentro + "]")), "Não consegui ler");
    }

    @Test
    void formatoLivreSaiDaTvNoPrazo() throws Exception {
        LocalDateTime agora = LocalDateTime.now(RIO).truncatedTo(ChronoUnit.MINUTES);
        Map<String, String> desenho = livre("#0a4fe0", peca("\"kind\":\"BOX\",\"color\":\"#ffffff\""));
        recusa(com(desenho, "endsAt", agora.minusDays(1).toString()), "quando o anúncio sai");
        envia(post("/admin/ads"), com(desenho, "endsAt", agora.plusMinutes(30).toString()))
                .andExpect(flash().attributeExists("success"));
        adService.place(unico().getId(), tv.getId(), 10);
        naTv("/tv/playlist").andExpect(jsonPath("$.slides.length()").value(1));
        // em Noronha já é uma hora mais tarde
        configura(Map.of("city", "Fernando de Noronha, PE"));
        naTv("/tv/playlist").andExpect(jsonPath("$.slides").isEmpty());
        envia(post("/admin/ads/" + unico().getId()), desenho).andExpect(flash().attributeExists("success"));
        assertNull(unico().getEndsAt());
        naTv("/tv/playlist").andExpect(jsonPath("$.slides.length()").value(1));
    }

    /** Só as partes que o sistema lê: o tipo, o índice com a duração e o codec, e o resto. */
    private static MockMultipartFile video(double segundos, String codec) {
        ByteBuffer mvhd = ByteBuffer.allocate(108).putInt(108).put("mvhd".getBytes()).position(20).putInt(1000).putInt((int) (segundos * 1000));
        ByteBuffer arquivo = ByteBuffer.allocate(16 + 5000 + 8 + 108 + 12)
                .putInt(16).put("ftypisom".getBytes()).position(16)
                .putInt(5000).put("mdat".getBytes()).position(5016)
                .putInt(128).put("moov".getBytes()).put(mvhd.array()).putInt(12).put(codec.getBytes());
        return new MockMultipartFile("video", "v.mp4", "video/mp4", arquivo.array());
    }

    @Test
    void videoPassaInteiroESaiAosPedacos() throws Exception {
        MockMultipartFile video = video(7.2, "avc1");
        envia(multipart("/admin/ads").file(video), Map.of("format", "IMAGE", "title", "Promoção"))
                .andExpect(flash().attributeExists("success"));
        Ad ad = unico();
        String endereco = "/ads/" + ad.getId() + "/video";
        naTv("/tv" + endereco).andExpect(status().isNotFound());
        adService.place(ad.getId(), tv.getId(), 10);
        naTv("/tv/playlist").andExpect(jsonPath("$.slides[0].video", containsString("/tv" + endereco + "?v=")))
                .andExpect(jsonPath("$.slides[0].seconds").value(14));
        naTv("/tv" + endereco).andExpect(status().isOk()).andExpect(content().contentType("video/mp4"))
                .andExpect(content().bytes(video.getBytes()));
        mvc.perform(get("/admin" + endereco).header("Range", "bytes=4-11").with(dono)).andExpect(status().isPartialContent())
                .andExpect(header().string("Content-Range", "bytes 4-11/" + video.getSize())).andExpect(content().string("ftypisom"));
        mvc.perform(get("/admin" + endereco).header("Range", "bytes=999999-").with(dono)).andExpect(status().isRequestedRangeNotSatisfiable());
        mvc.perform(get("/admin" + endereco).with(donoDe(novaLoja()))).andExpect(status().isForbidden());

        // salvar sem escolher outro mantém o vídeo, e uma imagem entra no lugar dele
        envia(post("/admin/ads/" + ad.getId()), Map.of("format", "IMAGE", "title", "Outro nome")).andExpect(flash().attributeExists("success"));
        assertEquals(ad.getVideoVersion(), unico().getVideoVersion());
        envia(multipart("/admin/ads/" + ad.getId()).file(foto("image")), Map.of("format", "IMAGE", "title", "Promoção"));
        assertNull(unico().getVideoVersion());
        naTv("/tv" + endereco).andExpect(status().isNotFound());
        envia(multipart("/admin/ads/" + ad.getId()).file(video), Map.of("format", "IMAGE", "title", "Promoção"));
        assertNull(unico().getImageVersion());
        envia(post("/admin/ads/" + ad.getId()), Map.of("format", "TEXT", "title", "Aberto"));
        naTv("/tv" + endereco).andExpect(status().isNotFound());
        naTv("/tv/playlist").andExpect(jsonPath("$.slides[0].seconds").value(10));
    }

    @Test
    void videoDentroDoFormatoLivre() throws Exception {
        String filme = peca("\"kind\":\"VIDEO\",\"round\":2,\"photo\":\"sobra\"");
        String texto = peca("\"kind\":\"TEXT\",\"text\":\"Happy hour\",\"size\":6,\"color\":\"#ffffff\"");
        String quadro = peca("\"kind\":\"BOARD\",\"enter\":\"FADE\",\"screens\":[{\"background\":\"#0a4fe0\",\"seconds\":5,\"pieces\":[" + filme + "]}]");
        recusa(livre("#0a4fe0", filme, texto), "O vídeo não chegou");
        recusa(livre("#0a4fe0", filme, filme), "pode ter um vídeo");
        recusa(livre("#0a4fe0", quadro), "Não consegui ler");

        envia(multipart("/admin/ads").file(video(12, "avc1")), livre("#0a4fe0", filme, texto)).andExpect(flash().attributeExists("success"));
        Ad ad = unico();
        String endereco = "/tv/ads/" + ad.getId() + "/video";
        adService.place(ad.getId(), tv.getId(), 10);
        naTv("/tv/playlist").andExpect(jsonPath("$.slides[0].video", containsString(endereco + "?v=")))
                .andExpect(jsonPath("$.slides[0].art.pieces[0].kind").value("VIDEO"))
                .andExpect(jsonPath("$.slides[0].art.pieces[0].photo").isEmpty())
                .andExpect(jsonPath("$.slides[0].seconds").value(12));
        naTv(endereco).andExpect(status().isOk());
        mvc.perform(get("/admin/ads/{id}", ad.getId()).with(dono)).andExpect(content().string(containsString("data-seconds=\"12\"")));

        // salvar sem escolher outro mantém o vídeo, e sem a peça ele é apagado
        envia(post("/admin/ads/{id}", ad.getId()), livre("#0a4fe0", texto, filme)).andExpect(flash().attributeExists("success"));
        assertEquals(ad.getVideoVersion(), unico().getVideoVersion());
        envia(multipart("/admin/ads/" + ad.getId()).file(video(5, "avc1")), livre("#0a4fe0", texto)).andExpect(flash().attributeExists("success"));
        assertNull(unico().getVideoVersion());
        naTv(endereco).andExpect(status().isNotFound());
    }

    @Test
    void videoQueATvNaoTocaERecusado() throws Exception {
        recusaVideo(video(7, "hvc1"), "MP4 (H.264)");
        recusaVideo(video(61, "avc1"), "até 60 segundos");
        recusaVideo(video(0, "avc1"), "MP4 (H.264)");
        recusaVideo(new MockMultipartFile("video", "v.mp4", "video/mp4", "isto não é um vídeo".getBytes()), "MP4 (H.264)");
        recusaVideo(new MockMultipartFile("video", "v.mp4", "video/mp4", new byte[40 * 1024 * 1024 + 1]), "até 40 MB");
    }

    @Test
    void semImagemFicaGuardadoEATvPula() throws Exception {
        envia(post("/admin/ads"), Map.of("format", "IMAGE", "title", "Vazio")).andExpect(flash().attributeExists("success"));
        adService.place(unico().getId(), tv.getId(), 10);
        naTv("/tv/playlist").andExpect(jsonPath("$.slides.length()").value(0));
        mvc.perform(get("/admin/ads").with(dono)).andExpect(content().string(containsString("Falta a imagem ou o vídeo.")));
    }

    private void recusaVideo(MockMultipartFile video, String motivo) throws Exception {
        envia(multipart("/admin/ads").file(video), Map.of("format", "IMAGE", "title", "Promoção"))
                .andExpect(flash().attribute("error", containsString(motivo)));
        assertTrue(adService.findByOrganization(loja.getId()).isEmpty());
    }

    private void recusa4Produtos() throws Exception {
        envia(post("/admin/ads"), Map.of("format", "SHOWCASE", "title", "Demais",
                "items[0].name", "A", "items[0].price", "1", "items[1].name", "B", "items[1].price", "1",
                "items[2].name", "C", "items[2].price", "1", "items[3].name", "D", "items[3].price", "1"))
                .andExpect(flash().attribute("error", containsString("até 3 produtos")));
    }

    @Test
    void mudarSoOPrecoDeUmProdutoTambemPedeAprovacaoDeNovo() throws Exception {
        Organization local = novaLoja();
        Screen tvDoLocal = screenService.assignOrganization(
                screenService.createPending("Vitrine", null).getId(), local.getId());
        screenService.configure(tvDoLocal.getId(), "Vitrine", true, Transition.FADE);
        Map<String, String> campos = Map.of("format", "TABLE", "title", "Feira",
                "items[0].name", "Tomate", "items[0].price", "7,49");
        envia(post("/admin/ads"), campos);
        AdPlacement pedido = adService.place(unico().getId(), tvDoLocal.getId(), 10);
        String visto = unico().getUpdatedAt().toString();

        envia(post("/admin/ads/" + unico().getId()), Map.of("format", "TABLE", "title", "Feira",
                "items[0].id", unico().getItems().getFirst().getId().toString(),
                "items[0].name", "Tomate", "items[0].price", "70,49"));
        mvc.perform(post("/admin/approvals/{id}", pedido.getId()).with(donoDe(local))
                .param("approve", "true").param("seen", visto));
        assertEquals(PlacementStatus.PENDING, adService.findPlacement(pedido.getId()).getStatus());
    }

    @Test
    void rodapeComHoraDiaETemperatura() throws Exception {
        naTv("/tv/info").andExpect(jsonPath("$.footer").isEmpty());
        mvc.perform(get("/tv/info")).andExpect(status().isGone());
        mvc.perform(get("/admin/cities").param("q", "sao paulo").with(dono))
                .andExpect(jsonPath("$[0]").value("São Paulo, SP"));

        configura(Map.of("footer", "INFO", "city", "Atlântida"))
                .andExpect(flash().attribute("error", containsString("Não achei essa cidade")));
        configura(Map.of("footer", "INFO", "city", "rio de janeiro,rj"))
                .andExpect(flash().attributeExists("success"));
        assertEquals("Rio de Janeiro, RJ", screenService.findById(tv.getId()).getCity());

        // a primeira resposta não espera pela consulta
        long fim = System.currentTimeMillis() + 10_000;
        while (!naTv("/tv/info").andReturn().getResponse().getContentAsString().contains("\"temperature\":27")) {
            assertTrue(System.currentTimeMillis() < fim, "a temperatura não chegou");
            Thread.sleep(50);
        }
        naTv("/tv/info").andExpect(jsonPath("$.footer.kind").value("INFO")).andExpect(jsonPath("$.icon").value("rain"))
                .andExpect(jsonPath("$.city").value("Rio de Janeiro"));
        assertEquals(2, consultas.get()); // o tempo de agora e a previsão
        naTv("/tv/info").andExpect(jsonPath("$.forecast.length()").value(4))
                .andExpect(jsonPath("$.forecast[0].high").value(24)).andExpect(jsonPath("$.forecast[0].low").value(16))
                .andExpect(jsonPath("$.forecast[0].icon").value("sun"));

        // fuso do Acre: duas horas a menos que o Rio
        long rio = relogio();
        configura(Map.of("footer", "INFO", "city", "Rio Branco, AC")).andExpect(flash().attributeExists("success"));
        assertEquals(2 * 3_600_000, rio - relogio(), 5_000);
    }

    private ResultActions configura(Map<String, String> campos) throws Exception {
        if (campos.containsKey("city")) { // a cidade é do cadastro da TV, e o resto, da aparência
            ResultActions cadastro = mvc.perform(post("/admin/screens/{id}", tv.getId()).with(dono).param("name", "Balcão")
                    .param("city", campos.get("city")));
            if (campos.size() == 1 || cadastro.andReturn().getFlashMap().containsKey("error")) return cadastro;
        }
        var pedido = post("/admin/screens/{id}/ads", tv.getId()).with(dono).param("transition", "FADE");
        campos.forEach(pedido::param);
        return mvc.perform(pedido);
    }

    @Test
    void ofertaRelampagoSaiDoArQuandoAcaba() throws Exception {
        LocalDateTime agora = LocalDateTime.now(RIO).truncatedTo(ChronoUnit.MINUTES);
        Map<String, String> oferta = Map.of("format", "FLASH", "title", "Bolo pela metade", "price", "4,95");
        recusa(oferta, "quando a oferta acaba");
        recusa(com(oferta, "endsAt", agora.minusDays(1).toString()), "quando a oferta acaba");
        recusa(com(com(oferta, "endsAt", agora.plusHours(3).toString()), "oldPrice", "4,95"), "maior que o da oferta");
        LocalDateTime fim = agora.plusMinutes(30);
        envia(post("/admin/ads"), com(com(oferta, "endsAt", fim.toString()), "oldPrice", "9,90"))
                .andExpect(flash().attributeExists("success"));
        adService.place(unico().getId(), tv.getId(), 10);
        naTv("/tv/playlist").andExpect(jsonPath("$.slides[0].oldPrice").value("9,90"))
                .andExpect(jsonPath("$.slides[0].endsAt").value(fim.toInstant(ZoneOffset.UTC).toEpochMilli()));
        mvc.perform(get("/admin/ads/" + unico().getId()).with(dono))
                .andExpect(content().string(containsString("value=\"" + fim.toString().substring(0, 16))));

        // em Noronha já é uma hora mais tarde, então lá ela acabou
        configura(Map.of("city", "Fernando de Noronha, PE"));
        naTv("/tv/playlist").andExpect(jsonPath("$.slides").isEmpty());
        // em outro formato, o prazo não fica para trás
        envia(post("/admin/ads/" + unico().getId()), Map.of("format", "TEXT", "title", "Bolo"));
        assertNull(unico().getEndsAt());
        naTv("/tv/playlist").andExpect(jsonPath("$.slides.length()").value(1));
    }

    private static Map<String, String> com(Map<String, String> campos, String nome, String valor) {
        Map<String, String> mais = new HashMap<>(campos);
        mais.put(nome, valor);
        return mais;
    }

    @Test
    void qrCodeAbreOEnderecoDigitado() throws Exception {
        recusa(Map.of("format", "QR", "title", "Peça"), "Escreva o endereço");
        recusa(Map.of("format", "QR", "title", "Peça", "link", "javascript://loja.com/x"), "não parece um site");
        recusa(Map.of("format", "QR", "title", "Peça", "link", "minha loja"), "não parece um site");
        envia(post("/admin/ads"), Map.of("format", "QR", "title", "Peça", "link", "www.sualoja.com.br/cardapio"))
                .andExpect(flash().attributeExists("success"));
        assertEquals("https://www.sualoja.com.br/cardapio", unico().getLink());
        assertEquals("https://www.sualoja.com.br/cardapio", leitura(QrCode.of(unico().getLink())));
        mvc.perform(get("/admin/qr").param("link", "sualoja.com.br").with(dono)).andExpect(jsonPath("$.size").isNumber());
        mvc.perform(get("/admin/qr").param("link", "sua").with(dono)).andExpect(status().isNoContent());
    }

    /** Desenha o path e lê com o leitor do ZXing, como o celular faria. */
    private static String leitura(QrCode qr) throws Exception {
        int lado = 8, margem = 4;
        int tamanho = (qr.size() + 2 * margem) * lado;
        BufferedImage imagem = new BufferedImage(tamanho, tamanho, BufferedImage.TYPE_INT_RGB);
        var g = imagem.createGraphics();
        g.setColor(java.awt.Color.WHITE);
        g.fillRect(0, 0, tamanho, tamanho);
        g.setColor(java.awt.Color.BLACK);
        var m = Pattern.compile("M(\\d+) (\\d+)h(\\d+)").matcher(qr.path());
        while (m.find()) {
            g.fillRect((Integer.parseInt(m.group(1)) + margem) * lado, (Integer.parseInt(m.group(2)) + margem) * lado,
                    Integer.parseInt(m.group(3)) * lado, lado);
        }
        return new MultiFormatReader().decode(new BinaryBitmap(new HybridBinarizer(
                new BufferedImageLuminanceSource(imagem)))).getText();
    }

    @Test
    void fotoComLegendaAvisoEHora() throws Exception {
        envia(post("/admin/ads"), Map.of("format", "NOTICE", "title", "Feriado", "eventDate", "2027-01-01"));
        adService.place(unico().getId(), tv.getId(), 10);
        naTv("/tv/playlist").andExpect(jsonPath("$.slides[0].day").value("1º"))
                .andExpect(jsonPath("$.slides[0].month").value("janeiro"));
        envia(post("/admin/ads/" + unico().getId()), Map.of("format", "CLOCK", "title", "Relógio"));
        naTv("/tv/playlist").andExpect(jsonPath("$.slides[0].format").value("CLOCK"))
                .andExpect(jsonPath("$.slides[0].day").isEmpty());
    }

    @Test
    void previaDeHoraSoMostraOTempoQueATvVaiMostrar() throws Exception {
        String falta = "Falta a cidade para a temperatura aparecer";
        mvc.perform(get("/admin/ads/new").with(dono)).andExpect(content().string(containsString(falta)))
                .andExpect(content().string(not(containsString("data-city"))));
        envia(post("/admin/ads"), Map.of("format", "CLOCK", "title", "Relógio"));
        adService.place(unico().getId(), tv.getId(), 10);
        mvc.perform(get("/admin/ads/{id}", unico().getId()).with(dono))
                .andExpect(content().string(containsString("/admin/screens/" + tv.getId() + "#city")));

        configura(Map.of("city", "Rio de Janeiro, RJ"));
        for (String url : new String[]{"/admin/ads/new", "/admin/ads/" + unico().getId(), "/admin/screens/" + tv.getId() + "/ads"}) {
            mvc.perform(get(url).with(dono)).andExpect(content().string(not(containsString(falta))))
                    .andExpect(content().string(containsString("data-city=\"Rio de Janeiro, RJ\"")));
        }
    }

    @Test
    void divisaoDaTelaEOutrosRodapes() throws Exception {
        naTv("/tv/playlist").andExpect(jsonPath("$.columns").value(1));
        configura(Map.of("layout", "DOUBLE", "footer", "NEXT")).andExpect(flash().attributeExists("success"));
        naTv("/tv/playlist").andExpect(jsonPath("$.columns").value(2));
        naTv("/tv/info").andExpect(jsonPath("$.column").isEmpty()).andExpect(jsonPath("$.footer.kind").value("NEXT"))
                .andExpect(jsonPath("$.version").isNotEmpty());

        configura(Map.of("layout", "COLUMN", "columnLink", "sualoja.com.br", "footer", "TICKER",
                "ticker", " Pão quentinho \r\n\r\nAceitamos Pix")).andExpect(flash().attributeExists("success"));
        naTv("/tv/info").andExpect(jsonPath("$.column.text").value("Aponte a câmera"))
                .andExpect(jsonPath("$.column.qr.path").isNotEmpty())
                .andExpect(jsonPath("$.footer.phrases.length()").value(2))
                .andExpect(jsonPath("$.footer.phrases[1]").value("Aceitamos Pix"));

        // com um campo errado, nada muda
        configura(Map.of("layout", "SINGLE", "footer", "TICKER")).andExpect(flash().attribute("error", containsString("uma frase")));
        configura(Map.of("layout", "SINGLE", "footer", "FORECAST")).andExpect(flash().attribute("error", containsString("cidade")));
        assertEquals(ScreenLayout.COLUMN, screenService.findById(tv.getId()).getLayout());

        configura(Map.of("footer", "STORE", "storeHours", "Até as 20h", "storeContact", "@loja"));
        naTv("/tv/info").andExpect(jsonPath("$.footer.store").value(loja.getName()))
                .andExpect(jsonPath("$.footer.contact").value("@loja"));
        mvc.perform(get("/admin/screens/" + tv.getId() + "/ads").with(dono)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Até as 20h")));
    }

    @Test
    void logoEPrevisaoNaColuna() throws Exception {
        String url = "/admin/screens/" + tv.getId();
        configura(Map.of("layout", "COLUMN", "columnLogo", "true")).andExpect(flash().attribute("error", containsString("logo")));
        // com outra divisão, a opção marcada sem arquivo não atrapalha
        configura(Map.of("layout", "SINGLE", "columnLogo", "true")).andExpect(flash().attributeExists("success"));
        naTv("/tv/logo").andExpect(status().isNotFound());

        MockMultipartFile falso = new MockMultipartFile("logo", "logo.png", "image/png", "oi".getBytes());
        mvc.perform(multipart(url + "/ads").file(falso).param("layout", "COLUMN").param("columnLogo", "true").with(dono))
                .andExpect(flash().attribute("error", containsString("JPG ou PNG")));
        mvc.perform(multipart(url + "/ads").file(foto("logo")).param("layout", "COLUMN").param("columnLogo", "true")
                .param("columnForecast", "true").with(dono)).andExpect(flash().attributeExists("success"));
        naTv("/tv/info").andExpect(jsonPath("$.column.logo").value(containsString("/tv/logo?v=")))
                .andExpect(jsonPath("$.column.forecast").value(true));
        naTv("/tv/logo").andExpect(status().isOk()).andExpect(content().contentType("image/png"));
        mvc.perform(get(url + "/logo").with(dono)).andExpect(status().isOk());
        mvc.perform(get(url + "/logo").with(user("outra@teste.example").roles("USER"))).andExpect(status().isForbidden());

        // salvar de novo sem arquivo mantém o logo, e desmarcar tira
        configura(Map.of("layout", "COLUMN", "columnLogo", "true"));
        naTv("/tv/info").andExpect(jsonPath("$.column.logo").isNotEmpty()).andExpect(jsonPath("$.column.forecast").value(false));
        configura(Map.of("layout", "COLUMN"));
        naTv("/tv/info").andExpect(jsonPath("$.column.logo").isEmpty());

        configura(Map.of("layout", "SINGLE", "footer", "NEWS")).andExpect(flash().attributeExists("success"));
        naTv("/tv/info").andExpect(jsonPath("$.footer.kind").value("NEWS"));
    }

    private long relogio() throws Exception {
        String json = naTv("/tv/info").andReturn().getResponse().getContentAsString();
        return Long.parseLong(json.replaceAll(".*\"clock\":(\\d+).*", "$1"));
    }
}
