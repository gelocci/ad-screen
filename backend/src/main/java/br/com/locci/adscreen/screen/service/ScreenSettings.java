package br.com.locci.adscreen.screen.service;

import br.com.locci.adscreen.screen.entity.ScreenFooter;
import br.com.locci.adscreen.screen.entity.ScreenLayout;
import br.com.locci.adscreen.screen.entity.Transition;

/** O formulário de aparência da TV, com os campos como foram digitados. */
public record ScreenSettings(Transition transition, ScreenLayout layout, String columnText, String columnLink,
                             ScreenFooter footer, String ticker, String storeHours, String storeContact) {
}
