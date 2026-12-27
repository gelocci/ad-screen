package br.com.locci.adscreen.admin.controller;

import br.com.locci.adscreen.admin.service.AdminContextService;
import br.com.locci.adscreen.admin.service.DashboardService;
import br.com.locci.adscreen.auth.service.AuthCookies;
import br.com.locci.adscreen.login.CentralLogin;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.points.entity.PaymentCard.Sample;
import br.com.locci.adscreen.points.entity.PointPricing;
import br.com.locci.adscreen.points.entity.PointRequest;
import br.com.locci.adscreen.points.service.CheckoutService;
import br.com.locci.adscreen.points.service.Money;
import br.com.locci.adscreen.points.service.PointService;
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

/** Minha conta: quanto o estabelecimento paga, para quem contrata, a forma de pagamento, para os administradores, e os dados da própria pessoa. */
@Controller
@RequestMapping("/admin/account")
public class AccountController {

    private static final String PAGE = "redirect:/admin/account";

    private final AdminContextService context;
    private final PointService pointService;
    private final CheckoutService checkoutService;
    private final DashboardService dashboardService;
    private final OwnAccountService ownAccount;
    private final CentralLogin centralLogin;
    private final AuthCookies cookies;

    public AccountController(AdminContextService context, PointService pointService, CheckoutService checkoutService,
                             DashboardService dashboardService, OwnAccountService ownAccount, CentralLogin centralLogin,
                             AuthCookies cookies) {
        this.context = context;
        this.pointService = pointService;
        this.checkoutService = checkoutService;
        this.dashboardService = dashboardService;
        this.ownAccount = ownAccount;
        this.centralLogin = centralLogin;
        this.cookies = cookies;
    }

    /** A conta do mês. Os valores são nulos quando o preço é a combinar. */
    public record Bill(int points, String each, String full, String discount, int discounted, String total) {
        static Bill of(int points, PointPricing pricing) {
            if (pricing.getMonthlyCents() == null) {
                return new Bill(points, null, null, null, 0, null);
            }
            long full = (long) points * pricing.getMonthlyCents();
            long total = pricing.monthlyFor(points);
            return new Bill(points, Money.format(pricing.getMonthlyCents()), Money.format(full),
                    total == full ? null : Money.format(full - total), points - points % pricing.getDiscountEvery(), Money.format(total));
        }
    }

    public record Payment(LocalDateTime when, String with, String amount, int screens) {
        static Payment of(PointRequest r) {
            return new Payment(LocalDateTime.ofInstant(r.getCreatedAt(), ZoneId.of("America/Sao_Paulo")), r.getPaidWith(),
                    Money.format(r.getAddedCents()), r.getQuantity());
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
            model.addAttribute("bill", Bill.of(org.getScreenLimit(), pointService.pricingFor(org.getId())));
            model.addAttribute("list", dashboardService.screensOf(org));
            model.addAttribute("venueManager", context.can(auth, org.getId(), Permission.SCREENS));
        }
        if (administrator) {
            model.addAttribute("cards", checkoutService.cards(org.getId()));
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
