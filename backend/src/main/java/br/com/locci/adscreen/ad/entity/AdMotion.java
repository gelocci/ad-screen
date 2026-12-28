package br.com.locci.adscreen.ad.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

/**
 * O que se mexe no anúncio animado. ad.js desenha cada efeito.
 * title e badge: como a palavra e o selo entram na tela.
 * cutout: a foto não tem fundo, e o produto fica solto. As outras ganham uma moldura.
 */
@Embeddable
public record AdMotion(
        @Enumerated(EnumType.STRING) @Column(name = "motion_effect", length = 20) Effect effect,
        @Enumerated(EnumType.STRING) @Column(name = "motion_title", length = 20) TitleEntrance title,
        @Enumerated(EnumType.STRING) @Column(name = "motion_badge", length = 20) BadgeEntrance badge,
        @Column(name = "motion_cutout") Boolean cutout) {

    public enum Effect {
        PRICE("Preço gigante"), RAIN("Produto caindo"), LETTER("Foto dentro da letra"), JUMP("Pula"),
        CROSS("Atravessa"), BUBBLES("Bolhas"), SLICES("Fatias"), COVER("Foto cheia");

        private final String label;

        Effect(String label) { this.label = label; }

        public String getLabel() { return label; }
    }

    public enum TitleEntrance {
        DROP("Cai letra por letra"), FAST("Vem rápido"), RISE("Sobe");

        private final String label;

        TitleEntrance(String label) { this.label = label; }

        public String getLabel() { return label; }
    }

    public enum BadgeEntrance {
        FAST("Vem rápido"), DROP("Cai"), SPIN("Gira"), PULSE("Vem e pulsa");

        private final String label;

        BadgeEntrance(String label) { this.label = label; }

        public String getLabel() { return label; }
    }

    /** O que a pessoa não escolheu fica com a primeira opção. */
    AdMotion filled() {
        return new AdMotion(effect == null ? Effect.PRICE : effect, title == null ? TitleEntrance.DROP : title,
                badge == null ? BadgeEntrance.FAST : badge, Boolean.TRUE.equals(cutout));
    }
}
