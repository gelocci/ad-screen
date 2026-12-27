package br.com.locci.adscreen.points.controller;

import br.com.locci.adscreen.points.entity.PointRequest;
import br.com.locci.adscreen.points.service.Money;
import br.com.locci.adscreen.points.service.PointService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.UUID;

/** Lado do AdScreen: liberar pedidos e definir o preço. O SecurityConfig só deixa entrar o superadmin. */
@Controller
@RequestMapping("/admin/point-requests")
public class PointRequestsController {

    public record Row(UUID id, UUID organizationId, String organization, int current, int quantity, String quote) {
        static Row of(PointRequest r) {
            return new Row(r.getId(), r.getOrganization().getId(), r.getOrganization().getName(),
                    r.getOrganization().getScreenLimit(), r.getQuantity(), Money.format(r.getQuotedCents()));
        }
    }

    private final PointService pointService;

    public PointRequestsController(PointService pointService) {
        this.pointService = pointService;
    }

    @GetMapping
    public String page(Model model) {
        var pricing = pointService.pricing();
        List<Row> rows = pointService.pendingRequests().stream().map(Row::of).toList();
        model.addAttribute("superAdmin", true);
        model.addAttribute("requests", rows);
        model.addAttribute("pricing", pricing);
        model.addAttribute("price", pricing.getMonthlyCents() == null
                ? "" : Money.format(pricing.getMonthlyCents()).replace("R$", "").strip());
        return "admin/points/requests";
    }

    @PostMapping("/{id}")
    public String decide(@PathVariable UUID id, @RequestParam boolean approve, @RequestParam int quantity,
                         RedirectAttributes flash) {
        try {
            if (approve) {
                pointService.approve(id, quantity);
                flash.addFlashAttribute("success", "Pontos liberados. O estabelecimento já pode ativar as TVs.");
            } else {
                pointService.decline(id);
                flash.addFlashAttribute("success", "Pedido recusado.");
            }
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/point-requests";
    }

    @PostMapping("/pricing")
    public String pricing(@RequestParam String price, @RequestParam int discountEvery,
                          @RequestParam int discountPercent, RedirectAttributes flash) {
        try {
            pointService.changePricing(Money.parse(price), discountEvery, discountPercent);
            flash.addFlashAttribute("success", "Preço salvo. Vale para os próximos pedidos.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/point-requests";
    }
}
