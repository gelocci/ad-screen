package br.com.locci.adscreen.ad.controller;

import br.com.locci.adscreen.ad.entity.AdPlacement;
import br.com.locci.adscreen.ad.entity.PlacementStatus;
import br.com.locci.adscreen.ad.service.AdService;
import br.com.locci.adscreen.admin.service.AdminContextService;
import br.com.locci.adscreen.organization.entity.Organization;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.UUID;

@Controller
@RequestMapping({"/admin/approvals", "/platform/approvals"})
public class AdminApprovalController {

    private final AdService adService;
    private final AdminContextService context;

    public AdminApprovalController(AdService adService, AdminContextService context) {
        this.adService = adService;
        this.context = context;
    }

    @GetMapping
    public String list(Authentication auth, HttpServletRequest request, HttpServletResponse response, Model model) {
        context.fillContext(auth, request, response, model);
        model.addAttribute("pending", context.getUserOrganizations(auth).stream()
                .map(Organization::getId)
                .filter(id -> context.isAdministrator(auth, id))
                .flatMap(id -> adService.pendingFor(id).stream())
                .toList());
        return "admin/approvals/list";
    }

    /** seen é a versão do anúncio que estava na página: se mudou depois, a decisão não vale. */
    @PostMapping("/{placementId}")
    public String decide(@PathVariable UUID placementId, @RequestParam boolean approve, @RequestParam String seen,
                         Authentication auth, RedirectAttributes flash) {
        AdPlacement placement = adService.findPlacement(placementId);
        if (!context.isAdministrator(auth, placement.getScreen().getOrganization().getId())) {
            throw new AccessDeniedException("Só um administrador do local aprova anúncios de fora.");
        }
        if (placement.getStatus() != PlacementStatus.PENDING
                || !placement.getAd().getUpdatedAt().toString().equals(seen)) {
            flash.addFlashAttribute("error", "Este anúncio mudou enquanto você olhava. Confira de novo.");
        } else if (approve) {
            adService.approve(placementId);
            flash.addFlashAttribute("success", "Anúncio aprovado. Ele já entrou na programação da TV.");
        } else {
            adService.reject(placementId);
            flash.addFlashAttribute("success", "Anúncio recusado.");
        }
        return "redirect:/admin/approvals";
    }
}
