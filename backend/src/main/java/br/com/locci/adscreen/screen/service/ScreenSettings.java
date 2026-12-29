package br.com.locci.adscreen.screen.service;

import br.com.locci.adscreen.screen.entity.ScreenFooter;
import br.com.locci.adscreen.screen.entity.ScreenLayout;
import br.com.locci.adscreen.screen.entity.Transition;

import java.util.List;

/** O formulário de aparência da TV, com os campos como foram digitados. logo: nulo quando não veio arquivo novo. */
public record ScreenSettings(Transition transition, ScreenLayout layout, String columnText, String columnLink,
                             boolean columnLogo, byte[] logo, boolean columnForecast,
                             ScreenFooter footer, String ticker, String storeHours, String storeContact, Strip strip) {

    /** A faixa livre. still: uma coisa de cada vez, parada, em vez de correndo. api em branco: o texto não usa nenhuma. */
    public record Strip(List<String> shows, String text, String api, int every, boolean still) {
    }
}
