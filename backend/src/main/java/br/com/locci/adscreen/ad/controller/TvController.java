package br.com.locci.adscreen.ad.controller;

import br.com.locci.adscreen.ad.entity.Ad;
import br.com.locci.adscreen.ad.entity.AdArt;
import br.com.locci.adscreen.ad.entity.AdArt.What;
import br.com.locci.adscreen.ad.entity.AdPlacement;
import br.com.locci.adscreen.ad.service.AdService;
import br.com.locci.adscreen.ad.service.AdView;
import br.com.locci.adscreen.screen.entity.Screen;
import br.com.locci.adscreen.agenda.AgendaService;
import br.com.locci.adscreen.feeds.ApiAddress;
import br.com.locci.adscreen.feeds.FeedService;
import br.com.locci.adscreen.feeds.Feeds;
import br.com.locci.adscreen.feeds.MarketService;
import br.com.locci.adscreen.feeds.MarketService.Quote;
import br.com.locci.adscreen.feeds.RoadService;
import br.com.locci.adscreen.monitor.ScreenTest;
import br.com.locci.adscreen.news.Edition;
import br.com.locci.adscreen.news.NewsService;
import br.com.locci.adscreen.mural.MuralService;
import br.com.locci.adscreen.poll.PollService;
import br.com.locci.adscreen.reviews.ReviewService;
import br.com.locci.adscreen.qr.QrCode;
import br.com.locci.adscreen.screen.entity.ScreenFooter;
import br.com.locci.adscreen.screen.entity.ScreenLayout;
import br.com.locci.adscreen.screen.entity.ScreenMount;
import br.com.locci.adscreen.screen.entity.ScreenStatus;
import br.com.locci.adscreen.screen.entity.ScreenTerm;
import br.com.locci.adscreen.screen.entity.Transition;
import br.com.locci.adscreen.screen.entity.Wall;
import br.com.locci.adscreen.screen.entity.WallShape;
import br.com.locci.adscreen.screen.service.ScreenService;
import br.com.locci.adscreen.screen.service.WallService;
import br.com.locci.adscreen.tickets.TicketService;
import br.com.locci.adscreen.weather.Cities;
import br.com.locci.adscreen.weather.City;
import br.com.locci.adscreen.weather.Sun;
import br.com.locci.adscreen.weather.UvService;
import br.com.locci.adscreen.weather.WeatherService;
import br.com.locci.adscreen.weather.WeatherService.Weather;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import org.springframework.http.CacheControl;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/** O que roda na TV. Ela se identifica pelo cookie criado na ativação, sem login. */
@Controller
@RequestMapping("/tv")
public class TvController {

    private static final List<String> DAYS = List.of("Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom");

    private final ScreenService screenService;
    private final AdService adService;
    private final Cities cities;
    private final WeatherService weatherService;
    private final PlayerVersion version;
    private final WallService wallService;
    private final NewsService newsService;
    private final AgendaService agendaService;
    private final AdVideoResponse adVideo;
    private final ScreenTest screenTest;
    private final FeedService feedService;
    private final MarketService marketService;
    private final RoadService roadService;
    private final UvService uvService;
    private final TicketService ticketService;
    private final PollService pollService;
    private final MuralService muralService;
    private final ReviewService reviewService;

    public TvController(ScreenService screenService, AdService adService, Cities cities, WeatherService weatherService,
                        PlayerVersion version, WallService wallService, NewsService newsService,
                        AgendaService agendaService, AdVideoResponse adVideo,
                        FeedService feedService, MarketService marketService, ScreenTest screenTest, RoadService roadService, UvService uvService, TicketService ticketService, PollService pollService, MuralService muralService, ReviewService reviewService) {
        this.reviewService = reviewService;
        this.muralService = muralService;
        this.pollService = pollService;
        this.ticketService = ticketService;
        this.uvService = uvService;
        this.roadService = roadService;
        this.feedService = feedService;
        this.marketService = marketService;
        this.adVideo = adVideo;
        this.screenTest = screenTest;
        this.agendaService = agendaService;
        this.newsService = newsService;
        this.wallService = wallService;
        this.version = version;
        this.cities = cities;
        this.weatherService = weatherService;
        this.screenService = screenService;
        this.adService = adService;
    }

    /** O anúncio, quantos segundos ele fica e como ele entra: transition é nula quando a TV varia. */
    public record Slide(@JsonUnwrapped AdView ad, int seconds, String transition) {

