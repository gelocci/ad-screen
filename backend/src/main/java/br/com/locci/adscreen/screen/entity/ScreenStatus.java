package br.com.locci.adscreen.screen.entity;

public enum ScreenStatus {
    /** Um aparelho com o QR code na tela, sem dono. */
    PENDING,
    ACTIVE,
    /** Cadastrada pelo estabelecimento, que ainda não ativou nem paga por ela. */
    INACTIVE
}
