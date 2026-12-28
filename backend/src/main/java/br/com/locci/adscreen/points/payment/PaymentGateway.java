package br.com.locci.adscreen.points.payment;

import br.com.locci.adscreen.points.entity.PaymentCard;
import br.com.locci.adscreen.points.entity.PointRequest;

/**
 * O serviço que cobra. O valor é request.getAddedCents(), e request.getId() identifica a cobrança do lado de lá.
 * Quando um Pix cai, ou quando o cartão novo passa, o serviço avisa por CheckoutService.pay ou payWithNewCard.
 */
public interface PaymentGateway {

    /** Nada é cobrado de verdade: as telas avisam. */
    boolean demonstration();

    /** Cria o Pix e devolve o copia e cola, que também vira o QR code. */
    String pix(PointRequest request);

    /** O endereço da página em que a pessoa digita um cartão novo. O número não passa pelo AdScreen. */
    String cardPage(PointRequest request);

    /** O endereço da página que cadastra um cartão sem pagar nada. O serviço avisa por CheckoutService.addCard. */
    String newCardPage();

    /** Cobra na hora em um cartão salvo, sem a pessoa por perto. Falso quando o cartão é recusado. */
    boolean charge(PaymentCard card, PointRequest request);
}
