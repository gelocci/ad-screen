package br.com.locci.adscreen.points.controller;

import br.com.locci.adscreen.points.entity.PeriodDiscounts;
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
@RequestMapping("/platform/points")
public class PointRequestsController {

    public record Row(UUID organizationId, String organization, int current, String what, LocalDateTime when, String paidWith) {
        static Row of(PointRequest r) {
            return new Row(r.getOrganization().getId(), r.getOrganization().getName(),
                    r.getOrganization().getScreenLimit(), describe(r),
                    LocalDateTime.ofInstant(r.getCreatedAt(), ZoneId.of("America/Sao_Paulo")), r.getPaidWith());
        }
    }

    /** "Mais 2 pontos, 1 renovado". */
    private static String describe(PointRequest r) {
        int added = r.getQuantity() - r.getRenewed();
        String more = "Mais " + added + (added == 1 ? " ponto" : " pontos");
        String renewed = r.getRenewed() + (r.getRenewed() == 1 ? " ponto renovado" : " pontos renovados");
        return r.getRenewed() == 0 ? more : added == 0 ? renewed : more + " e " + renewed;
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
