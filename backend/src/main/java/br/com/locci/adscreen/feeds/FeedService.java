package br.com.locci.adscreen.feeds;

import br.com.locci.adscreen.ad.entity.AdArt;
import br.com.locci.adscreen.ad.entity.AdArt.What;
import br.com.locci.adscreen.agenda.AgendaService;
import br.com.locci.adscreen.news.Edition;
import br.com.locci.adscreen.news.NewsService;
import br.com.locci.adscreen.qr.QrCode;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class FeedService {

    /** Quantas manchetes de cada assunto vão para as prévias. */
    private static final int PREVIEWED = 2;

    private final NewsService news;
    private final AgendaService agenda;
    private final MarketService market;

    public FeedService(NewsService news, AgendaService agenda, MarketService market) {
        this.news = news;
        this.agenda = agenda;
        this.market = market;
    }

    /** Só o que o desenho usa. Nulo quando ele não tem nenhuma peça dessas. */
    public Feeds forTv(AdArt art, UUID organizationId, LocalDate today) {
        return of(art, organizationId, today, false);
    }

    public Feeds forPreview(AdArt art, UUID organizationId, LocalDate today) {
        return of(art, organizationId, today, true);
    }

    /** Tudo, para o editor. Sem o cliente escolhido, vem sem os aniversariantes. */
    public Feeds forEditor(AdArt art, UUID organizationId, LocalDate today) {
        return new Feeds(topics(Set.of()), organizationId == null ? null : agenda.week(organizationId, today),
                Holidays.from(today), market.now(), art == null ? Map.of() : qrs(art));
    }

    private Feeds of(AdArt art, UUID organizationId, LocalDate today, boolean preview) {
        Feeds feeds = new Feeds(preview && art.shows(What.NEWS) ? topics(art.topics()) : null,
                art.shows(What.BIRTHDAYS) ? agenda.week(organizationId, today) : null,
                art.shows(What.HOLIDAYS) ? Holidays.from(today) : null,
                preview && art.shows(What.MARKET) ? market.now() : null,
                art.shows(What.QR) ? qrs(art) : null);
        return feeds.equals(new Feeds(null, null, null, null, null)) ? null : feeds;
    }

    private List<Edition.Topic> topics(Set<String> chosen) {
        return news.latest().map(Edition::topics).orElse(List.of()).stream()
                .filter(t -> chosen.isEmpty() || chosen.contains(t.id()))
                .map(t -> new Edition.Topic(t.id(), t.name(), null, t.headlines().stream().limit(PREVIEWED).toList())).toList();
    }

    private static Map<String, QrCode> qrs(AdArt art) {
        return art.links().stream().collect(Collectors.toMap(Function.identity(), QrCode::of));
    }
}
