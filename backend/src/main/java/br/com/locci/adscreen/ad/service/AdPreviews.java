package br.com.locci.adscreen.ad.service;

import br.com.locci.adscreen.ad.entity.Ad;
import br.com.locci.adscreen.ad.entity.AdFormat;
import br.com.locci.adscreen.news.Edition;
import br.com.locci.adscreen.news.NewsService;
import java.time.LocalDateTime;
import java.time.ZoneId;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Para as telas do painel, como em th:data-ad="${@adPreviews.json(ad)}". */
@Component
public class AdPreviews {

    private final JsonMapper mapper;
    private final NewsService newsService;

    public AdPreviews(JsonMapper mapper, NewsService newsService) {
        this.newsService = newsService;
        this.mapper = mapper;
    }

    /** "12,90", como a pessoa digita no formulário. */
    public String price(int cents) {
        return AdView.price(cents);
    }

    /** No horário de Brasília. Cada TV confere pela hora da própria cidade. */
    public boolean ended(Ad ad) {
        return ad.hasEnded(LocalDateTime.now(ZoneId.of("America/Sao_Paulo")));
    }

    public String json(Ad ad) {
        if (ad == null) {
            return null;
        }
        AdView view = AdView.of(ad, "/admin/ads");
        return mapper.writeValueAsString(ad.getFormat() == AdFormat.NEWS
                ? view.withNews(newsService.first(ad.getTopics()).orElse(null)) : view);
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
