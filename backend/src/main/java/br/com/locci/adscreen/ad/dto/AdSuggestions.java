package br.com.locci.adscreen.ad.dto;

import java.util.List;

/** @param message o que mostrar quando não há sugestões, como uma pergunta do agente */
public record AdSuggestions(List<AdSuggestion> suggestions, String message) {
    public static AdSuggestions only(String message) {
        return new AdSuggestions(List.of(), message);
    }
}
