package br.com.locci.adscreen.ad.service;

import br.com.locci.adscreen.ad.entity.Ad;
import br.com.locci.adscreen.agenda.AgendaService;
import br.com.locci.adscreen.feeds.FeedService;
import br.com.locci.adscreen.news.Edition;
import br.com.locci.adscreen.news.NewsService;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Para as telas do painel, como em th:data-ad="${@adPreviews.json(ad)}". */
@Component
public class AdPreviews {

    private static final ZoneId BRASILIA = ZoneId.of("America/Sao_Paulo");

    private final JsonMapper mapper;
    private final NewsService newsService;
    private final AgendaService agendaService;
    private final FeedService feedService;

    public AdPreviews(JsonMapper mapper, NewsService newsService, AgendaService agendaService, FeedService feedService) {
        this.feedService = feedService;
        this.agendaService = agendaService;
        this.newsService = newsService;
        this.mapper = mapper;
    }

    /** "12,90", como a pessoa digita no formulário. */
    public String price(int cents) {
        return AdView.price(cents);
    }

    /** No horário de Brasília. Cada TV confere pela hora da própria cidade. */
    public boolean ended(Ad ad) {
        return ad.hasEnded(LocalDateTime.now(BRASILIA));
    }

    public String json(Ad ad) {
        if (ad == null) {
            return null;
        }
        AdView view = AdView.of(ad, "/admin/ads");
        UUID owner = ad.getOrganization().getId();
        return mapper.writeValueAsString(switch (ad.getFormat()) {
            case NEWS -> view.withNews(newsService.first(ad.getTopics()).orElse(null));
            case BIRTHDAYS -> view.withAgenda(agendaService.week(owner, LocalDate.now(BRASILIA)));
            case FREE -> view.withFeeds(feedService.forPreview(ad.getArt(), owner, LocalDate.now(BRASILIA)));
            default -> view;
        });
    }

    /** Para a prévia do formulário. Nulo sem o cliente escolhido. */
    public String week(UUID organizationId) {
        return organizationId == null ? null
                : mapper.writeValueAsString(agendaService.week(organizationId, LocalDate.now(BRASILIA)));
    }

    /** O que as peças que se atualizam mostram no editor. ad nulo é um anúncio novo. */
    public String feeds(Ad ad, UUID organizationId) {
        return mapper.writeValueAsString(feedService.forEditor(ad == null ? null : ad.getArt(), organizationId, LocalDate.now(BRASILIA)));
    }

    /** O desenho do formato livre, com o id de cada foto. */
    public String art(Ad ad) {
        return mapper.writeValueAsString(ad.getArt());
    }

    /** A primeira notícia do assunto, para a prévia do formulário. */
    public String news(Edition.Topic topic) {
        return mapper.writeValueAsString(NewsService.first(topic));
    }
}
