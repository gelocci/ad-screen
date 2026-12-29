package br.com.locci.adscreen.ad.entity;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

@Converter
public class AdArtConverter implements AttributeConverter<AdArt, String> {

    private static final JsonMapper MAPPER = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES).build();

    @Override
    public String convertToDatabaseColumn(AdArt art) {
        return art == null ? null : MAPPER.writeValueAsString(art);
    }

    @Override
    public AdArt convertToEntityAttribute(String json) {
        return json == null ? null : MAPPER.readValue(json, AdArt.class);
    }

    /** O que veio do navegador, ainda sem conferir. */
    public static AdArt read(String json) {
        try {
            AdArt art = json == null || json.length() > 300_000 ? null : MAPPER.readValue(json, AdArt.class);
            if (art != null) {
                return art;
            }
        } catch (JacksonException e) {
            // cai no erro abaixo
        }
        throw new IllegalArgumentException("Não consegui ler o desenho do anúncio. Tente de novo.");
    }
}
