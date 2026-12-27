package br.com.locci.adscreen.ad.service;

import br.com.locci.adscreen.ad.entity.Ad;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Para as telas do painel, como em th:data-ad="${@adPreviews.json(ad)}". */
@Component
public class AdPreviews {

    private final JsonMapper mapper;

    public AdPreviews(JsonMapper mapper) {
        this.mapper = mapper;
    }

    /** "12,90", como a pessoa digita no formulário. */
    public String price(int cents) {
        return AdView.price(cents);
    }

    public String json(Ad ad) {
        return ad == null ? null : mapper.writeValueAsString(AdView.of(ad, "/admin/ads"));
    }
}
