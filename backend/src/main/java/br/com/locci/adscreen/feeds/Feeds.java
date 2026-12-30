package br.com.locci.adscreen.feeds;

import br.com.locci.adscreen.agenda.Agenda;
import br.com.locci.adscreen.feeds.Holidays.Holiday;
import br.com.locci.adscreen.feeds.MarketService.Quote;
import br.com.locci.adscreen.mural.MuralService;
import br.com.locci.adscreen.news.Edition;
import br.com.locci.adscreen.qr.QrCode;
import br.com.locci.adscreen.reviews.ReviewService;

import java.util.List;
import java.util.Map;

/**
 * O que as peças que se atualizam mostram no formato livre. Cada campo é nulo quando nenhuma peça usa.
 * topics e market só vêm nas prévias: a TV os recebe em /tv/news e /tv/info, para a programação não recomeçar a cada mudança.
 * qrs: o QR code de cada endereço e, em HISTORY, o do artigo do dia.
 * apis: os campos de cada API, com o valor de agora. No editor, por endereço, e nas prévias, pelo apelido dela.
 * poll: a enquete do anúncio. Para a TV os votos vêm em /tv/votes.
 * mural: as fotos e os recados aprovados. Para a TV eles vêm em /tv/posts.
 * places: as lojas das avaliações do Google, pelo id. Só nas prévias: a TV as recebe em /tv/reviews.
 */
public record Feeds(List<Edition.Topic> topics, Agenda agenda, List<Holiday> holidays, List<Quote> market,
                    Map<String, QrCode> qrs, Map<String, Map<String, String>> apis,
                    List<Saying> phrases, List<Saying> trivia, List<Saying> history,
                    List<Question> quiz, List<LotteryService.Draw> lottery, Poll poll, Mural mural,
                    Map<String, ReviewService.Place> places) {

    /** qr abre a página de votar. votes nulo: ainda sem votos para mostrar, e as prévias usam um exemplo. */
    public record Poll(QrCode qr, Map<String, Integer> votes) {
    }

    /** qr abre a página de mandar. posts nulo num anúncio novo: as prévias usam um exemplo. */
    public record Mural(QrCode qr, List<MuralService.Post> posts) {
    }
}
