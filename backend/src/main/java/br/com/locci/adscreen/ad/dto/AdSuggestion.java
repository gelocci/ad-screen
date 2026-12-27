package br.com.locci.adscreen.ad.dto;

import br.com.locci.adscreen.ad.entity.AdColor;

/** Um anúncio proposto pelo agente. Só vira anúncio quando a pessoa escolhe e salva. */
public record AdSuggestion(String title, String subtitle, String badge, AdColor color) {
}
