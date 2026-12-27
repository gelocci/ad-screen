package br.com.locci.adscreen.points.controller;

import br.com.locci.adscreen.user.entity.Permission;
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

/** Lado do estabelecimento: ver os pontos que tem e contratar mais. */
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
        var pricing = pointService.pricingFor(org.getId());
        model.addAttribute("pricing", pricing);
        model.addAttribute("pointPrice", Money.format(pricing.getMonthlyCents()));
        model.addAttribute("monthly", Money.format(pricing.monthlyFor(org.getScreenLimit())));
        model.addAttribute("canContract", context.can(auth, org.getId(), Permission.POINTS));
        model.addAttribute("maxQuantity", PointRequest.MAX_QUANTITY);
        return "admin/points/mine";
    }

    @PostMapping
    public String contract(@RequestParam UUID organizationId, @RequestParam int current, @RequestParam int quantity,
                          Authentication auth, RedirectAttributes flash) {
        context.requireAny(auth, organizationId, Permission.POINTS);
        try {
            pointService.contract(organizationId, auth.getName(), current, quantity);
            flash.addFlashAttribute("success", "Pronto! Já pode ativar as TVs.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/points";
    }
}
