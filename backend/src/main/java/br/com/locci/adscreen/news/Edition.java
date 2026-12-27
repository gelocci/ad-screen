package br.com.locci.adscreen.news;

import br.com.locci.adscreen.qr.QrCode;

import java.util.List;

/**
 * As notícias de um dia, como a TV recebe.
 * version muda quando qualquer notícia muda. until é quando a edição fica velha demais para passar, na hora de
 * Brasília em milissegundos, para ler como UTC, igual ao relógio de /tv/info.
 */
public record Edition(String version, long until, List<Topic> topics) {

    /** O QR code abre a página do assunto no Digest, que leva a cada reportagem. */
    public record Topic(String id, String name, QrCode qr, List<Headline> headlines) {
    }

    public record Headline(String title, String source) {
    }

    /** Uma notícia pronta para o ad.js desenhar. */
    public record News(String topic, String title, String source, QrCode qr) {
    }
}
