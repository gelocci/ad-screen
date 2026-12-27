package br.com.locci.adscreen.points.controller;

import br.com.locci.adscreen.points.entity.PointRequest;
import br.com.locci.adscreen.points.service.Money;
import br.com.locci.adscreen.points.service.PointService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

/** Lado do AdScreen: definir o preço e acompanhar as contratações. O SecurityConfig só deixa entrar o superadmin. */
@Controller
@RequestMapping("/admin/point-requests")
public class PointRequestsController {

    public record Row(UUID organizationId, String organization, int current, int quantity, LocalDateTime when) {
        static Row of(PointRequest r) {
            return new Row(r.getOrganization().getId(), r.getOrganization().getName(),
                    r.getOrganization().getScreenLimit(), r.getQuantity(),
                    LocalDateTime.ofInstant(r.getCreatedAt(), ZoneId.of("America/Sao_Paulo")));
        }
    }

    private final PointService pointService;

    public PointRequestsController(PointService pointService) {
        this.pointService = pointService;
    }

    @GetMapping
    public String page(Model model) {
        var pricing = pointService.pricing();
        List<Row> rows = pointService.latest().stream().map(Row::of).toList();
        model.addAttribute("superAdmin", true);
        model.addAttribute("requests", rows);
        model.addAttribute("pricing", pricing);
        model.addAttribute("price", pricing.getMonthlyCents() == null
                ? "" : Money.format(pricing.getMonthlyCents()).replace("R$", "").strip());
        return "admin/points/requests";
    }

    @PostMapping("/pricing")
    public String pricing(@RequestParam String price, @RequestParam int discountEvery,
                          @RequestParam int discountPercent, RedirectAttributes flash) {
        try {
            pointService.changePricing(Money.parse(price), discountEvery, discountPercent);
            flash.addFlashAttribute("success", "Preço salvo. Já aparece no site.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/point-requests";
    }
}
