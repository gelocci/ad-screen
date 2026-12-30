package br.com.locci.adscreen.feeds;

import br.com.locci.adscreen.ad.entity.Ad;
import br.com.locci.adscreen.ad.entity.AdArt;
import br.com.locci.adscreen.ad.entity.AdArt.What;
import br.com.locci.adscreen.agenda.AgendaService;
import br.com.locci.adscreen.common.ShortId;
import br.com.locci.adscreen.mural.MuralService;
import br.com.locci.adscreen.news.Edition;
import br.com.locci.adscreen.news.NewsService;
import br.com.locci.adscreen.poll.PollService;
import br.com.locci.adscreen.qr.QrCode;
import br.com.locci.adscreen.reviews.ReviewService;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
public class FeedService {

    /** Quantas manchetes de cada assunto vão para as prévias. */
    private static final int PREVIEWED = 2;
    private static final String PANEL = "/admin/ads";

    private final NewsService news;
    private final AgendaService agenda;
    private final MarketService market;
    private final ApiService apis;
    private final SayingService sayings;
    private final HistoryService history;
    private final LotteryService lottery;
    private final PollService polls;
    private final MuralService murals;
    private final ReviewService reviews;

    public FeedService(NewsService news, AgendaService agenda, MarketService market, ApiService apis,
                       SayingService sayings, HistoryService history, LotteryService lottery, PollService polls, MuralService murals, ReviewService reviews) {
        this.reviews = reviews;
        this.murals = murals;
        this.polls = polls;
        this.lottery = lottery;
        this.sayings = sayings;
        this.history = history;
        this.apis = apis;
        this.news = news;
        this.agenda = agenda;
        this.market = market;
    }

    /** Só o que o desenho usa. Nulo quando ele não tem nenhuma peça dessas. */
    public Feeds forTv(Ad ad, LocalDate today) {
        return of(ad, today, false);
    }

    public Feeds forPreview(Ad ad, LocalDate today) {
        return of(ad, today, true);
    }

    /** Tudo, para o editor. ad nulo é um anúncio novo. Sem o cliente escolhido, vem sem os aniversariantes. */
    public Feeds forEditor(Ad ad, UUID organizationId, LocalDate today) {
        AdArt art = ad == null ? null : ad.getArt();
        return new Feeds(topics(Set.of()), organizationId == null ? null : agenda.week(organizationId, today),
                Holidays.from(today), market.now(), qrs(art, true, today),
                art == null ? Map.of() : values(art.fromApis().map(AdArt.Piece::api), UnaryOperator.identity()),
                sayings.phrases(), sayings.trivia(), history.on(today), sayings.quiz(), lottery.latest(today),
                new Feeds.Poll(polls.qr(ad == null ? ShortId.UNSAVED : ad.getId()), art != null && art.poll().isPresent() ? polls.votes(ad) : null),
                new Feeds.Mural(murals.qr(ad == null ? ShortId.UNSAVED : ad.getId()), art != null && art.mural().isPresent() ? murals.onTv(ad, PANEL) : null), places(art));
    }

    private Feeds of(Ad ad, LocalDate today, boolean preview) {
        AdArt art = ad.getArt();
        Feeds feeds = new Feeds(preview && art.shows(What.NEWS) ? topics(art.topics()) : null,
                art.shows(What.BIRTHDAYS) ? agenda.week(ad.getOrganization().getId(), today) : null,
                art.shows(What.HOLIDAYS) ? Holidays.from(today) : null,
                preview && art.shows(What.MARKET) ? market.now() : null,
                art.shows(What.QR) || art.shows(What.HISTORY) ? qrs(art, art.shows(What.HISTORY), today) : null,
                preview && art.fromApis().findAny().isPresent() ? values(art.fromApis().map(AdArt.Piece::api), ApiAddress::alias) : null,
                art.shows(What.PHRASE) ? sayings.phrases() : null,
                art.shows(What.TRIVIA) ? sayings.trivia() : null,
                art.shows(What.HISTORY) ? history.on(today) : null,
                art.shows(What.QUIZ) ? sayings.quiz() : null,
                art.shows(What.LOTTERY) ? lottery.latest(today) : null,
                art.shows(What.POLL) ? new Feeds.Poll(polls.qr(ad.getId()), preview ? polls.votes(ad) : null) : null,
                art.shows(What.MURAL) ? new Feeds.Mural(murals.qr(ad.getId()), preview ? murals.onTv(ad, PANEL) : null) : null,
                preview && art.shows(What.REVIEWS) ? places(art) : null);
        return feeds.equals(new Feeds(null, null, null, null, null, null, null, null, null, null, null, null, null, null)) ? null : feeds;
    }

    /** Só o que já está na memória: abrir uma lista de anúncios não pode custar uma consulta. O editor busca o que faltar. */
    private Map<String, ReviewService.Place> places(AdArt art) {
        Map<String, ReviewService.Place> places = new HashMap<>();
        if (art != null) {
            art.reviewed().keySet().forEach(id -> reviews.peek(id).ifPresent(place -> places.put(id, place)));
        }
        return places;
    }

    private List<Edition.Topic> topics(Set<String> chosen) {
        return news.latest().map(Edition::topics).orElse(List.of()).stream()
                .filter(t -> chosen.isEmpty() || chosen.contains(t.id()))
                .map(t -> new Edition.Topic(t.id(), t.name(), t.qr(), t.headlines().stream().limit(PREVIEWED).toList())).toList();
    }

    /** O que o rodapé da TV mostra. As notícias, a bolsa e as APIs a TV recebe à parte. */
    public Feeds forFooter(List<String> show, UUID organizationId, LocalDate today) {
        return new Feeds(null, show.contains(What.BIRTHDAYS.name()) ? agenda.week(organizationId, today) : null,
                show.contains(What.HOLIDAYS.name()) ? Holidays.from(today) : null, null, null, null,
                show.contains(What.PHRASE.name()) ? ofDay(sayings.phrases(), today) : null,
                show.contains(What.TRIVIA.name()) ? ofDay(sayings.trivia(), today) : null,
                show.contains(What.HISTORY.name()) ? ofDay(history.on(today), today) : null, null, null, null, null, null);
    }

    /** Só a do dia, a mesma que o ad.js escolheria: o rodapé vai para a TV a toda hora. */
    private static List<Saying> ofDay(List<Saying> all, LocalDate today) {
        return all.isEmpty() ? all : List.of(all.get((int) (today.toEpochDay() % all.size())));
    }

    /** Os valores de agora de cada API. A mais apressada dita o ritmo. */
    public Map<String, Map<String, String>> values(Stream<AdArt.Api> used, UnaryOperator<String> name) {
        return used.collect(Collectors.toMap(AdArt.Api::address, AdArt.Api::every, Math::min)).entrySet().stream()
                .collect(Collectors.toMap(e -> name.apply(e.getKey()), e -> apis.now(e.getKey(), e.getValue())));
    }

    private static Map<String, QrCode> qrs(AdArt art, boolean history, LocalDate today) {
        Map<String, QrCode> qrs = new HashMap<>();
        if (art != null) {
            art.links().forEach(link -> qrs.put(link, QrCode.of(link)));
        }
        if (history) {
            qrs.put(What.HISTORY.name(), QrCode.of(HistoryService.page(today)));
        }
        return qrs;
    }
}