        static Slide of(AdPlacement placement, AdView view) {
            Transition own = placement.getAd().getTransition();
            Transition transition = own != null ? own : placement.getScreen().getTransition();
            return new Slide(view, placement.getDurationSeconds(),
                    transition == null ? null : transition.getCssClass());
        }
    }

    /**
     * O que muda o tempo todo, fora da programação para ela não recomeçar.
     * version muda a cada versão do sistema, e a TV recarrega a página.
     * news é a versão das notícias: quando muda, a TV busca /tv/news. Nulo quando ainda não há nenhuma.
     * clock é a hora do local em milissegundos, para a TV ler como UTC: o relógio dela pode estar errado.
     * ends é quando o tempo pago acaba, na mesma conta do clock. Daí em diante a tela fica preta. Nulo quando não há prazo.
     * market: dólar, bolsa e os outros, para as peças do formato livre.
     * roads: o trânsito até os destinos dos anúncios desta TV. Nulo quando nenhum mostra, ou ainda não se sabe.
     * sky: o índice UV e o sol na cidade da TV. Nulo quando nenhum anúncio mostra, ou sem a cidade.
     */
    public record Info(String version, long clock, String city, Integer temperature, String icon, List<Forecast> forecast,
                       Column column, Footer footer, String news, Hours hours, Long ends, List<Quote> market, Roads roads, Sky sky) {
    }

    /** uv: o índice de cada hora do dia de hoje. Nulo quando nenhum anúncio mostra, ou ainda não se sabe. */
    public record Sky(List<Integer> uv, Sun sun) {
    }

    /** O tempo até cada lugar, e a hora local da consulta mais antiga, como "17:30". */
    public record Roads(String at, Map<String, RoadService.Trip> trips) {
    }

    /** Em minutos do dia, na hora do local. Fora deles a tela fica preta. */
    public record Hours(int opens, int closes) {

        static Hours of(Screen screen) {
            return screen.getOpensAt() == null ? null : new Hours(screen.getOpensAt().toSecondOfDay() / 60,
                    screen.getClosesAt().toSecondOfDay() / 60);
        }
    }

    /** O que a TV mostra quando a pessoa quer saber qual é qual, e por quantos milissegundos ainda. */
    public record Identity(int number, String name, String place, String city, long left) {
    }

    public record Forecast(String day, int high, int low, String icon) {
    }

    /** Nulo quando a tela não tem coluna. Texto, QR code e logo são opcionais. forecast: mostra os próximos dias. */
    public record Column(String text, QrCode qr, String logo, boolean forecast) {
    }

    /** Nulo quando a tela não tem rodapé. */
    public record Footer(ScreenFooter kind, List<String> phrases, String store, String hours, String contact, Strip strip) {
    }

    /** A faixa livre. feeds: os feriados e os aniversariantes, quando ela mostra. */
    public record Strip(List<String> show, String text, AdArt.Api api, boolean still, Feeds feeds) {
    }

    /** O lugar desta TV no painel. number só vem enquanto ele está sendo montado. */
    public record WallTile(Integer number, WallShape shape, int columns, int rows, int position, int gap,
                           boolean turnedLeft, String text, QrCode qr) {

        static WallTile of(Screen screen) {
            Wall w = screen.getWall();
            return w == null ? null : new WallTile(w.isReady() ? null : screen.getWallNumber(), w.getShape(),
                    w.getShape().getColumns(), w.getShape().getRows(), screen.getWallPosition(), w.getGap(),
                    w.isTurnedLeft(), w.getInfoText(), w.getInfoLink() == null ? null : QrCode.of(w.getInfoLink()));
        }
    }

    /**
     * columns: quantos anúncios aparecem juntos. wall: nulo quando a TV passa sozinha.
     * mount: como ela está na parede. O painel gira a imagem por conta própria.
     */
    public record Playlist(int columns, WallTile wall, ScreenMount mount, List<Slide> slides) {
    }

    @GetMapping
    public String player(@CookieValue(name = "screenId", required = false) String screenId, Model model) {
        Optional<Screen> screen = pairedScreen(screenId);
        if (screen.isEmpty()) {
            return "redirect:/activate";
        }
        model.addAttribute("screenName", screen.get().getName());
        return "tv/player";
    }

