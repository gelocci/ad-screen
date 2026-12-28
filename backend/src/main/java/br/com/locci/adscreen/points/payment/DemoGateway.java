package br.com.locci.adscreen.points.payment;

import br.com.locci.adscreen.points.entity.PaymentCard;
import br.com.locci.adscreen.points.entity.PointRequest;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.YearMonth;

/** Enquanto o serviço de pagamento não é escolhido: o Pix não é de nenhum banco, e só existem cartões de teste. */
@Component
@ConditionalOnProperty(name = DemoGateway.PROPERTY, havingValue = DemoGateway.NAME, matchIfMissing = true)
public class DemoGateway implements PaymentGateway {

    public static final String PROPERTY = "app.payments.service";
    public static final String NAME = "demo";

    @Override
    public boolean demonstration() {
        return true;
    }

    @Override
    public String pix(PointRequest request) {
        return "DEMONSTRACAO-" + request.getId();
    }

    @Override
    public String cardPage(PointRequest request) {
        return "/admin/screens/pay/" + request.getId() + "/card";
    }

    @Override
    public String newCardPage() {
        return "/admin/account/card";
    }

    @Override
    public boolean charge(PaymentCard card, PointRequest request) {
        return !card.isRefused() && !card.isExpired(YearMonth.now());
    }
}
