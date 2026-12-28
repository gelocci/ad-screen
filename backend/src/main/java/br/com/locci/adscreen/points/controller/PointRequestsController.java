package br.com.locci.adscreen.points.controller;

import br.com.locci.adscreen.points.entity.PeriodDiscounts;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.service.OrganizationService;
import br.com.locci.adscreen.points.entity.OrganizationPricing;
import br.com.locci.adscreen.points.service.Money;
import br.com.locci.adscreen.points.service.PointService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Lado do AdScreen: definir o preço padrão. O SecurityConfig só deixa entrar o superadmin. */
@Controller
@RequestMapping("/platform/points")
public class PointRequestsController {

    /** Quem tem preço próprio. O valor é o que a organização paga por TV. */
    public record OwnPrice(Organization organization, String price) {
    }

    private final PointService pointService;
    private final OrganizationService organizationService;

    public PointRequestsController(PointService pointService, OrganizationService organizationService) {
        this.organizationService = organizationService;
        this.pointService = pointService;
    }

    @GetMapping
    public String page(Model model) {
        var pricing = pointService.pricing();
        Map<UUID, OrganizationPricing> own = pointService.allOwnPricing().stream()
                .collect(Collectors.toMap(OrganizationPricing::getOrganizationId, Function.identity()));
        model.addAttribute("superAdmin", true);
        model.addAttribute("ownPrices", organizationService.findAll().stream().filter(o -> own.containsKey(o.getId()))
                .map(o -> new OwnPrice(o, Money.format(pricing.with(own.get(o.getId())).getMonthlyCents()))).toList());
        model.addAttribute("pricing", pricing);
        model.addAttribute("price", Money.toInput(pricing.getMonthlyCents()));
        model.addAttribute("examples", PriceExample.of(pricing));
        return "admin/points/requests";
    }

    @PostMapping("/pricing")
    public String pricing(@RequestParam String price, @RequestParam int discountEvery,
                          @RequestParam int discountPercent, @ModelAttribute PeriodDiscounts periods, RedirectAttributes flash) {
        try {
            pointService.changePricing(Money.parse(price), discountEvery, discountPercent, periods);
            flash.addFlashAttribute("success", "Preço padrão salvo. Já aparece no site.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/platform/points";
    }
}