    @GetMapping("/playlist")
    @ResponseBody
    public ResponseEntity<Playlist> playlist(@CookieValue(name = "screenId", required = false) String screenId) {
        return pairedScreen(screenId)
                .map(s -> ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(playlist(s)))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.GONE).build());
    }

    @GetMapping("/info")
    @ResponseBody
    public ResponseEntity<Info> info(@CookieValue(name = "screenId", required = false) String screenId) {
        return pairedScreen(screenId)
                .map(s -> ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(info(s)))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.GONE).build());
    }

    @GetMapping("/news")
    @ResponseBody
    public ResponseEntity<Edition> news(@CookieValue(name = "screenId", required = false) String screenId) {
        return pairedScreen(screenId).flatMap(s -> newsService.latest())
                .map(e -> ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(e))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /** Os valores das APIs que os anúncios e o rodapé desta TV usam. Só os campos que os textos mostram. */
    @GetMapping("/values")
    @ResponseBody
    public ResponseEntity<Map<String, Map<String, String>>> values(@CookieValue(name = "screenId", required = false) String screenId) {
        return pairedScreen(screenId)
                .map(s -> ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(values(s)))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.GONE).build());
    }

    private Map<String, Map<String, String>> values(Screen own) {
        Screen screen = wallService.leadOf(own);
        List<AdArt.Api> used = new ArrayList<>();
        StringBuilder texts = new StringBuilder();
        if (screen.getStatus() == ScreenStatus.ACTIVE) {
            adService.playlist(screen.getId()).stream().map(p -> p.getAd().getArt()).filter(Objects::nonNull)
                    .flatMap(AdArt::fromApis).forEach(p -> {
                        used.add(p.api());
                        texts.append(p.text());
                    });
        }
        if (own.getWall() == null && screen.getFooter() == ScreenFooter.FREE && screen.getStripApi() != null) {
            used.add(screen.getStripApi());
            texts.append(screen.getStripText());
        }
        Map<String, Map<String, String>> all = new HashMap<>();
        feedService.values(used.stream(), ApiAddress::alias).forEach((name, fields) -> all.put(name, fields.entrySet().stream()
                .filter(f -> isShown(f.getKey(), texts)).collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue))));
        return all;
    }

    /** O ranking pede a lista inteira: {equipe.*.nome} mostra equipe.0.nome, equipe.1.nome e assim por diante. */
    private static boolean isShown(String field, CharSequence texts) {
        String all = texts.toString();
        String[] path = field.split("\\.", -1);
        return all.contains("{" + field + "}") || IntStream.range(0, path.length).filter(i -> path[i].matches("\\d+")).anyMatch(i -> {
            String[] any = path.clone();
            any[i] = "*";
            return all.contains("{" + String.join(".", any) + "}");
        });
    }

    /** Os votos das enquetes desta TV, pelo id do anúncio. Só as TVs com alguma perguntam, a cada 5 segundos. */
    @GetMapping("/votes")
    @ResponseBody
    public ResponseEntity<Map<UUID, Map<String, Integer>>> votes(@CookieValue(name = "screenId", required = false) String screenId) {
        return pairedScreen(screenId).map(wallService::leadOf)
                .map(s -> ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(s.getStatus() != ScreenStatus.ACTIVE ? Map.<UUID, Map<String, Integer>>of()
                        : adService.playlist(s.getId()).stream().map(AdPlacement::getAd).filter(ad -> ad.getArt() != null && ad.getArt().poll().isPresent())
                        .collect(Collectors.toMap(Ad::getId, pollService::votes, (a, b) -> a))))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.GONE).build());
    }

    /** As fotos e os recados aprovados, pelo id do anúncio. Só as TVs com esse conteúdo perguntam, a cada 10 segundos. */
    @GetMapping("/posts")
    @ResponseBody
    public ResponseEntity<Map<UUID, List<MuralService.Post>>> posts(@CookieValue(name = "screenId", required = false) String screenId) {
        return pairedScreen(screenId).map(wallService::leadOf)
                .map(s -> ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(s.getStatus() != ScreenStatus.ACTIVE ? Map.<UUID, List<MuralService.Post>>of()
                        : adService.playlist(s.getId()).stream().map(AdPlacement::getAd).filter(ad -> ad.getArt() != null && ad.getArt().mural().isPresent())
                        .collect(Collectors.toMap(Ad::getId, ad -> muralService.onTv(ad, "/tv/ads"), (a, b) -> a))))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.GONE).build());
    }

    /** As lojas das avaliações do Google, só com as que podem passar. As TVs com esse conteúdo perguntam a cada minuto. */
    @GetMapping("/reviews")
    @ResponseBody
    public ResponseEntity<Map<String, ReviewService.Place>> reviews(@CookieValue(name = "screenId", required = false) String screenId) {
        return pairedScreen(screenId).map(wallService::leadOf)
                .map(s -> ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(reviews(s)))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.GONE).build());
    }

    /** Fora do horário a tela está preta, e a consulta é paga. */
    private Map<String, ReviewService.Place> reviews(Screen screen) {
        ZonedDateTime now = now(screen);
        Map<String, ReviewService.Place> places = new HashMap<>();
        if (screen.getStatus() != ScreenStatus.ACTIVE || !isOpen(Hours.of(screen), now) || screenService.isExpired(screen.getId())) {
            return places;
        }
        Map<String, List<String>> wanted = new HashMap<>();
        adService.playlist(screen.getId()).stream().map(AdPlacement::getAd)
                .filter(ad -> ad.getArt() != null && ad.getOrganization().isGoogleReviews() && !ad.hasEnded(now.toLocalDateTime()))
                .forEach(ad -> ad.getArt().reviewed().forEach((id, ids) -> wanted.computeIfAbsent(id, i -> new ArrayList<>()).addAll(ids)));
        wanted.forEach((id, ids) -> reviewService.forTv(id).ifPresent(place -> places.put(id, place.only(ids))));
        return places;
    }

    /** As senhas chamadas pelo celular. Só as TVs com esse anúncio perguntam, a cada 2 segundos. */
    @GetMapping("/calls")
    @ResponseBody
    public ResponseEntity<List<TicketService.Board>> calls(@CookieValue(name = "screenId", required = false) String screenId) {
        return pairedScreen(screenId).map(wallService::leadOf)
                .map(s -> ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(s.getStatus() != ScreenStatus.ACTIVE ? List.<TicketService.Board>of()
                        : ticketService.boards(adService.playlist(s.getId()).stream().map(AdPlacement::getAd)
                        .filter(ad -> ad.getArt() != null && ad.getArt().desks().isPresent()).map(Ad::getId).toList())))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.GONE).build());
    }

    /**
     * Fora do /info porque a pessoa está olhando para a TV e não quer esperar. Sem nada para mostrar, 204.
     * X-AdScreen-Test pede para a TV dar um sinal agora: alguém clicou em Testar.
     */
    @GetMapping("/identity")
    @ResponseBody
    public ResponseEntity<Identity> identity(@CookieValue(name = "screenId", required = false) String screenId,
                                             HttpServletResponse response) {
        Optional<Screen> screen = pairedScreen(screenId);
        if (screen.filter(s -> screenTest.isWaiting(s.getId())).isPresent()) {
            response.setHeader("X-AdScreen-Test", "1");
        }
        return screen.filter(s -> s.getIdentifyUntil() != null && !screenService.isExpired(s.getId())).map(s -> new Identity(s.getNumber(),
                        s.getName(), s.getPlace(), s.getCity(), Duration.between(Instant.now(), s.getIdentifyUntil()).toMillis()))
                .filter(i -> i.left() > 0)
                .map(i -> ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(i))
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    /** Só a hora, para as TVs do painel acertarem o compasso com mais precisão que o /info. */
    @GetMapping("/time")
    @ResponseBody
    public ResponseEntity<Long> time(@CookieValue(name = "screenId", required = false) String screenId) {
        return pairedScreen(screenId)
                .map(s -> ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(clock(now(wallService.leadOf(s)))))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.GONE).build());
    }

    private Playlist playlist(Screen own) {
        Screen screen = wallService.leadOf(own);
        return new Playlist(screen.getLayout() == ScreenLayout.DOUBLE ? 2 : 1,
                WallTile.of(own), own.getMount(), slides(screen));
    }

    private static long clock(ZonedDateTime now) {
        return now.toInstant().toEpochMilli() + now.getOffset().getTotalSeconds() * 1000L;
    }

    /** No painel, as TVs usam a cidade da que manda na programação, e não têm coluna nem rodapé. */
    private Info info(Screen own) {
        Screen screen = wallService.leadOf(own);
        boolean alone = own.getWall() == null;
        City city = cities.find(screen.getCity()).orElse(null);
        ZonedDateTime now = now(screen);
        Weather weather = city == null ? null : weatherService.now(city).orElse(null);
        return new Info(version.get(), clock(now), city == null ? null : city.name(),
                weather == null ? null : weather.temperature(), weather == null ? null : weather.icon(),
                weather == null ? List.of() : forecast(weather, now.toLocalDate()),
                alone ? column(screen) : null, alone ? footer(screen, now.toLocalDate()) : null,
                newsService.latest().map(Edition::version).orElse(null), Hours.of(screen),
                ends(own, now.getZone()), marketService.now(), roads(screen, now), city == null ? null : sky(screen, city, now));
    }

    private Sky sky(Screen screen, City city, ZonedDateTime now) {
        List<AdArt> arts = screen.getStatus() != ScreenStatus.ACTIVE ? List.of() : adService.playlist(screen.getId()).stream()
                .map(AdPlacement::getAd).filter(ad -> ad.getArt() != null && !ad.hasEnded(now.toLocalDateTime())).map(Ad::getArt).toList();
        boolean uv = arts.stream().anyMatch(a -> a.shows(What.UV));
        return !uv && arts.stream().noneMatch(a -> a.shows(What.SUN)) ? null
                : new Sky(uv && isOpen(Hours.of(screen), now) ? uvService.today(city, now).orElse(null) : null, Sun.of(city, now.toLocalDate()));
    }

    /** Fora do horário a tela está preta, e a consulta é paga. */
    private Roads roads(Screen screen, ZonedDateTime now) {
        if (screen.getAddress() == null || screen.getStatus() != ScreenStatus.ACTIVE || !isOpen(Hours.of(screen), now)
                || screenService.isExpired(screen.getId())) {
            return null;
        }
        Set<String> places = adService.playlist(screen.getId()).stream().map(AdPlacement::getAd)
                .filter(ad -> ad.getArt() != null && ad.getOrganization().isRoadTraffic() && !ad.hasEnded(now.toLocalDateTime()))
                .flatMap(ad -> ad.getArt().places().stream()).collect(Collectors.toSet());
        Map<String, RoadService.Trip> trips = places.isEmpty() ? Map.of() : roadService.from(screen.getDeparture(), places);
        return trips.values().stream().map(RoadService.Trip::at).min(Comparator.naturalOrder())
                .map(at -> new Roads(at.atZone(now.getZone()).format(DateTimeFormatter.ofPattern("HH:mm")), trips)).orElse(null);
    }

    private static boolean isOpen(Hours hours, ZonedDateTime now) {
        int minute = now.toLocalTime().toSecondOfDay() / 60;
        return hours == null || hours.opens() == hours.closes()
                || (hours.opens() < hours.closes() ? minute >= hours.opens() && minute < hours.closes()
                : minute >= hours.opens() || minute < hours.closes());
    }

    private Long ends(Screen own, ZoneId zone) {
        LocalDate until = screenService.paidUntil(own.getId());
        return until == null ? null : clock(until.plusDays(1).atStartOfDay(ScreenTerm.BRASILIA).withZoneSameInstant(zone));
    }

    private static List<Forecast> forecast(Weather weather, LocalDate today) {
        return weather.days().stream().filter(d -> d.date().isAfter(today)).limit(4)
                .map(d -> new Forecast(DAYS.get(d.date().getDayOfWeek().getValue() - 1), d.high(), d.low(), d.icon()))
                .toList();
    }

    private static Column column(Screen screen) {
        UUID logo = screen.isColumnLogo() ? screen.getOrganization().getLogoVersion() : null;
        return screen.getLayout() != ScreenLayout.COLUMN ? null : new Column(screen.getColumnText(),
                screen.getColumnLink() == null ? null : QrCode.of(screen.getColumnLink()),
                logo == null ? null : "/tv/logo?v=" + logo, screen.isColumnForecast());
    }

    private Footer footer(Screen screen, LocalDate today) {
        return screen.getFooter() == ScreenFooter.NONE ? null : new Footer(screen.getFooter(),
                screen.getTicker() == null ? List.of() : screen.getTicker().lines().toList(),
                screen.getOrganization().getName(), screen.getStoreHours(), screen.getStoreContact(),
                screen.getFooter() == ScreenFooter.FREE ? strip(screen, today) : null);
    }

    private Strip strip(Screen screen, LocalDate today) {
        AdArt.Api api = screen.getStripApi();
        return new Strip(screen.getStripShows(), screen.getStripText(),
                api == null ? null : new AdArt.Api(ApiAddress.alias(api.address()), api.every()), screen.isStripStill(),
                feedService.forFooter(screen.getStripShows(), screen.getOrganization().getId(), today));
    }

    private ZonedDateTime now(Screen screen) {
        return ZonedDateTime.now(cities.find(screen.getCity()).map(City::zone).orElse(ZoneId.of("America/Sao_Paulo")));
    }

    @GetMapping("/logo")
    public ResponseEntity<byte[]> logo(@CookieValue(name = "screenId", required = false) String screenId) {
        return AdImageResponse.ofLogo(pairedScreen(screenId).flatMap(s -> screenService.findLogo(s.getId())));
    }

    @GetMapping("/ads/{adId}/image")
    public ResponseEntity<byte[]> image(@PathVariable UUID adId,
                                        @CookieValue(name = "screenId", required = false) String screenId) {
        return isOnScreen(adId, screenId) ? AdImageResponse.of(adService.findImage(adId)) : ResponseEntity.notFound().build();
    }

    @GetMapping("/ads/{adId}/video")
    public void video(@PathVariable UUID adId, @CookieValue(name = "screenId", required = false) String screenId,
                      @RequestHeader(name = "Range", required = false) String range, HttpServletResponse response) throws IOException {
        if (!isOnScreen(adId, screenId)) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        adVideo.write(adId, range, response);
    }

    @GetMapping("/ads/{adId}/items/{itemId}/image")
    public ResponseEntity<byte[]> itemImage(@PathVariable UUID adId, @PathVariable UUID itemId,
                                            @CookieValue(name = "screenId", required = false) String screenId) {
        return isOnScreen(adId, screenId)
                ? AdImageResponse.ofItem(adService.findItemImage(adId, itemId)) : ResponseEntity.notFound().build();
    }

    @GetMapping("/ads/{adId}/photos/{photoId}")
    public ResponseEntity<byte[]> artPhoto(@PathVariable UUID adId, @PathVariable UUID photoId,
                                           @CookieValue(name = "screenId", required = false) String screenId) {
        return isOnScreen(adId, screenId)
                ? AdImageResponse.ofArt(adService.findArtPhoto(adId, photoId)) : ResponseEntity.notFound().build();
    }

    @GetMapping("/ads/{adId}/posts/{postId}")
    public ResponseEntity<byte[]> postPhoto(@PathVariable UUID adId, @PathVariable UUID postId,
                                            @CookieValue(name = "screenId", required = false) String screenId) {
        return isOnScreen(adId, screenId) ? muralService.photo(adId, postId, true) : ResponseEntity.notFound().build();
    }

    private boolean isOnScreen(UUID adId, String screenId) {
        return pairedScreen(screenId)
                .map(s -> adService.playlist(wallService.leadOf(s).getId()).stream().anyMatch(p -> p.getAd().getId().equals(adId)))
                .orElse(false);
    }

    private List<Slide> slides(Screen screen) {
        if (screen.getStatus() != ScreenStatus.ACTIVE) {
            return List.of();
        }
        LocalDateTime now = now(screen).toLocalDateTime();
        return adService.playlist(screen.getId()).stream()
                .filter(p -> !p.getAd().getFormat().isPremium() || p.getAd().getOrganization().isPremiumAds())
                .filter(p -> !p.getAd().isMissingImage())
                // no painel a oferta encerrada continua na lista, e cada TV a pula: tirar daqui mudaria o compasso
                .filter(p -> screen.getWall() != null || !p.getAd().hasEnded(now)).map(p -> Slide.of(p, view(p.getAd(), now.toLocalDate()))).toList();
    }

    /** Os aniversariantes e os feriados mudam com o dia: vão na programação, que a TV pergunta a toda hora. */
    private AdView view(Ad ad, LocalDate today) {
        AdView view = AdView.of(ad, "/tv/ads");
        return switch (ad.getFormat()) {
            case BIRTHDAYS -> view.withAgenda(agendaService.week(ad.getOrganization().getId(), today));
            case FREE -> view.withFeeds(feedService.forTv(ad, today));
            default -> view;
        };
    }

    private Optional<Screen> pairedScreen(String cookie) {
        if (cookie == null) {
            return Optional.empty();
        }
        try {
            Screen screen = screenService.findById(UUID.fromString(cookie));
            return screen.getOrganization() != null ? Optional.of(screen) : Optional.empty();
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
