package br.com.locci.adscreen.admin.controller;

import br.com.locci.adscreen.admin.service.AdminContextService;
import br.com.locci.adscreen.admin.service.DashboardService;
import br.com.locci.adscreen.auth.service.AuthCookies;
import br.com.locci.adscreen.login.CentralLogin;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.points.entity.PaymentCard.Sample;
import br.com.locci.adscreen.points.entity.PeriodDiscounts;
import br.com.locci.adscreen.points.entity.PointRequest;
import br.com.locci.adscreen.points.service.CheckoutService;
import br.com.locci.adscreen.points.service.Money;
import br.com.locci.adscreen.user.service.OwnAccountService;
import br.com.locci.adscreen.user.entity.Permission;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;

/** Minha conta: as TVs e quando vencem, para quem contrata, a forma de pagamento, para os administradores, e os dados da própria pessoa. */
@Controller
@RequestMapping("/admin/account")
public class AccountController {

    private static final String PAGE = "redirect:/admin/account";

    private final AdminContextService context;
    private final CheckoutService checkoutService;
    private final DashboardService dashboardService;
    private final OwnAccountService ownAccount;
    private final CentralLogin centralLogin;
    private final AuthCookies cookies;

    public AccountController(AdminContextService context, CheckoutService checkoutService,
                             DashboardService dashboardService, OwnAccountService ownAccount, CentralLogin centralLogin,
                             AuthCookies cookies) {
        this.context = context;
        this.checkoutService = checkoutService;
        this.dashboardService = dashboardService;
        this.ownAccount = ownAccount;
        this.centralLogin = centralLogin;
        this.cookies = cookies;
    }

    /** what: "3 TVs, 6 meses, Pix". pix: o Pix que ainda dá para pagar. */
    public record Payment(LocalDateTime when, String what, String amount, String state, String look, UUID pix) {
        static Payment of(PointRequest r) {
            return new Payment(LocalDateTime.ofInstant(r.getCreatedAt(), ZoneId.of("America/Sao_Paulo")),
                    (r.getQuantity() == 1 ? "1 TV, " : r.getQuantity() + " TVs, ")
                            + (r.getMonths() == null ? "" : PeriodDiscounts.label(r.getMonths()) + ", ") + r.getPaidWith(),
                    Money.format(r.getAddedCents()), r.isApproved() ? "Pago" : r.isDeclined() ? "Recusado" : "Esperando",
                    r.isApproved() ? "badge-active" : r.isDeclined() ? "badge-expired" : "badge-pending",
                    r.isWaiting() && r.getPixCode() != null ? r.getId() : null);
        }
    }

    @GetMapping
    public String page(Authentication auth, HttpServletRequest request, HttpServletResponse response, Model model) {
        Organization org = context.fillContext(auth, request, response, model);
        if (org == null) {
            return "redirect:/platform";
        }
        boolean administrator = context.isAdministrator(auth, org.getId());
        boolean seesBill = context.can(auth, org.getId(), Permission.POINTS);
        model.addAttribute("administrator", administrator);
        model.addAttribute("seesBill", seesBill);
        if (seesBill) {
            model.addAttribute("list", dashboardService.screensOf(org));
            model.addAttribute("venueManager", context.can(auth, org.getId(), Permission.SCREENS));
        }
        if (administrator) {
            model.addAttribute("cards", checkoutService.cards(org.getId()));
            model.addAttribute("demonstration", checkoutService.isDemonstration());
            model.addAttribute("samples", checkoutService.samples(org.getId()));
            model.addAttribute("pixInUse", checkoutService.isPixInUse(org.getId()));
            model.addAttribute("payments", checkoutService.payments(org.getId()).stream().map(Payment::of).toList());
        }
        return "admin/account";
    }

    @PostMapping("/payment")
    public String changePayment(@RequestParam UUID organizationId, @RequestParam String payment,
                                @RequestParam(required = false) Sample sample, Authentication auth, RedirectAttributes flash) {
        if (!context.isAdministrator(auth, organizationId)) {
            throw new AccessDeniedException("Só um administrador muda a forma de pagamento.");
        }
        return attempt(flash, "Forma de pagamento salva.",
                () -> checkoutService.changePayment(organizationId, payment, sample));
    }

    @PostMapping("/cards/{id}/delete")
    public String deleteCard(@PathVariable UUID id, @RequestParam UUID organizationId, Authentication auth, RedirectAttributes flash) {
        if (!context.isAdministrator(auth, organizationId)) {
            throw new AccessDeniedException("Só um administrador exclui um cartão.");
        }
        return attempt(flash, "Cartão excluído.", () -> checkoutService.deleteCard(organizationId, id));
    }

    @PostMapping("/renewal")
    public String renewal(@RequestParam UUID organizationId, @RequestParam UUID screenId,
                          @RequestParam(defaultValue = "false") boolean automatic, Authentication auth, RedirectAttributes flash) {
        if (!context.isAdministrator(auth, organizationId)) {
            throw new AccessDeniedException("Só um administrador muda a renovação automática.");
        }
        return attempt(flash, automatic ? "Renovação automática ligada." : "Renovação automática desligada.",
                () -> checkoutService.renewAutomatically(organizationId, screenId, automatic));
    }

    @PostMapping("/name")
    public String rename(@RequestParam String name, Authentication auth, RedirectAttributes flash) {
        return attempt(flash, "Nome salvo.", () -> ownAccount.rename(auth.getName(), name));
    }

    /** Só no login por senha. Com o Gelocci Auth, a senha é trocada lá. */
    @PostMapping("/password")
    public String changePassword(@RequestParam String current, @RequestParam String next, Authentication auth,
                                 HttpServletRequest request, HttpServletResponse response, RedirectAttributes flash) {
        if (centralLogin.enabled()) {
            throw new AccessDeniedException("A senha não fica no AdScreen.");
        }
        return attempt(flash, "Senha trocada. Os outros aparelhos vão pedir a senha nova.",
                () -> cookies.addRefresh(request, response, ownAccount.changePassword(auth.getName(), current, next)));
    }

    private static String attempt(RedirectAttributes flash, String done, Runnable change) {
        try {
            change.run();
            flash.addFlashAttribute("success", done);
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return PAGE;
    }
}
