package br.com.locci.adscreen.ad.controller;

import br.com.locci.adscreen.ad.dto.AdSuggestion;
import br.com.locci.adscreen.ad.dto.AdSuggestions;
import br.com.locci.adscreen.ad.entity.Ad;
import br.com.locci.adscreen.ad.entity.AdColor;
import br.com.locci.adscreen.ad.entity.AdPlacement;
import br.com.locci.adscreen.ad.service.AdService;
import br.com.locci.adscreen.ad.service.AdSuggestionService;
import br.com.locci.adscreen.admin.service.AdminContextService;
import br.com.locci.adscreen.agents.AgentsException;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.service.OrganizationService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

@Controller
@RequestMapping("/admin/ads")
public class AdminAdController {

    private final AdService adService;
    private final AdSuggestionService suggestionService;
    private final AdminContextService context;
    private final OrganizationService organizationService;

    public AdminAdController(
            AdService adService,
            AdSuggestionService suggestionService,
            AdminContextService context,
            OrganizationService organizationService
    ) {
        this.adService = adService;
        this.suggestionService = suggestionService;
        this.context = context;
        this.organizationService = organizationService;
    }

    @GetMapping
    public String list(Authentication auth, HttpServletRequest request, HttpServletResponse response, Model model) {
        Organization org = context.fillContext(auth, request, response, model);
        List<Ad> ads = org == null ? adService.findAll() : adService.findByOrganization(org.getId());
        model.addAttribute("ads", ads);
        model.addAttribute("canEdit", org == null || context.canEdit(auth, org.getId()));
        model.addAttribute("placements", adService.placementsByAd(ads));
        return "admin/ads/list";
    }

    @GetMapping("/new")
    public String newForm(Authentication auth, HttpServletRequest request, HttpServletResponse response, Model model) {
        Organization org = context.fillContext(auth, request, response, model);
        // o superadmin cria anúncios em nome de qualquer cliente
        model.addAttribute("canEdit", org == null || context.canEdit(auth, org.getId()));
        model.addAttribute("organizations", org == null ? organizationService.findAll() : List.of(org));
        model.addAttribute("colors", AdColor.values());
        fillAssistant(model);
        return "admin/ads/form";
    }

    private void fillAssistant(Model model) {
        model.addAttribute("assistant", suggestionService.isAvailable());
        model.addAttribute("briefMax", AdSuggestionService.BRIEF_MAX);
    }

