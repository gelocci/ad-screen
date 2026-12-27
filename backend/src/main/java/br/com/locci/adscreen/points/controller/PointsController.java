package br.com.locci.adscreen.points.controller;

import br.com.locci.adscreen.admin.service.AdminContextService;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.points.entity.PointRequest;
import br.com.locci.adscreen.points.service.Money;
import br.com.locci.adscreen.points.service.PointService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.UUID;

/** Lado do estabelecimento: ver os pontos que tem e pedir mais. */
@Controller
@RequestMapping("/admin/points")
public class PointsController {

    private final PointService pointService;
    private final AdminContextService context;

    public PointsController(PointService pointService, AdminContextService context) {
        this.pointService = pointService;
        this.context = context;
    }

    @GetMapping
    public String page(Authentication auth, HttpServletRequest request, HttpServletResponse response, Model model) {
        Organization org = context.fillContext(auth, request, response, model);
        if (org == null) {
            return "redirect:/admin/point-requests";
        }
        var pricing = pointService.pricing();
        model.addAttribute("pricing", pricing);
        model.addAttribute("pointPrice", Money.format(pricing.getMonthlyCents()));
        model.addAttribute("monthly", Money.format(pricing.monthlyFor(org.getScreenLimit())));
        model.addAttribute("canRequest", context.isVenueManager(auth, org.getId()));
        pointService.latestFor(org.getId()).ifPresent(latest -> {
            model.addAttribute("latest", latest);
            model.addAttribute("latestQuote", Money.format(latest.getQuotedCents()));
        });
        model.addAttribute("maxQuantity", PointRequest.MAX_QUANTITY);
        return "admin/points/mine";
    }

    @PostMapping
    public String request(@RequestParam UUID organizationId, @RequestParam int quantity,
                          Authentication auth, RedirectAttributes flash) {
        context.requireVenueManager(auth, organizationId);
        try {
            pointService.request(organizationId, quantity);
            flash.addFlashAttribute("success", "Pedido enviado. Os pontos entram assim que o AdScreen liberar.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/points";
    }

    @PostMapping("/cancel")
    public String cancel(@RequestParam UUID organizationId, Authentication auth, RedirectAttributes flash) {
        context.requireVenueManager(auth, organizationId);
        pointService.cancel(organizationId);
        flash.addFlashAttribute("success", "Pedido cancelado.");
        return "redirect:/admin/points";
    }
}
