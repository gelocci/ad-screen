package br.com.locci.adscreen.admin.controller;

import br.com.locci.adscreen.admin.service.AdminContextService;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.points.entity.PaymentCard.Sample;
import br.com.locci.adscreen.points.entity.PointRequest;
import br.com.locci.adscreen.points.payment.DemoGateway;
import br.com.locci.adscreen.points.service.CheckoutService;
import br.com.locci.adscreen.points.service.Money;
import br.com.locci.adscreen.user.entity.Permission;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/** Faz o papel do serviço de pagamento enquanto ele não é escolhido. Com o serviço de verdade, nada disto existe. */
@Controller
@RequestMapping("/admin/screens/pay/{id}")
@ConditionalOnProperty(name = DemoGateway.PROPERTY, havingValue = DemoGateway.NAME, matchIfMissing = true)
public class DemoPaymentController {

    private final AdminContextService context;
    private final CheckoutService checkoutService;

    public DemoPaymentController(AdminContextService context, CheckoutService checkoutService) {
        this.context = context;
        this.checkoutService = checkoutService;
    }

    /** O banco avisando que o Pix caiu. */
    @PostMapping("/simulate")
    public String simulate(@PathVariable UUID id, @RequestParam UUID organizationId, Authentication auth) {
        context.requireAny(auth, organizationId, Permission.POINTS);
        if (checkoutService.find(organizationId, id).filter(PointRequest::isWaiting).filter(r -> r.getPixCode() != null).isPresent()) {
            checkoutService.pay(id);
        }
        return "redirect:/admin/screens/pay/" + id;
    }

    /** O lugar da página em que se digita o cartão. */
    @GetMapping("/card")
    public String card(@PathVariable UUID id, Authentication auth, HttpServletRequest request, HttpServletResponse response, Model model) {
        Organization org = context.fillContext(auth, request, response, model);
        if (org == null || !context.isAdministrator(auth, org.getId())) {
            return "redirect:/admin/screens";
        }
        PointRequest order = checkoutService.find(org.getId(), id).filter(DemoPaymentController::isForCard).orElse(null);
        if (order == null) {
            return "redirect:/admin/screens/pay/" + id;
        }
        model.addAttribute("order", order);
        model.addAttribute("total", Money.format(order.getAddedCents()));
        model.addAttribute("samples", Sample.values());
        return "admin/screens/demo-card";
    }

    @PostMapping("/card")
    public String pay(@PathVariable UUID id, @RequestParam UUID organizationId, @RequestParam Sample sample, Authentication auth) {
        if (context.isAdministrator(auth, organizationId)
                && checkoutService.find(organizationId, id).filter(DemoPaymentController::isForCard).isPresent()) {
            if (sample.isRefused()) {
                checkoutService.declineNewCard(id, sample);
            } else {
                checkoutService.payWithNewCard(id, sample);
            }
        }
        return "redirect:/admin/screens/pay/" + id;
    }

    private static boolean isForCard(PointRequest order) {
        return order.isWaiting() && order.getPixCode() == null;
    }
}
