package br.com.locci.adscreen.tickets;

import br.com.locci.adscreen.ad.entity.Ad;
import br.com.locci.adscreen.ad.service.AdService;
import br.com.locci.adscreen.admin.service.AdminContextService;
import br.com.locci.adscreen.organization.address.OrganizationAddress;
import br.com.locci.adscreen.qr.QrCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.UUID;

/** O QR code que abre a tela de chamar senhas. */
@Controller
@RequestMapping({"/admin/ads/{id}/tickets", "/platform/ads/{id}/tickets"})
public class TicketLinkController {

    private final TicketService tickets;
    private final AdService adService;
    private final AdminContextService context;
    private final OrganizationAddress address;

    public TicketLinkController(TicketService tickets, AdService adService, AdminContextService context, OrganizationAddress address) {
        this.tickets = tickets;
        this.adService = adService;
        this.context = context;
        this.address = address;
    }

    @GetMapping
    public String page(@PathVariable UUID id, Authentication auth, HttpServletRequest request, HttpServletResponse response, Model model) {
        Ad ad = editable(id, auth);
        context.fillContext(auth, request, response, model);
        String link = address.main() + "/tickets/" + tickets.secret(id);
        model.addAttribute("ad", ad);
        model.addAttribute("link", link);
        model.addAttribute("qr", QrCode.of(link));
        return "admin/ads/tickets";
    }

    @PostMapping("/renew")
    public String renew(@PathVariable UUID id, Authentication auth, RedirectAttributes flash) {
        editable(id, auth);
        tickets.renew(id);
        flash.addFlashAttribute("success", "Link trocado. O antigo não abre mais.");
        return "redirect:/admin/ads/" + id + "/tickets";
    }

    private Ad editable(UUID id, Authentication auth) {
        Ad ad = adService.findAd(id);
        context.requireEditor(auth, ad.getOrganization().getId());
        return ad;
    }
}