    /** Opções escritas pelo agente de conteúdo. Não grava nada: a escolhida só preenche o formulário. */
    @PostMapping("/suggestions")
    @ResponseBody
    public ResponseEntity<AdSuggestions> suggest(
            @RequestParam UUID organizationId,
            @RequestParam String brief,
            @RequestParam(required = false) String title,
            @RequestParam(required = false) String subtitle,
            @RequestParam(required = false) String badge,
            @RequestParam(required = false) AdColor color,
            Authentication auth
    ) {
        context.requireEditor(auth, organizationId);
        try {
            return ResponseEntity.ok(suggestionService.suggest(organizationService.findById(organizationId), brief,
                    new AdSuggestion(title, subtitle, badge, color)));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(AdSuggestions.only(e.getMessage()));
        } catch (AgentsException e) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(AdSuggestions.only(e.getMessage()));
        }
    }

    @PostMapping
    public String create(
            @RequestParam UUID organizationId,
            @RequestParam String title,
            @RequestParam(required = false) String subtitle,
            @RequestParam(required = false) String badge,
            @RequestParam AdColor color,
            @RequestParam(defaultValue = "false") boolean fullScreen,
            @RequestParam(required = false) MultipartFile image,
            Authentication auth,
            RedirectAttributes flash
    ) throws IOException {
        context.requireEditor(auth, organizationId);
        try {
            Ad ad = adService.create(organizationService.findById(organizationId),
                    title, subtitle, badge, color, fullScreen, bytes(image));
            flash.addFlashAttribute("success", "Anúncio criado. Agora escolha em quais TVs ele passa.");
            return "redirect:/admin/ads/" + ad.getId();
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/admin/ads/new";
        }
    }

    @GetMapping("/{id}")
    public String edit(@PathVariable UUID id, Authentication auth, HttpServletRequest request,
                       HttpServletResponse response, Model model) {
        Ad ad = adService.findAd(id);
        context.requireMember(auth, ad.getOrganization().getId());
        context.fillContext(auth, request, response, model);
        model.addAttribute("ad", ad);
        model.addAttribute("canEdit", context.canEdit(auth, ad.getOrganization().getId()));
        model.addAttribute("colors", AdColor.values());
        model.addAttribute("placements", adService.placementsOf(id));
        model.addAttribute("availableScreens", adService.screensAvailableFor(ad));
        fillAssistant(model);
        return "admin/ads/form";
    }

    @PostMapping("/{id}")
    public String update(
            @PathVariable UUID id,
            @RequestParam String title,
            @RequestParam(required = false) String subtitle,
            @RequestParam(required = false) String badge,
            @RequestParam AdColor color,
            @RequestParam(defaultValue = "false") boolean fullScreen,
            @RequestParam(required = false) MultipartFile image,
            @RequestParam(defaultValue = "false") boolean removeImage,
            Authentication auth,
            RedirectAttributes flash
    ) throws IOException {
        requireAdEditor(auth, id);
        try {
            adService.update(id, title, subtitle, badge, color, fullScreen, bytes(image), removeImage);
            flash.addFlashAttribute("success", "Anúncio salvo.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/ads/" + id;
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable UUID id, Authentication auth, RedirectAttributes flash) {
        requireAdEditor(auth, id);
        adService.delete(id);
        flash.addFlashAttribute("success", "Anúncio excluído.");
        return "redirect:/admin/ads";
    }

    @PostMapping("/{id}/placements")
    public String place(@PathVariable UUID id, @RequestParam UUID screenId, @RequestParam int seconds,
                        Authentication auth, RedirectAttributes flash) {
        requireAdEditor(auth, id);
        try {
            AdPlacement placement = adService.place(id, screenId, seconds);
            flash.addFlashAttribute("success", placement.isThirdParty()
                    ? "Pedido enviado. O anúncio entra no ar quando o local aprovar."
                    : "Anúncio no ar nessa TV.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/ads/" + id;
    }

    @PostMapping("/{id}/placements/{placementId}/delete")
    public String removePlacement(@PathVariable UUID id, @PathVariable UUID placementId,
                                  Authentication auth, RedirectAttributes flash) {
        requireAdEditor(auth, id);
        if (!adService.findPlacement(placementId).getAd().getId().equals(id)) {
            throw new AccessDeniedException("Esta exibição é de outro anúncio.");
        }
        adService.removePlacement(placementId);
        flash.addFlashAttribute("success", "Anúncio retirado da TV.");
        return "redirect:/admin/ads/" + id;
    }

    /** Vê a foto quem é da organização do anúncio ou de um local onde ele foi pedido. */
    @GetMapping("/{id}/image")
    public ResponseEntity<byte[]> image(@PathVariable UUID id, Authentication auth) {
        List<UUID> mine = context.getUserOrganizations(auth).stream().map(Organization::getId).toList();
        boolean allowed = context.isSuperAdmin(auth)
                || mine.contains(adService.findAd(id).getOrganization().getId())
                || adService.placementsOf(id).stream()
                    .map(p -> p.getScreen().getOrganization())
                    .anyMatch(o -> o != null && mine.contains(o.getId()));
        if (!allowed) {
            throw new AccessDeniedException("Sem permissão para ver esta foto.");
        }
        return AdImageResponse.of(adService.findImage(id));
    }

    private void requireAdEditor(Authentication auth, UUID adId) {
        context.requireEditor(auth, adService.findAd(adId).getOrganization().getId());
    }

    private static byte[] bytes(MultipartFile file) throws IOException {
        return file == null || file.isEmpty() ? null : file.getBytes();
    }
}
