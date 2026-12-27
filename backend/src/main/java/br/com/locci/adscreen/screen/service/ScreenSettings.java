package br.com.locci.adscreen.screen.service;

import br.com.locci.adscreen.screen.entity.ScreenFooter;
import br.com.locci.adscreen.screen.entity.ScreenLayout;
import br.com.locci.adscreen.screen.entity.Transition;

/** O formulário "Sobre esta TV", com os campos como foram digitados. */
public record ScreenSettings(String name, boolean acceptsThirdParty, Transition transition, String city,
                             ScreenLayout layout, String columnText, String columnLink,
                             ScreenFooter footer, String ticker, String storeHours, String storeContact) {
}
